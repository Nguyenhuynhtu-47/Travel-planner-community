
# API Contract Guidelines

## 1. General
- Backend: Spring Boot REST API.
- Data exchange: JSON over HTTP/HTTPS.
- Both Flutter Mobile and Flutter Web use the same API.
- Follow existing endpoint and response conventions.
- Inspect current controllers and DTOs before adding APIs.

## 2. HTTP Methods
- GET: retrieve resources.
- POST: create resources or perform defined actions.
- PUT: replace a resource when appropriate.
- PATCH: partially update a resource.
- DELETE: delete a resource when permitted.

Use methods consistently with existing API conventions.

## 3. Endpoint Design
- Use resource-oriented and predictable URLs.
- Use plural resource names where appropriate.
- Keep route naming consistent.
- Do not duplicate endpoints for mobile and web.
- Document query parameters and request bodies.

## 4. Request and Response
For each endpoint, document:
- HTTP method and path.
- Authentication requirement.
- Required role or permissions.
- Path and query parameters.
- Request body.
- Success status and response schema.
- Possible error responses.
- Validation rules.

Use actual DTOs and implementation as the source of truth.

## 5. Error Handling
### Target Standard Error Response
All error responses from the Spring Boot API must adhere to a centralized JSON schema to be handled by `@RestControllerAdvice` in `Travel_Planner.Travel_Planner.exception`.

> **Note on Implementation Status**: This is the agreed target standard for all endpoints. In the current codebase, `Travel_Planner.Travel_Planner.exception/` only contains `.gitkeep`; `@RestControllerAdvice` has not yet been implemented in code.

```json
{
  "timestamp": "2026-10-17T01:30:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Dữ liệu gửi lên không hợp lệ",
  "path": "/api/itineraries",
  "validationErrors": {
    "title": "Tiêu đề lịch trình không được để trống",
    "budget": "Ngân sách dự kiến phải lớn hơn hoặc bằng 0"
  }
}
```

### Field Definitions and Data Types
| Field | Data Type | Required | Description |
|---|---|---|---|
| `timestamp` | String (ISO-8601) | Yes | Server time when the error occurred (e.g., `2026-10-17T01:30:00Z`). |
| `status` | Integer | Yes | HTTP status code matching the response header (e.g., 400, 401, 403, 404, 409, 500). |
| `error` | String | Yes | Standard HTTP reason phrase (e.g., `"Bad Request"`, `"Unauthorized"`, `"Forbidden"`). |
| `message` | String | Yes | Human-readable description safe to display to the user. Never leak database stack traces or SQL syntax. |
| `path` | String | Yes | The request URI path that produced the error. |
| `validationErrors` | Object (`Map<String, String>`) | Optional | Field-by-field validation error messages. Present only for input validation failures (HTTP 400). |

### Frontend Error Handling Flow
- **HTTP 400 (Bad Request)**:
  - If `validationErrors` is present, the frontend client maps field keys (`title`, `budget`) directly to inline form field error messages.
  - If `validationErrors` is absent, display `message` in a top banner or snackbar.
- **HTTP 401 (Unauthorized)**:
  - Auth token is missing, expired, or invalid.
  - Clear stored tokens from client storage and redirect the user to the Login screen with an optional redirect path.
- **HTTP 403 (Forbidden)**:
  - User is authenticated but lacks required role or is attempting to modify a resource owned by another user.
  - Display an access-denied state without navigating away.
- **HTTP 404 (Not Found)**:
  - The requested resource ID does not exist or was deleted.
  - Display a clean not-found empty/error state.
- **HTTP 409 (Conflict)**:
  - Business constraint conflict (e.g., duplicate username, email already registered, duplicate itinerary rating).
  - Display the specific conflict `message` to prompt user resolution.
- **HTTP 500 (Internal Server Error)**:
  - Unexpected server crash. Technical details are logged on the server.
  - Frontend displays a friendly fallback: *"Hệ thống gặp sự cố tạm thời. Vui lòng thử lại sau."*

