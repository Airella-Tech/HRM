package com.airella.hrm.entity;

import com.airella.hrm.dto.ChatResponseType;
import com.airella.hrm.dto.ConversationHistoryResponse;
import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.Instant;
import java.util.UUID;
import java.util.List;

/**
 * Individual message belonging to a {@link Conversation}.
 */
@Entity
@Table(
        name = "chat_messages",
        indexes = {
                @Index(name = "idx_chat_messages_conv_created", columnList = "conversation_id, created_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = "conversation")
@EqualsAndHashCode(of = "id")
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @Enumerated(EnumType.STRING)
    @Column(name = "sender", nullable = false, length = 20)
    private ConversationHistoryResponse.MessageSender sender;

    @Enumerated(EnumType.STRING)
    @Column(name = "response_type", length = 20)
    private ChatResponseType responseType;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "table_json", columnDefinition = "TEXT")
    private String tableJson;

    @Column(name = "link_label", length = 200)
    private String linkLabel;

    @Column(name = "link_path", length = 500)
    private String linkPath;

    @Column(name = "sources_json", columnDefinition = "TEXT")
    private String sourcesJson;

    @Column(name = "pending_action_id")
    private UUID pendingActionId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public ChatMessage(
            Conversation conversation,
            ConversationHistoryResponse.MessageSender sender,
            ChatResponseType responseType,
            String content
    ) {
        this.conversation = conversation;
        this.sender = sender;
        this.responseType = responseType;
        this.content = content;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
