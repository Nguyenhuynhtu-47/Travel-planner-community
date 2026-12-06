# Administrative Area Admin Management

**Date:** 2026-12-06
**Scope:** Flutter Web Admin + Spring Boot Backend; no mobile behavior or database schema/import changes.

## Summary

Upgraded the Administrative Areas admin screen to provide global Backend search and safe management of provinces and commune-level areas. Province responses now include the count of visible active, non-quarantined child areas before expansion. Child lists remain lazy-loaded and are cached in Flutter state; refresh and successful mutations invalidate the relevant client cache.

The Backend remains the only source of area data. The implementation does not add an external data source, hardcoded area catalog, schema migration, or hard-delete operation.

## API and Backend behavior

Existing routes remain in use:

- `GET /api/administrative-areas/provinces` — returns active provinces and their child counts.
- `GET /api/administrative-areas/{code}/children` — returns visible children on demand.
- `GET /api/administrative-areas/search` — global search across the Backend dataset.

Admin-only mutations were added:

- `POST /api/administrative-areas` — create a province or a commune-level area with validated hierarchy and unique code.
- `PUT /api/administrative-areas/{code}` — rename an existing area; code, type, and parent are not changed.
- `DELETE /api/administrative-areas/{code}` — safely deactivate an area (`INACTIVE`), never hard-delete it.

Mutation endpoints require `hasRole('ADMIN')`. Backend validation rejects invalid parent/type combinations. Deactivation is blocked when a province still has children or an area is referenced by a place; the API returns a conflict rather than cascading deletion. Request-body parsing/validation errors are returned as client errors.

The process-local Backend Caffeine caches for administrative-area reads were removed: their invalidation would not propagate across Backend instances. Reads now query the database; the required child-list cache remains in the Flutter screen and is refreshed after CRUD or explicit refresh.

## Flutter Web behavior

- Province child counts are displayed immediately from the Backend response.
- Child lists load only after expansion and remain cached for that page session.
- Search calls the global search endpoint with a 300 ms debounce and suppresses stale responses.
- Search results display code, name, type, parent, and status; choosing a child expands its parent and scrolls to that result.
- Admins can create areas, rename names, and request deactivation with confirmation. Backend errors remain visible in the page UI.

## Tests and verification

- `flutter analyze lib/features/administrative_areas test/admin_admin_areas_phase4_test.dart` — passed, no issues.
- `flutter test test/admin_admin_areas_phase4_test.dart` — passed, 7 tests.
- `mvnw -q -Dtest=AdministrativeAreaManagementServiceTest test` — passed; Mockito emitted its existing dynamic-agent/JDK warning.
- Inspected the service: child counts are aggregated in the province-list method; `getChildren()` does not run the province-wide count query.

No Spring/database integration test or live datasource verification was run for this feature. This was intentional: existing test configuration can mutate a database, and no safe isolated datasource was established as part of this task. No administrative-area production data was intentionally changed.

## Files changed for this feature

- Backend controller, service contract/implementation, repository, response DTOs, request DTOs, and exception handler.
- `frontend/web/lib/features/administrative_areas/data/administrative_area_repository.dart`
- `frontend/web/lib/features/administrative_areas/data/models/administrative_area_model.dart`
- `frontend/web/lib/features/administrative_areas/presentation/screens/admin_administrative_areas_screen.dart`
- `frontend/web/lib/features/administrative_areas/presentation/widgets/administrative_area_form_dialog.dart`
- `frontend/web/test/admin_admin_areas_phase4_test.dart`

The workspace contained unrelated pre-existing modifications; they were not reverted or broadly reformatted. No commit, push, branch switch, or database migration was performed.

## Remaining considerations

- Confirm production role mappings and deployment authorization in the normal release pipeline.
- If multiple Backend instances are deployed, database reads avoid process-cache staleness; Flutter's per-screen child cache is intentionally local and is invalidated by that screen's own mutations/refresh.
- Soft deactivation preserves references and history, but downstream product screens should continue filtering inactive areas where appropriate.
