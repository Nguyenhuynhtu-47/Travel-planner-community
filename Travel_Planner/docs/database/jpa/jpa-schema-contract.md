> Mapping revision 2026-12-09: conversations now has 12 columns (derived request recipient); messages has 11 columns (share_object_id FK, no persisted share target or metadata). The observed schema tables below are historical evidence from before that refactor, not proof of the current runtime schema. See CODEBASE_GUIDE/db_info/04_COLUMN_DICTIONARY.md and the current entities. No database was altered by this refactor.

# JPA Schema Contract

> **Evidence boundary:** This contract was decoded from existing audit/reference material for human review. The historical TSV snapshots contain literal `\\t` text instead of actual tab delimiters, so they are not valid comparator inputs and are not environment baselines. Canonical TSVs remain untouched. See [reference metadata README](reference-metadata.md) and the [readiness matrix](jpa-environment-readiness-matrix.md).
 — Travel Planner

**Status: observed reference, not an approved cross-environment physical contract.** JPA Entity mappings and mapping tests remain the only application schema-definition authority. This document organizes current source inventory and generated metadata evidence; it does not authorize SQL, DDL, data repair, or cutover.

> **New valid machine-readable reference:** A separate format-v2 disposable snapshot was captured and compared after Hibernate create/validate on 2026-12-07. It is stored in [versioned snapshot directory](reference-metadata-v2.md). It has 41 tables, 345 columns, 253 index-column rows and 71 FK-column rows, with full field widths and identical create/validate hashes. The prior TSVs remain unchanged and malformed; the new snapshot does not replace Entity authority or any environment baseline.

> [!WARNING]
> The historical parent TSV files use literal backslash-`t` separators rather than actual tab characters and are not valid inputs to `SchemaMetadataComparator`; this report decodes them only for human-readable inventory. Use the separate valid [format-v2 disposable snapshot](reference-metadata-v2.md) for machine comparison, while keeping it distinct from the unchanged parent files and all environment baselines.

## Authority, provenance, and scope

- Entity source and field inventory: [jpa-entity-audit-report.md](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/database/jpa/jpa-entity-audit-report.md) and the 41 source Entity classes under `backend/src/main/java/Travel_Planner/Travel_Planner/model/`.
- Historical physical observation: [reference metadata README](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/database/jpa/reference-metadata.md) describes a disposable MySQL 8.0.37 / Hibernate ORM 7.4.5.Final / Connector/J 9.7.0 observation. Those parent TSVs are malformed for automated comparison and are not an environment baseline.
- New machine-readable observation: the versioned v2 snapshot is from disposable MySQL 8.0.36 / Hibernate ORM 7.4.5.Final / Connector/J 9.7.0 / Java 22.0.2. It captures schema/table charset-collation, column character set/collation/length/numeric and datetime precision/generation expression, index direction/uniqueness/prefix/type/expression, defaults/extra, and FK ordering/actions. Database session timezone and SQL mode are not recorded by the TSV exporter.
- Counts in the new run: **41 tables, 345 columns, 253 index-column rows, 71 foreign-key-column rows**. Exact field counts and file hashes are in the linked versioned snapshot README.

## Entity and table inventory

| Entity | JPA table | Source identifier mapping | Entity source |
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

## Observed table engine and collation

| Table | Engine | Table collation |
|---|---|---|
| activities | InnoDB | utf8mb4_0900_ai_ci |
| administrative_areas | InnoDB | utf8mb4_0900_ai_ci |
| announcement_reads | InnoDB | utf8mb4_0900_ai_ci |
| audit_logs | InnoDB | utf8mb4_0900_ai_ci |
| comments | InnoDB | utf8mb4_0900_ai_ci |
| content_objects | InnoDB | utf8mb4_0900_ai_ci |
| conversation_read_states | InnoDB | utf8mb4_0900_ai_ci |
| conversations | InnoDB | utf8mb4_0900_ai_ci |
| email_change_requests | InnoDB | utf8mb4_0900_ai_ci |
| email_verification_tokens | InnoDB | utf8mb4_0900_ai_ci |
| favorites | InnoDB | utf8mb4_0900_ai_ci |
| follows | InnoDB | utf8mb4_0900_ai_ci |
| friendships | InnoDB | utf8mb4_0900_ai_ci |
| itineraries | InnoDB | utf8mb4_0900_ai_ci |
| itinerary_access_grants | InnoDB | utf8mb4_0900_ai_ci |
| itinerary_categories | InnoDB | utf8mb4_0900_ai_ci |
| itinerary_days | InnoDB | utf8mb4_0900_ai_ci |
| itinerary_places | InnoDB | utf8mb4_0900_ai_ci |
| itinerary_shares | InnoDB | utf8mb4_0900_ai_ci |
| media_assets | InnoDB | utf8mb4_0900_ai_ci |
| messages | InnoDB | utf8mb4_0900_ai_ci |
| notification_like_actors | InnoDB | utf8mb4_0900_ai_ci |
| notifications | InnoDB | utf8mb4_0900_ai_ci |
| offline_downloads | InnoDB | utf8mb4_0900_ai_ci |
| password_reset_tokens | InnoDB | utf8mb4_0900_ai_ci |
| place_provider_mappings | InnoDB | utf8mb4_0900_ai_ci |
| places | InnoDB | utf8mb4_0900_ai_ci |
| post_likes | InnoDB | utf8mb4_0900_ai_ci |
| post_media | InnoDB | utf8mb4_0900_ai_ci |
| post_reports | InnoDB | utf8mb4_0900_ai_ci |
| posts | InnoDB | utf8mb4_0900_ai_ci |
| ratings | InnoDB | utf8mb4_0900_ai_ci |
| saved_itineraries | InnoDB | utf8mb4_0900_ai_ci |
| system_announcements | InnoDB | utf8mb4_0900_ai_ci |
| system_settings | InnoDB | utf8mb4_0900_ai_ci |
| user_blocks | InnoDB | utf8mb4_0900_ai_ci |
| user_device_tokens | InnoDB | utf8mb4_0900_ai_ci |
| user_identities | InnoDB | utf8mb4_0900_ai_ci |
| user_messaging_settings | InnoDB | utf8mb4_0900_ai_ci |
| user_sessions | InnoDB | utf8mb4_0900_ai_ci |
| users | InnoDB | utf8mb4_0900_ai_ci |

## Observed columns

`COLUMN_TYPE` includes the MySQL family and its declared length/precision. `<NULL>` denotes SQL NULL in `COLUMN_DEFAULT`; it is distinct from the `Nullable` field.