## 6. Authentication and Authorization
- **Current Codebase Status**:
  - `SecurityConfig.java` currently configures stateless session management and allows all requests (`permitAll()`).
  - Neither JWT filter, UserDetailsService, nor token issuance logic is implemented yet.
  - Do not treat JWT authentication as already functional in the codebase.
- **Confirmed Authentication Architecture**:
  - **JWT Bearer Token** transmitted via HTTP header `Authorization: Bearer <token>` is the confirmed authentication method for the shared REST API serving Flutter Mobile and Flutter Web.
- **Decisions Pending Project Owner Confirmation**:
  - Access token lifespan and whether a refresh token flow (rotation, storage) will be used.
  - Token revocation and logout strategy (blacklisting tokens, database token tracking, or relying purely on short token lifespans).
  - Client token storage mechanisms on Web and Mobile.
  - CORS configuration in Spring Security allowing development origins `http://localhost:8081` and `http://127.0.0.1:8081` (production configured separately).

## 7. Pagination, Filtering and Sorting
Pagination is applied to collection endpoints that return open-ended lists (e.g., public itinerary search, reviews, comments, admin user lists). Pagination is **not** mandatory for bounded collections (e.g., activities within a single day).

### Query Parameters
| Parameter | Type | Default | Constraint / Behavior |
|---|---|---|---|
| `page` | Integer | `0` | 0-indexed page number. If `< 0`, server normalizes to `0` or responds with HTTP 400. |
| `size` | Integer | `10` | Items per page. Maximum allowed: `50`. If `> 50`, server caps to `50`; if `<= 0`, server defaults to `10`. |
| `sort` | String | `createdAt,desc` | Format: `fieldName,asc` or `fieldName,desc`. If invalid field name is passed, server falls back to default sorting or returns HTTP 400. |

### Standard Paginated JSON Response Wrapper
```json
{
  "content": [],
  "pageNumber": 0,
  "pageSize": 10,
  "totalElements": 42,
  "totalPages": 5,
  "last": false
}
```

## 8. API Change Process
1. Inspect the existing controller and DTO.
2. Define the required contract with request/response schemas.
3. Implement backend validation, transactions, and business rules.
4. Update the Flutter API client and data models.
5. Handle success, loading, empty, and failure states in UI.
6. Test the endpoint and affected screens with automated tests.
7. Update API documentation.

## 9. Endpoint Inventory
Current inventory of API endpoints:

