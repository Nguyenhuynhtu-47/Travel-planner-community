# JPA Entity Audit — Travel Planner

## Current implementation correction — 2026-12-07

This current-source addendum supersedes prior statements in this report that application startup runners or SQL resources still own schema DDL. The current backend scan has no executable schema DDL in startup Java and no active `.sql` resource/framework. Hibernate `validate` is configured for default, test, and production; Hibernate `create` is exercised only by the identity/emptiness-verified disposable path. Entity contract tests cover exactly 41 entities and tables, 30 `EnumType.STRING` fields, 5 `@MapsId`, 2 `@EmbeddedId`, relationship/cascade contracts, and indexes. Runner-owned index declarations now have corresponding Entity metadata, including admin, token, session, and email-change indexes. No bulk enum, FK, default, timestamp, collation, uniqueness, or column-type conversion was made in this implementation follow-up.

The current query/service evidence supports keeping both target FK columns nullable and retaining generated `NO ACTION`: Place deletion is soft-hide; AdministrativeArea deletion is soft-inactivation and is blocked while child areas or Places remain; administrative-area unlink is an explicit update to null. No current service hard-deletes these parents. Do not adopt historical runner `SET NULL` actions or cascade actions merely to recreate old DDL. `DestinationConsolidationMigrationRunner` is now opt-in, data-only, transactional and idempotent for missing canonical links; its legacy contraction always throws and no longer performs schema DDL. `admin_role_guard` has no current application consumer or drop path; any actual environment object state remains unverified. The category icon is still Entity-mapped and no legacy SQL is executed.

Older sections below are retained as historical inspection context. Where those sections describe the former DDL-owning runners, SQL resources, or old Hibernate `update` profiles, they no longer describe current code. The current cutover remains blocked on per-environment metadata, DBA-approved semantics, and backup/restore evidence; no protected database was accessed.

**Audit date:** 2026-12-07  
**Scope:** Read-only static audit of backend JPA entities, mappings, Hibernate configuration, schema-affecting runners/resources, and the prior schema risk reports.  
**Decision context:** JPA Entity mappings are intended to become the sole schema-definition authority; Hibernate `create` is intended only for controlled fresh schemas, `validate` for protected schemas, and `update` is not an upgrade mechanism.

> [!WARNING]
> This report does not assert the current shape or contents of any database. No project database or `.env` was accessed; no application, Spring startup, tests, Hibernate DDL, SQL, or schema/data mutation was run. Existing database observations are labelled historical and are not treated as current state.

## 1. Executive Summary

The backend contains **41 JPA entity classes mapping 41 tables** in `Travel_Planner.Travel_Planner.model`. There are **76 relationship annotation declarations** (8 `@OneToOne`, 2 `@OneToMany`, 66 `@ManyToOne`), 71 `@JoinColumn` declarations, 5 `@MapsId` declarations, and no `@ManyToMany`/`@JoinTable`. The relationship declarations include both owning and inverse sides; 76 is not a count of independent FK constraints.

Mapping inventory also found 55 `@Index` declarations, 21 `@UniqueConstraint` declarations, 8 `unique=true` occurrences, 4 explicit `@ForeignKey` declarations, 30 `@Enumerated` declarations, 2 `@EmbeddedId` mappings, 5 `@MapsId` mappings, one `@ColumnDefault`, one Hibernate `@OnDelete`, and 16 `columnDefinition` usages. No `@Check`, `@Formula`, `@Transient`, or `@Convert` was found in the model tree. The entity-level enumeration is complete for `@Entity` classes under `backend/src/main/java/Travel_Planner/Travel_Planner/model`; it is source inventory, not a Hibernate boot result.

**Current readiness:** JPA/Hibernate is the only active application schema authority and the disposable create/validate/full-startup rehearsal has been recorded in the implementation report. This static entity inventory still does not prove protected-environment parity. Local/Test/Production cutover remains **NOT READY** until authorized metadata baselines and owner/DBA decisions/recovery evidence are available. The old paragraph's profile and runner findings are historical and superseded by the current implementation correction above.

No conclusively proven entity annotation that makes Hibernate unable to construct mappings was found by static inspection; however, **fresh-schema completeness and `validate` correctness remain unverified**, and the split ownership below is a deployment blocker. `validate` is not a schema diff: it does not prove index definitions, uniqueness semantics, FK delete rules, SQL defaults, collation, generated expressions, or absence of extra objects. A separate approved metadata comparison is necessary.

### Short readiness matrix

| Area | Count / assessment | P0 | P1 | P2 | P3 |
|---|---:|---:|---:|---:|---:|
| Entity inventory | 41 entities / 41 mapped tables | 0 | 1 | 2 | 0 |
| Relationships | 76 relationship annotation declarations | 0 | 1 | 2 | 0 |
| Indexes / constraints | 55 `@Index`, 21 `@UniqueConstraint`, 8 `unique=true`, 4 explicit `@ForeignKey` | 0 | 2 | 0 | 0 |
| Schema ownership | 17 startup/manual components (12 `*MigrationRunner`, backfill runner, seeder, postprocessor, 2 SQL files) | 2 | 5 | 2 | 1 |
| **Total distinct findings** | **18 findings, severity assigned below** | **2** | **9** | **6** | **1** |

The summary counts audit findings, not every individual annotation or schema object. The P0/P1/P2 findings and affected source are enumerated in §9. The single P3 is a consistency/documentation improvement and does not block a controlled migration rehearsal.

## 2. Entity Inventory

All listed entity classes are in package `Travel_Planner.Travel_Planner.model`. Table name and key below are source declarations; the file link opens the entity source. Every entity uses field access (the mapping annotations, including `@Id`, are on fields). An omitted `@Table(name=...)` or `@Column(name=...)` means Hibernate applies its implicit/physical naming conventions; the effective identifier must be confirmed under the exact Hibernate/Spring Boot version and naming strategy before relying on it.

| Entity | Table | Primary key (Java type; generation) | Source |
|---|---|---|---|
| Activity | `activities` | `activityId` (`Integer`; IDENTITY) | [Activity.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Activity.java) |
| AdministrativeArea | `administrative_areas` | `areaId` (`Long`; IDENTITY) | [AdministrativeArea.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/AdministrativeArea.java) |
| AnnouncementRead | `announcement_reads` | `Id` (`@EmbeddedId`; `announcementId` + `userId`) | [AnnouncementRead.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/AnnouncementRead.java) |
| AuditLog | `audit_logs` | `logId` (`Long`; IDENTITY) | [AuditLog.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/AuditLog.java) |
| Comment | `comments` | `commentId` (`Integer`; IDENTITY) | [Comment.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Comment.java) |
| ContentObject | `content_objects` | `objectId` (`Long`; IDENTITY) | [ContentObject.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/ContentObject.java) |
| Conversation | `conversations` | `conversationId` (`Long`; IDENTITY) | [Conversation.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Conversation.java) |
| ConversationReadState | `conversation_read_states` | `id` (`@EmbeddedId`; `conversationId` + `userId`) | [ConversationReadState.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/ConversationReadState.java) |
| EmailChangeRequest | `email_change_requests` | `id` (`Long`; IDENTITY) | [EmailChangeRequest.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/EmailChangeRequest.java) |
| EmailVerificationToken | `email_verification_tokens` | `tokenId` (`Long`; IDENTITY) | [EmailVerificationToken.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/EmailVerificationToken.java) |
| Favorite | `favorites` | `favoriteId` (`Integer`; IDENTITY) | [Favorite.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Favorite.java) |
| Follow | `follows` | `followId` (`Integer`; IDENTITY) | [Follow.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Follow.java) |
| Friendship | `friendships` | `friendshipId` (`Long`; IDENTITY) | [Friendship.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Friendship.java) |
| Itinerary | `itineraries` | `itineraryId` (`Integer`; IDENTITY) | [Itinerary.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Itinerary.java) |
| ItineraryAccessGrant | `itinerary_access_grants` | `grantId` (`Long`; IDENTITY) | [ItineraryAccessGrant.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/ItineraryAccessGrant.java) |
| ItineraryCategory | `itinerary_categories` | `categoryId` (`Long`; IDENTITY) | [ItineraryCategory.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/ItineraryCategory.java) |
| ItineraryDay | `itinerary_days` | `dayId` (`Integer`; IDENTITY) | [ItineraryDay.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/ItineraryDay.java) |
| ItineraryPlace | `itinerary_places` | `id` (`Long`; IDENTITY) | [ItineraryPlace.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/ItineraryPlace.java) |
| ItineraryShare | `itinerary_shares` | `shareId` (`Integer`; IDENTITY) | [ItineraryShare.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/ItineraryShare.java) |
| MediaAsset | `media_assets` | `mediaAssetId` (`Long`; IDENTITY) | [MediaAsset.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/MediaAsset.java) |
| Message | `messages` | `messageId` (`Long`; IDENTITY) | [Message.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Message.java) |
| Notification | `notifications` | `notificationId` (`Long`; IDENTITY) | [Notification.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Notification.java) |
| NotificationLikeActor | `notification_like_actors` | `notificationLikeActorId` (`Long`; IDENTITY) | [NotificationLikeActor.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/NotificationLikeActor.java) |
| OfflineDownload | `offline_downloads` | `downloadId` (`Integer`; IDENTITY) | [OfflineDownload.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/OfflineDownload.java) |
| PasswordResetToken | `password_reset_tokens` | `tokenId` (`Long`; IDENTITY) | [PasswordResetToken.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/PasswordResetToken.java) |
| Place | `places` | `placeId` (`Long`; IDENTITY) | [Place.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Place.java) |
| PlaceProviderMapping | `place_provider_mappings` | `mappingId` (`Long`; IDENTITY) | [PlaceProviderMapping.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/PlaceProviderMapping.java) |
| Post | `posts` | `postId` (`Long`; IDENTITY) | [Post.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Post.java) |
| PostLike | `post_likes` | `likeId` (`Long`; IDENTITY) | [PostLike.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/PostLike.java) |
| PostMedia | `post_media` | `postMediaId` (`Long`; IDENTITY) | [PostMedia.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/PostMedia.java) |
| PostReport | `post_reports` | `reportId` (`Long`; IDENTITY) | [PostReport.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/PostReport.java) |
| Rating | `ratings` | `ratingId` (`Integer`; IDENTITY) | [Rating.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Rating.java) |
| SavedItinerary | `saved_itineraries` | `saveId` (`Integer`; IDENTITY) | [SavedItinerary.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/SavedItinerary.java) |
| SystemAnnouncement | `system_announcements` | `announcementId` (`Long`; IDENTITY) | [SystemAnnouncement.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/SystemAnnouncement.java) |
| SystemSetting | `system_settings` | `settingKey` (`String`; assigned) | [SystemSetting.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/SystemSetting.java) |
| User | `users` | `userId` (`Integer`; IDENTITY) | [User.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/User.java) |
| UserBlock | `user_blocks` | `blockId` (`Long`; IDENTITY) | [UserBlock.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/UserBlock.java) |
| UserDeviceToken | `user_device_tokens` | `deviceTokenId` (`Long`; IDENTITY) | [UserDeviceToken.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/UserDeviceToken.java) |
| UserIdentity | `user_identities` | `identityId` (`Integer`; IDENTITY) | [UserIdentity.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/UserIdentity.java) |
| UserMessagingSettings | `user_messaging_settings` | `userId` (`Integer`; shared PK / `@MapsId`) | [UserMessagingSettings.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/UserMessagingSettings.java) |
| UserSession | `user_sessions` | `sessionId` (`String`, 36; assigned) | [UserSession.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/UserSession.java) |

