package com.airella.hrm.entity;

import jakarta.persistence.*;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Persisted chatbot conversation stored in {@code hrm_db_chatbot}.
 * Owned strictly by {@code userId} from the authenticated {@code UserContext}.
 */
@Entity
@Table(
        name = "conversations",
        indexes = {
                @Index(name = "idx_conversations_user_updated", columnList = "user_id, updated_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = "messages")
@EqualsAndHashCode(of = "id")
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "user_role", nullable = false, length = 50)
    private String userRole;


    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "conversation", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("createdAt ASC")
    private List<ChatMessage> messages = new ArrayList<>();

    public Conversation(Long userId, String userRole, String title) {
        this.userId = userId;
        this.userRole = userRole;
        this.title = title;
    }

    public void addMessage(ChatMessage message) {
        this.messages.add(message);
        message.setConversation(this);
    }

    public void touch() {
        this.updatedAt = Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = this.createdAt;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