| Table | Column | MySQL type / length / precision | Nullable | Default | Extra |
|---|---|---|---|---|---|
| activities | activity_id | `int` | NO | <NULL> | auto_increment |
| activities | cost | `decimal(15,2)` | NO | <NULL> |  |
| activities | day_id | `int` | NO | <NULL> |  |
| activities | display_order | `int` | NO | <NULL> |  |
| activities | end_time | `time` | YES | <NULL> |  |
| activities | latitude | `decimal(10,7)` | YES | <NULL> |  |
| activities | longitude | `decimal(10,7)` | YES | <NULL> |  |
| activities | start_time | `time` | YES | <NULL> |  |
| activities | visited | `tinyint(1)` | NO | 0 |  |
| activities | canonical_place_id | `bigint` | YES | <NULL> |  |
| activities | created_at | `datetime(6)` | NO | <NULL> |  |
| activities | deleted_at | `datetime(6)` | YES | <NULL> |  |
| activities | object_id | `bigint` | NO | <NULL> |  |
| activities | updated_at | `datetime(6)` | NO | <NULL> |  |
| activities | location_provider | `varchar(30)` | YES | <NULL> |  |
| activities | place_id | `varchar(100)` | YES | <NULL> |  |
| activities | location_name | `varchar(150)` | YES | <NULL> |  |
| activities | name | `varchar(150)` | NO | <NULL> |  |
| activities | image_url | `varchar(500)` | YES | <NULL> |  |
| activities | description | `text` | YES | <NULL> |  |
| activities | location_address | `varchar(255)` | YES | <NULL> |  |
| administrative_areas | effective_from | `date` | YES | <NULL> |  |
| administrative_areas | effective_to | `date` | YES | <NULL> |  |
| administrative_areas | area_id | `bigint` | NO | <NULL> | auto_increment |
| administrative_areas | created_at | `datetime(6)` | NO | <NULL> |  |
| administrative_areas | parent_id | `bigint` | YES | <NULL> |  |
| administrative_areas | updated_at | `datetime(6)` | NO | <NULL> |  |
| administrative_areas | code | `varchar(20)` | NO | <NULL> |  |
| administrative_areas | source | `varchar(50)` | YES | <NULL> |  |
| administrative_areas | name | `varchar(150)` | NO | <NULL> |  |
| administrative_areas | normalized_name | `varchar(150)` | NO | <NULL> |  |
| administrative_areas | area_type | `enum('CENTRAL_CITY','COMMUNE','PROVINCE','SPECIAL_ZONE','WARD')` | NO | <NULL> |  |
| administrative_areas | status | `enum('ACTIVE','HISTORICAL','INACTIVE')` | NO | <NULL> |  |
| administrative_areas | trust_classification | `enum('MISMATCH','UNVERIFIED_AND_QUARANTINED','VERIFIED_AND_TRUSTED','VERIFIED_WITH_LIMITATIONS')` | NO | <NULL> |  |
| announcement_reads | user_id | `int` | NO | <NULL> |  |
| announcement_reads | announcement_id | `bigint` | NO | <NULL> |  |
| announcement_reads | read_at | `datetime(6)` | NO | <NULL> |  |
| audit_logs | actor_id | `int` | NO | <NULL> |  |
| audit_logs | created_at | `datetime` | NO | CURRENT_TIMESTAMP | DEFAULT_GENERATED |
| audit_logs | log_id | `bigint` | NO | <NULL> | auto_increment |
| audit_logs | result_status | `varchar(30)` | NO | SUCCESS |  |
| audit_logs | ip_address | `varchar(45)` | YES | <NULL> |  |
| audit_logs | action_type | `varchar(50)` | NO | <NULL> |  |
| audit_logs | actor_username | `varchar(50)` | NO | <NULL> |  |
| audit_logs | target_type | `varchar(50)` | NO | <NULL> |  |
| audit_logs | correlation_id | `varchar(64)` | YES | <NULL> |  |
| audit_logs | target_id | `varchar(100)` | NO | <NULL> |  |
| audit_logs | after_data_json | `text` | YES | <NULL> |  |
| audit_logs | before_data_json | `text` | YES | <NULL> |  |
| audit_logs | reason | `varchar(255)` | YES | <NULL> |  |
| audit_logs | user_agent | `varchar(255)` | YES | <NULL> |  |
| comments | comment_id | `int` | NO | <NULL> | auto_increment |
| comments | parent_comment_id | `int` | YES | <NULL> |  |
| comments | root_comment_id | `int` | YES | <NULL> |  |
| comments | user_id | `int` | NO | <NULL> |  |
| comments | created_at | `datetime(6)` | NO | <NULL> |  |
| comments | object_id | `bigint` | NO | <NULL> |  |
| comments | updated_at | `datetime(6)` | NO | <NULL> |  |
| comments | content | `text` | NO | <NULL> |  |
| comments | status | `enum('ACTIVE','DELETED','HIDDEN')` | NO | <NULL> |  |
| content_objects | created_at | `datetime(6)` | NO | <NULL> |  |
| content_objects | object_id | `bigint` | NO | <NULL> | auto_increment |
| content_objects | object_type | `enum('ACTIVITY','ITINERARY','POST')` | NO | <NULL> |  |
| conversation_read_states | user_id | `int` | NO | <NULL> |  |
| conversation_read_states | conversation_id | `bigint` | NO | <NULL> |  |
| conversation_read_states | last_read_at | `datetime(6)` | YES | <NULL> |  |
| conversation_read_states | last_read_sequence | `bigint` | NO | <NULL> |  |
| conversations | request_recipient_user_id | `int` | YES | <NULL> |  |
| conversations | requester_user_id | `int` | YES | <NULL> |  |
| conversations | user_high_id | `int` | NO | <NULL> |  |
| conversations | user_low_id | `int` | NO | <NULL> |  |
| conversations | conversation_id | `bigint` | NO | <NULL> | auto_increment |
| conversations | created_at | `datetime(6)` | NO | <NULL> |  |
| conversations | last_message_at | `datetime(6)` | YES | <NULL> |  |
| conversations | last_message_id | `bigint` | YES | <NULL> |  |
| conversations | last_message_sequence | `bigint` | NO | <NULL> |  |
| conversations | request_created_at | `datetime(6)` | YES | <NULL> |  |
| conversations | request_declined_at | `datetime(6)` | YES | <NULL> |  |
| conversations | updated_at | `datetime(6)` | NO | <NULL> |  |
| conversations | conversation_status | `enum('ACCEPTED','DECLINED','PENDING')` | YES | <NULL> |  |
| email_change_requests | attempts | `int` | NO | <NULL> |  |
| email_change_requests | user_id | `int` | NO | <NULL> |  |
| email_change_requests | created_at | `datetime(6)` | NO | <NULL> |  |
| email_change_requests | expires_at | `datetime(6)` | NO | <NULL> |  |
| email_change_requests | id | `bigint` | NO | <NULL> | auto_increment |
| email_change_requests | otp_hash | `varchar(64)` | NO | <NULL> |  |
| email_change_requests | new_email | `varchar(100)` | NO | <NULL> |  |
| email_change_requests | old_email | `varchar(100)` | NO | <NULL> |  |
| email_change_requests | status | `enum('CANCELLED','COMPLETED','EXPIRED','PENDING')` | NO | <NULL> |  |
| email_verification_tokens | attempts | `int` | NO | <NULL> |  |
| email_verification_tokens | user_id | `int` | NO | <NULL> |  |
| email_verification_tokens | created_at | `datetime(6)` | NO | <NULL> |  |
| email_verification_tokens | expires_at | `datetime(6)` | NO | <NULL> |  |
| email_verification_tokens | token_id | `bigint` | NO | <NULL> | auto_increment |
| email_verification_tokens | token_type | `varchar(30)` | NO | <NULL> |  |
| email_verification_tokens | token_hash | `varchar(64)` | NO | <NULL> |  |
| favorites | favorite_id | `int` | NO | <NULL> | auto_increment |
| favorites | itinerary_id | `int` | NO | <NULL> |  |
| favorites | user_id | `int` | NO | <NULL> |  |
| favorites | created_at | `datetime(6)` | NO | <NULL> |  |
| follows | follow_id | `int` | NO | <NULL> | auto_increment |
| follows | follower_id | `int` | NO | <NULL> |  |
| follows | following_id | `int` | NO | <NULL> |  |
| follows | created_at | `datetime(6)` | NO | <NULL> |  |
| friendships | requested_by_user_id | `int` | NO | <NULL> |  |
| friendships | user_high_id | `int` | NO | <NULL> |  |
| friendships | user_low_id | `int` | NO | <NULL> |  |
| friendships | created_at | `datetime(6)` | NO | <NULL> |  |
| friendships | friendship_id | `bigint` | NO | <NULL> | auto_increment |
| friendships | updated_at | `datetime(6)` | NO | <NULL> |  |
| friendships | status | `enum('ACCEPTED','PENDING','REJECTED')` | NO | <NULL> |  |
| itineraries | budget | `decimal(15,2)` | NO | <NULL> |  |
| itineraries | comment_count | `int` | NO | <NULL> |  |
| itineraries | favorite_count | `int` | NO | <NULL> |  |
| itineraries | itinerary_id | `int` | NO | <NULL> | auto_increment |
| itineraries | original_itinerary_id | `int` | YES | <NULL> |  |
| itineraries | rating_count | `int` | NO | <NULL> |  |
| itineraries | reuse_count | `int` | NO | <NULL> |  |
| itineraries | total_days | `int` | NO | <NULL> |  |
| itineraries | user_id | `int` | NO | <NULL> |  |
| itineraries | view_count | `int` | NO | <NULL> |  |
| itineraries | category_id | `bigint` | NO | <NULL> |  |
| itineraries | created_at | `datetime(6)` | NO | <NULL> |  |
| itineraries | deleted_at | `datetime(6)` | YES | <NULL> |  |
| itineraries | object_id | `bigint` | NO | <NULL> |  |
| itineraries | updated_at | `datetime(6)` | NO | <NULL> |  |
| itineraries | location | `varchar(150)` | NO | <NULL> |  |
| itineraries | title | `varchar(150)` | NO | <NULL> |  |
| itineraries | cover_image | `varchar(500)` | YES | <NULL> |  |
| itineraries | description | `text` | YES | <NULL> |  |
| itineraries | status | `enum('ACTIVE','DELETED','HIDDEN')` | NO | <NULL> |  |
| itineraries | visibility | `enum('PRIVATE','PUBLIC')` | NO | <NULL> |  |
| itinerary_access_grants | granted_by_user_id | `int` | NO | <NULL> |  |
| itinerary_access_grants | grantee_user_id | `int` | NO | <NULL> |  |
| itinerary_access_grants | itinerary_id | `int` | NO | <NULL> |  |
| itinerary_access_grants | created_at | `datetime(6)` | NO | <NULL> |  |
| itinerary_access_grants | grant_id | `bigint` | NO | <NULL> | auto_increment |
| itinerary_access_grants | revoked_at | `datetime(6)` | YES | <NULL> |  |
| itinerary_access_grants | status | `enum('ACTIVE','REVOKED')` | NO | <NULL> |  |
| itinerary_categories | is_active | `bit(1)` | NO | <NULL> |  |
| itinerary_categories | category_id | `bigint` | NO | <NULL> | auto_increment |
| itinerary_categories | created_at | `datetime(6)` | NO | <NULL> |  |
| itinerary_categories | updated_at | `datetime(6)` | NO | <NULL> |  |
| itinerary_categories | icon_code | `varchar(100)` | NO | category |  |
| itinerary_categories | name | `varchar(100)` | NO | <NULL> |  |
| itinerary_categories | description | `varchar(500)` | YES | <NULL> |  |
| itinerary_days | date | `date` | YES | <NULL> |  |
| itinerary_days | day_id | `int` | NO | <NULL> | auto_increment |
| itinerary_days | day_number | `int` | NO | <NULL> |  |
| itinerary_days | itinerary_id | `int` | NO | <NULL> |  |
| itinerary_days | created_at | `datetime(6)` | NO | <NULL> |  |
| itinerary_days | deleted_at | `datetime(6)` | YES | <NULL> |  |
| itinerary_days | updated_at | `datetime(6)` | NO | <NULL> |  |
| itinerary_days | title | `varchar(150)` | YES | <NULL> |  |
| itinerary_places | itinerary_id | `int` | NO | <NULL> |  |
| itinerary_places | id | `bigint` | NO | <NULL> | auto_increment |
| itinerary_places | place_id | `bigint` | NO | <NULL> |  |
| itinerary_places | saved_at | `datetime(6)` | NO | <NULL> |  |
| itinerary_shares | itinerary_id | `int` | NO | <NULL> |  |
| itinerary_shares | share_id | `int` | NO | <NULL> | auto_increment |
| itinerary_shares | created_at | `datetime(6)` | NO | <NULL> |  |
| itinerary_shares | expires_at | `datetime(6)` | YES | <NULL> |  |
| itinerary_shares | share_token | `varchar(255)` | NO | <NULL> |  |
| media_assets | retry_count | `int` | NO | <NULL> |  |
| media_assets | uploaded_by | `int` | NO | <NULL> |  |
| media_assets | created_at | `datetime(6)` | NO | <NULL> |  |
| media_assets | dead_lettered_at | `datetime(6)` | YES | <NULL> |  |
| media_assets | locked_at | `datetime(6)` | YES | <NULL> |  |
| media_assets | media_asset_id | `bigint` | NO | <NULL> | auto_increment |
| media_assets | next_retry_at | `datetime(6)` | YES | <NULL> |  |
| media_assets | updated_at | `datetime(6)` | NO | <NULL> |  |
| media_assets | claim_token | `varchar(36)` | YES | <NULL> |  |
| media_assets | media_type | `varchar(50)` | NO | <NULL> |  |
| media_assets | locked_by | `varchar(100)` | YES | <NULL> |  |
| media_assets | last_error | `varchar(500)` | YES | <NULL> |  |
| media_assets | secure_url | `varchar(500)` | NO | <NULL> |  |
| media_assets | cloudinary_public_id | `varchar(255)` | NO | <NULL> |  |
| media_assets | status | `enum('ATTACHED','DELETED','DELETING','UNATTACHED')` | NO | <NULL> |  |
| messages | recipient_visible | `bit(1)` | YES | <NULL> |  |
| messages | sender_user_id | `int` | NO | <NULL> |  |
| messages | conversation_id | `bigint` | NO | <NULL> |  |
| messages | created_at | `datetime(6)` | NO | <NULL> |  |
| messages | message_id | `bigint` | NO | <NULL> | auto_increment |
| messages | sequence_number | `bigint` | NO | <NULL> |  |
| messages | share_target_id | `bigint` | YES | <NULL> |  |
| messages | client_message_id | `varchar(36)` | NO | <NULL> |  |
| messages | share_batch_id | `varchar(64)` | YES | <NULL> |  |
| messages | content | `text` | NO | <NULL> |  |
| messages | share_metadata | `text` | YES | <NULL> |  |
| messages | message_type | `enum('SHARE','TEXT')` | NO | <NULL> |  |
| messages | share_target_type | `enum('ITINERARY','POST')` | YES | <NULL> |  |
| notification_like_actors | actor_user_id | `int` | NO | <NULL> |  |
| notification_like_actors | created_at | `datetime(6)` | NO | <NULL> |  |
| notification_like_actors | notification_id | `bigint` | NO | <NULL> |  |
| notification_like_actors | notification_like_actor_id | `bigint` | NO | <NULL> | auto_increment |
| notifications | actor_user_id | `int` | YES | <NULL> |  |
| notifications | recipient_user_id | `int` | NO | <NULL> |  |
| notifications | created_at | `datetime(6)` | NO | <NULL> |  |
| notifications | notification_id | `bigint` | NO | <NULL> | auto_increment |
| notifications | read_at | `datetime(6)` | YES | <NULL> |  |
| notifications | target_id | `varchar(100)` | YES | <NULL> |  |
| notifications | title | `varchar(160)` | NO | <NULL> |  |
| notifications | source_event_key | `varchar(191)` | YES | <NULL> |  |
| notifications | body | `varchar(500)` | YES | <NULL> |  |
| notifications | action_type | `enum('ACCOUNT_RESTORED','ACCOUNT_ROLE_CHANGED','ACCOUNT_SESSIONS_REVOKED','ACCOUNT_SUSPENDED','ITINERARY_HIDDEN','ITINERARY_RESTORED','POST_HIDDEN','POST_PURGED','POST_REMOVED','POST_RESTORED','REPORT_DISMISSED','REPORT_RESOLVED')` | YES | <NULL> |  |
| notifications | target_type | `enum('ACTIVITY','COMMENT','ITINERARY','POST','REPORT','USER')` | YES | <NULL> |  |
| notifications | type | `enum('ACTIVITY_COMMENT','COMMENT_REPLY','FRIEND_REQUEST','FRIEND_REQUEST_ACCEPTED','ITINERARY_COMMENT','MODERATION_UPDATE','NEW_FOLLOWER','POST_COMMENT','POST_COMMENT_REPLY','POST_LIKE','SYSTEM')` | NO | <NULL> |  |
| offline_downloads | download_id | `int` | NO | <NULL> | auto_increment |
| offline_downloads | itinerary_id | `int` | NO | <NULL> |  |
| offline_downloads | user_id | `int` | NO | <NULL> |  |
| offline_downloads | downloaded_at | `datetime(6)` | NO | <NULL> |  |
| password_reset_tokens | attempts | `int` | NO | <NULL> |  |
| password_reset_tokens | user_id | `int` | NO | <NULL> |  |
| password_reset_tokens | created_at | `datetime(6)` | NO | <NULL> |  |
| password_reset_tokens | expires_at | `datetime(6)` | NO | <NULL> |  |
| password_reset_tokens | token_id | `bigint` | NO | <NULL> | auto_increment |
| password_reset_tokens | token_hash | `varchar(64)` | NO | <NULL> |  |
| place_provider_mappings | last_synced_at | `datetime(6)` | NO | <NULL> |  |
| place_provider_mappings | mapping_id | `bigint` | NO | <NULL> | auto_increment |
| place_provider_mappings | place_id | `bigint` | NO | <NULL> |  |
| place_provider_mappings | provider | `varchar(50)` | NO | <NULL> |  |
| place_provider_mappings | provider_type | `varchar(50)` | YES | <NULL> |  |
| place_provider_mappings | metadata_json | `text` | YES | <NULL> |  |
| place_provider_mappings | provider_place_id | `varchar(255)` | NO | <NULL> |  |
| places | latitude | `decimal(10,7)` | NO | <NULL> |  |
| places | longitude | `decimal(10,7)` | NO | <NULL> |  |
| places | administrative_area_id | `bigint` | YES | <NULL> |  |
| places | created_at | `datetime(6)` | NO | <NULL> |  |
| places | place_id | `bigint` | NO | <NULL> | auto_increment |
| places | updated_at | `datetime(6)` | NO | <NULL> |  |
| places | name | `varchar(150)` | NO | <NULL> |  |
| places | normalized_name | `varchar(150)` | NO | <NULL> |  |
| places | image_url | `varchar(500)` | YES | <NULL> |  |
| places | address | `varchar(255)` | NO | <NULL> |  |
| places | description | `text` | YES | <NULL> |  |
| places | category | `enum('ATTRACTION','CAFE','ENTERTAINMENT','HOTEL','OTHER','RESTAURANT','SHOPPING')` | NO | <NULL> |  |
| places | status | `enum('ACTIVE','HIDDEN')` | NO | <NULL> |  |
| post_likes | user_id | `int` | NO | <NULL> |  |
| post_likes | created_at | `datetime(6)` | NO | <NULL> |  |
| post_likes | like_id | `bigint` | NO | <NULL> | auto_increment |
| post_likes | post_id | `bigint` | NO | <NULL> |  |
| post_media | display_order | `int` | NO | <NULL> |  |
| post_media | created_at | `datetime(6)` | NO | <NULL> |  |
| post_media | media_asset_id | `bigint` | NO | <NULL> |  |
| post_media | post_id | `bigint` | NO | <NULL> |  |
| post_media | post_media_id | `bigint` | NO | <NULL> | auto_increment |
| post_reports | reporter_id | `int` | NO | <NULL> |  |
| post_reports | resolved_by_id | `int` | YES | <NULL> |  |
| post_reports | created_at | `datetime(6)` | NO | <NULL> |  |
| post_reports | post_id | `bigint` | NO | <NULL> |  |
| post_reports | report_id | `bigint` | NO | <NULL> | auto_increment |
| post_reports | resolved_at | `datetime(6)` | YES | <NULL> |  |
| post_reports | reason | `varchar(50)` | NO | <NULL> |  |
| post_reports | details | `text` | YES | <NULL> |  |
| post_reports | status | `enum('DISMISSED','PENDING','RESOLVED')` | NO | <NULL> |  |
| posts | author_id | `int` | NO | <NULL> |  |
| posts | comment_count | `int` | NO | <NULL> |  |
| posts | itinerary_id | `int` | YES | <NULL> |  |
| posts | like_count | `int` | NO | <NULL> |  |
| posts | moderated_by_id | `int` | YES | <NULL> |  |
| posts | share_count | `int` | NO | <NULL> |  |
| posts | created_at | `datetime(6)` | NO | <NULL> |  |
| posts | deleted_at | `datetime(6)` | YES | <NULL> |  |
| posts | moderated_at | `datetime(6)` | YES | <NULL> |  |
| posts | object_id | `bigint` | NO | <NULL> |  |
| posts | post_id | `bigint` | NO | <NULL> | auto_increment |
| posts | updated_at | `datetime(6)` | NO | <NULL> |  |
| posts | content | `text` | YES | <NULL> |  |
| posts | moderation_reason | `varchar(255)` | YES | <NULL> |  |
| posts | status | `enum('ACTIVE','DELETED','HIDDEN','PENDING','REJECTED')` | NO | <NULL> |  |
| posts | visibility | `enum('FRIENDS','PRIVATE','PUBLIC')` | NO | <NULL> |  |
| ratings | itinerary_id | `int` | NO | <NULL> |  |
| ratings | rating_id | `int` | NO | <NULL> | auto_increment |
| ratings | score | `int` | NO | <NULL> |  |
| ratings | user_id | `int` | NO | <NULL> |  |
| ratings | created_at | `datetime(6)` | NO | <NULL> |  |
| ratings | updated_at | `datetime(6)` | NO | <NULL> |  |
| saved_itineraries | itinerary_id | `int` | NO | <NULL> |  |
| saved_itineraries | save_id | `int` | NO | <NULL> | auto_increment |
| saved_itineraries | user_id | `int` | NO | <NULL> |  |
| saved_itineraries | created_at | `datetime(6)` | NO | <NULL> |  |
| system_announcements | created_by_user_id | `int` | YES | <NULL> |  |
| system_announcements | announcement_id | `bigint` | NO | <NULL> | auto_increment |
| system_announcements | created_at | `datetime(6)` | NO | <NULL> |  |
| system_announcements | expires_at | `datetime(6)` | YES | <NULL> |  |
| system_announcements | published_at | `datetime(6)` | YES | <NULL> |  |
| system_announcements | updated_at | `datetime(6)` | NO | <NULL> |  |
| system_announcements | type | `varchar(24)` | NO | <NULL> |  |
| system_announcements | title | `varchar(160)` | NO | <NULL> |  |
| system_announcements | body | `text` | NO | <NULL> |  |
| system_announcements | status | `enum('CANCELLED','DRAFT','PUBLISHED')` | NO | <NULL> |  |
| system_settings | updated_at | `datetime` | NO | CURRENT_TIMESTAMP | DEFAULT_GENERATED on update CURRENT_TIMESTAMP |
| system_settings | value_type | `varchar(20)` | NO | STRING |  |
| system_settings | setting_group | `varchar(50)` | NO | <NULL> |  |
| system_settings | updated_by | `varchar(50)` | YES | <NULL> |  |
| system_settings | setting_key | `varchar(100)` | NO | <NULL> |  |
| system_settings | description | `varchar(255)` | YES | <NULL> |  |
| system_settings | setting_value | `text` | NO | <NULL> |  |
| user_blocks | blocked_user_id | `int` | NO | <NULL> |  |
| user_blocks | blocker_user_id | `int` | NO | <NULL> |  |
| user_blocks | block_id | `bigint` | NO | <NULL> | auto_increment |
| user_blocks | created_at | `datetime(6)` | NO | <NULL> |  |
| user_device_tokens | user_id | `int` | NO | <NULL> |  |
| user_device_tokens | created_at | `datetime(6)` | NO | <NULL> |  |
| user_device_tokens | device_token_id | `bigint` | NO | <NULL> | auto_increment |
| user_device_tokens | disabled_at | `datetime(6)` | YES | <NULL> |  |
| user_device_tokens | last_seen_at | `datetime(6)` | NO | <NULL> |  |
| user_device_tokens | updated_at | `datetime(6)` | NO | <NULL> |  |
| user_device_tokens | platform | `varchar(16)` | NO | <NULL> |  |
| user_device_tokens | fcm_token_hash | `varchar(64)` | NO | <NULL> |  |
| user_device_tokens | fcm_token | `text` | NO | <NULL> |  |
| user_identities | identity_id | `int` | NO | <NULL> | auto_increment |
| user_identities | user_id | `int` | NO | <NULL> |  |
| user_identities | created_at | `datetime(6)` | NO | <NULL> |  |
| user_identities | updated_at | `datetime(6)` | NO | <NULL> |  |
| user_identities | provider | `varchar(50)` | NO | <NULL> |  |
| user_identities | email | `varchar(100)` | YES | <NULL> |  |
| user_identities | provider_subject | `varchar(255)` | NO | <NULL> |  |
| user_messaging_settings | user_id | `int` | NO | <NULL> |  |
| user_messaging_settings | updated_at | `datetime(6)` | NO | <NULL> |  |
| user_messaging_settings | inbound_policy | `enum('EVERYONE','FRIENDS_ONLY','NOBODY')` | NO | <NULL> |  |
| user_sessions | user_id | `int` | NO | <NULL> |  |
| user_sessions | created_at | `datetime(6)` | NO | <NULL> |  |
| user_sessions | expires_at | `datetime(6)` | NO | <NULL> |  |
| user_sessions | last_active_at | `datetime(6)` | NO | <NULL> |  |
| user_sessions | session_id | `varchar(36)` | NO | <NULL> |  |
| user_sessions | ip_address | `varchar(45)` | YES | <NULL> |  |
| user_sessions | device_info | `varchar(255)` | YES | <NULL> |  |
| user_sessions | status | `enum('ACTIVE','EXPIRED','REVOKED')` | NO | <NULL> |  |
| users | email_verified | `bit(1)` | NO | <NULL> |  |
| users | token_version | `int` | NO | <NULL> |  |
| users | user_id | `int` | NO | <NULL> | auto_increment |
| users | created_at | `datetime(6)` | NO | <NULL> |  |
| users | updated_at | `datetime(6)` | NO | <NULL> |  |
| users | phone | `varchar(20)` | YES | <NULL> |  |
| users | handle | `varchar(30)` | NO | <NULL> |  |
| users | username | `varchar(50)` | NO | <NULL> |  |
| users | email | `varchar(100)` | NO | <NULL> |  |
| users | full_name | `varchar(100)` | YES | <NULL> |  |
| users | avatar | `varchar(500)` | YES | <NULL> |  |
| users | address | `varchar(255)` | YES | <NULL> |  |
| users | bio | `text` | YES | <NULL> |  |
| users | password | `varchar(255)` | NO | <NULL> |  |
| users | role | `enum('ADMIN','USER')` | NO | <NULL> |  |
| users | status | `enum('ACTIVE','BANNED','INACTIVE')` | NO | <NULL> |  |