## 3. Column Mapping Audit

### 3.1 Mapping rules and SQL type expectations

The entity source uses field access. Fields annotated `@Column(name=...)` explicitly establish the physical column identifier; fields without a name use the implicit logical name and the Spring Boot/Hibernate physical naming strategy. Common Spring Boot defaults convert camel case identifiers to snake case, but no explicit `PhysicalNamingStrategy` or `ImplicitNamingStrategy` was found in the inspected properties/configuration. Treat that as a framework default, not a project-pinned contract.

| Java mapping | Expected MySQL family (dialect-dependent) | Audit notes |
|---|---|---|
| `Integer` / `int` | `INT` | Used by several IDs and counts. Nullable Java wrapper does not by itself guarantee SQL `NULL` when the field has `nullable=false` or is an association key. |
| `Long` / `long` | `BIGINT` | Used by IDs, counters, and sequence-like values. |
| `String` | `VARCHAR(n)` (default length if omitted) | Explicit lengths vary; omitted lengths depend on JPA/Hibernate default (typically 255). `columnDefinition="TEXT"` overrides family for selected large text fields. |
| `Boolean` / `boolean` | Boolean-compatible MySQL type | Exact physical type is dialect-specific; explicit `columnDefinition` appears for `Activity.visited`. Java builder/field defaults are not automatically database defaults. |
| `BigDecimal` | `DECIMAL(p,s)` | Six explicit precision declarations: Activity lat/lon and cost, Itinerary budget, Place lat/lon. Geographic precision is 10,7; money values 15,2. |
| `LocalDate` | `DATE` | No `@Temporal`; java.time types are mapped by Hibernate directly. |
| `LocalDateTime` | `TIMESTAMP`/`DATETIME` family | Exact MySQL DDL representation/precision depends on dialect and provider. Many created/updated values have no database default or `ON UPDATE` declaration in the Entity. |
| `LocalTime` | `TIME` | Used for Activity start/end time. |
| Enums | `VARCHAR(length)` for `EnumType.STRING` | 30 explicit `@Enumerated(EnumType.STRING)` mappings; string lengths must remain large enough for all enum literals. No ordinal mapping was found in entity source. |
| Embedded IDs | Columns of embeddable ID class | `AnnouncementRead.Id` maps `announcement_id` + `user_id`; `ConversationReadStateId` maps `conversation_id` + `user_id`. `@MapsId` reuses those key columns for associations; this is intentional shared-column mapping, not a duplicate-column defect. |

### 3.2 Column surface / field-level evidence

The detailed mappings are declared in the linked entity files in §2. Examples of the schema-shaping metadata are `Activity.java:42-111`, `AdministrativeArea.java` (identity, enum lengths, parent FK and dates), `ItineraryCategory.java` (icon default), `Place.java` (coordinates and named FK), `SystemAnnouncement.java:23-43` (implicit column names), and `AnnouncementRead.java:14-24` (embedded/composite key). The following source-derived rules apply across all 41 files:

- Fields with no `@Column` still map as persistent columns unless excluded by JPA semantics. They inherit the field name, nullability inference, length/type defaults, and naming strategy behavior. Examples include `Conversation.lastMessageSequence`, `SystemAnnouncement.title/body/type`, and several Java defaults/counters.
- `@Column(nullable=...)` is explicit for many fields. Association optionality and join-column nullability also affect join columns. Absence of `nullable` does not mean that runtime application data is guaranteed non-null; inspect Java type, relationship `optional`, Bean Validation, database default, and existing data separately.
- `@Builder.Default`, field initializers, and `@PrePersist` callbacks initialize Java objects; they are not SQL `DEFAULT` clauses. Only the explicit `@ColumnDefault` on `ItineraryCategory.iconCode` and SQL `columnDefinition` defaults express database-side default intent in Entity metadata. Runner DDL sometimes supplies additional defaults not represented in the Entity.
- `updatable=false` is an ORM DML restriction, not a database immutable constraint. The entity uses multiple `@PrePersist`/`@PreUpdate` callbacks for timestamps/default values; callbacks do not affect schema generation.
- `TEXT`, boolean defaults, timestamp precision/defaults and `ON UPDATE` behavior are not portable across SQL dialects. `columnDefinition` embeds dialect-oriented SQL and needs fresh-create rehearsal against the production MySQL family/version.
- No entity inheritance hierarchy with `@MappedSuperclass`, `@Inheritance`, `@SecondaryTable`, or `@AttributeOverride` was found during source review. The two embeddable ID classes are nested in entity types. No entity field uses `@Formula`, `@Transient`, or `@Convert`.

> [!NOTE]
> The project contains 41 entity mapping source files, not 41 independently verified physical tables in a live database. The physical schema, actual defaults, collation, indexes and constraints are not asserted by this static audit.

## 4. Relationship Audit

### 4.1 Inventory and semantics

Direct annotation count in the model tree: `@OneToOne` 8, `@OneToMany` 2, `@ManyToOne` 66, `@ManyToMany` 0, `@JoinColumn` 71, `@JoinTable` 0, `@MapsId` 5. The 8 one-to-one and 2 one-to-many include inverse `mappedBy` sides; these do not independently create a child FK. Most owning join columns do not specify an explicit FK name or `@ForeignKey`, so generated names are provider/database-version dependent. For most relationships, there is no Entity-level delete action. The single Hibernate-specific `@OnDelete` occurrence is `NotificationLikeActor.notification` (`CASCADE`).