| Module | Method | Endpoint | Auth Level | Purpose | Status |
|---|---|---|---|---|---|
| System | GET | `/api/health` | Public | Service health check | **Implemented** |
| Auth | POST | `/api/auth/register` | Public | Register new account | **Implemented** |
| Auth | POST | `/api/auth/login` | Public | Log in and receive JWT token | **Implemented** |
| Auth | GET | `/api/auth/me` | Authenticated | Validate token and fetch current account | **Implemented** |
| Profile | GET | `/api/user/profile` | Authenticated | Fetch current user profile | **Implemented** |
| Profile | PUT | `/api/user/profile` | Authenticated | Update user full name, avatar, phone, address, bio | **Implemented** |
| User Itinerary | GET | `/api/user/itineraries` | Authenticated | List current user's itineraries with pagination/filter | **Implemented** |
| Itinerary | GET | `/api/itineraries` | Public | Explore public active itineraries with filters & pagination | **Implemented** |
| Itinerary | GET | `/api/itineraries/{id}` | Public/Owner | Get itinerary details (public or owned private) | **Implemented** |
| Itinerary | POST | `/api/itineraries` | Authenticated | Create a new travel itinerary with initial days | **Implemented** |
| Itinerary | PUT | `/api/itineraries/{id}` | Owner | Update owned itinerary basic info | **Implemented** |
| Itinerary | DELETE| `/api/itineraries/{id}` | Owner | Soft delete owned itinerary (`status = DELETED`) | **Implemented** |
| Itinerary Day | POST | `/api/itineraries/{id}/days` | Owner | Append a new day to owned itinerary | **Implemented** |
| Itinerary Day | PUT | `/api/itineraries/{id}/days/{dayId}` | Owner | Update day title and date | **Implemented** |
| Itinerary Day | DELETE| `/api/itineraries/{id}/days/{dayId}` | Owner | Delete day, cascaded activities & renumber remaining | **Implemented** |
| Activity | POST | `/api/itineraries/{id}/days/{dayId}/activities` | Owner | Create activity in day (destination nullable) | **Implemented** |
| Activity | PUT | `/api/itineraries/{id}/days/{dayId}/activities/{activityId}` | Owner | Update activity details | **Implemented** |
| Activity Visit | PUT | `/api/itineraries/{id}/days/{dayId}/activities/{activityId}/visit-status` | Itinerary owner | Idempotently set owner visit progress | **Implemented** |
| Activity | DELETE| `/api/itineraries/{id}/days/{dayId}/activities/{activityId}` | Owner | Delete activity & renumber display order | **Implemented** |
| Activity | PUT | `/api/itineraries/{id}/days/{dayId}/activities/reorder` | Owner | Two-pass batch reorder activities | **Implemented** |
| Reuse | POST | `/api/itineraries/{id}/reuse` | Authenticated | Clone itinerary as personal copy | Planned |
| Reviews | GET | `/api/itineraries/{id}/ratings` | Public | List ratings and feedback | Planned |
| Reviews | POST | `/api/itineraries/{id}/ratings` | Authenticated | Submit itinerary rating | Planned |
| Comments | GET | `/api/itineraries/{id}/comments` | Public | List active comments on a public active itinerary (paginated) | Implemented |
| Comments | POST | `/api/itineraries/{id}/comments` | Authenticated | Post a comment on a public active itinerary | Implemented |
| Comments | GET/POST | `/api/activities/{activityId}/comments` | Public read / authenticated write | List or create activity comments | Implemented |
| Comments | GET/POST | `/api/comments/{commentId}/replies` | Public read / authenticated write | List a paginated thread or reply to the addressed parent | Implemented |
| Comments | PUT/DELETE | `/api/comments/{commentId}` | Authenticated owner/admin | Edit or soft-delete a comment | Implemented |
| Public User | GET | `/api/users/{userId}/public-profile` | Public | Read allowlisted profile and follow state | Implemented |
| Public User | GET | `/api/users/{userId}/itineraries` | Public | List public active itineraries (paginated) | Implemented |
| Follow | POST/DELETE | `/api/users/{userId}/follow` | Authenticated | Idempotent follow/unfollow | Implemented |
| Follow | GET | `/api/users/{userId}/followers` | Public | List active followers (paginated) | Implemented |
| Follow | GET | `/api/users/{userId}/following` | Public | List active followed users (paginated) | Implemented |
| Admin | GET | `/api/admin/dashboard` | Admin | Administrative metrics dashboard | Planned |
| Admin | GET | `/api/admin/users` | Admin | List and manage users | Planned |
| Admin | PUT | `/api/admin/moderation` | Admin | Moderate reported content/trips | Planned |

---

## 10. Itinerary CRUD Specification (Phase 1)

### Comments
- **List:** `GET /api/itineraries/{id}/comments?page=0&size=10` is public and returns `200 OK` with `PageResponse<CommentResponse>`. Results include active comments only, ordered newest first; `page` is zero-based and `size` defaults to 10 and is capped at 50.
- **Create:** `POST /api/itineraries/{id}/comments` requires a Bearer JWT and accepts `{"content":"..."}`. Content must not be blank. Returns `201 Created` with `CommentResponse` containing `commentId`, `content`, `creator` (`userId`, `username`, `fullName`, `avatar`), `createdAt`, and `updatedAt`.
- Both operations only expose active, public itineraries whose owner account is active. Missing, private, or non-active itineraries return `404`; missing authentication returns `401`; invalid content returns `400`.
- Creating a comment persists an `ACTIVE` record and increments the itinerary comment counter in the same transaction. Comment editing/deletion and eligibility based on itinerary reuse remain unspecified and are not included.