## Observed indexes and uniqueness

One row per index column; `Sequence` preserves physical order. `A`/`D` is the observed direction. `Non-unique=0` means unique, including primary key columns (`PRIMARY`).

| Table | Index | Sequence | Column | Direction | Non-unique |
|---|---|---:|---|---|---:|
| activities | idx_activities_canonical_place | 1 | canonical_place_id | A | 1 |
| activities | idx_activities_coordinates | 1 | latitude | A | 1 |
| activities | idx_activities_coordinates | 2 | longitude | A | 1 |
| activities | idx_activities_day_deleted_order | 1 | day_id | A | 1 |
| activities | idx_activities_day_deleted_order | 2 | deleted_at | A | 1 |
| activities | idx_activities_day_deleted_order | 3 | display_order | A | 1 |
| activities | PRIMARY | 1 | activity_id | A | 0 |
| activities | UKaxe0xaxy7jxx9aof31lhpvrr1 | 1 | object_id | A | 0 |
| administrative_areas | idx_admin_areas_normalized_name | 1 | normalized_name | A | 1 |
| administrative_areas | idx_admin_areas_parent_id | 1 | parent_id | A | 1 |
| administrative_areas | idx_admin_areas_trust_class | 1 | trust_classification | A | 1 |
| administrative_areas | idx_admin_areas_type_status | 1 | area_type | A | 1 |
| administrative_areas | idx_admin_areas_type_status | 2 | status | A | 1 |
| administrative_areas | PRIMARY | 1 | area_id | A | 0 |
| administrative_areas | uk_admin_areas_code | 1 | code | A | 0 |
| announcement_reads | FKcxrtvy6pots48xyliinxlff5h | 1 | announcement_id | A | 1 |
| announcement_reads | idx_announcement_reads_user_announcement | 1 | user_id | A | 1 |
| announcement_reads | idx_announcement_reads_user_announcement | 2 | announcement_id | A | 1 |
| announcement_reads | PRIMARY | 1 | user_id | A | 0 |
| announcement_reads | PRIMARY | 2 | announcement_id | A | 0 |
| audit_logs | idx_audit_action_created | 1 | action_type | A | 1 |
| audit_logs | idx_audit_action_created | 2 | created_at | D | 1 |
| audit_logs | idx_audit_actor_created | 1 | actor_id | A | 1 |
| audit_logs | idx_audit_actor_created | 2 | created_at | D | 1 |
| audit_logs | idx_audit_correlation_id | 1 | correlation_id | A | 1 |
| audit_logs | idx_audit_created_at | 1 | created_at | D | 1 |
| audit_logs | idx_audit_target_created | 1 | target_type | A | 1 |
| audit_logs | idx_audit_target_created | 2 | target_id | A | 1 |
| audit_logs | idx_audit_target_created | 3 | created_at | D | 1 |
| audit_logs | PRIMARY | 1 | log_id | A | 0 |
| comments | FK8omq0tc18jd43bu5tjh6jvraq | 1 | user_id | A | 1 |
| comments | FKa6c2hitqsewqwxrtwnhwq706f | 1 | root_comment_id | A | 1 |
| comments | idx_comments_object_root_page | 1 | object_id | A | 1 |
| comments | idx_comments_object_root_page | 2 | parent_comment_id | A | 1 |
| comments | idx_comments_object_root_page | 3 | status | A | 1 |
| comments | idx_comments_object_root_page | 4 | created_at | A | 1 |
| comments | idx_comments_object_root_page | 5 | comment_id | A | 1 |
| comments | idx_comments_object_status | 1 | object_id | A | 1 |
| comments | idx_comments_object_status | 2 | status | A | 1 |
| comments | idx_comments_object_thread_page | 1 | object_id | A | 1 |
| comments | idx_comments_object_thread_page | 2 | root_comment_id | A | 1 |
| comments | idx_comments_object_thread_page | 3 | status | A | 1 |
| comments | idx_comments_object_thread_page | 4 | created_at | A | 1 |
| comments | idx_comments_object_thread_page | 5 | comment_id | A | 1 |
| comments | idx_comments_parent | 1 | parent_comment_id | A | 1 |
| comments | PRIMARY | 1 | comment_id | A | 0 |
| content_objects | idx_content_objects_type_created | 1 | object_type | A | 1 |
| content_objects | idx_content_objects_type_created | 2 | created_at | A | 1 |
| content_objects | PRIMARY | 1 | object_id | A | 0 |
| conversation_read_states | FKc6d1ecaxm403dt9lp5oe5f579 | 1 | conversation_id | A | 1 |
| conversation_read_states | idx_read_state_user_conversation | 1 | user_id | A | 1 |
| conversation_read_states | idx_read_state_user_conversation | 2 | conversation_id | A | 1 |
| conversation_read_states | PRIMARY | 1 | user_id | A | 0 |
| conversation_read_states | PRIMARY | 2 | conversation_id | A | 0 |
| conversations | fk_conversations_last_message | 1 | last_message_id | A | 1 |
| conversations | FKrs9hu1qvj926jmgql1g734cnn | 1 | requester_user_id | A | 1 |
| conversations | idx_conversations_high_activity | 1 | user_high_id | A | 1 |
| conversations | idx_conversations_high_activity | 2 | last_message_at | A | 1 |
| conversations | idx_conversations_high_activity | 3 | conversation_id | A | 1 |
| conversations | idx_conversations_low_activity | 1 | user_low_id | A | 1 |
| conversations | idx_conversations_low_activity | 2 | last_message_at | A | 1 |
| conversations | idx_conversations_low_activity | 3 | conversation_id | A | 1 |
| conversations | idx_conversations_request_inbox | 1 | request_recipient_user_id | A | 1 |
| conversations | idx_conversations_request_inbox | 2 | conversation_status | A | 1 |
| conversations | idx_conversations_request_inbox | 3 | updated_at | A | 1 |
| conversations | PRIMARY | 1 | conversation_id | A | 0 |
| conversations | uk_conversations_user_pair | 1 | user_low_id | A | 0 |
| conversations | uk_conversations_user_pair | 2 | user_high_id | A | 0 |
| email_change_requests | idx_ecr_new_email | 1 | new_email | A | 1 |
| email_change_requests | idx_ecr_status | 1 | status | A | 1 |
| email_change_requests | idx_ecr_user_id | 1 | user_id | A | 1 |
| email_change_requests | PRIMARY | 1 | id | A | 0 |
| email_verification_tokens | idx_evt_token_hash | 1 | token_hash | A | 1 |
| email_verification_tokens | idx_evt_user_type | 1 | user_id | A | 1 |
| email_verification_tokens | idx_evt_user_type | 2 | token_type | A | 1 |
| email_verification_tokens | PRIMARY | 1 | token_id | A | 0 |
| favorites | FKc4975uqiy1r9kx31puq8wt9os | 1 | itinerary_id | A | 1 |
| favorites | PRIMARY | 1 | favorite_id | A | 0 |
| favorites | uk_favorite_user_itinerary | 1 | user_id | A | 0 |
| favorites | uk_favorite_user_itinerary | 2 | itinerary_id | A | 0 |
| follows | FKonkdkae2ngtx70jqhsh7ol6uq | 1 | following_id | A | 1 |
| follows | PRIMARY | 1 | follow_id | A | 0 |
| follows | uk_follow_follower_following | 1 | follower_id | A | 0 |
| follows | uk_follow_follower_following | 2 | following_id | A | 0 |
| friendships | idx_friendship_high_status | 1 | user_high_id | A | 1 |
| friendships | idx_friendship_high_status | 2 | status | A | 1 |
| friendships | idx_friendship_high_status | 3 | updated_at | A | 1 |
| friendships | idx_friendship_low_status | 1 | user_low_id | A | 1 |
| friendships | idx_friendship_low_status | 2 | status | A | 1 |
| friendships | idx_friendship_low_status | 3 | updated_at | A | 1 |
| friendships | idx_friendship_requester_status | 1 | requested_by_user_id | A | 1 |
| friendships | idx_friendship_requester_status | 2 | status | A | 1 |
| friendships | idx_friendship_requester_status | 3 | updated_at | A | 1 |
| friendships | PRIMARY | 1 | friendship_id | A | 0 |
| friendships | uk_friendships_user_pair | 1 | user_low_id | A | 0 |
| friendships | uk_friendships_user_pair | 2 | user_high_id | A | 0 |
| itineraries | FKedy4gxkhapn2hpovc9899u3vt | 1 | user_id | A | 1 |
| itineraries | FKgrcw3c2ljt601wo479w110b95 | 1 | original_itinerary_id | A | 1 |
| itineraries | FKnxup9my3hvqwc3wrj64swv89p | 1 | category_id | A | 1 |
| itineraries | idx_itineraries_admin_query | 1 | status | A | 1 |
| itineraries | idx_itineraries_admin_query | 2 | visibility | A | 1 |
| itineraries | idx_itineraries_admin_query | 3 | created_at | D | 1 |
| itineraries | PRIMARY | 1 | itinerary_id | A | 0 |
| itineraries | UKh3qhr9wmoie9kohl76hd1kh1j | 1 | object_id | A | 0 |
| itinerary_access_grants | FKbl6pd9edm5g4ciegwcva8sm0d | 1 | granted_by_user_id | A | 1 |
| itinerary_access_grants | idx_itinerary_access_grants_grantee | 1 | grantee_user_id | A | 1 |
| itinerary_access_grants | idx_itinerary_access_grants_grantee | 2 | status | A | 1 |
| itinerary_access_grants | idx_itinerary_access_grants_lookup | 1 | itinerary_id | A | 1 |
| itinerary_access_grants | idx_itinerary_access_grants_lookup | 2 | grantee_user_id | A | 1 |
| itinerary_access_grants | idx_itinerary_access_grants_lookup | 3 | status | A | 1 |
| itinerary_access_grants | PRIMARY | 1 | grant_id | A | 0 |
| itinerary_access_grants | uk_itinerary_access_grants_pair | 1 | itinerary_id | A | 0 |
| itinerary_access_grants | uk_itinerary_access_grants_pair | 2 | grantee_user_id | A | 0 |
| itinerary_categories | PRIMARY | 1 | category_id | A | 0 |
| itinerary_categories | uk_itinerary_category_name | 1 | name | A | 0 |
| itinerary_days | idx_itinerary_days_itinerary_deleted_number | 1 | itinerary_id | A | 1 |
| itinerary_days | idx_itinerary_days_itinerary_deleted_number | 2 | deleted_at | A | 1 |
| itinerary_days | idx_itinerary_days_itinerary_deleted_number | 3 | day_number | A | 1 |
| itinerary_days | PRIMARY | 1 | day_id | A | 0 |
| itinerary_places | idx_itinerary_places_itinerary | 1 | itinerary_id | A | 1 |
| itinerary_places | idx_itinerary_places_place | 1 | place_id | A | 1 |
| itinerary_places | PRIMARY | 1 | id | A | 0 |
| itinerary_places | uk_itinerary_place | 1 | itinerary_id | A | 0 |
| itinerary_places | uk_itinerary_place | 2 | place_id | A | 0 |
| itinerary_shares | FKqr96u8g3t2upoa1r7byw0sjio | 1 | itinerary_id | A | 1 |
| itinerary_shares | PRIMARY | 1 | share_id | A | 0 |
| itinerary_shares | UKqg80k7m7ck4j33xq6mrf37vud | 1 | share_token | A | 0 |
| media_assets | idx_media_assets_cleanup | 1 | status | A | 1 |
| media_assets | idx_media_assets_cleanup | 2 | dead_lettered_at | A | 1 |
| media_assets | idx_media_assets_cleanup | 3 | next_retry_at | A | 1 |
| media_assets | idx_media_assets_cleanup | 4 | locked_at | A | 1 |
| media_assets | idx_media_assets_owner_status | 1 | uploaded_by | A | 1 |
| media_assets | idx_media_assets_owner_status | 2 | status | A | 1 |
| media_assets | idx_media_assets_owner_status | 3 | created_at | A | 1 |
| media_assets | PRIMARY | 1 | media_asset_id | A | 0 |
| media_assets | uk_media_assets_public_id | 1 | cloudinary_public_id | A | 0 |
| messages | idx_messages_conversation_sequence | 1 | conversation_id | A | 1 |
| messages | idx_messages_conversation_sequence | 2 | sequence_number | A | 1 |
| messages | idx_messages_sender_created | 1 | sender_user_id | A | 1 |
| messages | idx_messages_sender_created | 2 | created_at | A | 1 |
| messages | idx_messages_share_batch | 1 | share_batch_id | A | 1 |
| messages | idx_messages_share_batch | 2 | share_target_type | A | 1 |
| messages | idx_messages_share_batch | 3 | share_target_id | A | 1 |
| messages | idx_messages_share_target | 1 | share_target_type | A | 1 |
| messages | idx_messages_share_target | 2 | share_target_id | A | 1 |
| messages | PRIMARY | 1 | message_id | A | 0 |
| messages | uk_messages_conversation_sequence | 1 | conversation_id | A | 0 |
| messages | uk_messages_conversation_sequence | 2 | sequence_number | A | 0 |
| messages | uk_messages_sender_client_id | 1 | sender_user_id | A | 0 |
| messages | uk_messages_sender_client_id | 2 | client_message_id | A | 0 |
| notification_like_actors | idx_notification_like_actor_user | 1 | actor_user_id | A | 1 |
| notification_like_actors | idx_notification_like_actor_user | 2 | notification_id | A | 1 |
| notification_like_actors | PRIMARY | 1 | notification_like_actor_id | A | 0 |
| notification_like_actors | uk_notification_like_actor | 1 | notification_id | A | 0 |
| notification_like_actors | uk_notification_like_actor | 2 | actor_user_id | A | 0 |
| notifications | FKc8j0u0suv08ytbh1lamjb5n28 | 1 | actor_user_id | A | 1 |
| notifications | idx_notifications_action_target_created | 1 | action_type | A | 1 |
| notifications | idx_notifications_action_target_created | 2 | target_type | A | 1 |
| notifications | idx_notifications_action_target_created | 3 | target_id | A | 1 |
| notifications | idx_notifications_action_target_created | 4 | created_at | A | 1 |
| notifications | idx_notifications_action_target_created | 5 | notification_id | A | 1 |
| notifications | idx_notifications_recipient_created | 1 | recipient_user_id | A | 1 |
| notifications | idx_notifications_recipient_created | 2 | created_at | A | 1 |
| notifications | idx_notifications_recipient_created | 3 | notification_id | A | 1 |
| notifications | idx_notifications_recipient_read_created | 1 | recipient_user_id | A | 1 |
| notifications | idx_notifications_recipient_read_created | 2 | read_at | A | 1 |
| notifications | idx_notifications_recipient_read_created | 3 | created_at | A | 1 |
| notifications | PRIMARY | 1 | notification_id | A | 0 |
| notifications | uk_notifications_recipient_event | 1 | recipient_user_id | A | 0 |
| notifications | uk_notifications_recipient_event | 2 | source_event_key | A | 0 |
| offline_downloads | FKg85mbf5e4g206onniw9prercl | 1 | itinerary_id | A | 1 |
| offline_downloads | FKleug31mtwv95u6c6cjjg0o5ln | 1 | user_id | A | 1 |
| offline_downloads | PRIMARY | 1 | download_id | A | 0 |
| password_reset_tokens | idx_prt_token_hash | 1 | token_hash | A | 1 |
| password_reset_tokens | idx_prt_user | 1 | user_id | A | 1 |
| password_reset_tokens | PRIMARY | 1 | token_id | A | 0 |
| place_provider_mappings | idx_mapping_place_id | 1 | place_id | A | 1 |
| place_provider_mappings | idx_mapping_provider_id | 1 | provider | A | 1 |
| place_provider_mappings | idx_mapping_provider_id | 2 | provider_place_id | A | 1 |
| place_provider_mappings | PRIMARY | 1 | mapping_id | A | 0 |
| place_provider_mappings | uk_provider_place_id | 1 | provider | A | 0 |
| place_provider_mappings | uk_provider_place_id | 2 | provider_place_id | A | 0 |
| places | idx_places_admin_area | 1 | administrative_area_id | A | 1 |
| places | idx_places_category | 1 | category | A | 1 |
| places | idx_places_coords | 1 | latitude | A | 1 |
| places | idx_places_coords | 2 | longitude | A | 1 |
| places | idx_places_normalized_name | 1 | normalized_name | A | 1 |
| places | idx_places_status | 1 | status | A | 1 |
| places | PRIMARY | 1 | place_id | A | 0 |
| post_likes | FKkgau5n0nlewg6o9lr4yibqgxj | 1 | user_id | A | 1 |
| post_likes | PRIMARY | 1 | like_id | A | 0 |
| post_likes | uk_post_likes | 1 | post_id | A | 0 |
| post_likes | uk_post_likes | 2 | user_id | A | 0 |
| post_media | idx_post_media_post_order | 1 | post_id | A | 1 |
| post_media | idx_post_media_post_order | 2 | display_order | A | 1 |
| post_media | PRIMARY | 1 | post_media_id | A | 0 |
| post_media | uk_post_media_asset | 1 | media_asset_id | A | 0 |
| post_reports | FK6oum72hg1a4bnrxofypjnnpkj | 1 | resolved_by_id | A | 1 |
| post_reports | FK7ccpkj5jys037f9pq98l31ya2 | 1 | post_id | A | 1 |
| post_reports | FKqi5fmh45u32i63971en0rmrvo | 1 | reporter_id | A | 1 |
| post_reports | idx_post_reports_status | 1 | status | A | 1 |
| post_reports | idx_post_reports_status | 2 | created_at | A | 1 |
| post_reports | PRIMARY | 1 | report_id | A | 0 |
| posts | FKa8uaqytwgfur4636imtq6dref | 1 | itinerary_id | A | 1 |
| posts | FKfivsuxvr0ie56tukwsu0g8wrt | 1 | moderated_by_id | A | 1 |
| posts | idx_posts_author | 1 | author_id | A | 1 |
| posts | idx_posts_author | 2 | status | A | 1 |
| posts | idx_posts_author | 3 | created_at | A | 1 |
| posts | idx_posts_feed_public | 1 | status | A | 1 |
| posts | idx_posts_feed_public | 2 | visibility | A | 1 |
| posts | idx_posts_feed_public | 3 | created_at | A | 1 |
| posts | idx_posts_feed_public | 4 | post_id | A | 1 |
| posts | PRIMARY | 1 | post_id | A | 0 |
| posts | UK4hys3qo0gxbqjyy9a5cl9xqpj | 1 | object_id | A | 0 |
| ratings | FK5wqbhvqwoum2lymyfwyroschn | 1 | itinerary_id | A | 1 |
| ratings | PRIMARY | 1 | rating_id | A | 0 |
| ratings | uk_rating_user_itinerary | 1 | user_id | A | 0 |
| ratings | uk_rating_user_itinerary | 2 | itinerary_id | A | 0 |
| saved_itineraries | FKf3jr1p2diiwa0qpbi4ob77rf6 | 1 | itinerary_id | A | 1 |
| saved_itineraries | PRIMARY | 1 | save_id | A | 0 |
| saved_itineraries | uk_saved_user_itinerary | 1 | user_id | A | 0 |
| saved_itineraries | uk_saved_user_itinerary | 2 | itinerary_id | A | 0 |
| system_announcements | FKrao39xkhr6jjoyb7416vqyll6 | 1 | created_by_user_id | A | 1 |
| system_announcements | idx_announcement_status_window | 1 | status | A | 1 |
| system_announcements | idx_announcement_status_window | 2 | published_at | A | 1 |
| system_announcements | idx_announcement_status_window | 3 | expires_at | A | 1 |
| system_announcements | PRIMARY | 1 | announcement_id | A | 0 |
| system_settings | PRIMARY | 1 | setting_key | A | 0 |
| user_blocks | idx_user_blocks_blocked_blocker | 1 | blocked_user_id | A | 1 |
| user_blocks | idx_user_blocks_blocked_blocker | 2 | blocker_user_id | A | 1 |
| user_blocks | PRIMARY | 1 | block_id | A | 0 |
| user_blocks | uk_user_blocks_pair | 1 | blocker_user_id | A | 0 |
| user_blocks | uk_user_blocks_pair | 2 | blocked_user_id | A | 0 |
| user_device_tokens | idx_device_tokens_user_active | 1 | user_id | A | 1 |
| user_device_tokens | idx_device_tokens_user_active | 2 | disabled_at | A | 1 |
| user_device_tokens | PRIMARY | 1 | device_token_id | A | 0 |
| user_device_tokens | uk_device_tokens_fcm_token_hash | 1 | fcm_token_hash | A | 0 |
| user_identities | idx_user_identities_user_id | 1 | user_id | A | 1 |
| user_identities | PRIMARY | 1 | identity_id | A | 0 |
| user_identities | uk_user_identities_provider_subject | 1 | provider | A | 0 |
| user_identities | uk_user_identities_provider_subject | 2 | provider_subject | A | 0 |
| user_messaging_settings | PRIMARY | 1 | user_id | A | 0 |
| user_sessions | idx_us_expires_at | 1 | expires_at | A | 1 |
| user_sessions | idx_us_status | 1 | status | A | 1 |
| user_sessions | idx_us_user_id | 1 | user_id | A | 1 |
| user_sessions | PRIMARY | 1 | session_id | A | 0 |
| users | idx_users_admin_filter | 1 | role | A | 1 |
| users | idx_users_admin_filter | 2 | status | A | 1 |
| users | idx_users_admin_filter | 3 | created_at | D | 1 |
| users | PRIMARY | 1 | user_id | A | 0 |
| users | UK6dotkott2kjsp8vw4d0m25fb7 | 1 | email | A | 0 |
| users | UKr43af9ap4edm43mmtq01oddj6 | 1 | username | A | 0 |
| users | UKtpu0euqmn8f2vw66lyuv3dfoh | 1 | handle | A | 0 |

