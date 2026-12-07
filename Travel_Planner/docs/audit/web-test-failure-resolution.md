# Web Admin Flutter Test and Analyze Resolution

**Date:** 2026-12-07  
**Scope:** Flutter Web Admin tests and analyzer warning.  
**Audit baseline:** [`flutter-test-failure-analysis.md`](flutter-test-failure-analysis.md)

## Outcome

| Check | Baseline | Final | Result |
|---|---:|---:|---|
| Web Admin tests | 148/166 passed; 18 failed | 166/166 passed | **Passed** |
| Web `flutter analyze` | `unused_local_variable` in the global Admin header | `No issues found!` | **Passed** |

Final commands, both run from `frontend/web`: `flutter test --reporter expanded` (exit code 0) and `flutter analyze` (exit code 0).

## Resolved failure groups

| Cluster | Root cause and evidence | Resolution | Priority / impact |
|---|---|---|---|
| Places titles across standalone/shell screens | The standalone page, `AdminTab` metadata, and tests used inconsistent titles. Embedded screens also risked duplicate/noncanonical headings. | Made the screen title use the canonical `AdminTab.places.title` contract in both standalone and AdminShell contexts; updated test finders to the canonical title. | P1 contract reconciliation; affects Places navigation and all viewports. |
| Sidebar collapse and health indicator | Sidebar tooltip copy differed from the established collapse action. `isOnline` was computed in the global header but unused; the existing design/test contract requires service health status. | Aligned the collapse tooltip; rendered the health state from `isOnline`, eliminating the unused-local warning without removing its logic. | P1/P2; accessibility affordance and analyzer warning resolved. |
| Dashboard, login, AdminShell, itinerary copy | Tests expected prior literal/casing and layout assumptions (dashboard health text, login welcome wording, embedded title duplication, and itinerary title casing) rather than the current screens. | Updated test expectations/finders to the observed current UI contract while retaining checks for dashboard data/actions, login-to-shell navigation, session restoration, active navigation, pagination/filter/detail, and responsive layout. | P2; stale copy/structure assumptions, not backend failures. |
| Moderation restore of `HIDDEN` posts | The moderation screen reused the `ACTIVE` status transition used for approval and did not distinguish restore intent/confirmation in the `HIDDEN` path. | Added explicit restore intent for hidden posts while preserving the `ACTIVE` API status transition; retained the existing filter/action/confirmation flow and verified the restored state. | P1 genuine moderation logic defect. |
| CARTO basemap output | The test binding continues to emit HTTP 400 messages for CARTO tiles; these did not fail the suite. | No API key, runtime configuration, or map behavior was changed. Tile isolation remains a separate cleanup opportunity, not a blocker for this remediation. | No direct test impact; environment noise only. |

## Files changed

**Application source**
- `frontend/web/lib/features/layout/presentation/widgets/admin_header.dart` — health status now consumes `isOnline`; analyzer warning removed.
- `frontend/web/lib/features/layout/presentation/widgets/admin_sidebar.dart` — collapse tooltip contract.
- `frontend/web/lib/features/locations/presentation/screens/admin_places_screen.dart` — canonical Places title.
- `frontend/web/lib/features/itineraries/presentation/screens/admin_itineraries_screen.dart` — canonical itinerary title.
- `frontend/web/lib/features/moderation/presentation/screens/admin_posts_screen.dart` — explicit hidden-post restore path.

**Tests**
- Updated dashboard, portal layout, Places, login integration, and widget tests to match the current title, copy, menu, status, and shell contracts while preserving the original interaction and responsive assertions.

## Verification

- Final complete Web Admin run: **166/166 passed**.
- Final Web `flutter analyze`: **No issues found!**
- CARTO tile HTTP 400 logs may still appear during widget tests; the full test command exited successfully. Runtime configuration and backend/API services were not modified.
- No tests were deleted, skipped, disabled, or excluded. No backend, database, API server, credentials, dependency, or environment configuration was changed.
