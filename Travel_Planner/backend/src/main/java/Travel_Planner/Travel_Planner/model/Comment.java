package Travel_Planner.Travel_Planner.model;

import Travel_Planner.Travel_Planner.model.enums.CommentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "comments", indexes = {
        @Index(name = "idx_comments_object_root_page",
                columnList = "object_id, parent_comment_id, status, created_at, comment_id"),
        @Index(name = "idx_comments_object_thread_page",
                columnList = "object_id, root_comment_id, status, created_at, comment_id"),
        @Index(name = "idx_comments_parent", columnList = "parent_comment_id"),
        @Index(name = "idx_comments_object_status", columnList = "object_id, status")
})
@Getter
@Setter
@Builder
@AllArgsConstructor
public class Comment {

    public Comment() { }

    public Comment(Integer commentId, User user, ContentObject contentObject, Comment parentComment,
                   Comment rootComment, String content, CommentStatus status,
                   LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.commentId = commentId;
        this.user = user;
        this.contentObject = contentObject;
        this.parentComment = parentComment;
        this.rootComment = rootComment;
        this.content = content;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "comment_id")
    private Integer commentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "object_id", nullable = false)
    private ContentObject contentObject;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_comment_id")
    private Comment parentComment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "root_comment_id")
    private Comment rootComment;

    @Column(name = "content", columnDefinition = "TEXT", nullable = false)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private CommentStatus status = CommentStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (status == null) status = CommentStatus.ACTIVE;
        if (parentComment == null) rootComment = null;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
