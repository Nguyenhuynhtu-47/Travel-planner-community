package Travel_Planner.Travel_Planner.model;

import jakarta.persistence.*;
import lombok.*;
import Travel_Planner.Travel_Planner.model.enums.ContentObjectType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "activities",
    indexes = {
        @Index(name = "idx_activities_coordinates", columnList = "latitude, longitude"),
        @Index(name = "idx_activities_canonical_place", columnList = "canonical_place_id"),
        @Index(name = "idx_activities_day_deleted_order", columnList = "day_id, deleted_at, display_order")
    }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Activity {

    public Activity(Integer activityId, ItineraryDay itineraryDay, Place place, String name,
                    String description, LocalTime startTime, LocalTime endTime, BigDecimal cost,
                    Integer displayOrder, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.activityId = activityId;
        this.itineraryDay = itineraryDay;
        this.place = place;
        this.name = name;
        this.description = description;
        this.startTime = startTime;
        this.endTime = endTime;
        this.cost = cost;
        this.displayOrder = displayOrder;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "activity_id")
    private Integer activityId;

    @OneToOne(fetch = FetchType.LAZY, cascade = CascadeType.PERSIST, optional = false)
    @JoinColumn(name = "object_id", nullable = false, unique = true)
    @Builder.Default
    private ContentObject contentObject = new ContentObject(ContentObjectType.ACTIVITY);

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "day_id", nullable = false)
    private ItineraryDay itineraryDay;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "canonical_place_id", nullable = true)
    private Place place;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "location_name", length = 150)
    private String locationName;

    @Column(name = "location_address", length = 255)
    private String locationAddress;

    @Column(name = "latitude", precision = 10, scale = 7)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 10, scale = 7)
    private BigDecimal longitude;

    @Column(name = "place_id", length = 100)
    private String placeId;

    @Column(name = "location_provider", length = 30)
    private String locationProvider;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "start_time")
    private LocalTime startTime;

    @Column(name = "end_time")
    private LocalTime endTime;

    @Column(name = "cost", nullable = false, precision = 15, scale = 2)
    @Builder.Default
    private BigDecimal cost = BigDecimal.ZERO;

    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @Column(name = "visited", nullable = false, columnDefinition = "boolean default false")
    @Builder.Default
    private Boolean visited = false;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        if (contentObject == null) contentObject = new ContentObject(ContentObjectType.ACTIVITY);
        if (contentObject.getObjectType() != ContentObjectType.ACTIVITY) {
            throw new IllegalStateException("Activity must reference an ACTIVITY content object");
        }
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        if (this.cost == null) {
            this.cost = BigDecimal.ZERO;
        }
        if (this.visited == null) {
            this.visited = false;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
