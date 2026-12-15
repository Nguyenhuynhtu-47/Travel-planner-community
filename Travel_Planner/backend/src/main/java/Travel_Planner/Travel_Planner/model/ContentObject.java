package Travel_Planner.Travel_Planner.model;

import Travel_Planner.Travel_Planner.model.enums.ContentObjectType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "content_objects", indexes = {
        @Index(name = "idx_content_objects_type_created", columnList = "object_type, created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class ContentObject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "object_id")
    private Long objectId;

    @Enumerated(EnumType.STRING)
    @Column(name = "object_type", nullable = false, length = 30)
    private ContentObjectType objectType;

    @OneToOne(mappedBy = "contentObject", fetch = FetchType.LAZY)
    private Post post;

    @OneToOne(mappedBy = "contentObject", fetch = FetchType.LAZY)
    private Itinerary itinerary;

    @OneToOne(mappedBy = "contentObject", fetch = FetchType.LAZY)
    private Activity activity;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public ContentObject(ContentObjectType objectType) {
        this.objectType = objectType;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