### Community comments, public profiles and follows

- Itinerary comment routes above remain backward compatible. Activity roots use `GET/POST /api/activities/{activityId}/comments`; only activity comments for an `ACTIVE` + `PUBLIC` itinerary with an active owner are visible.
- Replies use `GET/POST /api/comments/{commentId}/replies?page=0&size=10`. POST treats `commentId` as the immediate parent, stores the parent FK, resolves the root through the parent chain, and returns a paginated flat thread. Reply pages are queried in the database using `rootCommentId`; the server does not load a whole tree before paging.
- `PUT/DELETE /api/comments/{commentId}` requires an active authenticated account and the comment owner or an admin. Delete is soft; a deleted parent with active descendants remains as a placeholder. `CommentResponse` retains old fields and adds parent/root IDs, reply count, deletion state, reply-to creator, and target type/id.
- Public profile uses `GET /api/users/{userId}/public-profile`; the response is an allowlist and must not include email, phone, address, role, status, or password. Public itineraries are filtered to `PUBLIC` + `ACTIVE` and active owners.
- Follow writes derive the follower from the authenticated principal; self-follow is rejected. Repeated follow/unfollow calls are idempotent. Followers/following results contain public user summaries and are database-paginated.
- Schema fields are mapped by JPA/Hibernate `ddl-auto=update`; existing comment roots with `root_comment_id = NULL` remain roots (`parent_comment_id IS NULL`) and resolve their root ID to their own `commentId`. No startup backfill or migration runner is configured.

### 10.1. List Authenticated User's Itineraries
- **Path:** `GET /api/user/itineraries`
- **Auth:** Bearer JWT required.
- **Query Parameters:**
  - `status` (optional): `ACTIVE`, `DRAFT`, `DELETED` (default excludes `DELETED`).
  - `visibility` (optional): `PUBLIC`, `PRIVATE`.
  - `page` (default 0), `size` (default 10, max 50), `sort` (e.g. `createdAt,desc`).
- **Response:** `200 OK` with `PageResponse<ItinerarySummaryResponse>`.
- **Integrity:** Owner username is resolved directly from JWT principal. Private itineraries of other users are never returned.

### 10.2. Create Itinerary
- **Path:** `POST /api/itineraries`
- **Auth:** Bearer JWT required.
- **Request Body (`CreateItineraryRequest`):**
  ```json
  {
    "title": "Chuyen di Da Lat 3N2D",
    "description": "Lich trinh nghi duong va kham pha",
    "location": "Da Lat",
    "coverImage": "https://example.com/dalat.jpg",
    "totalDays": 3,
    "budget": 3500000.00,
    "theme": "Nghi duong",
    "visibility": "PUBLIC",
    "status": "ACTIVE"
  }
  ```
- **Validation:**
  - `title`: required, max 100 characters.
  - `location`: required, max 100 characters.
  - `totalDays`: required, between 1 and 30.
  - `budget`: optional, must be >= 0.
  - `visibility`: required (`PUBLIC` or `PRIVATE`).
  - `status`: optional (`ACTIVE` or `DRAFT`, defaults to `ACTIVE`).
- **Response:** `201 Created` with `ItineraryDetailResponse`.
- **Side Effect:** Automatically creates initial empty `ItineraryDay` records for `dayNumber = 1..totalDays`.