| Relationship pattern | Source → target / FK | Nullable/uniqueness and notes |
|---|---|---|
| Activity content object | `activities.object_id` → `content_objects.object_id` | One-to-one owner, `nullable=false`, `unique=true`; cascade `PERSIST`; inverse `ContentObject.activity`. |
| Itinerary content object | `itineraries.object_id` → `content_objects.object_id` | One-to-one owner, `nullable=false`, `unique=true`; cascade `PERSIST`; inverse `ContentObject.itinerary`. |
| Post content object | `posts.object_id` → `content_objects.object_id` | One-to-one owner, non-null/unique; cascade `PERSIST, REMOVE`; inverse `ContentObject.post`. Removal cascade affects associated entity lifecycle, so validate intended ownership. |
| Activity place | `activities.canonical_place_id` → `places.place_id` | Nullable `ManyToOne`; no JPA `@ForeignKey` name or delete action; runner independently creates the same FK with `ON DELETE SET NULL`. |
| Place administrative area | `places.administrative_area_id` → `administrative_areas.area_id` | Entity declares named FK `fk_places_admin_area`; runner also creates it with `ON DELETE SET NULL`; no Entity delete rule. `Place.administrativeArea` is EAGER while most associations are LAZY. |
| Administrative-area hierarchy | `administrative_areas.parent_id` → same table `area_id` | Nullable parent; `children` is inverse (`mappedBy="parent"`), `cascade=ALL`, `LAZY`. Cascade can propagate removes from a parent through children and requires explicit confirmation of catalog deletion semantics. |
| Place provider mappings | `place_provider_mappings.place_id` → `places.place_id` | Owning `ManyToOne` plus inverse `Place.providerMappings` with `cascade=ALL`, `orphanRemoval=true`; child rows are lifecycle-owned by Place according to mapping. No Entity on-delete action. |
| Notification like actor | `notification_like_actors.notification_id` → `notifications.notification_id` | `@OnDelete(CASCADE)` appears only here; inspect generated FK and DB enforcement in isolated rehearsal. Another user association references `actor_user_id`. |
| Shared/composite IDs | `announcement_reads` → announcement/user; `conversation_read_states` → conversation/user; `user_messaging_settings` → user | `@EmbeddedId`/`@MapsId` reuse key columns. Verify constraint names and not-null behavior against actual generated metadata; source does not explicitly name these FKs. |
| Remaining many-to-one associations | User/content/itinerary/activity/message/post/place and self references to their mapped parent tables | Primarily LAZY, explicit `@JoinColumn(name=..., nullable=false)` on ownership fields; no `@JoinTable`/many-to-many. See individual entity source links in §2 for exact fields, join-column names and optionality. |

### 4.2 Relationship risks

1. **Duplicate canonical Place FK ownership (P1):** `Activity.place` and `DestinationConsolidationMigrationRunner` describe/create the same logical association. Entity omits constraint name and `SET NULL`; runner creates named `fk_activities_canonical_place ... ON DELETE SET NULL` with name-oriented existence checking. The prior [duplicate-FK audit](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/audit/duplicate-activity-canonical-place-fk-audit.md) documents historical read-only evidence of two such FKs in the local DB snapshot as of 2026-12-06. This audit did not connect or confirm current state. Do not remove either FK based on name alone; business delete semantics and every referencing FK must be evaluated first.
2. **Place deletion semantics (P1):** `Place` is referenced by `Activity`, `ItineraryPlace`, and `PlaceProviderMapping`; a historical snapshot reported restrictive `NO ACTION` constraints for some references, while the source mapping has a `SET NULL` runner action for administrative-area association and `orphanRemoval` for provider mappings. Application Place deletion is described as soft-hide in prior audit. Hard deletion must not be inferred safe from one FK's action.
3. **Cascade semantics (P2):** `AdministrativeArea.children` uses cascade `ALL`; `Place.providerMappings` uses cascade `ALL` and orphan removal; Post owns `ContentObject` with remove cascade; Hibernate `@OnDelete(CASCADE)` is set for notification actor associations. Confirm product-level retention and delete behavior for these relationships; cascade is not synonymous with a database `ON DELETE` action in every mapping.
4. **Potential column sharing is mostly intentional:** `@MapsId` with embedded IDs and `UserMessagingSettings.userId` shared PK map one physical key to both identifier and association. Validate mapping at Hibernate boot; do not “fix” by renaming or duplicating join columns.
5. **Ordering cycles:** Entity graph has cyclic references (e.g., `Conversation.lastMessage` vs `Message.conversation`; content object to its one-to-one subtypes; user/profile references). Relational databases permit cyclic FK graphs, but fresh schema creation ordering and insert/update behavior must be confirmed against MySQL metadata and deferred constraint capabilities. No data-preserving order can be claimed from static source alone.

## 5. Index and Constraint Audit

### 5.1 Source inventory

Static annotation counts from model classes: 55 `@Index` declarations, 21 `@UniqueConstraint` declarations, 8 `unique=true` attributes, and 4 explicit `@ForeignKey` declarations. These counts overlap conceptually and are **not additive object counts**. Column-level `unique=true` may create implicit unique keys with provider-generated names. Each `@ManyToOne`/`@OneToOne` owning association can imply an FK constraint even without an explicit `@ForeignKey`. No `@Check` was found.

**Ownership classification:**

1. **Entity explicit:** named table-level indexes/unique constraints and explicit `unique`, `nullable`, FK names, `@ColumnDefault`, enum and SQL-type metadata in model classes.
2. **Hibernate inferred:** unnamed entity table/column identifiers, implicit FK names, association FKs, unique constraints from `unique=true`, identifier column DDL, string default length and SQL temporal/boolean families.
3. **Runner-created:** indexes/FKs/columns/tables described in §7. Several duplicate Entity indexes or FK objects by intent, and several runner-created definitions have descending sort order, SQL defaults, delete rules, charset/collation or other details not fully expressed in Entity metadata.
4. **SQL-resource-created:** `itinerary_categories.icon_code` addition; `admin_role_guard` drop (and its verification query). They are not automatically executed by Spring or a migration framework.
5. **Unresolved current physical ownership:** Without a new object-level snapshot, it is not possible to determine which objects exist now, whether multiple definitions coexist, or whether external deployment tooling changes them.

### 5.2 Main risks

- **Definition mismatch despite equal names:** Hibernate validation does not establish that an index has the expected column sequence, uniqueness, descending order, prefix or included columns. Runner checks described in the historical audit often test only an index/FK name or table presence.
- **FK naming drift:** Many relationships leave names to Hibernate/database naming. Names can vary across provider versions and database state. Stable names are useful operationally, but should be set only with agreed FK ownership; do not use a name-only check as semantic equivalence.
- **Unique keys:** table/column unique mappings exist alongside runner/SQL unique keys. Confirm overlap by actual target table/column set, not by name. Verify pre-existing duplicates before adding uniqueness; Entity metadata cannot resolve data violations.
- **Delete actions:** JPA association mapping usually expresses object navigation/nullability, not database `ON DELETE`. `@OnDelete` is a Hibernate extension and is present only once. Runner SQL specifies actions for some FKs; business semantics may differ and require owner approval before adopting Entity-side DDL.
- **Descending indexes:** several custom indexes include `created_at DESC`; `@Index.columnList` can express column ordering as text but whether the supported Hibernate/MySQL versions render/validate it identically is unverified. It must not be silently replaced by an ascending index if query behavior depends on it.
- **Unmapped infrastructure:** `admin_role_guard`, legacy `destinations` and legacy columns are not modeled as active JPA entities. They require a planned retirement/data migration path, not automatic Hibernate creation.

## 6. Hibernate Configuration Audit

### 6.1 Observed static settings

| Source | Observed configuration | Audit result |
|---|---|---|
| `backend/src/main/resources/application.properties` | `spring.jpa.hibernate.ddl-auto=update`; datasource URL/driver/user/password are property/environment based; `app.seed.enabled=true`; administrative-area import and Place linking default disabled. | Default profile mutates schema at startup; not a safe long-term upgrade path. No credentials are reproduced here. |
| `backend/src/test/resources/application.properties` | `spring.jpa.hibernate.ddl-auto=update`; seed disabled. | Test contexts may mutate whichever datasource they resolve to; this audit did not run tests or resolve environment credentials. Disposable isolation must be proven per test. |
| `backend/src/main/resources/application-prod.properties` | `spring.jpa.hibernate.ddl-auto=validate`; seed disabled; import/link runners disabled. | Hibernate is not intended to mutate production schema, but custom pre-JPA runners remain active and other runners are post-EMF. This does not itself prove a safe deployment. |
| `TravelPlannerApplication` | `@SpringBootApplication` at package root `Travel_Planner.Travel_Planner`. | Default component and entity scanning covers descendant packages, including `model`; no explicit `@EntityScan`/persistence.xml was found. |
| `pom.xml` | Spring Boot Data JPA + MySQL connector; no Flyway/Liquibase dependency identified. | Two SQL files are static resources, not automatically versioned/executed by Spring Boot. |
| Dialect/naming | No explicit `hibernate.dialect`, `PhysicalNamingStrategy`, `ImplicitNamingStrategy`, default schema, or `packagesToScan` override was found in searched `application*.properties/.yml/.yaml` and application entrypoint. | Boot/Hibernate infer/select defaults from provider and JDBC metadata. The effective dialect and naming strategy are version-dependent and were not queried from a live boot. |

The default `spring.datasource` URL includes a local default database name and create-database option, but this audit did not use it. No secret value is included in this report.

### 6.2 Entity scanning and boot order

