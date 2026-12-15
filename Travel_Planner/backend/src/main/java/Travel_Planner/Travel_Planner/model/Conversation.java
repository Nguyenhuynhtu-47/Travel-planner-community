package Travel_Planner.Travel_Planner.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;
import Travel_Planner.Travel_Planner.model.enums.ConversationStatus;

@Entity
@Table(name = "conversations", uniqueConstraints = @UniqueConstraint(name = "uk_conversations_user_pair", columnNames = {"user_low_id", "user_high_id"}), indexes = {
    @Index(name = "idx_conversations_low_activity", columnList = "user_low_id,last_message_at,conversation_id"),
    @Index(name = "idx_conversations_high_activity", columnList = "user_high_id,last_message_at,conversation_id")
})
@Getter @Setter @NoArgsConstructor
public class Conversation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "conversation_id")
    private Long conversationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_low_id", nullable = false)
    private User userLow;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_high_id", nullable = false)
    private User userHigh;

    @Column(name = "last_message_sequence", nullable = false)
    private Long lastMessageSequence = 0L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "last_message_id", foreignKey = @ForeignKey(name = "fk_conversations_last_message"))
    private Message lastMessage;

    @Column(name = "last_message_at")
    private LocalDateTime lastMessageAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "conversation_status", nullable = false, length = 16)
    private ConversationStatus status = ConversationStatus.ACCEPTED;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requester_user_id")
    private User requester;

    @Column(name = "request_created_at")
    private LocalDateTime requestCreatedAt;

    @Column(name = "request_declined_at")
    private LocalDateTime requestDeclinedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        validateParticipants();
        if (lastMessageSequence == null) lastMessageSequence = 0L;
    }

    @PreUpdate
    protected void onUpdate() {
        validateParticipants();
        updatedAt = LocalDateTime.now();
    }

    private void validateParticipants() {
        if (userLow == null || userHigh == null || userLow.getUserId() == null
                || userHigh.getUserId() == null || userLow.getUserId() >= userHigh.getUserId()) {
            throw new IllegalStateException("Conversation members must be distinct and ordered by ID");
        }
        if (status == null) throw new IllegalStateException("Conversation status is required");
        getRequestRecipient();
        if (status == ConversationStatus.PENDING && requester == null) {
            throw new IllegalStateException("Pending conversation requires a requester");
        }
    }

    public User getRequestRecipient() {
        if (requester == null) return null;
        if (!includes(requester.getUserId())) {
            throw new IllegalStateException("Requester must be a conversation member");
        }
        return otherUser(requester.getUserId());
    }

    public boolean includes(Integer userId) {
        return userId != null && (userLow.getUserId().equals(userId) || userHigh.getUserId().equals(userId));
    }

    public boolean isAccepted() {
        return status == ConversationStatus.ACCEPTED;
    }

    public void acceptForFriendship() {
        status = ConversationStatus.ACCEPTED;
        requester = null;
        requestDeclinedAt = null;
    }

    public User otherUser(Integer userId) {
        if (userLow.getUserId().equals(userId)) return userHigh;
        if (userHigh.getUserId().equals(userId)) return userLow;
        throw new IllegalArgumentException("User is not a conversation member");
    }
}