### 10.3. Update Itinerary
- **Path:** `PUT /api/itineraries/{id}`
- **Auth:** Bearer JWT required (Owner only). Returns `403 Forbidden` if modified by a different user.
- **Request Body (`UpdateItineraryRequest`):**
  ```json
  {
    "title": "Chuyen di Da Lat cap nhat",
    "description": "Mo ta moi",
    "location": "Da Lat, Lam Dong",
    "coverImage": "https://example.com/dalat-new.jpg",
    "budget": 4000000.00,
    "theme": "Kham pha",
    "visibility": "PRIVATE",
    "status": "ACTIVE"
  }
  ```
- **Validation:** Same bounds as create. `totalDays` cannot be modified here; day management endpoints must be used instead.
- **Response:** `200 OK` with `ItineraryDetailResponse`.

### 10.4. Soft Delete Itinerary
- **Path:** `DELETE /api/itineraries/{id}`
- **Auth:** Bearer JWT required (Owner only).
- **Behavior:** Sets `status = DELETED`. Preserves database rows so existing ratings, comments, and favorites maintain foreign key integrity. Immediately hides the itinerary from public explore.
- **Persistence:** Also sets `deleted_at`; child day/activity rows and their comments remain attached to their original IDs and become inaccessible through inherited visibility checks.
- **Response:** `200 OK` with `{"message": "Đã xóa lịch trình thành công"}`.

### 10.5. Day Management
- **Add Day:** `POST /api/itineraries/{id}/days`
  - Body (`CreateDayRequest`): `{"title": "Ngay 4: Mua sam", "date": "2026-11-04"}`.
  - Automatically appends at `dayNumber = totalDays + 1` and increments `itinerary.totalDays`.
  - Response: `201 Created` with `ItineraryDayResponse`.
- **Update Day:** `PUT /api/itineraries/{id}/days/{dayId}`
  - Body (`UpdateDayRequest`): `{"title": "Tieu de ngay moi", "date": "2026-11-04"}`.
  - Verifies day belongs to itinerary.
  - Response: `200 OK` with `ItineraryDayResponse`.
- **Delete Day:** `DELETE /api/itineraries/{id}/days/{dayId}`
  - Soft-deletes the day by setting `deleted_at`; child activities and their comments remain stored and hidden through the deleted parent.
  - Recomputes `totalDays` from active days. Blocks deletion if that would leave no active day.
  - Renumbers only active days contiguously. Deleted days retain their previous `day_number`; the service serializes day mutations by locking the parent itinerary, and the database does not enforce uniqueness across deleted rows.
  - Response: `200 OK` with `{"message": "Đã xóa ngày thành công"}`.

### 10.5a. Location Search and Nearby Discovery
- `GET /api/locations/search?query=...&limit=10&latitude=...&longitude=...` returns the existing LocationIQ autocomplete array. Query length is 2–100 characters and limit is 1–20. Viewport coordinates are optional search context, not a selection.
- Activity location search appends the itinerary's `location` to the typed query when available (within the 100-character limit); the LocationIQ adapter restricts autocomplete results to Vietnam (`countrycodes=vn`). The city text biases relevance but does not create a strict administrative boundary.
- `GET /api/locations/nearby?latitude=...&longitude=...&category=ALL&radiusMeters=2000&limit=10` returns nearby points of interest. Supported categories: `ALL`, `ATTRACTION`, `FOOD`, `CAFE`, `STAY`; radius is 100–10,000 metres and limit is 1–20.
- Nearby discovery is opt-in through `LOCATIONIQ_NEARBY_ENABLED` (default `false`) and requires the existing LocationIQ API key. Disabled/unconfigured requests return HTTP 503; upstream quota exhaustion returns HTTP 429. No paid-provider fallback is performed.
- Both endpoints use application rate limiting and server-side caching. Invalid upstream coordinates are discarded; valid zero coordinates remain valid.
- `GET /api/locations/reverse-geocode?latitude=...&longitude=...` supplies descriptive address information for a manual pin. The pin retains its coordinates and does not inherit an identity from the reverse-geocoded nearby place.

