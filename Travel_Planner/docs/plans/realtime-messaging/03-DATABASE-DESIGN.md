# Messaging database design

Current JPA mapping after the 2026-12-09 storage refactor. No migration or live database change was executed. The developer will recreate the development database separately.

## Core tables

### conversations (12 columns)

| Column | JPA/MySQL type | Nullable | Key | Meaning |
|---|---|---|---|---|
| `conversation_id` | BIGINT | No | PK | Conversation identity |
| `user_low_id` | INT | No | FK users | Lower member ID |
| `user_high_id` | INT | No | FK users | Higher member ID |
| `last_message_sequence` | BIGINT | No |  | Latest sequence, initially 0 |
| `last_message_id` | BIGINT | Yes | FK messages | Latest persisted message |
| `last_message_at` | DATETIME(6) | Yes |  | Last message time |
| `conversation_status` | Enum string (16) | No |  | PENDING / ACCEPTED / DECLINED |
| `requester_user_id` | INT | Yes | FK users | Request sender; must be a member |
| `request_created_at` | DATETIME(6) | Yes |  | Request round creation time |
| `request_declined_at` | DATETIME(6) | Yes |  | Decline time; existing one-day retry delay |
| `created_at` | DATETIME(6) | No |  | Creation time |
| `updated_at` | DATETIME(6) | No |  | Update time |

12 columns. Request recipient is derived by `Conversation.getRequestRecipient()` from requester and the canonical pair; invalid requester membership is rejected. Status is NOT NULL. Unique `(user_low_id,user_high_id)`; indexes `(user_low_id,last_message_at,conversation_id)` and `(user_high_id,last_message_at,conversation_id)`. Ordered user locks serialize creation. No request-recipient persistence column.

### messages (11 columns)

| Column | JPA/MySQL type | Nullable | Key | Meaning |
|---|---|---|---|---|
| `message_id` | BIGINT | No | PK | Message identity |
| `conversation_id` | BIGINT | No | FK conversations | Parent conversation |
| `sequence_number` | BIGINT | No | Composite UK | Conversation-local ordering |
| `sender_user_id` | INT | No | FK users / composite UK | Sender |
| `client_message_id` | VARCHAR(36) | No | Composite UK | Idempotency key scoped to sender |
| `content` | TEXT | No |  | Text or optional share note |
| `message_type` | Enum string (16) | No |  | TEXT / SHARE |
| `share_batch_id` | VARCHAR(64) | Yes |  | Existing multi-recipient batch identity |
| `share_object_id` | BIGINT | Yes | FK content_objects.object_id | Existing POST / ITINERARY object; no cascade |
| `recipient_visible` | BOOLEAN | Yes |  | False hides message from recipient; legacy null remains visible |
| `created_at` | DATETIME(6) | No |  | Send time |

11 columns. Unique `(conversation_id,sequence_number)` and `(sender_user_id,client_message_id)`. Indexes `(sender_user_id,created_at)` and `(share_object_id,share_batch_id)`; the conversation-sequence unique key also serves pagination. No persisted share type/target ID/metadata. API preview fields are derived in batches and filtered by current viewer access. Unavailable content has a generic preview and null navigation target. Existing post purge cascades to ContentObject and therefore conflicts with the new FK for shared posts; no retention policy was changed.

## Supporting tables (unchanged)

- content_objects: object_id, object_type, created_at. Existing POST, ITINERARY, ACTIVITY only; only POST/ITINERARY may be shared.
- conversation_read_states (4): conversation_id, user_id, last_read_sequence, last_read_at; composite primary key.
- friendships (7): friendship_id, user_low_id, user_high_id, requested_by_user_id, status, created_at, updated_at.
- user_blocks (4): block_id, blocker_user_id, blocked_user_id, created_at.
- user_messaging_settings (3): user_id, inbound_policy, updated_at.
- itinerary_access_grants (7): grant_id, itinerary_id, grantee_user_id, granted_by_user_id, status, created_at, revoked_at.
- user_device_tokens (9): device_token_id, user_id, fcm_token, fcm_token_hash, platform, created_at, updated_at, last_seen_at, disabled_at.

Eight messaging/support tables total 57 columns rather than 60. content_objects remains a separate existing three-column shared registry. No new table, shadow/version/generated column or object type was introduced.

## Data flows and examples

For users 5 and 9 with requester 9, the derived recipient is 5. Opening a new direct thread locks users in ascending ID order, reuses the canonical pair if it exists and assigns ACCEPTED for friends or PENDING otherwise. Accepting friendship immediately changes an existing PENDING/DECLINED conversation to ACCEPTED and publishes the existing MESSAGE_REQUEST_ACCEPTED event. Old inconsistent friend conversations are repaired when opened, sent to or shared into. The one-day declined-request retry rule applies only while users are not friends. Block/inactive-account restrictions remain in force.