The application root package contains the model package, so Spring Boot's default entity scan should discover the 41 model entities. This is a source-based expectation, **not a successful runtime bootstrap proof**. `AuditSchemaDependsOnPostProcessor` wires `AuditLogMigrationRunner`, `AdminUserMigrationRunner`, `AdminItineraryMigrationRunner`, and `SystemSettingMigrationRunner` as dependencies of the EntityManagerFactory. Those four implement `InitializingBean` as well as `ApplicationRunner`; the other nine `ApplicationRunner`s run after EntityManagerFactory construction. `@Order` applies to application runners and does not move them before Hibernate initialization. Equal `@Order` values do not define a dependency order.

## 7. Schema Ownership Dependency Audit

The table below covers all 17 inspected non-Entity runtime/manual components. “Can Entity replace?” means only structural DDL; it does not imply the data or lifecycle behavior can be removed. Detailed implementation lives in each linked source file; previous ownership audit is retained as historical corroborating context.

| Component | Schema object(s) affected | Related Entity/table | Type of operation | Can Entity replace? |
|---|---|---|---|---|
| [AdministrativeAreaMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/AdministrativeAreaMigrationRunner.java) | `administrative_areas`, `trust_classification`, unique/index/FK objects | `AdministrativeArea` | CREATE TABLE / ADD COLUMN / unique/index/FK + catalog upsert/delete and checksum validation | Entity can represent much of shape; **cannot** replace source catalog import, reconciliation, checksum, deletes, or resolve all SQL defaults/delete semantics. |
| [AdminItineraryMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/AdminItineraryMigrationRunner.java) | `itineraries` admin query index | `Itinerary` | CREATE INDEX + pre/post-JPA inspection | Partially. Entity index would need matching definition; `validate` will not create a missing index. |
| [AdminUserMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/AdminUserMigrationRunner.java) | `users` admin index; legacy `admin_role_guard` | `User`; legacy infrastructure | CREATE INDEX / DROP TABLE / runtime check | Entity can represent `users` index if aligned; cannot represent retirement of unmapped guard table. |
| [AuditLogMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/AuditLogMigrationRunner.java) | `audit_logs`, `correlation_id`, five indexes | `AuditLog` | CREATE TABLE / ADD COLUMN / CREATE INDEX / pre/post-JPA validation | Entity models the table, but runner adds/indexes and SQL defaults/order/precision can differ; runner should not remain a second owner after deliberate reconciliation. |
| [DestinationConsolidationMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/DestinationConsolidationMigrationRunner.java) | `activities.canonical_place_id` + FK/index; optional drops of `destination_id`, `source_destination_id`, FKs and `destinations` | `Activity`, `Place`; legacy `destinations` | ADD COLUMN/FK/index; DML backfill; conditional DROP/RENAME contract | Entity can describe active column/index/relation only. **Cannot** backfill legacy values or safely contract/drop old structures; delete rule must be chosen. |
| [EmailVerificationMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/EmailVerificationMigrationRunner.java) | `users.email_verified`, `token_version`; `email_verification_tokens`, FK/indexes | `User`, `EmailVerificationToken` | ADD COLUMN / CREATE TABLE/FK/index + user data backfill/update | Entity models current shape; cannot perform conditional user-status data correction or staged default change. Historical audit flags risk of the backfill marking users verified based on absence of token. |
| [PasswordResetMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/PasswordResetMigrationRunner.java) | `password_reset_tokens`, FK/indexes | `PasswordResetToken`, `User` | CREATE TABLE/FK/index | Entity models table; runner includes delete/default/index details not fully mapped; a table-exists guard is not shape reconciliation. |
| [PlaceAdministrativeAreaMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/PlaceAdministrativeAreaMigrationRunner.java) | `administrative_areas.trust_classification`, index; `places.administrative_area_id`, FK/index | `AdministrativeArea`, `Place` | ADD COLUMN/FK/index + trust-classification data transformation + geographic linking | Entity maps columns/association/index partially; cannot classify catalog rows or batch-link Place data. |
| [SampleItineraryPlaceMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/SampleItineraryPlaceMigrationRunner.java) | `itinerary_places` rows, derived from activities/day/place | `ItineraryPlace`, `Activity`, `ItineraryDay`, `Place` | Data backfill (`INSERT … SELECT`) | No; mapping can declare the table/relations but not backfill missing link rows. Soft-delete filtering needs review. |
| [SessionAndEmailChangeMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/SessionAndEmailChangeMigrationRunner.java) | `user_sessions`, `email_change_requests`, FKs/indexes | `UserSession`, `EmailChangeRequest`, `User` | CREATE TABLE/FK/index | Partially; Entity models data columns, but custom indexes/delete/default semantics need reconciliation; `validate` cannot create missing objects. |
| [SystemSettingMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/SystemSettingMigrationRunner.java) | `system_settings` | `SystemSetting` | CREATE TABLE + seed defaults + startup lock/check | Entity can model table; cannot seed required application settings or provide runtime lock policy. |
| [UserIdentityMigrationRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/UserIdentityMigrationRunner.java) | `user_identities`, FK/unique/index | `UserIdentity`, `User` | CREATE TABLE/FK/unique/index | Entity models table/constraints partially; delete rules/defaults and table bootstrap remain distinct. |
| [UserHandleBackfillRunner.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/UserHandleBackfillRunner.java) | `users.handle`, unique key | `User` | ADD/MODIFY COLUMN / UNIQUE + existing-user data backfill | No; `@PrePersist` only affects new entity persistence, not existing legacy rows. A collision-aware data migration and verification are still required. |
| [DataSeeder.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/seeder/DataSeeder.java) | `itinerary_categories` always; conditionally users, places/mappings, itineraries/content objects, days, activities, itinerary places, comments, ratings, favorites, saves, follows, shares, downloads and counters | 16+ entities/tables | DML seed + counter sync; not schema definition | No. Seed policy, sample graph creation, deduplication and counter synchronization are data operations. Category seeding occurs before the seed-enabled early return; evaluate that behavior separately for protected profiles. |
| [AuditSchemaDependsOnPostProcessor.java](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/AuditSchemaDependsOnPostProcessor.java) | No SQL object directly | Selected four runner beans / EntityManagerFactory | Runtime infrastructure: bean dependency ordering | No. It changes Spring bean initialization order, not schema mapping. Its need is coupled to pre-JPA custom schema operations and must be redesigned when those owners are retired. |
| [add_itinerary_category_icon_code.sql](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/resources/db/migration/add_itinerary_category_icon_code.sql) | `itinerary_categories.icon_code` | `ItineraryCategory` | Manual `ALTER TABLE ADD COLUMN` | Column is Entity-mapped; SQL is legacy duplicate DDL and not automatically executed. It also specifies a database default/position that must be reconciled with Entity. |
| [drop_admin_role_guard_table.sql](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/backend/src/main/resources/db/migration/drop_admin_role_guard_table.sql) | `admin_role_guard` | Legacy runtime lock table, no active Entity | DROP TABLE + information_schema verification SELECT | No; schema retirement and cross-version deployment ordering are operational/data migration concerns. |

**Runner category totals:** 12 classes named `*MigrationRunner` plus `UserHandleBackfillRunner` (13 `ApplicationRunner` classes total); four of these also implement `InitializingBean` (`AdminItinerary`, `AdminUser`, `AuditLog`, `SystemSetting`). One data seeder, one bean-factory postprocessor, and two manually applied SQL resources bring the matrix to 17 components. No Flyway/Liquibase or central migration history was found in the inspected backend POM/resources.

### 7.1 What cannot be retired by Entity metadata

- Existing data backfills/transforms: legacy handle normalization; canonical Place linkage from legacy destination data; administrative-area catalog import and trust classification; Place-to-area batch linking; itinerary-place row backfill; email/token state updates; system setting defaults; demo/catalog seeding and counter reconciliation.
- Runtime lifecycle: `AuditSchemaDependsOnPostProcessor` bean ordering, application locks, conditional runner toggles, and verification/error behavior.
- Legacy cleanup: drops of `admin_role_guard`, legacy `destinations` and legacy columns/constraints. These require explicit compatibility/data-preservation planning, independent of JPA mapping.
- The two SQL resources are manual, not auto-run migrations. Confirm rollout history before retiring or rewriting their responsibility; do not infer current execution state from their presence.

## 8. Known Risk Reassessment

This section separates source facts from older live snapshot facts. The risk names below are not assertions about current databases.

