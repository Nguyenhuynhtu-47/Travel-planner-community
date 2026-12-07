# Archived manual schema SQL

These scripts were removed from `backend/src/main/resources/db/migration/` after source search found no application or test consumer. They are retained here only as historical/operational records and are not classpath resources or startup inputs. Do not execute them automatically.

| Script | Historical purpose | Current handling |
|---|---|---|
| `artifacts/database/legacy-sql/add_itinerary_category_icon_code.sql` | Adds Entity-mapped `itinerary_categories.icon_code` with a fallback for existing rows. | Treat any needed schema reconciliation as a separately approved DBA one-time action after inspecting the target; the application Entity is the schema definition. No environment was inspected or altered here. |
| `artifacts/database/legacy-sql/drop_admin_role_guard_table.sql` | Drops the legacy `admin_role_guard` object after all old backend versions are stopped. | Destructive legacy-object retirement remains blocked pending consumer/version/FK/data checks and DBA approval. Do not execute on any environment without that review. |

No script in this archive is executed by Spring Boot, Hibernate, Maven, or application startup.