### 10.6. Activity Management & Safe Reordering
- **Add Activity:** `POST /api/itineraries/{id}/days/{dayId}/activities`
  - Body (`CreateActivityRequest`):
    ```json
    {
      "name": "Tham quan quang truong",
      "description": "Check-in chup anh",
      "startTime": "09:00:00",
      "endTime": "10:30:00",
      "cost": 0,
      "destinationId": 1,
      "imageUrl": "https://res.cloudinary.com/<cloud>/image/upload/<asset>"
    }
    ```
  - `destinationId` is optional (nullable) for activities without specific POIs (rest, free time).
  - `imageUrl` is optional and limited to HTTPS Cloudinary delivery URLs. Mobile uploads through the existing authenticated image endpoint and saves its returned URL; catalog image is the display fallback when this field is empty.
  - Automatically assigned `displayOrder = maxOrder + 1`.
  - Response: `201 Created` with `ActivityResponse`, including the activity's active `commentCount`.
- **Update Activity:** `PUT /api/itineraries/{id}/days/{dayId}/activities/{activityId}`
  - Body (`UpdateActivityRequest`): updates name, description, start/end time, cost, location and optional `imageUrl`.
  - Omitted/null `imageUrl` preserves the current activity image for older clients; an empty string clears it.
  - Response: `200 OK` with `ActivityResponse`, including the activity's active `commentCount`.
- **Delete Activity:** `DELETE /api/itineraries/{id}/days/{dayId}/activities/{activityId}`
  - Soft-deletes the activity by setting `deleted_at`, retains its content object and comments, and renumbers active activities contiguously.
  - Response: `200 OK` with `{"message": "Đã xóa hoạt động thành công"}`.
- **Reorder Activities:** `PUT /api/itineraries/{id}/days/{dayId}/activities/reorder`
  - Body: List of `ReorderActivityItem`: `[{"activityId": 2, "displayOrder": 1}, {"activityId": 1, "displayOrder": 2}]`.
  - Validates that all IDs belong to `dayId`, no duplicates, and order values form a contiguous 1..N permutation.
  - Validates the complete active-activity permutation and updates `display_order` inside the transaction while holding locks on the parent itinerary and day. Deleted activities retain their previous order; uniqueness among active rows is enforced by the service.
  - Response: `200 OK` with `List<ActivityResponse>` ordered by `displayOrder`; each item includes its active `commentCount`.
- Itinerary detail and day activity responses include `commentCount`, calculated from active comments attached to each activity. List responses use a grouped count query rather than one query per activity.
- `ActivityResponse.visited` represents the itinerary owner's progress. It is stored in `activities.visited` (non-null, default `false`). Only the itinerary owner receives the persisted value; anonymous and non-owner viewers always receive `false`.
- `PUT /api/itineraries/{id}/days/{dayId}/activities/{activityId}/visit-status` accepts `{"visited": true}` or `false` and returns `{"activityId": 123, "visited": true, "updatedAt": "..."}`. Only the authenticated ACTIVE itinerary owner may update; the backend verifies itinerary/day/activity hierarchy. A non-owner receives 403 for a visible itinerary, while inaccessible private/deleted/blocked resources and mismatched parent IDs remain not found. The existing `updatedAt` response field is the operation timestamp; visit state no longer has a separately persisted timestamp. The endpoint updates only `activities.visited`, leaving `activities.updated_at` unchanged. There is no separate `activity_visits` table in the current model.

## 11. Image Upload