| Previously identified area | Current source evidence | Audit conclusion / unknown |
|---|---|---|
| Duplicate `activities.canonical_place_id` FK | `Activity.place` maps nullable FK; `DestinationConsolidationMigrationRunner` creates named FK with `ON DELETE SET NULL` and index; entity does not declare action/name. | Confirmed source-level duplicate ownership. Prior local snapshot audit saw generated-name `NO ACTION` plus named `SET NULL` FKs on same column, and 114 activity rows all had valid references at that time; this is historical only. Current state and production state are unknown. Do not drop a FK until full semantics and all Place references are reviewed. |
| FK `itinerary_places.place_id` and `place_provider_mappings.place_id` | Both are mapped owning relationships to `Place`; runner/backfill also touches `itinerary_places`; `Place.providerMappings` uses cascade/orphan removal. | Existing constraints and delete rules require current schema metadata. Prior audit said these FKs can independently block hard deletion; this is not a fresh DB observation. |
| `places.administrative_area_id` delete action | Entity names `fk_places_admin_area`; PlaceAdministrativeArea runner requests this FK with `ON DELETE SET NULL`. | Potentially aligned by name but still multi-owner and action is not encoded in portable Entity metadata. Current constraint existence/action unknown. |
| `places.normalized_name` index | `Place` maps `normalized_name`; prior source audit identifies runner/entity index overlap for admin/trust classification, but does not establish current physical indexes. | Inspect exact `Place` indexes/unique constraints and runner DDL against query needs; no current DB index state asserted. |
| Place–Activity semantics | Activity stores nullable `canonical_place_id` association plus independent snapshot fields: location name/address, lat/lon, provider/place ID and image. | FK set-null must preserve snapshot semantics; source data migration and deletion policy must define whether snapshots survive a deleted/merged Place. |
| `activities.location_*` | Mapped as nullable snapshot columns, including coordinate precision 10,7; not derivable solely from association. | Destination runner must not overwrite/erase snapshots without a reviewed transform; column existence/current values unknown. |
| `itineraries.location` | Required (`nullable=false`) string, length 150; it describes itinerary scope/location, not a canonical Place FK. | Keep semantically distinct from place canonicalization; do not replace or infer it from `Place`. |
| Legacy `place_id` / `destinations` linkage | Entity retains Activity's `placeId` string and `canonical_place_id` association; consolidation runner reads old `destinations` and performs backfill; optional contract drops legacy destination fields/table. | Actual surviving legacy columns/table, values, and backfill completeness are unknown. Need new baseline and preservation checks before contract cleanup. |
| `normalized_name` uniqueness | `Place.normalized_name` is mapped non-null; catalog/runner behavior uses normalized names, but source does not alone prove intended global uniqueness. | Do not impose a new unique key without business scope decision and duplicate-data analysis. Existing audit database counts are not current evidence. |
| Runner-created tables/objects | `AuditLog`, auth/session/token, settings and area objects have corresponding entities, but runner definitions include defaults, delete actions/indexes or precision not fully expressed. `admin_role_guard`/`destinations` are legacy unmapped objects. | Fresh schema may differ materially from runner-created legacy schema; no physical comparison was run. |

The source report [backend-schema-ownership-audit.md](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/audit/backend-schema-ownership-audit.md) and [pre-implementation audit](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/audit/backend-schema-pre-implementation-audit.md) contain historical findings. Their database evidence is not a live-state certificate for this audit date.

## 9. Entity Readiness Assessment

### 9.1 Findings by severity

| ID | Priority | Finding / evidence | Current vs expected behavior | Risk and remediation direction | Data change? |
|---|---|---|---|---|---|
| JPA-01 | **P0** | Default/test use `ddl-auto=update`; production uses `validate`. Nine schema-changing `ApplicationRunner`s execute after EntityManagerFactory; only four `InitializingBean` runners are wired as pre-JPA dependencies. | Current startup behavior is split and profile-dependent. `validate` expects mapped schema before ordinary runners can create it; `update` may pre-create mapped tables/columns and cause `CREATE TABLE IF NOT EXISTS` / existence guards to skip runner-specific indexes, FK actions, and defaults. | Do not adopt/create/validate cutover until every object and pre-JPA dependency is inventoried, legacy DDL/data work has a deployment sequence, and controlled fresh-schema + validate rehearsals pass. No `update` as long-term upgrade path. | Potentially, in separate approved rollout; no change now. |
| JPA-02 | **P0** | Fresh-schema creation and protected validation were not executed (forbidden by task); current source has 17 additional startup/manual schema/data owners. | `ddl-auto=create` is not configured; static entity coverage does not prove all constraints and non-entity/runtime objects are present. | Block any claim of JPA-only readiness until isolated MySQL creation, restart, `validate`, and object-level comparison are reviewed. | No, test schema only in separately approved work. |
| JPA-03 | **P1** | `Activity.place` and `DestinationConsolidationMigrationRunner` define the same `canonical_place_id` relationship, but only runner expresses `ON DELETE SET NULL`; old local snapshot reported duplicate FKs with different delete actions. | Hibernate default FK and runner FK can coexist under `update`; `validate` does not reconcile semantic equivalence. | Decide deletion semantics with owners, compare all current FK definitions read-only when authorized, then plan one owner and an explicit repair that preserves Activity snapshots. Do not remove by name alone. | Yes, only if approved repair/backfill is required. |
| JPA-04 | **P1** | `PlaceAdministrativeAreaMigrationRunner` overlaps `Place`/`AdministrativeArea` Entity columns, FK/index, and trust-classification mapping; duplicate setup also occurs in AdministrativeArea runner. | Three components can target the same schema field/index; runner actions and Entity actions may differ. | Reconcile DDL ownership and seed/catalog sync separately; compare column/index/FK definitions. | Data transformation may be required for trust/linking. |
| JPA-05 | **P1** | Auth/session/identity runners create tables that are also mapped by entities, with extra indexes, FK actions and defaults. | Under `update`, Hibernate can create first, making table-exists guards skip richer runner DDL; under `validate`, post-EMF runners are too late. | Define the precise desired Entity contract and preserve necessary DB defaults/actions/indexes; move data transforms out of schema ownership with explicit sequencing. | Usually schema-only; backfill status must be checked. |
| JPA-06 | **P1** | `UserHandleBackfillRunner` performs DDL and existing-row backfill while `User.handle` is already `nullable=false, unique=true`; runner lacks central version history and swallows some failures per prior source audit. | Existing null/blank handles need transformation before constraints; `@PrePersist` only covers new rows. | Validate collisions and null/blank inventory in an isolated/current approved read-only baseline; retain as data migration until proof it is no longer needed. | Yes, existing user rows. |
| JPA-07 | **P1** | `DestinationConsolidationMigrationRunner` can backfill then conditionally drop legacy fields/table; `SampleItineraryPlaceMigrationRunner` backfills links. | Entities cannot recreate this data transformation; optional contract drop is irreversible and boot-time. | Establish completeness/invariant checks, backup/restore, compatibility window, and release gating before any contract step. | Yes. |
| JPA-08 | **P1** | `DataSeeder` writes category data before the seed-disabled short-circuit; default/prod profile settings therefore do not make all startup DML absent. | Schema bootstrap and startup data initialization are coupled; category insertion can occur in protected profiles. | Decide ownership and environment policy for required categories separately from sample/demo data; make no assumption that `app.seed.enabled=false` means no writes. | Yes. |
| JPA-09 | **P1** | Runner DDL specifies non-Entity behavior (e.g., cascade FK, SQL defaults/`ON UPDATE`, descending indexes, named constraints); object checks may be table/name-presence only. | Equal tables/columns do not imply semantically equivalent schemas; Hibernate validate is not comprehensive constraint/index diff. | Build reviewed Entity-vs-runner SQL object matrix, approve semantics, and use metadata comparator for missing/extra/index/FK/default/collation/action differences. | Usually schema; data exceptions above. |
| JPA-10 | **P1** | Dialect and naming strategy are not pinned in source properties; many column and FK names/lengths/types are implicit. | Effective DDL depends on Spring Boot/Hibernate version and JDBC metadata. | Record supported MySQL version/provider and assert generated names/types via isolated schema snapshot. Pin strategy only after compatibility review. | No, unless transition requires renames. |
| JPA-11 | **P2** | Temporal/boolean/enum/text/decimal mapping is provider- and dialect-sensitive; application Java defaults differ from DB defaults. | `LocalDateTime`, enums, boolean definitions, `columnDefinition`, fractional seconds and runner-created defaults may diverge. | Normalize precision/defaults and enum literal capacity; compare generated SQL to approved physical contract in disposable MySQL. | No, if no existing data conversion. |
| JPA-12 | **P1** | 55 indexes and 21 unique constraints are declared in Entity source, with additional runner-created indexes; names alone are insufficient. | Hibernate validate may miss incorrect index shape, uniqueness or descending order. | Inventory every index by ordered columns, uniqueness, prefix/order and query intent; compare to metadata independently. | Unique-key adoption may require data dedupe. |
| JPA-13 | **P2** | Most FK names/delete actions implicit; only four explicit `@ForeignKey` annotations and one `@OnDelete` occurrence. | Names/actions can differ between fresh DDL and runner-established schemas. | Approve FK naming and delete semantics per relationship, preserving business behavior; avoid broad cascade changes. | No unless orphan repair is found. |
| JPA-14 | **P2** | Multiple association graphs use cascades (`AdministrativeArea.children`, `Place.providerMappings`, Post→ContentObject) and shared composite IDs. | ORM cascades and DB delete actions may be mistaken for each other; `@MapsId` needs boot-time validation. | Add isolated mapping and deletion tests for intended owner/child semantics before rollout. | No unless test reveals pre-existing invalid data. |
| JPA-15 | **P2** | Non-entity infra objects include `admin_role_guard` and legacy `destinations`/columns; SQL resources include manual ADD/DROP. | Hibernate create/validate only sees entity metadata and will not retire or verify all legacy objects. | Document retirement ownership/compatibility explicitly and include extras in schema comparator allowlist with expiry. | Potentially destructive; separate approval. |
| JPA-16 | **P2** | `AuditSchemaDependsOnPostProcessor` encodes a four-bean pre-JPA dependency list; it is runtime infrastructure, not schema mapping. | Removing/reordering DDL owners can alter initialization and `SystemSettingService` query behavior. | Replace only after tests prove bean lifecycle dependencies are no longer needed; do not simply delete. | No. |
| JPA-17 | **P2** | Framework defaults and Java builder/initializer/callback defaults are not consistently distinguished from physical SQL defaults in mapping documentation. | Maintainers can assume a Java default becomes a DB default or that unannotated fields are excluded. | Maintain an explicit source-of-truth mapping catalog and name/type conventions. | No. |
| JPA-18 | **P3** | Existing historical audit text contains database-specific snapshots that can be mistaken for present state. | Future decisions may use outdated counts or constraint inventory. | Keep evidence timestamps and labels; require a fresh, authorized read-only baseline before DDL planning. | No. |