## Observed foreign keys and actions

One row per FK column. Composite constraints appear in multiple ordered rows. Actions are disposable Hibernate observations, not approved target semantics.

| Table | Constraint | Sequence | Child column | Referenced table | Referenced column | ON UPDATE | ON DELETE |
|---|---|---:|---|---|---|---|---|
| activities | FK4pn144mhh9bx5748agxr0jm7b | 1 | day_id | itinerary_days | day_id | NO ACTION | NO ACTION |
| activities | FK5fcjn4k8kx35gft3tv65pxhnc | 1 | object_id | content_objects | object_id | NO ACTION | NO ACTION |
| activities | FK9hr1wllp7504fng6emkgehkqm | 1 | canonical_place_id | places | place_id | NO ACTION | NO ACTION |
| administrative_areas | FK1dgpes1cmdktfmmds2fpyjua9 | 1 | parent_id | administrative_areas | area_id | NO ACTION | NO ACTION |
| announcement_reads | FKcxrtvy6pots48xyliinxlff5h | 1 | announcement_id | system_announcements | announcement_id | NO ACTION | NO ACTION |
| announcement_reads | FKowxc7tj305v1kwnrvf3tuh9gy | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| comments | FK7h839m3lkvhbyv3bcdv7sm4fj | 1 | parent_comment_id | comments | comment_id | NO ACTION | NO ACTION |
| comments | FK8omq0tc18jd43bu5tjh6jvraq | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| comments | FKa6c2hitqsewqwxrtwnhwq706f | 1 | root_comment_id | comments | comment_id | NO ACTION | NO ACTION |
| comments | FKdkn014xc5e5b9xp89xao49j6l | 1 | object_id | content_objects | object_id | NO ACTION | NO ACTION |
| conversation_read_states | FKc6d1ecaxm403dt9lp5oe5f579 | 1 | conversation_id | conversations | conversation_id | NO ACTION | NO ACTION |
| conversation_read_states | FKn5h81tk4mirdgsejwpqd3wyxk | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| conversations | fk_conversations_last_message | 1 | last_message_id | messages | message_id | NO ACTION | NO ACTION |
| conversations | FKb4fxelf4n319h23x6v0ldkmu0 | 1 | request_recipient_user_id | users | user_id | NO ACTION | NO ACTION |
| conversations | FKhg6flv5tx4yav2c121bep7qpe | 1 | user_low_id | users | user_id | NO ACTION | NO ACTION |
| conversations | FKq37f5g5xr7b0fng6wdnrvdo4x | 1 | user_high_id | users | user_id | NO ACTION | NO ACTION |
| conversations | FKrs9hu1qvj926jmgql1g734cnn | 1 | requester_user_id | users | user_id | NO ACTION | NO ACTION |
| email_change_requests | FKgdat3m1hi3w6cvtrdk7yhsm0j | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| email_verification_tokens | FKi1c4mmamlb8keqt74k4lrtwhc | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| favorites | FKc4975uqiy1r9kx31puq8wt9os | 1 | itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| favorites | FKk7du8b8ewipawnnpg76d55fus | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| follows | FKonkdkae2ngtx70jqhsh7ol6uq | 1 | following_id | users | user_id | NO ACTION | NO ACTION |
| follows | FKqnkw0cwwh6572nyhvdjqlr163 | 1 | follower_id | users | user_id | NO ACTION | NO ACTION |
| friendships | FK1gk8npar37ffx7h9tduot852f | 1 | requested_by_user_id | users | user_id | NO ACTION | NO ACTION |
| friendships | FK1kukwner1tilmw25qn2uwrxjn | 1 | user_high_id | users | user_id | NO ACTION | NO ACTION |
| friendships | FKam7mqav9ftig3lyqilc0rm020 | 1 | user_low_id | users | user_id | NO ACTION | NO ACTION |
| itineraries | FKedy4gxkhapn2hpovc9899u3vt | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| itineraries | FKgrcw3c2ljt601wo479w110b95 | 1 | original_itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| itineraries | FKjcm418fsto2cvwej4ey9rr0y7 | 1 | object_id | content_objects | object_id | NO ACTION | NO ACTION |
| itineraries | FKnxup9my3hvqwc3wrj64swv89p | 1 | category_id | itinerary_categories | category_id | NO ACTION | NO ACTION |
| itinerary_access_grants | FKbl6pd9edm5g4ciegwcva8sm0d | 1 | granted_by_user_id | users | user_id | NO ACTION | NO ACTION |
| itinerary_access_grants | FKhj2l2nclod0tn8oo5u2xg0dww | 1 | itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| itinerary_access_grants | FKl823ptlrypjnwurnouw2fbxbf | 1 | grantee_user_id | users | user_id | NO ACTION | NO ACTION |
| itinerary_days | FKib3kgo39dhcha9umbhwn7emue | 1 | itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| itinerary_places | FKh3brxihncky9fvtk1h2i6blxf | 1 | place_id | places | place_id | NO ACTION | NO ACTION |
| itinerary_places | FKkkt0w385svgyr1ymxpcs04wax | 1 | itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| itinerary_shares | FKqr96u8g3t2upoa1r7byw0sjio | 1 | itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| media_assets | FK52mya62bulnfr5x0btrx1tyx2 | 1 | uploaded_by | users | user_id | NO ACTION | NO ACTION |
| messages | FKk4mpqp6gfuaelpcamqv01brkr | 1 | sender_user_id | users | user_id | NO ACTION | NO ACTION |
| messages | FKt492th6wsovh1nush5yl5jj8e | 1 | conversation_id | conversations | conversation_id | NO ACTION | NO ACTION |
| notification_like_actors | fk_notification_like_actor_notification | 1 | notification_id | notifications | notification_id | NO ACTION | CASCADE |
| notification_like_actors | fk_notification_like_actor_user | 1 | actor_user_id | users | user_id | NO ACTION | NO ACTION |
| notifications | FKc8j0u0suv08ytbh1lamjb5n28 | 1 | actor_user_id | users | user_id | NO ACTION | NO ACTION |
| notifications | FKt8ievafor22iuvg5sd4p7lhbk | 1 | recipient_user_id | users | user_id | NO ACTION | NO ACTION |
| offline_downloads | FKg85mbf5e4g206onniw9prercl | 1 | itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| offline_downloads | FKleug31mtwv95u6c6cjjg0o5ln | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| password_reset_tokens | FKk3ndxg5xp6v7wd4gjyusp15gq | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| place_provider_mappings | FKfd1kvt2daq1awme0q4sx5x3aw | 1 | place_id | places | place_id | NO ACTION | NO ACTION |
| places | fk_places_admin_area | 1 | administrative_area_id | administrative_areas | area_id | NO ACTION | NO ACTION |
| post_likes | FKa5wxsgl4doibhbed9gm7ikie2 | 1 | post_id | posts | post_id | NO ACTION | NO ACTION |
| post_likes | FKkgau5n0nlewg6o9lr4yibqgxj | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| post_media | FK1urcum9dtf0vgul7k405f4r2d | 1 | post_id | posts | post_id | NO ACTION | NO ACTION |
| post_media | FKnm652d1b8gir8bann1jb4gikc | 1 | media_asset_id | media_assets | media_asset_id | NO ACTION | NO ACTION |
| post_reports | FK6oum72hg1a4bnrxofypjnnpkj | 1 | resolved_by_id | users | user_id | NO ACTION | NO ACTION |
| post_reports | FK7ccpkj5jys037f9pq98l31ya2 | 1 | post_id | posts | post_id | NO ACTION | NO ACTION |
| post_reports | FKqi5fmh45u32i63971en0rmrvo | 1 | reporter_id | users | user_id | NO ACTION | NO ACTION |
| posts | FK6xvn0811tkyo3nfjk2xvqx6ns | 1 | author_id | users | user_id | NO ACTION | NO ACTION |
| posts | FKa8uaqytwgfur4636imtq6dref | 1 | itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| posts | FKfivsuxvr0ie56tukwsu0g8wrt | 1 | moderated_by_id | users | user_id | NO ACTION | NO ACTION |
| posts | FKsnyesdvwu6ps1119hgmvxy9ic | 1 | object_id | content_objects | object_id | NO ACTION | NO ACTION |
| ratings | FK5wqbhvqwoum2lymyfwyroschn | 1 | itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| ratings | FKb3354ee2xxvdrbyq9f42jdayd | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| saved_itineraries | FK6oej72hl93aqeo7papaaq7kcv | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| saved_itineraries | FKf3jr1p2diiwa0qpbi4ob77rf6 | 1 | itinerary_id | itineraries | itinerary_id | NO ACTION | NO ACTION |
| system_announcements | FKrao39xkhr6jjoyb7416vqyll6 | 1 | created_by_user_id | users | user_id | NO ACTION | NO ACTION |
| user_blocks | FK5ecu1bc458flvnwbxoi0tf1ry | 1 | blocker_user_id | users | user_id | NO ACTION | NO ACTION |
| user_blocks | FK88ycaua2bsajvea7bx6yg3jw2 | 1 | blocked_user_id | users | user_id | NO ACTION | NO ACTION |
| user_device_tokens | FKevk16cemgy1bwx5s0d6oa8x41 | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| user_identities | FKl8i188j5rgpteq6erbt6x1h0m | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| user_messaging_settings | FKmx9qkxrp5gnjs90oa3rsktyqo | 1 | user_id | users | user_id | NO ACTION | NO ACTION |
| user_sessions | FK8klxsgb8dcjjklmqebqp1twd5 | 1 | user_id | users | user_id | NO ACTION | NO ACTION |

