# Database và Backend Architecture Design

## B+ implemented source contract (2026-12-09)

This section supersedes older design/evidence sections below. It describes current JPA source, not an applied migration or a verified live schema. Existing databases are not converted by this change. The owner will recreate their disposable development database separately; no database was reset, altered or seeded during this task, and ddl-auto was not changed.

| Table | Before | Current | Change |
|---|---:|---:|---|
| notifications | 12 | 11 | Fold action_type into persisted type; target_id becomes BIGINT/Long. |
| notification_like_actors -> notification_actors | 4 | 3 | Replace generated actor ID with composite PK (notification_id, actor_user_id). |
| system_announcements | 10 | 9 | Remove constant type; DTO still returns SYSTEM. |
| announcement_reads | 3 | 3 | No change. |
| user_device_tokens | 9 | 9 | No schema change; registration refreshes last_seen_at. |
| audit_logs | 14 | 14 | No change, including its action_type and append-only policy. |
| **Total** | **52** | **49** | Six mapped tables; no extra event/group/delivery table. |

### Verified findings versus unverified risks

Source inspection confirmed redundant constant announcement type, a separable Admin action column, numeric source IDs stored as strings, a generated membership ID in addition to an already unique actor pair, registration not refreshing last_seen_at, synchronous per-token announcement sends, an unbounded coalescing map, and the incorrect cross-source cursor tie predicate. These findings are supported by code and regression/metadata tests, not measurements of a production database.

The existing recipient-row locks and announcement PESSIMISTIC_WRITE transitions already provided useful serialization; they were retained, not replaced with a process-local correctness lock. Multi-instance MySQL behavior, actual lock contention/deadlocks, query execution plans, token-throughput, phone delivery and a restart-loss scenario have not been exercised here. They remain verification gaps rather than demonstrated production failures.

### Current columns, identifiers and relationships

- **notifications (11):** notification_id BIGINT PK; recipient_user_id INT FK users (required owner); actor_user_id INT FK users (optional representative); type enum NotificationType (social kind or concrete Admin action); target_type enum (navigation domain); target_id BIGINT (business ID, optional, no polymorphic FK); source_event_key VARCHAR(191) (recipient-scoped idempotency key); title VARCHAR(160) (display/history); body VARCHAR(500) (public reason/template, optional); created_at DATETIME(6) (immutable creation order); read_at DATETIME(6) (null = unread).
- **notification_actors (3):** notification_id BIGINT PK/FK notifications (cascade only when the notification itself is deleted); actor_user_id INT PK/FK users (one membership per person/group); created_at DATETIME(6) (UTC membership creation). It stores membership, not comment events, and cannot infer which individual comment belongs to which group.
- **system_announcements (9):** announcement_id BIGINT PK; created_by_user_id INT FK users (optional creator); title VARCHAR(160); body TEXT; status enum DRAFT/PUBLISHED/CANCELLED; created_at DATETIME(6); updated_at DATETIME(6); published_at DATETIME(6) (planned time while DRAFT, actual time after publication); expires_at DATETIME(6) (optional visibility end).
- **announcement_reads (3):** announcement_id BIGINT PK/FK system_announcements; user_id INT PK/FK users; read_at DATETIME(6). Created only on explicit open, never audience fanout or personal read-all.
- **user_device_tokens (9):** device_token_id BIGINT PK; user_id INT FK users; fcm_token TEXT (delivery credential); fcm_token_hash VARCHAR(64) UNIQUE (SHA-256 identity); platform VARCHAR(16); created_at DATETIME(6); updated_at DATETIME(6); last_seen_at DATETIME(6) (registration/re-registration, not send success); disabled_at DATETIME(6) (null = active).
- **audit_logs (14, unchanged):** log_id BIGINT PK; actor_id INT (historical ID); actor_username VARCHAR(50); action_type VARCHAR(50); target_type VARCHAR(50); target_id VARCHAR(100); reason VARCHAR(255); result_status VARCHAR(30); before_data_json TEXT; after_data_json TEXT; ip_address VARCHAR(45); user_agent VARCHAR(255); correlation_id VARCHAR(64); created_at DATETIME. Deliberately independent of content/user lifecycle, no new FK or deletion policy.

JPA enum storage may be a native MySQL ENUM under this Hibernate dialect; VARCHAR lengths in annotations are not proof of the live SQL enum definition. The offline Hibernate contract test verifies column counts, Long target ID and composite primary key without opening JDBC.