### 9.2 Severity roll-up by findings

Each finding is assigned once to a primary group in the summary table. Overall: **2 P0, 9 P1, 6 P2, 1 P3**. No schema or data issue was repaired in this audit.

## 10. Fresh Schema Creation Assessment

**Conclusion: Not demonstrated; not ready to assert complete entity-only fresh creation.**

Positive source evidence: all 41 model entities are under the default scan package, and the root Spring Boot application should discover them. The mapped entities describe a broad set of domain tables and relationships. This is sufficient to prepare a controlled experiment, not to claim successful schema creation.

Blocking uncertainties:

1. No Hibernate `create`/`create-drop` path is configured; current default is `update`. No create-generated DDL or metadata snapshot is available from this task.
2. Runners and SQL resources define/modify schema semantics not fully visible in Entity annotations: named FK actions, extra indexes, SQL defaults, catalog-table DDL, pre-JPA objects and legacy retirement.
3. `AuditLog`, token/session/settings tables are mapped, but custom runners also create them with definitions that may not match Hibernate output. In `update`, table-existence checks can skip runner-specific objects; in `validate`, some post-EMF runners cannot execute first.
4. Database defaults, collations, timestamp fractional precision, descending index support, and provider-generated constraint names must be checked against the actual supported MySQL and Hibernate versions.
5. Data bootstrap requirements are separate: required categories/settings/catalog data and existing-data transforms are not created by Hibernate Entity DDL.

**Allowed future verification (proposal only):** after approval, use a newly provisioned disposable MySQL instance/schema that is isolated from all project datasources and contains synthetic data only. Use a dedicated test configuration, assert target identity before any DDL, run Hibernate `create` once, capture `SHOW CREATE TABLE`/`information_schema` for every object, restart with `validate`, compare expected tables/columns/indexes/unique/FKs/actions/defaults/collations and verify no runner can touch non-synthetic targets. Do not run that procedure as part of this task.

## 11. Protected Schema Validation Assessment

**Conclusion: Production is configured for `validate`, but safe/correct use is not established by configuration alone.**

Hibernate schema validation generally checks that mapped tables and columns are present and that mapped column types are compatible enough for the provider. Exact checks depend on Hibernate version/dialect. It is not a complete schema-diff or drift-remediation tool. In particular, do not rely on it to prove:

- every index exists with exact ordered columns, uniqueness, prefix length or `DESC` direction;
- every unique constraint and FK is present exactly once or has the required name;
- FK `ON DELETE`/`ON UPDATE` actions match business semantics;
- defaults, `ON UPDATE`, collation, charset, storage engine, check constraints, generated expressions or extra objects are correct;
- data satisfies uniqueness, referential integrity, enum-domain, nullability/backfill, or application invariants;
- the database contains no legacy or unexpected objects.

Before `validate`, tables and columns needed by the persistence unit must already exist. Ordinary `ApplicationRunner`s happen after EntityManagerFactory creation. The four selected `InitializingBean` dependencies are not a complete entity schema bootstrap. Existing target schema therefore needs an independently reviewed inventory and ordered data/schema plan before Hibernate is switched or relied upon.

A safer target workflow is: external/approved schema provisioning from reviewed Entity-generated DDL or explicitly approved schema changes; Hibernate `validate` at application start; independent object-level schema comparison and data invariants in release verification. This audit does not prescribe a DDL implementation or authorize a database change.

## 12. Recommended Remediation Plan (Planning Only)

1. **Approve the physical schema contract.** Fix MySQL server/provider versions, naming strategy, default schema, time zone/precision, enum policy, FK delete/update actions, uniqueness scopes, index definitions, charset/collation, defaults and audit requirements.
2. **Reconcile Entity vs runner DDL.** For each of 17 components, classify each operation as entity-owned schema, data migration, seed, legacy retirement or runtime infrastructure. Resolve direct duplicate ownership and any DB behavior needed by Entity mapping. Preserve data work as distinct approved operations.
3. **Audit migration invariants without mutation.** Obtain a separately approved read-only object-level baseline per environment; test nulls, duplicate candidate keys, orphans, legacy columns, FK actions, all candidate backfills and data preservation. Do not treat old snapshot counts as current.
4. **Prepare an isolated rehearsal.** Only after authorization, use a disposable MySQL environment with synthetic data. Test blank-schema entity create, repeated application boot/`validate`, partial schema failure, runner-disabled bootstrap, controlled data transforms, and metadata comparison. No Local/Test/Production target.
5. **Stage protected-environment validation.** Document preconditions/deployment order so schema is complete before `EntityManagerFactory`; test application startup with `validate`, then verify object-level equivalence beyond Hibernate checks.
6. **Retire schema DDL only after equivalence.** Remove/disable individual DDL paths only under a separate reviewed implementation plan. Keep required data migrations/seeding/runtime bean dependencies until independently proven obsolete. Do not treat the 12 `*MigrationRunner`s as one homogeneous set.
7. **Review destructive/semantic behavior.** Specifically review canonical Place FK semantics and snapshot preservation, optional destination contract drops, admin lock table retirement, handle backfill, area trust/catalog reconciliation, and seed policy with product/data owners.

## 13. Open Questions and Evidence Gaps

- Which MySQL server versions and Hibernate/Spring Boot versions are supported in each environment? No live version query or dependency build analysis was performed for this read-only audit beyond source POM inspection.
- What is the approved canonical FK action for `activities.canonical_place_id` and `places.administrative_area_id`? Does hard Place deletion remain unsupported/soft-hide only?
- Are the historical `destinations` table/columns, `admin_role_guard`, and old duplicate FKs still present in any target database? No current database was inspected.
- What exact index shape (including descending order) does each production query require? Which names are contractual versus incidental?
- Which database defaults and update timestamps must be enforced for direct SQL writers, as distinct from JPA callbacks/Java defaults?
- Are audit log and system settings required to exist before Hibernate bootstrap? Could their schema be included in the reviewed Entity-generated contract without pre-JPA custom DDL?
- Is the unconditional default-category seed desired in production? Are settings, administrative areas, sample itineraries and demo users required in each environment?
- What data invariants and preservation criteria govern canonical place backfill, itinerary-place backfill, administrative area classification/linking and User.handle backfill?
- Which runner operations have been applied in which release/environment? No deployment history or current metadata was verified.
- Hibernate's exact `validate` behavior for indexes, FK actions and SQL defaults must be established for the pinned provider version, then complemented by an object-level comparator.

## 14. Audit Scope, Verification, and Boundaries

- Read project `Travel_Planner/AGENTS.md`, development log, prior ownership/duplicate-FK/pre-implementation audit reports, entity source tree, configuration, runner source, and SQL resources.
- Inspected source and historical audit evidence only. No database was connected; no `.env` or application credentials were read; no Spring application, migration, SQL, or tests were run.
- No Java source, entity, repository, service, controller, Maven, configuration, runner, seeder, postprocessor, SQL resource, or database was changed.
- No files were staged, committed, or pushed. Existing worktree changes and untracked files were preserved.
- The audit does not authorize implementation. Wait for project-owner review before any source/configuration change or disposable MySQL DDL rehearsal.

## Appendix A. Field inventory (all entity-declared persistent attributes)

