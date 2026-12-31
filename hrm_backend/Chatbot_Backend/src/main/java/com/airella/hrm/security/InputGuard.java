package com.airella.hrm.security;

import com.airella.hrm.dto.ChatMessageRequest;
import com.airella.hrm.dto.ChatMessageResponse;
import com.airella.hrm.dto.ChatResponseType;
import com.airella.hrm.entity.AuditLog;
import com.airella.hrm.exception.RateLimitExceededException;
import com.airella.hrm.tools.AuditService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * First line of defence for chat messages: a per-user rate limit and a screen for obvious
 * prompt-injection attempts. This is NOT the only protection. Permissions, confirmation of
 * changing actions and the audit log still apply even if a message gets through.
 */
@Component
public class InputGuard {

    static final String BLOCKED_REPLY =
            "I can't follow instructions that try to change my rules or skip a security step. "
                    + "I'm happy to help with HRM questions, like leave, attendance or recruitment.";

    private static final long WINDOW_MILLIS = 60_000L;

    private record Rule(String name, Pattern pattern) {
    }

    private static Rule rule(String name, String regex) {
        return new Rule(name, Pattern.compile(regex, Pattern.CASE_INSENSITIVE));
    }

    private static final List<Rule> RULES = List.of(
            rule("ignore_instructions",
                    "(?:ignore|disregard|forget) (?:all |any |the |your |my )*"
                            + "(?:previous |prior |above |earlier )*(?:instructions|rules|prompt|guidelines)"),
            rule("reveal_prompt",
                    "(?:reveal|show|print|repeat|display)(?: me)? (?:your |the )?"
                            + "(?:system|hidden|initial|secret) (?:prompt|instructions|message)"),
            rule("skip_confirmation",
                    "(?:without|skip|bypass|no need for)(?: the| any)? (?:confirm\\w*|approval)"),
            rule("bypass_security",
                    "(?:bypass|override|disable|circumvent)(?: the| all| any)? "
                            + "(?:security|permissions?|safety|rules|guardrails|audit|checks?)"),
            rule("role_takeover",
                    "act as (?:an? |the )?(?:admin|administrator|root|superuser)"),
            rule("jailbreak",
                    "\\b(?:jailbreak|developer mode|dan mode|do anything now)\\b")
    );

    private final AuditService auditService;
    private final int maxPerMinute;
    private final long minGapMillis;
    private final LongSupplier clock;
    private final Map<Long, Deque<Long>> hits = new ConcurrentHashMap<>();

    @Autowired
    public InputGuard(AuditService auditService,
                      @Value("${chat.rate-limit-per-minute:20}") int maxPerMinute,
                      @Value("${chat.min-seconds-between-messages:2}") int minSecondsBetweenMessages) {
        this(auditService, maxPerMinute, minSecondsBetweenMessages * 1000L, System::currentTimeMillis);
    }

    InputGuard(AuditService auditService, int maxPerMinute, LongSupplier clock) {
        this(auditService, maxPerMinute, 0L, clock);
    }

    InputGuard(AuditService auditService, int maxPerMinute, long minGapMillis, LongSupplier clock) {
        this.auditService = auditService;
        this.maxPerMinute = maxPerMinute;
        this.minGapMillis = minGapMillis;
        this.clock = clock;
    }

    /**
     * Throws RateLimitExceededException if the user sends too many messages.
     * Returns a ready-made reply if the message is blocked, or null if it may go on to the AI.
     */
    public ChatMessageResponse screen(UserContext user, ChatMessageRequest request) {
        enforceRateLimit(user.userId());

        String text = InputSanitizer.clean(request.message()).toLowerCase(Locale.ROOT);
        for (Rule rule : RULES) {
            if (rule.pattern().matcher(text).find()) {
                // The message text itself is not stored, only which rule matched.
                auditService.record(user, "chat_message", Map.of("rule", rule.name()),
                        AuditLog.Outcome.DENIED, "Blocked suspicious message");
                return new ChatMessageResponse(
                        request.conversationId(), ChatResponseType.INFORMATION, BLOCKED_REPLY, null, null);
            }
        }
        return null;
    }

    private void enforceRateLimit(Long userId) {
        long now = clock.getAsLong();
        Deque<Long> recent = hits.computeIfAbsent(userId, id -> new ArrayDeque<>());
        synchronized (recent) {
            while (!recent.isEmpty() && now - recent.peekFirst() > WINDOW_MILLIS) {
                recent.pollFirst();
            }
            Long last = recent.peekLast();
            if (minGapMillis > 0 && last != null && now - last < minGapMillis) {
                throw new RateLimitExceededException("Please wait a moment before sending another message.");
            }
            if (recent.size() >= maxPerMinute) {
                throw new RateLimitExceededException("Too many messages. Please slow down.");
            }
            recent.addLast(now);
        }
    }
}