### Inserts, updates and deletes

1. Domain transitions call existing SocialNotificationServiceImpl -> NotificationServiceImpl inside their transaction. Self social events are suppressed. Personal inserts retain UNIQUE(recipient_user_id, source_event_key); repeat keys return the existing record without another push. Recipient-row locking serializes absent-group creation, actor membership changes, mark-read and read-all on the same user. This is database locking, not an in-memory multi-instance mutex. It deliberately retains the existing per-recipient scope: contention for a very busy recipient is a known tradeoff, not a proven high-throughput claim.
2. Likes join one unread group for recipient/post/UTC day. One composite actor row per person; count queries and a single representative avoid loading the actor collection. Unlike removes membership only from unread groups; zero members deletes that unread notification; otherwise the latest remaining member becomes representative. Read history is preserved. A later like after read creates/joins another unread group.
3. Root comments and replies remain individual records with their existing comment-ID event keys and targets. Activity comments retain parent-itinerary navigation. Neither title/body nor event keys hide comment collections. **Fallback selected:** the approved 49-column schema cannot durably map each comment ID to a historical group after read/delete/late retry. A separate comment-event -> notification-group relation (comment_id, notification_id, and a durable deletion/tombstone policy) would be the minimum additional design to review, but is NOT implemented or authorized here.
4. Admin actions persist the concrete existing action in notifications.type. NotificationResponse derives type=SYSTEM and actionType=<action>, preserving historical title/body/reason and the Admin history API. AuditLog remains separate and unchanged. Shared announcements store one content row; receipts remain independent of personal read state. Current ACTIVE accounts, including later registrations, see published, unexpired announcements.
5. Feed reads request at most size+1 rows per source and merge at most 2*(size+1), ordered descending by (time,id,source), N before A at an exact tie. Announcement cursor predicate now accepts an equal ID only when the preceding cursor source is N; it does not admit all larger announcement IDs at the same time. SYSTEM filtering includes both Admin personal items and shared announcements. created_at keeps its original meaning; likes do not artificially move it. Latest-activity ordering is not introduced.
6. Personal unread + currently active unread announcements forms the bell count. Chat counts and WebSocket delivery are independent. No message creates a notifications/notification_actors row. Navigation still uses existing domain APIs, which perform current visibility/block/grant/status checks; a notification is never a grant. Social payloads contain generic templates, not comment/message text. Blocked actor details are redacted from feed responses; Admin historical actions remain visible. Delayed social pushes recheck blocks and reread the current group, so a group deleted by unlike does not send its stale payload.

### Indexes and query bounds

notifications retains UNIQUE(recipient_user_id,source_event_key), recipient-created/id and recipient-read-created indexes. The former action-target-created index now begins with type for Admin history; a recipient/type/target_type/target_id/read_at/created_at/id index serves unread-group lookup. notification_actors PK already provides membership/count lookup; actor_user_id/notification_id supports unlike, and notification_id/created_at/actor_user_id supports latest representative. No redundant unique constraint duplicates the composite PK. Announcement/read/token indexes are retained. EXPLAIN and production selectivity remain unverified.

### Push, scheduling and reliability