The following index enumerates private fields declared in each `@Entity` source, including association fields and embedded identifier members. The snake-case name after each arrow is a **candidate inferred name only**; it is not the physical column name when a `@Column(name=...)` or `@JoinColumn(name=...)` overrides it, and association properties map to join columns rather than ordinary scalar columns. Use the linked source in §2 as the authority for explicit identifiers, `length`, `nullable`, defaults, precision/scale, enum strategy, relationship metadata and SQL definitions. Java field initialization is not a SQL default. Embedded-ID members belong to their owning entity table.

### Activity
- `activityId` → `activity_id` (Integer); `contentObject` → `content_object` (ContentObject); `itineraryDay` → `itinerary_day` (ItineraryDay); `place` → `place` (Place); `name` → `name` (String); `description` → `description` (String); `locationName` → `location_name` (String); `locationAddress` → `location_address` (String); `latitude` → `latitude` (BigDecimal); `longitude` → `longitude` (BigDecimal); `placeId` → `place_id` (String); `locationProvider` → `location_provider` (String); `imageUrl` → `image_url` (String); `startTime` → `start_time` (LocalTime); `endTime` → `end_time` (LocalTime); `cost` → `cost` (BigDecimal); `displayOrder` → `display_order` (Integer); `visited` → `visited` (Boolean); `deletedAt` → `deleted_at` (LocalDateTime); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### AdministrativeArea
- `areaId` → `area_id` (Long); `code` → `code` (String); `name` → `name` (String); `normalizedName` → `normalized_name` (String); `areaType` → `area_type` (AdministrativeAreaType); `parent` → `parent` (AdministrativeArea); `children` → `children` (List<AdministrativeArea>); `status` → `status` (AdministrativeAreaStatus); `trustClassification` → `trust_classification` (AdministrativeAreaTrustClassification); `source` → `source` (String); `effectiveFrom` → `effective_from` (LocalDate); `effectiveTo` → `effective_to` (LocalDate); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### AnnouncementRead
- `id` → `id` (Id) [EmbeddedId]; `announcement` → `announcement` (SystemAnnouncement); `user` → `user` (User); `readAt` → `read_at` (LocalDateTime); `announcementId` → `announcement_id` (Long); `userId` → `user_id` (Integer)

### AuditLog
- `logId` → `log_id` (Long); `actorId` → `actor_id` (Integer); `actorUsername` → `actor_username` (String); `actionType` → `action_type` (AuditActionType); `targetType` → `target_type` (AuditTargetType); `targetId` → `target_id` (String); `reason` → `reason` (String); `resultStatus` → `result_status` (AuditResultStatus); `beforeDataJson` → `before_data_json` (String); `afterDataJson` → `after_data_json` (String); `ipAddress` → `ip_address` (String); `userAgent` → `user_agent` (String); `correlationId` → `correlation_id` (String); `createdAt` → `created_at` (LocalDateTime)

### Comment
- `commentId` → `comment_id` (Integer); `contentObject` → `content_object` (ContentObject); `user` → `user` (User); `parentComment` → `parent_comment` (Comment); `rootComment` → `root_comment` (Comment); `content` → `content` (String); `status` → `status` (CommentStatus); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### ContentObject
- `objectId` → `object_id` (Long); `objectType` → `object_type` (ContentObjectType); `post` → `post` (Post); `itinerary` → `itinerary` (Itinerary); `activity` → `activity` (Activity); `createdAt` → `created_at` (LocalDateTime)

### Conversation
- `conversationId` → `conversation_id` (Long); `userLow` → `user_low` (User); `userHigh` → `user_high` (User); `lastMessageSequence` → `last_message_sequence` (Long); `lastMessage` → `last_message` (Message); `lastMessageAt` → `last_message_at` (LocalDateTime); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime); `status` → `status` (ConversationStatus); `requester` → `requester` (User); `requestRecipient` → `request_recipient` (User); `requestCreatedAt` → `request_created_at` (LocalDateTime); `requestDeclinedAt` → `request_declined_at` (LocalDateTime)

### ConversationReadState
- `id` → `id` (ConversationReadStateId); `conversation` → `conversation` (Conversation); `user` → `user` (User); `lastReadSequence` → `last_read_sequence` (Long); `lastReadAt` → `last_read_at` (LocalDateTime)

### EmailChangeRequest
- `id` → `id` (Long); `user` → `user` (User); `oldEmail` → `old_email` (String); `newEmail` → `new_email` (String); `otpHash` → `otp_hash` (String); `attempts` → `attempts` (Integer); `status` → `status` (EmailChangeStatus); `expiresAt` → `expires_at` (LocalDateTime); `createdAt` → `created_at` (LocalDateTime)

### EmailVerificationToken
- `tokenId` → `token_id` (Long); `user` → `user` (User); `tokenHash` → `token_hash` (String); `tokenType` → `token_type` (String); `attempts` → `attempts` (Integer); `expiresAt` → `expires_at` (LocalDateTime); `createdAt` → `created_at` (LocalDateTime)

### Favorite
- `favoriteId` → `favorite_id` (Integer); `user` → `user` (User); `itinerary` → `itinerary` (Itinerary); `createdAt` → `created_at` (LocalDateTime)

### Follow
- `followId` → `follow_id` (Integer); `follower` → `follower` (User); `following` → `following` (User); `createdAt` → `created_at` (LocalDateTime)

### Friendship
- `friendshipId` → `friendship_id` (Long); `userLow` → `user_low` (User); `userHigh` → `user_high` (User); `requestedByUser` → `requested_by_user` (User); `status` → `status` (FriendshipStatus); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### Itinerary
- `itineraryId` → `itinerary_id` (Integer); `contentObject` → `content_object` (ContentObject); `user` → `user` (User); `originalItinerary` → `original_itinerary` (Itinerary); `title` → `title` (String); `description` → `description` (String); `location` → `location` (String); `coverImage` → `cover_image` (String); `totalDays` → `total_days` (Integer); `budget` → `budget` (BigDecimal); `category` → `category` (ItineraryCategory); `visibility` → `visibility` (Visibility); `status` → `status` (ItineraryStatus); `viewCount` → `view_count` (Integer); `favoriteCount` → `favorite_count` (Integer); `ratingCount` → `rating_count` (Integer); `commentCount` → `comment_count` (Integer); `reuseCount` → `reuse_count` (Integer); `deletedAt` → `deleted_at` (LocalDateTime); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### ItineraryAccessGrant
- `grantId` → `grant_id` (Long); `itinerary` → `itinerary` (Itinerary); `grantee` → `grantee` (User); `grantedBy` → `granted_by` (User); `status` → `status` (GrantStatus); `createdAt` → `created_at` (LocalDateTime); `revokedAt` → `revoked_at` (LocalDateTime)

### ItineraryCategory
- `categoryId` → `category_id` (Long); `name` → `name` (String); `description` → `description` (String); `iconCode` → `icon_code` (String); `active` → `active` (Boolean); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### ItineraryDay
- `dayId` → `day_id` (Integer); `itinerary` → `itinerary` (Itinerary); `dayNumber` → `day_number` (Integer); `title` → `title` (String); `date` → `date` (LocalDate); `deletedAt` → `deleted_at` (LocalDateTime); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### ItineraryPlace
- `id` → `id` (Long); `itinerary` → `itinerary` (Itinerary); `place` → `place` (Place); `savedAt` → `saved_at` (LocalDateTime)

### ItineraryShare
- `shareId` → `share_id` (Integer); `itinerary` → `itinerary` (Itinerary); `shareToken` → `share_token` (String); `createdAt` → `created_at` (LocalDateTime); `expiresAt` → `expires_at` (LocalDateTime)

### MediaAsset
- `mediaAssetId` → `media_asset_id` (Long); `uploadedBy` → `uploaded_by` (User); `cloudinaryPublicId` → `cloudinary_public_id` (String); `secureUrl` → `secure_url` (String); `mediaType` → `media_type` (String); `status` → `status` (MediaAssetStatus); `claimToken` → `claim_token` (String); `lockedAt` → `locked_at` (LocalDateTime); `lockedBy` → `locked_by` (String); `retryCount` → `retry_count` (Integer); `nextRetryAt` → `next_retry_at` (LocalDateTime); `deadLetteredAt` → `dead_lettered_at` (LocalDateTime); `lastError` → `last_error` (String); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### Message
- `messageId` → `message_id` (Long); `conversation` → `conversation` (Conversation); `sequenceNumber` → `sequence_number` (Long); `sender` → `sender` (User); `clientMessageId` → `client_message_id` (String); `shareBatchId` → `share_batch_id` (String); `content` → `content` (String); `messageType` → `message_type` (MessageType); `shareTargetType` → `share_target_type` (ShareTargetType); `shareTargetId` → `share_target_id` (Long); `shareMetadata` → `share_metadata` (String); `createdAt` → `created_at` (LocalDateTime); `recipientVisible` → `recipient_visible` (Boolean)

