package Travel_Planner.Travel_Planner.model;

import Travel_Planner.Travel_Planner.model.enums.MessageType;
import Travel_Planner.Travel_Planner.model.enums.ContentObjectType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name = "messages", uniqueConstraints = {
    @UniqueConstraint(name = "uk_messages_conversation_sequence", columnNames = {"conversation_id", "sequence_number"}),
    @UniqueConstraint(name = "uk_messages_sender_client_id", columnNames = {"sender_user_id", "client_message_id"})
}, indexes = {
    @Index(name = "idx_messages_sender_created", columnList = "sender_user_id,created_at"),
    @Index(name = "idx_messages_share_object_batch", columnList = "share_object_id,share_batch_id")
})
@Getter @Setter @NoArgsConstructor
public class Message {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "message_id")
    private Long messageId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @Column(name = "sequence_number", nullable = false)
    private Long sequenceNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_user_id", nullable = false)
    private User sender;

    @Column(name = "client_message_id", nullable = false, length = 36)
    private String clientMessageId;

    @Column(name = "share_batch_id", length = 64)
    private String shareBatchId;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "message_type", nullable = false, length = 16)
    private MessageType messageType = MessageType.TEXT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "share_object_id", foreignKey = @ForeignKey(name = "fk_messages_share_object"))
    private ContentObject shareObject;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Null rows are legacy and remain visible; false means only the sender may read this message.
    @Column(name = "recipient_visible")
    private Boolean recipientVisible = true;

    @PrePersist
    protected void onCreate() {
        validateShare();
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (messageType == null) messageType = MessageType.TEXT;
    }

    @PreUpdate
    protected void validateShare() {
        if (messageType == MessageType.SHARE) {
            if (shareObject == null || shareObject.getObjectId() == null
                    || (shareObject.getObjectType() != ContentObjectType.POST
                        && shareObject.getObjectType() != ContentObjectType.ITINERARY)) {
                throw new IllegalStateException("Share requires an existing POST or ITINERARY content object");
            }
        } else if (shareObject != null || shareBatchId != null) {
            throw new IllegalStateException("Text messages cannot reference shared content or a share batch");
        }
    }

    public boolean isShare() {
        return MessageType.SHARE.equals(messageType);
    }
}