- Path: POST /api/media/images
- Auth: Bearer JWT required (any authenticated user).
- Content-Type: multipart/form-data with one file field.
- Validation: JPEG, PNG or WebP file signatures; maximum file size 5 MiB. SVG and other file types are rejected.
- Response: 201 Created with ImageUploadResponse: {"secureUrl":"https://res.cloudinary.com/..."}.
- Storage: Spring Boot signs and sends the image to Cloudinary. Existing users.avatar and itineraries.cover_image URL columns remain the persisted image fields; no local files or schema migration are used.
- Errors: 400 for invalid, empty or oversized files; 401 for missing or invalid JWT; 502 for Cloudinary errors; 503 when Cloudinary settings are missing.
- Asset lifecycle: Replaced or abandoned Cloudinary assets are not deleted automatically until a safe reference and ownership policy is defined.


## Messaging storage compatibility (2026-12-09)

Messaging REST paths, pagination, DTO field names and WebSocket event names remain unchanged.
`shareTargetType`, `shareTargetId` and the JSON-string `shareMetadata` remain response fields, derived from the existing shared content object and current source content. `shareTargetId` is the original post/itinerary business ID, never the content object ID. Batch resolution checks active author, content status/deleted state, privacy, friendship/block relationships and itinerary grants before returning preview data. Inaccessible content returns a generic UNAVAILABLE preview, no author/image/details and a null target ID, reusing the existing Flutter unavailable-content handler. This is an access-dependent response, not removal of the DTO fields.

The request recipient is inferred from requester and the ordered participant pair. No API requires a caller to send the derived recipient. Existing ACCEPTED/PENDING/DECLINED behavior, one-day declined-request retry delay, NOBODY compatibility and separate unread cursors/badges are retained. Read updates must reference visible messages and cannot move the cursor backwards.

TEXT creates only a Message; SHARE refers to an existing POST/ITINERARY ContentObject. Neither creates a new content object/comment/post/itinerary. Message share data no longer stores a snapshot. Metadata edits are reflected when history is read. WebSocket SHARE payloads are rebuilt for each participant after commit; FCM keeps its generic conversation payload without content previews.

Soft deletion retains the share FK and all chat history. Existing `DELETE /api/admin/community/posts/{id}/purge` still deletes post likes, comments, post media and the Post (whose ORM remove cascade deletes ContentObject); media assets are marked DELETING. If a Message refers to that ContentObject, the new FK prevents that purge. The transaction rolls back; Message history is not silently removed or nulled. Resolving this existing purge policy requires a separate retention decision.


### Friendship acceptance and request retry correction (2026-12-09)

Accepting a friendship immediately accepts any existing PENDING/DECLINED direct conversation, irrespective of request cooldown, and publishes MESSAGE_REQUEST_ACCEPTED for both participants. Old inconsistent accepted-friend conversations are repaired when opened/sent/shared. No endpoint, DTO field or database column is added. Block and account-status checks remain required. Previously hidden request messages stay hidden and read cursors are not advanced by becoming friends.

For non-friends, a declined chat request still requires 24 elapsed hours before retry. A rejected friend invitation can be resent immediately, reusing the same friendship row; no rejection cooldown applies. Unanswered PENDING invitations remain pending; repeated sends within 24 hours are idempotent without new notifications. The same sender may resend through the existing send-request endpoint after 24 hours, reusing the friendship row and refreshing updated_at. A recipient with an incoming pending friend invitation must accept/decline it instead of creating a reverse invitation. Existing cancellation behavior is unchanged.


## Notification B+ storage compatibility (2026-12-09)

No notification endpoint or DTO field was removed. Concrete Admin actions now persist in Notification.type but serialize as type=SYSTEM plus actionType; targetId is still a JSON string despite Long/BIGINT storage. Announcements still return type=SYSTEM without a stored type column. SYSTEM filter includes shared announcements as well as personal Admin records. Opaque cursor stays (time,id,source); exact ties are ordered N before A. Blocked social actor information returns the generic unavailable response with no actor/target details; Admin historical reasons are retained. Root comments/replies remain individual with existing keys and navigation, because no durable comment/group relation was approved. Bell/read-all and chat badges remain independent. FCM data keys/deep links and WebSocket payloads are preserved.