## Mapping strategies and unresolved decisions

| Area | Current Entity / disposable observation | Alternatives or uncertainty | Status and impact |
|---|---|---|---|
| Entity inventory | 41 `@Entity` mappings; contract test enforces explicit unique table names and identifiers. | Unmapped infrastructure/legacy objects may exist in individual environments. | `DBA/OWNER DECISION REQUIRED` for legacy retention/retirement. |
| SQL dialect / server version | Existing reference says MySQL 8.0.37; current disposable harness pins 8.0.36. | Supported patch/version and upgrade policy are not approved. | `DBA/OWNER DECISION REQUIRED`; DDL rendering may differ. |
| Enum storage | 30 fields explicitly use `EnumType.STRING`; observed Hibernate output includes native MySQL `enum(...)` and `varchar(...)`. AuditLog fields were pinned to VARCHAR. | Native MySQL ENUM vs VARCHAR with sufficient capacity. | `DBA/OWNER DECISION REQUIRED`; enum additions/renames affect compatibility. No bulk conversion authorized. |
| Charset/collation | Observed table collation is `utf8mb4_0900_ai_ci`; historical runner SQL used `utf8mb4_unicode_ci` for some objects. | Server/database/table/column defaults may differ; comparison and uniqueness semantics vary. | `DBA/OWNER DECISION REQUIRED`; collation changes affect comparisons, uniqueness and indexes. |
| FK actions | Reference rows record generated actions. Historical runner requested `SET NULL` for `activities.canonical_place_id` and `places.administrative_area_id`; generated reference uses `NO ACTION`. | Restrict/`NO ACTION`, `SET NULL`, or cascade require service/data semantics. | `DBA/OWNER DECISION REQUIRED`; no action is selected here. |
| Indexes / uniqueness | Snapshot captures exact column sequence, direction and uniqueness. | Target may differ by prefixes, direction, uniqueness, extras or legacy duplicates. | `REQUIRES DBA REVIEW`; check data duplicates before any proposed unique constraint. |
| Defaults | Snapshot captures physical column defaults; Java initializers, `@Builder.Default`, callbacks and SQL `DEFAULT` are distinct. | Application default vs database-side default. | `DBA/OWNER DECISION REQUIRED` for physical default mismatch. |
| Timestamps / timezone | Snapshot captures physical type and fractional precision; JPA `LocalDateTime` carries no zone. | `DATETIME` vs `TIMESTAMP`, precision, UTC/session conversion, defaults and `ON UPDATE`. | `DBA/OWNER DECISION REQUIRED`; wrong assumptions can shift/truncate values. |
| Nullability / lengths / precision | Snapshot records physical nullability and type capacity; Entity annotations include explicit and implicit defaults. | Existing rows may violate tightened constraints; omitted length/provider behavior needs exact-version validation. | `DATA RECONCILIATION REQUIRED` where existing data violates proposed mapping; do not tighten before profiling. |
| Key names / constraint behavior | PK and FK rows are captured; many FK names are provider-generated. | Live names/actions may differ or duplicate by same key tuple. | `REQUIRES DBA REVIEW`; do not repair by name-only matching. |