AFTER_COMMIT listeners submit work to an existing-module bounded executor (2 workers, queue 128); caller never runs network delivery as a rejection fallback. The social 3-second coalescer is bounded to 1024 keys/scheduled tasks. Rejection logs capacity/failure explicitly. SDK asynchronous work uses 8 workers and a queue of 512; HTTP connect/read/write timeouts are 5/10/10 seconds. Broadcast token reads remain keyset batches of 200 (below Firebase's 500 limit), now sent with sendEachForMulticast and indexed response handling. Cancelled/expired announcements are rechecked between batches. Active token/user data is fetched together rather than lazily accessed after the repository transaction.

Temporary INTERNAL/UNAVAILABLE failures have bounded exponential backoff with jitter (up to two application retries). Retry-After seconds/date headers delay retry; a delay above the five-second worker wait budget stops retries instead of sending earlier. Quota failures are logged without aggressive immediate retry. Partial batch retries resend only failed tokens, never the successful indexes. UNREGISTERED alone disables registration, with an atomic ID/user/last_seen_at comparison so an older result cannot disable a subsequently registered/transferred token. Sending never updates last_seen_at. Token logout/ownership and message privacy policy stay in existing services.

Existing PESSIMISTIC_WRITE announcement transitions serialize publish/cancel/scheduler decisions; only a transition from eligible DRAFT emits publication. FCM is outside those transactions/locks. No new scheduler state column, version, outbox, topic, retry table, retention or hard-delete flow was introduced.

**Limits:** queues/coalescing are process-local and non-durable; backend restart/crash can lose pending push, including the interval after publishing and before delivery. A full queue can reject push although the Center record remains. Multiple instances can coalesce separate social bursts independently. Ambiguous network failures/SDK retries can duplicate delivery; neither exactly-once nor guaranteed device delivery is claimed. No load-test or live-Firebase success is inferred from mocks. Large broadcasts can occupy the two dispatch workers; throughput/latency under load still needs measurement.

### Column nullability and key matrix

Types below follow the current JPA/MySQL mapping; timestamps are LocalDateTime. NO means nullable=false/primary key. The target ID has no FK by design, and audit actor_id is a snapshot rather than a relationship.

| Table | Columns that are NOT NULL | Nullable columns | Key/relationship |
|---|---|---|---|
| notifications | notification_id, recipient_user_id, type, title, created_at | actor_user_id, target_type, target_id, source_event_key, body, read_at | PK notification_id; recipient/actor FKs users; UK (recipient_user_id,source_event_key). |
| notification_actors | notification_id, actor_user_id, created_at | none | PK (notification_id,actor_user_id); both are FKs; notification deletion cascades to membership. |
| system_announcements | announcement_id, title, body, status, created_at, updated_at | created_by_user_id, published_at, expires_at | PK announcement_id; optional creator FK users. |
| announcement_reads | announcement_id, user_id, read_at | none | Composite PK; FKs announcement/users; no other UNIQUE. |
| user_device_tokens | device_token_id, user_id, fcm_token, fcm_token_hash, platform, created_at, updated_at, last_seen_at | disabled_at | PK device_token_id; user FK; UK fcm_token_hash. |
| audit_logs | log_id, actor_id, actor_username, action_type, target_type, target_id, result_status, created_at | reason, before_data_json, after_data_json, ip_address, user_agent, correlation_id | PK log_id; no FK or extra UNIQUE. |

Retained explicit indexes: system_announcements(status,published_at,expires_at); announcement_reads(user_id,announcement_id); user_device_tokens(user_id,disabled_at). Audit indexes remain (actor_id,created_at DESC), (action_type,created_at DESC), (target_type,target_id,created_at DESC), (created_at DESC), and (correlation_id). No index on body/title is introduced. The complete notification/actor index order is described above and declared on their Entity @Table annotations.

### Example records and writes (illustrative, not inserted into a live database)

- Owner U10, post P90: U20 likes -> INSERT notification N1 and actor (N1,U20). U21 likes before read -> INSERT (N1,U21), UPDATE N1 summary/representative; unread count remains one. A retry from U20 does not increment membership, replace the latest representative or enqueue another push. Unlike U21 before read -> DELETE (N1,U21), UPDATE representative to U20; unlike U20 too -> DELETE its membership and the now-empty unread N1. If N1 was already read, unlike changes neither its historical membership nor summary. After-read re-like creates another unread group. PostService already locks the post and only invokes notification creation on a new actual PostLike, so repeated successful HTTP like requests do not re-emit an old like after read.
- U20 comments C501 then C502 on P90 -> two notifications with keys post-comment:501 and post-comment:502, no actor-group row. U21 comments C503 -> another record. Duplicate delivery of C501 returns the existing record. Replies keep post-comment-reply:<id> or itinerary/activity-comment-reply:<id> and target the direct parent author. Activity comments preserve their existing parent-itinerary target. Deletion keeps notification history; existing target APIs prevent opening unavailable/deleted content. No fabricated comment/group mapping is inferred.
- U20 follows U10 -> one notification for that Follow ID/creation generation. Unfollow then follow creates a new Follow generation, allowing a new notification. A repeated event for the same generation is deduplicated. Friend request/acceptance uses the existing friendship row plus its flushed microsecond transition timestamp; a valid later reminder/resend can notify again, whereas a repeated same event has the same key. Immediate rejected-friend-invitation resend and declined stranger-chat cooldown are unchanged.
- Admin creates A7 -> INSERT one DRAFT system_announcements row plus the existing strict audit entry. Publish/scheduler -> locked UPDATE to PUBLISHED and one after-commit event; never N copies for N users. U10 opens A7 -> INSERT announcement_reads(A7,U10), idempotently. A new U30 sees A7 until expiry; personal read-all does not mark A7 read. Cancel/expiry -> status update, not content/receipt deletion.
- U10 opens personal N1 -> scoped UPDATE notifications.read_at. Read-all captures the latest personal ID under the same recipient lock as inserts/group writes and updates only that recipient's existing rows through that watermark. Chat badges are not touched.
- Chat send -> existing messages/conversation event path and MessagingPushPolicy, no Notification row. After commit, FCM runs on the bounded push executor; transport has no authority to grant access. Token registration/re-registration updates last_seen_at, owner and disabled state; logout removes only the authenticated owner's matching installation. Send success does not update token timestamps. UNREGISTERED conditionally sets disabled_at only if the registration snapshot still matches.
- Soft deletion of post/trip/day/activity/comment keeps the source module's existing lifecycle. This refactor neither cascades notification history deletion nor introduces purge/delete jobs. The known pre-existing hard-purge interaction with referenced ContentObject/message shares is not repaired or exercised by this task.

### Changed-file index (paths relative to repository root)

Only working-tree changes made by this notification task are listed; already-staged messaging work is preserved separately. CODEBASE_GUIDE files are already ignored by Git in this repository, were updated on disk for the requested catalog/ERD, and were not force-added.

| File | Change/purpose |
|---|---|
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/config/FirebaseMessagingConfiguration.java` | Bounded dispatch/SDK pools, network timeouts; dedicated executors do not replace the normal async executor. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/dto/response/NotificationResponse.java` | Preserve public actionType/string targetId and blocked-actor redaction. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Follow.java` | Use persisted microsecond timestamp precision; no schema change. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Friendship.java` | Use microsecond timestamp precision to match persisted event-generation identity; no column added. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/Notification.java` | Eleven-column entity, numeric target ID, revised indexes. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/NotificationActor.java` | Replacement three-column membership entity and FK/index mapping. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/NotificationLikeActor.java` | Replaced by the composite-key NotificationActor, not a parallel implementation. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/SystemAnnouncement.java` | Remove constant stored type, keep lifecycle. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/model/enums/NotificationType.java` | Persist concrete Admin action types; derive public SYSTEM alias. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/repository/NotificationActorRepository.java` | Composite ID repository and bounded latest-member lookup. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/repository/NotificationLikeActorRepository.java` | Replaced by NotificationActorRepository. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/repository/NotificationRepository.java` | Admin/filter enum queries, Long target parameters and push reread. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/repository/SystemAnnouncementRepository.java` | Constant SYSTEM filter and correct mixed-source cursor tie predicate. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/repository/UserDeviceTokenRepository.java` | Fetch user with tokens and conditional invalidation by registration snapshot. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/CommittedMessagePush.java` | Internal token registration snapshot used for safe invalidation. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/FcmMessageSender.java` | Extend the existing sender contract for indexed multicast results. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/MessagingPushListener.java` | Move existing policy/transport after commit to bounded executor; same message policy. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/MessagingPushPolicy.java` | Include registration snapshot in the internal push token DTO; no public payload change. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/NotificationPushListener.java` | Bounded coalescing/async dispatch, multicast, cancellation and stale-token guards. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/AdminAnnouncementServiceImpl.java` | Drop writes to removed constant type column. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/DeviceTokenServiceImpl.java` | Refresh last_seen_at on every registration. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/FirebaseFcmMessageSender.java` | Firebase multicast and bounded, classified retries with Retry-After/jitter. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/FriendshipServiceImpl.java` | Flush the existing transition timestamp before using it for event deduplication. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/NotificationServiceImpl.java` | Reuses current orchestration for actor membership, numeric IDs, feed and privacy. |
| `Travel_Planner/backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/SocialNotificationServiceImpl.java` | Stable friendship generation keys while preserving existing comment/reply event keys. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/AdminUserConcurrencyIntegrationTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/AdminUserControllerTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/DeviceTokenServiceImplTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/EntityRelationshipAndConstraintContractTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/FirebaseFcmMessageSenderTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/NotificationDatabaseIntegrationTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/NotificationPushListenerTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/NotificationServiceImplTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/NotificationStorageRefactorTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/SocialNotificationServiceImplTest.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/backend/src/test/java/Travel_Planner/Travel_Planner/TestDatabaseCleaner.java` | Update regression tests/fixtures for the replacement schema and preserved behavior. |
| `Travel_Planner/docs/ai/03-api-contract.md` | Update current schema/API/design notes; retain historical observations as historical. |
| `Travel_Planner/docs/database/jpa/jpa-schema-contract.md` | Update current schema/API/design notes; retain historical observations as historical. |
| `Travel_Planner/docs/plans/notification/00_NOTIFICATION_MASTER_PLAN.md` | Update current schema/API/design notes; retain historical observations as historical. |
| `Travel_Planner/docs/plans/notification/10_DATABASE_AND_ARCHITECTURE_DESIGN.md` | Update current schema/API/design notes; retain historical observations as historical. |

Updated ignored on-disk references: CODEBASE_GUIDE/04_DATABASE_DATA_MAPPING.md and CODEBASE_GUIDE/db_info/{00_DATABASE_OVERVIEW,01_ERD_OVERVIEW,02_ERD_BY_DOMAIN,03_TABLE_CATALOG,04_COLUMN_DICTIONARY,05_DATA_FLOW_AND_CRUD}.md. No new mapper, service implementation, migration framework, SQL script, technical column or runtime database conversion is introduced.

### Compatibility and verification

REST paths/methods/request/response names, string targetId, actionType, SYSTEM announcement type, cursor format, FCM data keys, deep links and Flutter layouts remain. Existing notification/mobile/web repositories and screens already consume these fields; comment fallback requires no new group widget. Existing content_objects, messaging schemas, badges and WebSocket payloads are unchanged.

NotificationStorageRefactorTest checks all six tables/49 columns, composite PK, numeric target mapping, Hibernate HQL/count queries and Spring Data derived property paths offline. Unit/controller tests cover social/Admin dispatch, idempotency, scoped read operations, group retry, UTC group key, SYSTEM feed, invalid targets, registration refresh, bounded queue/coalescer, multicast response indexes, UNREGISTERED-only disabling and bounded retries. MySQL integration fixtures were updated to the replacement actor table; the disposable Docker daemon is unavailable, so MySQL concurrency, rollback, unique/FK execution, scheduler multi-instance races, EXPLAIN and load tests are not claimed as executed. Real phone/FCM tests remain manual and no real broadcast is sent.


**Trạng thái:** Logical proposal and implementation reviewed against the project's JPA/Hibernate schema convention. The additive notification mappings were verified on owner-approved `travel_planner_test` (MySQL 8.0.44) on 2026-11-26. Production schema remains unverified and must be provisioned through the existing operational database process.

## Source schema evidence

JPA source maps `User` to `users` with `user_id` Java Integer; `Friendship` to `friendships` with unique `(user_low_id,user_high_id)`; `Follow` to `follows` with pair uniqueness; `Post` to `posts`; `PostLike` to `post_likes` unique `(post_id,user_id)`; `PostComment` to `post_comments`; itinerary/activity thread comments to `comments` with nullable activity/parent/root; `PostReport` to `post_reports`; `Conversation`, `Message`, `ConversationReadState` to messaging tables; `AuditLog` to `audit_logs`; settings to `system_settings`. IDs vary: Post/Message/Comment often Long, User/Itinerary/Activity Integer. Confirm actual column type and FK in MySQL before new FK.

`CODEBASE_GUIDE/db_info` is a source-derived inventory, not proof current runtime schema equals source. Existing schema strategy/config, exact production version and migration history must be verified before rollout. No destructive change or inferred runtime table claim.

## Proposed tables

### 1. `notifications` — Center personal social/moderation items

| Column proposal | Type/logical constraints | Purpose |
|---|---|---|
| `notification_id` | BIGINT auto PK (confirm convention) | Stable sort/read identifier |
| `recipient_user_id` | NOT NULL FK to `users.user_id`; physical type must match Integer column | Owner/authorization and user feed |
| `actor_user_id` | nullable FK to users | Social actor or Admin who performed an action |
| `type` | bounded VARCHAR or JPA string enum, NOT NULL | Personal event type or the single `SYSTEM` Center group; messaging stays push-only |
| `action_type` | nullable JPA string enum | Concrete Admin action such as `ACCOUNT_SUSPENDED`, `POST_HIDDEN`, `REPORT_RESOLVED`; null for non-Admin notifications |
| `target_type` | nullable bounded VARCHAR | Explicit target discriminator |
| `target_id` | nullable signed ID matching target domain only after mapping | Polymorphic target; cannot FK a single column to multiple domain tables |
| `source_event_key` | nullable bounded VARCHAR, unique where supported | Idempotency per actual state transition (do not key only actor+target for repeat comments) |
| `title` | bounded VARCHAR | Snapshot display title or template output |
| `body` | bounded VARCHAR/TEXT per UX limits | Safe user-facing text; never message content or admin-private note |
| `created_at` | NOT NULL datetime consistent with existing LocalDateTime storage | Stable feed order |
| `read_at` | nullable datetime | NULL means unread; avoid duplicate boolean |
| Like aggregation fields | only if group-row selected: `group_started_at`, `group_window_end`, aggregate count if not derived | Limit use to C4; avoid unused nullable fields on every row if separate group table selected |

**PK/FK:** PK `notification_id`; recipient/actor FKs. Target is resolved by allowlisted domain query and reauthorization, not polymorphic FK. Actor deletion rule should follow user deletion/anonymization policy.

**Indexes:** `(recipient_user_id, created_at, notification_id)` for descending cursor; unread index candidate `(recipient_user_id, read_at, created_at)` only after MySQL EXPLAIN. Unique `source_event_key` may need nullable semantics/unique scope; define per-type operation before DDL. Avoid redundant indexes.

**Reads:** recipient page with projection; unread `COUNT(*) WHERE recipient=? AND read_at IS NULL`; read-one updates `WHERE id=? AND recipient=? AND read_at IS NULL`; read-all uses cutoff/watermark to leave concurrent new records unread.

**Deletion:** choose cascade/anonymize for user deletion and retention for old notifications. Do not cascade a target deletion into another owner's history without explicit policy; stale target resolver displays safe unavailable content. Define retention period before adding cleanup.

### 2. `system_announcements` — one content record per publication

| Column proposal | Purpose |
|---|---|
| `announcement_id` BIGINT PK | Stable announcement identity |
| `created_by_user_id` FK to users, nullable only if preserving content after admin deletion is required | Authorship/audit link |
| `title` bounded VARCHAR, NOT NULL | Notification list title |
| `body` TEXT/bounded by API | User-facing body, no internal notes |
| `type` VARCHAR(24), legacy compatibility | No longer an announcement category; writes normalize to `SYSTEM`, API returns `SYSTEM` |
| `status` VARCHAR DRAFT/PUBLISHED/CANCELLED | Lifecycle; expiration can be derived from `expires_at` |
| `created_at`, `updated_at` | Audit timestamps |
| `published_at` nullable | Publication time |
| `expires_at` nullable | Exclude expired announcements from Center and badge |
| optional delivery fields | `push_status/attempt_count/next_attempt_at/sent_at` only if approved durable broadcast job uses this row; not required for Center |

FK creator deletion: preserve immutable announcement and set creator null only if policy/schema permits. Publish/cancel transitions audited. Published body edit behavior/versioning remains a decision; proposal is immutable after publish and create a replacement if corrected.

### 3. `announcement_reads` — receipt per user/content

Columns `announcement_id`, `user_id`, `read_at`; PK `(announcement_id,user_id)`; FKs to announcement/users; upsert once, idempotent. User-first index `(user_id,announcement_id)` can support a consolidated read list, but test EXPLAIN. Delete receipts with purged announcement; retain announcement content/history per admin policy. User deletion cascades/anonymizes by account policy.

### 4. `user_device_tokens` — FCM registration, not push history

Columns `device_token_id` PK, `user_id` FK, unique `fcm_token`, `platform`, `created_at`, `updated_at`, `last_seen_at`, nullable `disabled_at`. Candidate index `(user_id,disabled_at)`. No model/device name/location/fingerprint. Token upsert transfers unique token to current account; invalid FCM token is disabled. Logout unregister vs detach, account deletion, token retention need approval. Never return token in normal API or log.

### 5. `notification_like_actors` — selected for C4

This child table stores current actor membership for an unread grouped-Like notification; it is not a copy of all `post_likes` and is not required to render every actor in the UI. It uses a generated PK, unique `(notification_id,actor_user_id)`, FK to notification and actor, `created_at`, and indexes for actor lookup/count. The notification row keeps latest actor and aggregate text/count for the Center tile; membership makes unlike behavior exact even when the actor is not the latest displayed actor.

## C4 Like aggregation — approved decision (2026-11-26)

- Use fixed UTC calendar-day aggregation per `(recipient, post, type)` for the current unread group. A read group is immutable; a later day creates a new row. The child actor relation supports exact membership and race-safe counts.
- Unlike before mark-read removes actor membership; count derives from child rows; if empty, delete the unread group. Unlike after read preserves history. Re-like adds the actor to the current unread bucket, creating a fresh unread row when the prior group is already read. This differs from current total `Post.likeCount`, which counts active domain likes.
- Concurrent like/unlike/read operations: persist domain PostLike unique pair and serialize aggregate/read mutation with the recipient row lock; parent and actor uniqueness protect duplicate membership. Do not catch arbitrary DB errors as idempotent.
- Alternative single `notifications` row with JSON actor IDs rejected: unbounded, concurrency/read updates costly. Individual rows + UI aggregation is simpler storage schema but violates the requirement to aggregate persisted like items; not selected.
- Rolling 24h was not selected. The selected child table is mapped as a JPA entity and tested in the isolated test schema; no feature-specific SQL or migration framework is used.

## Announcement storage comparison

| Option | Space/write | Pagination/unread | Future account | Decision |
|---|---|---|---|---|
| One shared row + read receipt | O(announcements + actual reads); no audience fanout | Anti-join for unread; Center merges two sorted feeds/cursor | Visible while active if query-time audience | Recommended, if future users should see active items |
| Copy one Notification row per recipient | O(user count × announcements) | Simple unified list/count | Requires backfill for new accounts | Reject: duplicate content/fanout, contradicts scale goal |
| Global cursor/watermark per user | Few read rows | A single watermark cannot represent arbitrary per-item reads unless order/exception model grows | New user baseline semantics complex | Not selected unless all-read-only UX |
| FCM topic only | No Center storage | No history, no read state/unread page | No replay for later users | Not sufficient; topic is dispatch only |

Unread announcement count: active `PUBLISHED` and (`expires_at IS NULL OR > now`) rows anti-joined against receipt for principal. List includes both read/unread for active items. Query-time audience means future active accounts see unexpired announcement; requires owner approval.

## Event and transaction architecture

1. Domain service establishes successful transition and recipient.
2. Social/moderation Center record is inserted in same DB transaction, using explicit event key; rollback removes both domain mutation and notification.
3. AFTER_COMMIT event sends FCM/realtime invalidation. FCM must not run before commit.
4. Best-effort `@TransactionalEventListener(AFTER_COMMIT)` has crash-loss window; `@Async` does not make it durable. Existing chat listener is after-commit with local simple broker; no generic durable worker verified.
5. Outbox: consider bounded outbox for social/moderation retry only if reliability SLA requires it. Alternative delivery state on notification row couples concerns. Announcement row itself can represent a pending broadcast if delivery state columns are approved. Message Push is separate and has no per-message outbox; durable option, if required, is coalesced by recipient/conversation/window.

## API/data security

Principal sets recipient. Admin endpoints role-guarded. Unique ids must not reveal other users. Target IDs are hints, not authorization. FCM token is secret. Body/actor snapshot privacy and localization must be decided. User deletion, notification retention and stale target behavior must be tested.

## DDL gate

Before a production schema rollout: confirm live database name/version/schema fingerprint without printing credentials; rehearse backup/restore; review the compatible migration method, data types/constraints, execution order and additive rollback plan. Do not trust Hibernate `update` as a production migration. The current test-database approval does not authorize production DDL.

### Admin action notification schema update — 2026-11-26

- `notifications.action_type` is nullable and stores `NotificationActionType`; no new history table or FK is added.
- The Admin history endpoint filters this column and indexes `(action_type, target_type, target_id, created_at, notification_id)` for target-filtered, newest-first review; it paginates in the database and fetches the actor in the same query.
- The existing MySQL test database auto-added this column via JPA and persisted/read an Admin action successfully. Only `travel_planner_test` was changed.
- The source no longer maps `system_announcements.type` as an enum. Its existing non-null column is retained as a string for compatibility and set to `SYSTEM` on new/update writes. On a production database still using a MySQL enum, provision the column as `VARCHAR(24)` through the existing reviewed DBA process before deploying `ddl-auto=validate`.
- Ensure production `notifications.type` accepts `SYSTEM` (retain `MODERATION_UPDATE` for old rows or convert the column to a string column), and add nullable `notifications.action_type` with the new action enum values. Inspect the live schema before writing the corresponding DDL.
- Existing `MODERATION_UPDATE` rows remain readable as a deprecated compatibility alias and are normalized to `SYSTEM` by API/filtering; no existing notification history is rewritten by app startup.
- No SQL deployment script or schema reset was added. Production schema and rollback rehearsal are unverified.

## Phase 1 implementation evidence — 2026-11-26

- Source now maps the additive `notifications` table in `model/Notification.java`; it references `users.user_id` for recipient and optional actor, and stores polymorphic target IDs as bounded strings because source entity IDs vary between Integer and Long.
- MySQL test confirmed the FK types, unique `(recipient_user_id, source_event_key)`, feed/unread indexes, keyset query, unread aggregate, scoped read updates and watermark update. Integration tests ran against `travel_planner_test` / MySQL 8.0.44; no dev/production database was accessed.
- Notification tables are mapped by JPA entities and repositories and follow the existing local/test `ddl-auto=update` convention. Production remains `ddl-auto=validate`; provisioning through the existing operational database process has not been verified. This feature adds no migration framework or SQL deployment scripts.
- The service locks the recipient row for create and read-all. Create deduplicates by the recipient-scoped event key; a unique constraint remains the final guard.
- C4 is implemented in source: UTC calendar-day grouping; unlike removes actor only while unread and preserves read history; re-like joins the current unread group. The `notification_like_actors` JPA mapping was exercised in `travel_planner_test`. Notification retention is unchanged.
- Rollback is forward-safe: an application rollback leaves the additive table in place. Do not drop it as part of rollback; archive/retain records and remove the table only under a separately reviewed data-retention procedure.

## Phase 3 implementation decision — 2026-11-26

- User approved the shared-row design and future-user semantics: any ACTIVE account can read currently PUBLISHED, unexpired announcements, including accounts created later.
- `system_announcements` and `announcement_reads` are modeled in JPA. Local/test schema follows Hibernate configuration; production schema provisioning remains unverified and is outside this source change.
- Announcement receipts are inserted only after an explicit open. Personal `read-all` deliberately does not create announcement receipts.
- Mobile feed merges bounded source queries using opaque Base64 cursor `(createdAt,id,source)` and at most `2*(size+1)` rows; no audience fanout/copies are created.
- FCM delivery is not enabled in this phase. Token registration, reliable delivery and credentials remain later-phase work and unverified.

## B+ verification result (2026-12-09)

- Backend command from repository root: `Travel_Planner/backend/mvnw.cmd -o -q -f Travel_Planner/backend/pom.xml -Dtest=NotificationStorageRefactorTest,FirebaseFcmMessageSenderTest,NotificationServiceImplTest,NotificationControllerTest,SocialNotificationServiceImplTest,NotificationPushListenerTest,AdminAnnouncementPushTest,AdminUserModerationNotificationTest,DeviceTokenServiceImplTest,MessagingPushPolicyTest,FriendshipPrivacyServiceTest,EntityRelationshipAndConstraintContractTest,ChatEventListenerTest,MessagingShareTest,MessageRequestServiceTest,MessagingStorageRefactorTest package`.
- Final result: **117 tests, zero failures/errors/skips**, compiled all main/test sources and produced the Spring Boot package. This is the selected 16-class suite, not every repository test. Fixture compile errors and obsolete mock expectations encountered during refactoring were corrected; there are no remaining failures in the final selected run.
- Mobile command from frontend/mobile: `flutter test --no-pub test/features/notifications`: **11 tests passed**, including repository parsing, unread state, bell and screen behavior.
- Web command from frontend/web: `flutter analyze --no-pub lib/features/notifications`: **No issues found**. No live browser/phone or full frontend build was run.
- `git diff --check` passed. No conflict markers or references to the removed actor Entity/Repository remain in notification source.
- New real-MySQL regression cases cover concurrent first likes and read-all racing with a like, in addition to existing scoped reads/idempotency/like history tests. They compiled but were **not executed**. Docker's daemon pipe is unavailable. No JDBC SQL count, EXPLAIN, load benchmark, live-Firebase broadcast or exactly-once delivery result is claimed.
- The development log was appended in docs/ai/09-development-log.md. Existing staged changes were left staged; no git add/commit/push was performed. Env files, ddl-auto and ContentObject/messaging database columns were not edited by this task.
- Raw command output is in repository-root `artifacts/verification/notification-bplus/`. The detailed field/key/index report above and the updated on-disk catalog/ERD supersede older notification snapshots without rewriting their historical observations.
