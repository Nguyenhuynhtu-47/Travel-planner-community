package Travel_Planner.Travel_Planner.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import java.time.LocalDateTime;

@Entity
@Table(name = "itinerary_categories", uniqueConstraints =
        @UniqueConstraint(name = "uk_itinerary_category_name", columnNames = "name"))
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class ItineraryCategory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "category_id")
    private Long categoryId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "icon_code", nullable = false, length = 100)
    @ColumnDefault("'category'")
    @Builder.Default
    private String iconCode = "category";

    @Column(name = "is_active", nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
        if (active == null) active = true;
        if (iconCode == null || iconCode.isBlank()) iconCode = "category";
        normalizeName();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
        normalizeName();
    }

    private void normalizeName() {
        if (name != null) name = name.trim();
    }
}
