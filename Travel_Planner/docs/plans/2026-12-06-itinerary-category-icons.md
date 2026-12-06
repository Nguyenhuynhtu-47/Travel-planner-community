# Itinerary Category Icons Implementation Plan

> **For Claude:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Let Admin assign a stable, validated category icon in Web Admin, persist it through Backend/MySQL, and render it consistently in Mobile.

**Architecture:** Add `icon_code` to the existing `itinerary_categories` table with a backward-compatible default, and validate it against a single Backend-supported code set. Web Admin and Mobile each map the stable code to Material `IconData`; Mobile consumes the API value and uses a safe fallback for legacy/unknown codes. Reuse existing Admin navigation, theme, search, status, pagination, and status-transition behavior.

**Tech Stack:** Spring Boot/JPA/MySQL, Flutter Web, Flutter Mobile, Material Icons, JUnit/Mockito, Flutter widget/unit tests.

---

### Task 1: Add failing Backend contract tests

**Files:** `backend/src/test/java/Travel_Planner/Travel_Planner/ItineraryCategoryServiceTest.java`

- Add tests for create with supported icon, update icon, reject unknown icon, null/default behavior, and both active/admin responses returning `iconCode` while preserving count.
- Run the focused test and confirm failure due to missing icon contract.

### Task 2: Implement Backend icon contract and migration

**Files:**
- Modify `backend/src/main/java/Travel_Planner/Travel_Planner/model/ItineraryCategory.java`
- Modify `backend/src/main/java/Travel_Planner/Travel_Planner/dto/request/SaveItineraryCategoryRequest.java`
- Modify `backend/src/main/java/Travel_Planner/Travel_Planner/dto/response/ItineraryCategoryResponse.java`
- Modify `backend/src/main/java/Travel_Planner/Travel_Planner/service/impl/ItineraryCategoryServiceImpl.java`
- Create a category icon-code enum/registry and an idempotent migration runner (plus migration SQL if consistent with the project deployment pattern).
- Make create/update reject unsupported codes; null legacy inputs resolve to `category`; response includes `iconCode`; existing rows receive a non-null supported default.
- Run Backend service tests and compile.

### Task 3: Add failing Mobile registry/model tests

**Files:**
- Create a Mobile category icon registry under `frontend/mobile/lib/features/itinerary/data/`
- Modify `frontend/mobile/lib/features/itinerary/data/models/itinerary_category.dart`
- Add tests under `frontend/mobile/test/` for supported codes, distinct mappings, null and unknown fallback, and legacy JSON parsing.

Run the focused test first to verify expected failures, then implement parser and resolver.

### Task 4: Wire Mobile category consumers

**Files:**
- Modify `frontend/mobile/lib/features/explore/presentation/screens/explore_screen.dart`
- Audit existing category display/filter consumers.
- Replace the hardcoded Explore icon with the shared registry; do not infer icons from names.
- Add/adjust widget coverage proving API `iconCode` is reflected in the Explore category card and retain category selection/filter behavior.

### Task 5: Add failing Web icon picker tests

**Files:**
- Create an icon-code catalog/picker widget in `frontend/web/lib/features/itinerary_categories/presentation/widgets/`
- Modify `frontend/web/lib/features/itinerary_categories/data/itinerary_category_admin_repository.dart`
- Modify `frontend/web/lib/features/itinerary_categories/presentation/screens/admin_itinerary_categories_screen.dart`
- Add Web widget/repository tests under `frontend/web/test/`.

Verify picker selection, preview, update/create payload, row icon, and error/loading/search/status behavior. Run tests RED before implementation.

### Task 6: Integrate the Web picker and align screen patterns

- Reuse Admin theme/components and avoid duplicate screen title if the shell/header already provides it.
- Add an icon column and a grouped visual picker with selected preview; no manual icon-code entry.
- Keep search, status filter, pagination, activation/deactivation, itinerary counts, replacement workflow, errors, and responsive overflow behavior.
- Save the chosen icon code through the current CRUD API and reload after success.
- Run focused Web tests and scoped analysis.

### Task 7: Full focused verification and docs

- Run Backend category tests/compile, Mobile model/widget tests/analyze, and Web category tests/analyze.
- Do not run database integration tests unless an isolated datasource is explicitly configured; do not modify production data.
- Append `docs/ai/09-development-log.md` and add a detailed Markdown report in `docs/ai/` with root cause, migration, API, UI/mobile changes, verification, and limitations.
- Run `git diff --check` on touched paths; do not commit, push, switch branches, reset, or overwrite unrelated changes.