A TEXT message advances sequence and updates the conversation in the existing transaction; share_object_id and share_batch_id remain null. For post 25 with object 501, SHARE stores share_object_id=501. The response exposes shareTargetType=POST, shareTargetId=25. Itinerary 30 with object 502 uses 502 in storage and 30 in navigation. Multiple recipients use the existing share batch identity, and multiple shares reuse the same content object. Post share counts retain distinct batch counting with message-ID fallback and the existing stored-counter/max behavior.

History, inbox previews and requests resolve content IDs by page in batches, fetch visible posts/itineraries with their authors and objects, and fetch post cover assets in one batch. Permission checks happen in the content queries before preview serialization. Unavailable shares keep their messages/object FK but return a generic UNAVAILABLE card with no target ID or private details. WebSocket rechecks each viewer after commit; FCM contains no content snapshot. No Redis/outbox/cache tables were added.

Read cursors only advance, belong to a member, and must point to visible sequence numbers. Unread counts exclude own messages, honor recipient_visible and accepted state; message request counts remain separate. Block and account checks are preserved.

## Known purge conflict and verification limits

The existing admin post purge endpoint is `/api/admin/community/posts/{id}/purge`, implemented by PostServiceImpl.purgePost. It removes likes, comments and media relations, marks media assets DELETING, and removes the Post. Post has CascadeType.REMOVE to ContentObject. The new messages.share_object_id FK prevents removal of a referenced object. Existing comments/PostReport relationships also retain their own constraints; no policy for deleting or retaining those rows was changed here. Proposed separate decision: retain shared content-object tombstones on purge, or disallow physical purge of referenced content. Neither policy was implemented in this storage task.

Unit tests and Flutter contract/widget tests are executable without touching the development DB. MessagingStorageDatabaseTest covers new-schema column counts, shared-object identity, distinct batch counts, derived request queries, soft-delete redaction and the explicitly unresolved purge FK conflict. Run it only through backend/scripts/run-disposable-tests.ps1. Actual MySQL DDL/query/concurrency validation remains pending when Docker is unavailable. Historical schema exports under artifacts/ were not overwritten and are not current-schema verification.


## Implementation files

All paths below are relative to the backend Java package `src/main/java/Travel_Planner/Travel_Planner/` unless stated otherwise.

| File | Change and reason |
|---|---|
| model/Conversation.java | Remove persisted recipient, derive/validate recipient membership, require explicit non-null status, retain canonical pair constraints and inbox indexes. |
| model/Message.java | Replace target type/ID/snapshot with nullable LAZY shareObject FK, no cascade; validate TEXT/SHARE shape and remove redundant pagination index. |
| repository/ConversationRepository.java | Derive recipient predicates from requester/participant IDs; remove legacy null-status queries. |
| repository/MessageRepository.java | Use content object for batch/share counts, join back to business post ID, batch-fetch message sender/object, visible-sequence validation and same-batch recipient retry lookup. |
| repository/PostRepository.java | Batch source-content lookup filtered by current viewer, active status, privacy/friendship and block rules. |
| repository/ItineraryRepository.java | Batch source-content lookup filtered by current viewer, active status, visibility, active access grant and block rules. |
| service/impl/MessagingServiceImpl.java preview helpers | Batch preview construction is kept inside the existing implementation, following the project owner's requested organization; no separate mapper class. |
| service/MessagingService.java | Internal viewer-specific message rendering method, with no new HTTP endpoint. |
| service/impl/MessagingServiceImpl.java | Persist existing objects, preserve API DTOs, derive recipients, batch preview mapping, enforce visible read cursors; reuse a prior same-batch/recipient share rather than sending it again. |
| service/ChatEventListener.java | Build each participant's SHARE preview after commit in a fresh read transaction, avoiding sender-preview leaks. |

Updated tests: ChatEventListenerTest, MessageRequestServiceTest, MessagingPushPolicyTest and MessagingShareTest. Added MessagingStorageRefactorTest (mapping/query/privacy/identity regressions) and MessagingStorageDatabaseTest (disposable MySQL-only coverage).

Current database design, API compatibility, source catalog/dictionary/ERDs/schema-verification notes and the development log were updated. Historical observed schema exports were not regenerated. CODEBASE_GUIDE files are ignored by the repository's existing Git rules; their on-disk updates are not automatically included in Git changes.

## Existing counter caveat