### Notification
- `notificationId` → `notification_id` (Long); `recipient` → `recipient` (User); `actor` → `actor` (User); `type` → `type` (NotificationType); `actionType` → `action_type` (NotificationActionType); `targetType` → `target_type` (NotificationTargetType); `targetId` → `target_id` (String); `sourceEventKey` → `source_event_key` (String); `title` → `title` (String); `body` → `body` (String); `createdAt` → `created_at` (LocalDateTime); `readAt` → `read_at` (LocalDateTime)

### NotificationLikeActor
- `notificationLikeActorId` → `notification_like_actor_id` (Long); `notification` → `notification` (Notification); `actor` → `actor` (User); `createdAt` → `created_at` (LocalDateTime)

### OfflineDownload
- `downloadId` → `download_id` (Integer); `user` → `user` (User); `itinerary` → `itinerary` (Itinerary); `downloadedAt` → `downloaded_at` (LocalDateTime)

### PasswordResetToken
- `tokenId` → `token_id` (Long); `user` → `user` (User); `tokenHash` → `token_hash` (String); `attempts` → `attempts` (Integer); `expiresAt` → `expires_at` (LocalDateTime); `createdAt` → `created_at` (LocalDateTime)

### Place
- `placeId` → `place_id` (Long); `name` → `name` (String); `normalizedName` → `normalized_name` (String); `address` → `address` (String); `description` → `description` (String); `imageUrl` → `image_url` (String); `latitude` → `latitude` (BigDecimal); `longitude` → `longitude` (BigDecimal); `category` → `category` (PlaceCategory); `status` → `status` (PlaceStatus); `administrativeArea` → `administrative_area` (AdministrativeArea); `providerMappings` → `provider_mappings` (List<PlaceProviderMapping>); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### PlaceProviderMapping
- `mappingId` → `mapping_id` (Long); `place` → `place` (Place); `provider` → `provider` (String); `providerPlaceId` → `provider_place_id` (String); `providerType` → `provider_type` (String); `metadataJson` → `metadata_json` (String); `lastSyncedAt` → `last_synced_at` (LocalDateTime)

### Post
- `postId` → `post_id` (Long); `contentObject` → `content_object` (ContentObject); `author` → `author` (User); `itinerary` → `itinerary` (Itinerary); `content` → `content` (String); `visibility` → `visibility` (PostVisibility); `status` → `status` (PostStatus); `likeCount` → `like_count` (Integer); `commentCount` → `comment_count` (Integer); `shareCount` → `share_count` (Integer); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime); `deletedAt` → `deleted_at` (LocalDateTime); `moderatedAt` → `moderated_at` (LocalDateTime); `moderatedBy` → `moderated_by` (User); `moderationReason` → `moderation_reason` (String)

### PostLike
- `likeId` → `like_id` (Long); `post` → `post` (Post); `user` → `user` (User); `createdAt` → `created_at` (LocalDateTime)

### PostMedia
- `postMediaId` → `post_media_id` (Long); `post` → `post` (Post); `mediaAsset` → `media_asset` (MediaAsset); `displayOrder` → `display_order` (Integer); `createdAt` → `created_at` (LocalDateTime)

### PostReport
- `reportId` → `report_id` (Long); `post` → `post` (Post); `reporter` → `reporter` (User); `reason` → `reason` (String); `details` → `details` (String); `status` → `status` (ReportStatus); `createdAt` → `created_at` (LocalDateTime); `resolvedAt` → `resolved_at` (LocalDateTime); `resolvedBy` → `resolved_by` (User)

### Rating
- `ratingId` → `rating_id` (Integer); `user` → `user` (User); `itinerary` → `itinerary` (Itinerary); `score` → `score` (Integer); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### SavedItinerary
- `saveId` → `save_id` (Integer); `user` → `user` (User); `itinerary` → `itinerary` (Itinerary); `createdAt` → `created_at` (LocalDateTime)

### SystemAnnouncement
- `announcementId` → `announcement_id` (Long); `createdBy` → `created_by` (User); `title` → `title` (String); `body` → `body` (String); `type` → `type` (String); `status` → `status` (AnnouncementStatus); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime); `publishedAt` → `published_at` (LocalDateTime); `expiresAt` → `expires_at` (LocalDateTime)

### SystemSetting
- `settingKey` → `setting_key` (String); `settingValue` → `setting_value` (String); `settingGroup` → `setting_group` (String); `description` → `description` (String); `valueType` → `value_type` (String); `updatedAt` → `updated_at` (LocalDateTime); `updatedBy` → `updated_by` (String)

### User
- `userId` → `user_id` (Integer); `username` → `username` (String); `handle` → `handle` (String); `password` → `password` (String); `email` → `email` (String); `emailVerified` → `email_verified` (Boolean); `role` → `role` (Role); `status` → `status` (UserStatus); `tokenVersion` → `token_version` (Integer); `avatar` → `avatar` (String); `fullName` → `full_name` (String); `phone` → `phone` (String); `address` → `address` (String); `bio` → `bio` (String); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### UserBlock
- `blockId` → `block_id` (Long); `blocker` → `blocker` (User); `blockedUser` → `blocked_user` (User); `createdAt` → `created_at` (LocalDateTime)

### UserDeviceToken
- `deviceTokenId` → `device_token_id` (Long); `user` → `user` (User); `fcmToken` → `fcm_token` (String); `fcmTokenHash` → `fcm_token_hash` (String); `platform` → `platform` (String); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime); `lastSeenAt` → `last_seen_at` (LocalDateTime); `disabledAt` → `disabled_at` (LocalDateTime)

### UserIdentity
- `identityId` → `identity_id` (Integer); `user` → `user` (User); `provider` → `provider` (String); `providerSubject` → `provider_subject` (String); `email` → `email` (String); `createdAt` → `created_at` (LocalDateTime); `updatedAt` → `updated_at` (LocalDateTime)

### UserMessagingSettings
- `userId` → `user_id` (Integer); `user` → `user` (User); `inboundPolicy` → `inbound_policy` (InboundMessagePolicy); `updatedAt` → `updated_at` (LocalDateTime)

### UserSession
- `sessionId` → `session_id` (String); `user` → `user` (User); `deviceInfo` → `device_info` (String); `ipAddress` → `ip_address` (String); `status` → `status` (UserSessionStatus); `createdAt` → `created_at` (LocalDateTime); `lastActiveAt` → `last_active_at` (LocalDateTime); `expiresAt` → `expires_at` (LocalDateTime)



## 2026-12-07 addendum — disposable generated-schema evidence

The preceding sections are a historical static inventory; their `@Index`/`@ColumnDefault` counts and default/test configuration statements predate the changes below. Do not use them as a current generated-schema baseline.

A newly created, loopback-bound MySQL 8.0.37 container with no mounted volumes and `tmpfs` data directory was positively checked for identity and zero application tables. A minimal Spring Boot 4.1.1/Hibernate 7.4.5.Final JPA-only context (no component scan of runners, services or seeders) created **41 mapped tables**. A separate `validate` context passed on the generated schema and the JDBC metadata inventory remained unchanged. The reference snapshot is in [jpa-reference-metadata/README.md](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/audit/jpa-reference-metadata/README.md): 41 tables, 345 columns, 246 index-column rows and 71 FK-column rows. The initial rehearsal failed to create `audit_logs` because `datetime(6) DEFAULT CURRENT_TIMESTAMP` was rejected; `AuditLog.createdAt` was then mapped to `DATETIME DEFAULT CURRENT_TIMESTAMP`, after which a new empty disposable target passed. The three AuditLog enums were explicitly pinned to `VARCHAR`, matching the old runner's storage type. An independent negative check intentionally removed `audit_logs.reason` only on another synthetic disposable schema; Hibernate `validate` rejected it with `Schema validation: missing column [reason] in table [audit_logs]`.

This proves **mapping bootstrap and provider-level validation on the synthetic target**, not semantic parity for all 41 Entities or full application startup. In the generated metadata, both `activities.canonical_place_id` and `places.administrative_area_id` FKs have `NO ACTION`; the old runner SQL requests `ON DELETE SET NULL`. The generated database collation is `utf8mb4_0900_ai_ci`, whereas old audit/settings CREATE SQL specifies `utf8mb4_unicode_ci`. Hibernate still generates native MySQL `enum(...)` for several other string enum fields (including User and Itinerary); existing-environment storage and desired cutover type are not approved. Normalized-name uniqueness, cascade/delete policies, additional FK names, SQL defaults, legacy objects and real-data compatibility remain unresolved. No source-wide automatic mapping rewrite was attempted for those ambiguities.

Only `User` and `Itinerary` gained their two exact non-unique admin query indexes with descending `created_at`, confirmed as `D` in the disposable `information_schema.statistics` export. `AuditLog`'s five indexes also have the expected ordered/directed keys. The reference snapshot was not compared with any current Local, Test or Production baseline; the read-only comparator is available but has no protected-target input. Do not infer that Hibernate `validate` checked those indexes, FK actions or defaults.
