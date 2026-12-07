# Itinerary Categories: Admin UI and Icon Synchronization

**Date:** 2026-12-06
**Scope:** Flutter Web Admin, Spring Boot, MySQL migration, and Flutter Mobile.

## 1. Root cause

Mobile category records were fetched from `GET /api/itinerary-categories`, but neither the Backend entity/DTO nor the Mobile `ItineraryCategory` model carried an icon field. In Explore, `explore_screen.dart` constructed every category card with the same hard-coded `Icons.category_outlined`; the card simply rendered that supplied `IconData`. Thus the uniform icon was caused by the presentation code, not established by any live database inspection. The previous API contract had no icon data that could be stored/read from MySQL.

The itinerary detail view also used a generic category glyph. The detail response now includes the category's icon code so that this category-specific display uses the same Mobile registry.

## 2. Icon contract and persistence

- Added `icon_code VARCHAR(100) NOT NULL DEFAULT 'category'` to `itinerary_categories`.
- Added one-time SQL migration: `backend/src/main/resources/db/migration/add_itinerary_category_icon_code.sql`. It adds a default without deleting or recreating rows, so existing categories receive a valid fallback.
- Entity initializes new categories to `category`, and the response layer safely falls back to `category` if legacy/corrupt data is null or unknown.
- `SaveItineraryCategoryRequest` accepts `iconCode`; create/update validate it against the Backend `ItineraryCategoryIconCode` allowlist. Create with a missing code defaults to `category`; update from an older client that omits the field preserves the current icon. Arbitrary codes are rejected.
- Both active and Admin category responses include `iconCode`. The itinerary detail API additionally exposes `categoryIconCode` for its category metadata icon.
- The supported code set is identical in Backend, Web and Mobile (24 codes): `category`, `restaurant`, `coffee`, `compass`, `mountain`, `beach`, `museum`, `landmark`, `hotel`, `spa`, `shopping_bag`, `festival`, `hiking`, `sports`, `car`, `camera`, `map`, `flight`, `camping`, `temple`, `ticket`, `music`, `boat`, `bicycle`.
- The existing DataSeeder's builder-based category creation inherits the entity default; no category or itinerary data was rewritten.

### Production migration note

`application-prod.properties` uses `spring.jpa.hibernate.ddl-auto=validate`, so production deployment must apply the SQL migration **once before** deploying the new Backend. The migration was not executed against any configured database as part of this task; no live database or production rows were changed. Development environments using Hibernate `update` can add the new mapped column automatically, with the entity's SQL default.

## 3. Backend API and business behavior

- Kept current endpoints and security model. Public `GET /api/itinerary-categories` and Admin `GET /api/itinerary-categories/admin` now include icon data.
- Existing create/update routes accept the additive `iconCode` JSON property. Admin endpoints remain guarded with `@PreAuthorize("hasRole('ADMIN')")`.
- Existing category uniqueness, active/inactive behavior, itinerary counts, row locking and safe deactivation/reassignment behavior remain unchanged.
- Detail responses carry `categoryIconCode` without changing itinerary/category relationships or count queries.

## 4. Flutter Web Admin

- Rebuilt the page using existing `AdminPageHeader`, `AdminToolbar`, `AdminDataTable`, and `AdminStatusBadge` components and current theme tokens instead of introducing a separate design system. Search, active-state filter, refresh, paging, loading/error/empty states, add/edit, activation/deactivation and itinerary reassignment remain available.
- Added an icon column with the resolved preview/code.
- Added a grouped, scrollable picker to the create/edit dialog. It shows the existing code while editing, marks the selected option, and updates a preview immediately. Admin selects a visual option; the form does not accept manually typed icon codes.
- Repository create/update payloads include `iconCode`. API errors are surfaced without dropping existing status workflow behavior.

## 5. Flutter Mobile

- `ItineraryCategory.fromJson` parses `iconCode`, defaulting to `category` for older responses.
- Added one `ItineraryCategoryIconRegistry` mapping codes to Flutter Material `IconData`; null/unknown values resolve safely to `Icons.category_outlined`. No category-name mapping or third-party icon dependency was added.
- Explore category cards now resolve the icon from the API code. Itinerary detail's category metadata icon also uses the registry and the new additive detail response field.
- Category records are fetched on Explore entry as before; `ExploreNotifier.refreshAll` now refreshes them too, so app resume/pull-to-refresh and current refresh hooks can pick up Admin changes. The app does not keep a persistent category-icon cache.
- Filter and itinerary create/edit category controls display names only, not category icon glyphs; their category selection/API behavior is unchanged.

## 6. Verification

- Backend: `mvnw.cmd -q -Dtest=ItineraryCategoryServiceTest test` passed (12 tests). Coverage includes valid create/update codes, invalid-code rejection, missing/legacy fallback, omitted-field preservation, existing reassignment safeguards, and itinerary counts. Mockito reported its JDK dynamic-agent warning.
- Flutter Web: `flutter test test/itinerary_category_icons_test.dart` passed (3 tests), including picker selection, create/update payloads, and a Web Admin create-then-edit widget flow. Scoped `flutter analyze` reported no issues. `flutter build web --no-pub` succeeded.
- Flutter Mobile: `itinerary_category_icon_registry_test.dart` passed (4 tests); `explore_category_icon_integration_test.dart` passed (1 test) including refresh after changing the API code; `explore_sections_test.dart` passed (15 tests). Scoped analyzer reported no issues.
- Compared supported icon-code sets: Backend/Web/Mobile = 24/24/24, with no drift.
- Updated two stale Explore test fixtures/assertions to match the current section title `Khám phá theo danh mục` and provide the category API response; no runtime section copy was changed.
- Focused diff whitespace check passed. No database integration/migration test was run because the configured datasource was not established as isolated.

## 7. Files and remaining limitations

Main changes are in the existing category model/service/controller DTO flow, new SQL migration and icon enum; Web category repository/screen plus catalog, picker and form dialog; Mobile category model/registry, Explore refresh/screen and itinerary detail response model. Focused tests were added/updated in the Backend, Web and Mobile test suites.

The icon allowlist is intentionally duplicated across three clients/layers and parity is currently verified by an explicit set comparison; future icon additions must update all three registries together. The production SQL migration still requires a planned deployment step. No new backend permission tests or real production-schema verification were performed. No commit, push, branch switch, or production database operation was performed.
