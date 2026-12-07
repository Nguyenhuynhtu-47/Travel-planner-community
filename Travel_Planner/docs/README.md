# Documentation Index

This is the main navigation page for Travel Planner documentation. **It is the only file permitted directly under `docs/`.** Before creating a document, inspect this index and the relevant folder, then place the file under the matching function. Raw data and generated technical artifacts belong in repository-level `artifacts/`, not in `docs/`.

## Documentation areas

| Folder | Purpose | Key entry points |
|---|---|---|
| [`ai/`](ai/) | Project-wide AI-agent rules, development workflow, and cumulative development log. | [`00-project-context.md`](ai/00-project-context.md), [`08-agent-workflow.md`](ai/08-agent-workflow.md), [`09-development-log.md`](ai/09-development-log.md) |
| [`project/`](project/) | Project status, scope, milestones, and coordination. | [`status-and-next-steps.md`](project/status-and-next-steps.md) |
| [`requirements/`](requirements/) | Functional requirements and product specifications. | [`Travel_Planner_Function_Specification.md`](requirements/Travel_Planner_Function_Specification.md) |
| [`analysis/`](analysis/) | Research, product discovery, assessments, and recommendations. | [`product-discovery/`](analysis/product-discovery/) |
| [`architecture/`](architecture/) | System and feature architecture, technical designs, and data-source decisions. | [`phase-3-administrative-area-design.md`](architecture/phase-3-administrative-area-design.md) |
| [`database/`](database/) | Database and JPA-only audits, schema procedures, snapshot provenance, and archive notes. | [`jpa/`](database/jpa/), [`jpa/reference-metadata.md`](database/jpa/reference-metadata.md), [`jpa/reference-metadata-v2.md`](database/jpa/reference-metadata-v2.md) |
| [`plans/`](plans/) | Plans, roadmaps, feature design, and implementation history merged from the former `plan/` and `plans/` folders. Existing topics and phase subfolders are retained. | [`authentication-enhances/`](plans/authentication-enhances/), [`notification/`](plans/notification/), [`realtime-messaging/`](plans/realtime-messaging/) |
| [`audit/`](audit/) | Cross-cutting audits, review findings, and quality investigations. | [`flutter-test-failure-analysis.md`](audit/flutter-test-failure-analysis.md) |
| [`verification/`](verification/) | Human-readable technical evidence, interpreted results, test reports, and acceptance documents organized by phase. Raw tabular data is stored outside this folder. | [`phase-3-1-2-4/`](verification/phase-3-1-2-4/), [`phase-6/`](verification/phase-6/) |
| [`reports/`](reports/) | Periodic reports, implementation summaries, and repository organization records. | [`weekly/`](reports/weekly/), [`implementation/`](reports/implementation/), [`organization/`](reports/organization/) |
| [`prompts/`](prompts/) | Reusable development and analysis prompts. | [`entity_generation.md`](prompts/entity_generation.md) |
| [`guides/`](guides/) | Practical local-development and administration guidance. | [`local-development-test-accounts.md`](guides/local-development-test-accounts.md) |

The canonical project API contract guidance remains in [`ai/03-api-contract.md`](ai/03-api-contract.md). Feature-specific API contracts are kept with their associated plan or verification package where that preserves context.

## Technical artifacts

Raw datasets, row-level verification exports, JPA metadata snapshots, archived SQL, and machine-generated files are kept at repository-level `artifacts/`:

- `artifacts/data/` — source or generated datasets.
- `artifacts/verification/` — raw CSV/JSON/TSV evidence, arranged by phase.
- `artifacts/database/reference-metadata/` — observed JPA schema snapshots. These are evidence, not canonical schema definitions or environment baselines.
- `artifacts/database/legacy-sql/` — archived SQL only; not automatically executable migrations.

See the [database artifact notes](database/jpa/) for provenance and limitations.

## Reorganization records

- [Per-file source-to-destination mapping](reports/organization/documentation-reorganization-mapping.md)
- [Reorganization completion report](reports/organization/reorganization-completion-report.md) (created when validation is complete)
