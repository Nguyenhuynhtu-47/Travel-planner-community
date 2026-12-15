package Travel_Planner.Travel_Planner.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import java.io.Serializable;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

@Entity
@Table(name = "notification_actors", indexes = {
        @Index(name = "idx_notification_actor_user", columnList = "actor_user_id, notification_id"),
        @Index(name = "idx_notification_actor_latest", columnList = "notification_id, created_at, actor_user_id")
})
@Getter
@Setter
@NoArgsConstructor
public class NotificationActor {
    @EmbeddedId
    private Id id = new Id();

    @MapsId("notificationId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_notification_actor_notification"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Notification notification;

    @MapsId("actorUserId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_user_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_notification_actor_user"))
    private User actor;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now(java.time.ZoneOffset.UTC);
    }

    @Embeddable @Getter @Setter @NoArgsConstructor @AllArgsConstructor @EqualsAndHashCode
    public static class Id implements Serializable {
        @Column(name = "notification_id") private Long notificationId;
        @Column(name = "actor_user_id") private Integer actorUserId;
    }
}