PostService retains the existing `max(stored shareCount, distinct message batch count)` behavior. The counter update's existing read-before-increment pattern can race if concurrent requests reuse a batch ID across recipients; the aggregate counts remain distinct but the stored counter may overcount. The counter formula/persistence policy was not changed in this task, as required. A separate change would need an agreed batch/counter concurrency policy. Ordinary TEXT retry retains sender-scoped client_message_id idempotency; repeated sharing with the same explicit batch/object/conversation now returns the already persisted message under the existing conversation/user locks. A new batch ID still means a new share.


## Verification recorded on 2026-12-09

- Backend: `mvnw.cmd -B -Dtest=MessagingShareTest,MessageRequestServiceTest,MessagingStorageRefactorTest,MessagingPushPolicyTest,ChatEventListenerTest,ChatRateLimiterTest,MessagingSettingsServiceTest,CommunityPostServiceTest test` passed: 90 tests, 0 failures, 0 errors, 0 skipped. These are isolated unit/mapping tests, not MySQL integration execution. Hibernate compiled queries declared by the four affected repositories and verified the 12/11/3-column metadata without a JDBC connection.
- Backend build: `mvnw.cmd -B -DskipTests package` passed after final edits. All test sources, including the five MySQL integration cases, compiled; MySQL integration cases were not executed.
- Flutter Mobile: `flutter test test/features/messaging test/features/social/post_share_count_test.dart` passed: 51 tests.
- Flutter Mobile: `flutter analyze --no-pub lib/features/messaging test/features/messaging` passed: no issues.
- `git diff --check` passed. Existing staged bootstrap/config changes and the IDE cache modification were preserved; no staging, commit or push was performed.
- Disposable MySQL unavailable: `docker info --format '{{.ServerVersion}}'` failed because the Docker Desktop Linux engine pipe does not exist. No fallback to the development database was used. Physical DDL/FK enforcement, MySQL query plans, real concurrent transactions, purge rollback behavior and database-level grant redaction remain unexecuted. MessagingStorageDatabaseTest is provided for the existing disposable launcher once Docker is available.
- No real FCM delivery, connected Android device test, multi-device WebSocket session or Flutter Web runtime test was performed. Flutter Web source has no consumers of the changed messaging storage fields; the HTTP DTO contract is retained.

Documentation changed: this design; docs/ai/03-api-contract.md; docs/ai/09-development-log.md; docs/database/jpa/jpa-schema-contract.md (historical-schema disclaimer); CODEBASE_GUIDE/04_DATABASE_DATA_MAPPING.md; CODEBASE_GUIDE/db_info/01_ERD_OVERVIEW.md, 02_ERD_BY_DOMAIN.md, 03_TABLE_CATALOG.md, 04_COLUMN_DICTIONARY.md and 07_SCHEMA_VERIFICATION.md. The CODEBASE_GUIDE paths remain ignored under the existing Git configuration.

Scope confirmation: only conversations/messages entity storage changed; six support tables and ContentObject remain unchanged. No migrations, SQL resources, database writes, DDL setting changes, new tables, generated/shadow/version columns, new content types or dependencies. No frontend source/UI edits. Existing one-to-one messaging, request states/privacy policies, read cursors, Notification Center separation and comment persistence were retained. The shared-post purge incompatibility and existing concurrent stored-share-counter caveat above remain open; this is not a claim that every production or purge path is verified compatible.


2026-12-09 organization follow-up: removed the temporary MessageShareMapper class and moved its batch resolution, serialization and preview helpers into MessagingServiceImpl as private methods. MessagingStorageRefactorTest now exercises those helpers through the public message-history service flow. Storage, endpoints and response fields are unchanged by this follow-up.


## Friendship and messaging rule correction (2026-12-09)

The project owner explicitly changed the earlier rule that friendship acceptance and message-request acceptance were independent. FriendshipServiceImpl.accept now accepts an existing pending/declined conversation in the same transaction, holding the existing ordered user locks and conversation write lock. Both clients receive the existing MESSAGE_REQUEST_ACCEPTED event after commit. It does not create a conversation if none exists, mark history read or reveal messages previously hidden by decline/privacy. MessagingServiceImpl repairs older inconsistent friend conversations when opening, sending or sharing; friends do not wait for the stranger cooldown. Block and inactive-account checks still apply.

Friendship retries reuse the existing row and updated_at. A rejected invitation can be sent again immediately, reusing the existing friendship row. Repeating an unanswered pending invitation before 24 hours is idempotent and does not send another notification; calling the send-request API after 24 hours refreshes the attempt timestamp and reuses the existing notification/event service. There is no automatic expiration or duplicate friendship row. Existing UI actions/layout are retained; no additional reminder button was added. Relationship contexts immediately expose rejected-request retry eligibility. The remaining cooldowns for declined stranger chat requests and unanswered pending-invitation reminders use 24 elapsed hours, not a calendar-midnight reset.