## Contract use and change control

1. Treat Entity source, naming/dialect dependencies, and mapping tests as schema-definition authority; this report and snapshot are observational aids.
2. For protected comparison, obtain explicit read-only authorization and capture metadata only; keep Local, Shared Test and Production snapshots separate and label source/version/time without credentials.
3. Compare valid exports with `SchemaMetadataComparator`; classify discrepancies using [schema reconciliation procedure](file:///D:/CODE/HCMUTE/TLCN/Travel-planner-community/Travel_Planner/docs/database/jpa/jpa-schema-reconciliation-procedure.md). It is read-only and does not generate/execute DDL.
4. Refresh the reference only through a separately reviewed change after a fresh identity/emptiness-verified disposable create/validate rehearsal succeeds. Never point Hibernate `create` at an existing environment.



## Notification B+ source override (2026-12-09)

Current JPA source replaces notification_like_actors with notification_actors, whose PK is (notification_id BIGINT,actor_user_id INT) and whose only other column is created_at. notifications has 11 columns: action_type is folded into type; target_id is Long/BIGINT. system_announcements has 9 columns without type. announcement_reads (3), user_device_tokens (9) and audit_logs (14) are unchanged: total 49 across six tables. No migration/DDL/database reset was executed. Historical metadata tables above remain snapshots of their original observation and do not describe an applied B+ schema. Full fields, indexes, fallback decision and limits: [current notification design](../../plans/notification/10_DATABASE_AND_ARCHITECTURE_DESIGN.md#b-implemented-source-contract-2026-12-09).
