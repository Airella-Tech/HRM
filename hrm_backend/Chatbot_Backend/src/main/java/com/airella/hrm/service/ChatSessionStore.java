package com.airella.hrm.service;

import com.airella.hrm.dto.ConversationHistoryResponse.MessageItem;
import com.airella.hrm.security.UserContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Temporary, in-memory chat state. Nothing here is written to the database.
 * A chat is visible only to the login (JWT) that created it, so a new login starts fresh.
 * Chats are also lost when the service restarts or after the idle timeout.
 */
@Component
public class ChatSessionStore {

    private static final int MAX_MESSAGES_PER_CHAT = 100;

    private final Map<UUID, ChatSession> sessions = new ConcurrentHashMap<>();
    private final Duration idleTimeout;

    public ChatSessionStore(@Value("${chat.session-idle-minutes:120}") long idleMinutes) {
        this.idleTimeout = Duration.ofMinutes(idleMinutes);
    }

    /** A new chat. It is kept only after the first successful {@link #append}. */
    public ChatSession newSession(UserContext user, String area, String title) {
        return new ChatSession(UUID.randomUUID(), user.userId(), area, loginKey(user), title);
    }

    public Optional<ChatSession> find(UserContext user, String area, UUID id) {
        purgeExpired();
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(sessions.get(id))
                .filter(session -> session.belongsTo(user, area));
    }

    public List<ChatSession> list(UserContext user, String area) {
        purgeExpired();
        return sessions.values().stream()
                .filter(session -> session.belongsTo(user, area))
                .sorted(Comparator.comparing(ChatSession::updatedAt).reversed())
                .toList();
    }

    public void append(ChatSession session, MessageItem... items) {
        session.add(items);
        sessions.put(session.id(), session);
    }

    public void delete(ChatSession session) {
        sessions.remove(session.id());
    }

    private void purgeExpired() {
        Instant cutoff = Instant.now().minus(idleTimeout);
        sessions.values().removeIf(session -> session.updatedAt().isBefore(cutoff));
    }

    /** Hash of the login token, so the raw JWT is not kept in the store. */
    private static String loginKey(UserContext user) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(String.valueOf(user.jwt()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    public static final class ChatSession {
        private final UUID id;
        private final Long userId;
        private final String area;
        private final String loginKey;
        private final String title;
        private final Instant createdAt = Instant.now();
        private final List<MessageItem> messages = new ArrayList<>();
        private volatile Instant updatedAt = createdAt;

        private ChatSession(UUID id, Long userId, String area, String loginKey, String title) {
            this.id = id;
            this.userId = userId;
            this.area = area;
            this.loginKey = loginKey;
            this.title = title;
        }

        public UUID id() { return id; }
        public String title() { return title; }
        public Instant createdAt() { return createdAt; }
        public Instant updatedAt() { return updatedAt; }

        public synchronized List<MessageItem> messages() {
            return List.copyOf(messages);
        }

        private synchronized void add(MessageItem... items) {
            messages.addAll(List.of(items));
            while (messages.size() > MAX_MESSAGES_PER_CHAT) {
                messages.remove(0);
            }
            updatedAt = Instant.now();
        }

        private boolean belongsTo(UserContext user, String requestedArea) {
            return userId.equals(user.userId())
                    && area.equals(requestedArea)
                    && loginKey.equals(loginKey(user));
        }
    }
}
