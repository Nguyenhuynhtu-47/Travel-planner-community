# Test quality audit — 2026-12-10

## Method and confidence

Every current test/helper/resource/script in the inventoried roots was scanned for declarations, dependencies, assertion calls, invocation targets, guards and naming. Every case is mapped below/in the change plan. Automated indicators are review leads, not proof of correctness. Direct semantic findings below are distinguished from cases needing deeper review. No claim that every business oracle has been manually proven is made.

## Confirmed findings

| Priority | Evidence | Finding and disposition |
|---|---|---|
| P1 | ManualSmtpSmokeTest.sendSmokeEmail | Missing credentials returns normally: false pass. Direct JavaMailSenderImpl bypasses app.mail.enabled. Plan explicit opt-in, JUnit assumption/skip and disposable SMTP; no live credential use. |
| P1 | EntityMappingInventoryContractTest.stringEnumsAndSharedCompositeIdentifiersRemainExplicit | Runtime failure 30 vs 28; source counts @MapsId 7 / @EmbeddedId 3. Replace obsolete count oracle while preserving STRING and relationships. |
| P1 | SchemaModeConfigurationTest.ordinaryProfilesValidateRatherThanUpdateOrCreateSchema | Literal oracle disagrees with supported placeholder and bootstrap guard. Test resolved default, prod/test and opt-in prohibition boundaries. |
| P1 | TravelPlannerApplicationTests.contextLoads; pom Failsafe includes | Excluded default by mysql tag and missed Failsafe singular *Test.java include. Preserve smoke coverage; plan IT naming/discovery adjustment. |
| P2 | ActivityCommentPreservationTest | Service soft-delete and never-delete repository checks are useful. Local comment is never persisted or given to SUT: checking its unchanged fields cannot prove DB retention/visibility. Keep unit checks, add/extend disposable database test. |
| P2 | AdminLockServiceTest completionReleases helper | Two tests have no inline assertion but helper checks acquire/release/transaction binding. KEEP: do not flag as empty or delete. |
| P2 | MessagingStorageRefactorTest | Useful ContentObject preview/redaction/recipient/no-cascade regressions plus offline Hibernate integration; name and mixed layers need cleanup. Native SQL, persisted FKs and real concurrency not established by HQL translation. |
| P2 | NotificationStorageRefactorTest | Useful SYSTEM DTO compatibility, large IDs, composite PK, HQL and derived paths. Keep as contract metadata in unit/integration groups. Exact column counts are schema snapshots, not notification delivery verification. |
| P2 | phase_6a_e2e_integration_test.dart; login_flow_integration_test.dart | testWidgets with substituted auth/repositories/transports: widget tests, not deployed-system E2E. Rename by selected component/flow. |
| P2 | admin_moderation_test.dart vs admin_moderation_phase3_test.dart | Legacy 3-tab moderation widget and current separate shell tabs can both pass against their own components. Relevance of old entry point needs route/reachability review; no deletion justified yet. |

## Duplication and obsolete tests

No REMOVE/MERGE is authorized by this audit. Similar names (CRUD/API, old/new dashboard, contract/entity tests) do not establish equivalent assertions, setup or security scope. Exact body hashes are inspected for candidates, but helper delegation and different fixtures prevent blanket conclusions. Failed/stale or Docker-blocked tests retain useful requirements. No test is obsolete solely because its name says Phase/refactor.

## Assertion and execution risks

Per-case assertion_summary, invoked_methods, boundary_security_signals and issues are in inventory. Clock calls in fixtures are risk indicators only: LocalDateTime.now assigned once does not itself prove flakiness. Async schedules, transaction after-commit callbacks and Thread.sleep require targeted clock/executor review. Mocked repositories prove service decisions, not FK constraints, transaction rollback or MySQL row locks. MockClient tests prove frontend requests/rendering, not server authorization. Regex cannot prove absence of a transitive assertion or detect every SUT-mocking/same-oracle error; those cases remain NEEDS_REVIEW.

## Business coverage and remaining verification

| Existing module | Current evidence | Next risk-based verification (not new business rules) |
|---|---|---|
| Auth/RBAC | AuthControllerTest, JwtTokenProviderTest, AuthSecurityUnitTest, EmailVerificationConcurrencyTest, PasswordResetConcurrencyTest | P1: rerun existing MySQL OTP/session/token-version, wrong-role and ownership tests; boundary expiry/cooldown with deterministic clocks. |
| User/profile/social | PublicUserServiceTest, FriendshipPrivacyServiceTest, UserHandleDatabasePersistenceTest, MessageRequestServiceTest | P1: friend acceptance reopens declined chat, blocked pairs remain denied; rejected friendship resend and per-installation account switching. |
| Places/admin areas | TomTomPlacesProviderTest, OpenRouteServiceRoutingProviderTest, LocationSearchAndFilteringTest, AdministrativeAreaRepositoryTest | P2: provider errors/malformed coordinates/quota with mocks; disposable deduplication and administrative parent consistency. |
| Itinerary/day/activity | ItineraryCrudTest, ActivityCommentPreservationTest, CloneConcurrencyAndRollbackTest, activity_visit_tracking_test.dart | P1: persisted soft-delete hierarchy/comment visibility and active ordering under concurrent edits; owner-only visited vs public rendering; cost sum after add/edit/delete, zero/default boundaries and clone independence. |
| Categories/favorites/ratings | ItineraryCategoryServiceTest, FavoriteControllerTest, SavedItineraryControllerTest, RatingBlockAccessTest | P2: inactive categories, idempotent add/remove and counters with rollback; private/deleted/blocked resources. |
| Posts/comments/replies/media | CommunityPostServiceTest, CommentThreadServiceTest, PostServiceJpaIntegrationTest, MediaCleanupTransactionTest | P1: persisted ContentObject target/root/parent consistency, unauthorized cross-object replies and hidden/deleted ancestors; asset cleanup rollback/FK retention. |
| Reports/moderation/admin/audit | AdminCommunityControllerTest, AdminUserConcurrencyIntegrationTest, AuditLogRepositoryTest | P1: actor loses role while waiting for mutex, reason validation, atomic moderation/audit/notification and forbidden access. Existing tests blocked on Docker. |
| Messaging/read/share | MessagingShareTest, MessagingStorageDatabaseTest, MessageRequestServiceTest | P1: unique canonical conversation pair concurrent creation, monotonic read cursor, shares redact current hidden/private content, share idempotency and transaction rollback on real MySQL. |
| Notifications/admin announcements | NotificationServiceImplTest, SocialNotificationServiceImplTest, NotificationDatabaseIntegrationTest, AdminAnnouncementPushTest | P1: notification actor membership/read-all race and UTC-day like grouping on MySQL; announcement cancellation/expiry/future users/scoped receipts. B+ comment fallback is individual notifications: do not invent grouped-comment expectations. |
| Device tokens/push | DeviceTokenServiceImplTest, FirebaseFcmMessageSenderTest, NotificationPushListenerTest | P1: stale invalid-token response must not disable refreshed registration; bounded queues, recipient isolation, cancellation/retries via mocks. Native Android lifecycle/tap/permission must be separately approved for manual device checks. |
| Flutter UI/sync | Host unit/widget suites and global_auto_refresh_integration_test.dart | P2: retain loading/error/empty/optimistic rollback/navigation/keyboard tests; add route-specific regressions only when absent after reviewing existing cases. Fake widgets are not browser/device E2E. |

## Source/document discrepancies

The functional specification still marks some implemented auth/social features “Cần xác nhận”; implementation and concrete API/refactor contracts take priority for present-state audit. Testing guidance says ordinary schema update prohibited while README/current guard permit explicit local bootstrap: keep safety invariant and document this conflict, do not change business rules. Historical plan Phase labels and database reference snapshots are not evidence of current runtime schema. See logs/source-evidence.json for exact source/doc paths and excerpts.

## Phase/generic naming candidates

| File | Relevant groups / declarations | Proposed component naming |
|---|---|---|
| backend/src/test/java/Travel_Planner/Travel_Planner/DataSeederTest.java | testCaseA_sameNameDifferentAddressAt30Meters_neverMerged; testCaseB_andCaseF_multipleProvidersForSamePlace_preserved; testCaseC_andCaseD_proximityFallbackUnderAndOver50Meters; testCaseE_repeatedSeedingPreservesExactMappingCount | DataSeederIT.java |
| backend/src/test/java/Travel_Planner/Travel_Planner/DestinationConsolidationMigrationRunnerTest.java | legacyContractPhaseIsNeverPerformedByTheApplication | DestinationConsolidationMigrationRunnerTest.java |
| backend/src/test/java/Travel_Planner/Travel_Planner/MessagingShareTest.java | test1_sharePublicItinerary_success; test2_sharePrivateItinerary_byOwner_success_andGrantCreated; test3_shareValidPost_success; test4_shareNonExistentContent_throws404; test5_nonOwnerSharePrivateItinerary_throws403; test6_recipientBlocked_failsItemWithoutFailingBatch; test7_batchMixedRecipients_partialSuccess; test8_batchExceedingTenRecipients_throws400; test9_revokeAccessGrant_byOwner_success; test10_readPrivateItineraryAfterGrantRevoked_throws404; test11_clonePrivateItinerary_whenGrantActive_success; test12_clonePrivateItinerary_whenGrantRevoked_throws403; test13_nonOwnerWithGrant_updateOrDeleteItinerary_throws403; test14_legacyTextMessage_sentAndReadNormally; test15_realtimeEventPublished_withCorrectPayload; test16_monotonicSequenceNumbers_andUnreadTracking; test17_concurrentShare_idempotentGrantActivation; test18_shareDeletedOrHiddenPost_throwsError; test19_sharePostToOneRecipient_incrementsShareCountByOne; test20_sharePostToMultipleRecipients_incrementsShareCountByOnlyOne; test21_sharePostPartialSuccess_incrementsShareCountByOne; test22_sharePostAllRecipientsFail_neverIncrementsShareCount; test23_retryAfterPartialSuccess_doesNotDoubleCount; test24_shareItinerary_neverTouchesPostShareCount | MessagingShareTest.java |
| backend/src/test/java/Travel_Planner/Travel_Planner/MessagingStorageRefactorTest.java | derivesRecipientInBothDirectionsAndRejectsForeignRequester; repeatedSharesResolveCurrentPreviewOncePerContentAndKeepBusinessId; revokedHiddenOrPrivateContentReturnsNoSensitivePreviewOrNavigationId; itineraryPreviewUsesCurrentTitleAndOriginalItineraryId; textDoesNotLoadOrCreateAnyContent; validatesExistingShareObjectWithoutCascadingPersistenceOrDeletion; hibernateCompilesMappingsAndMessagingQueriesWithoutOpeningADatabase | MessagingContentObjectContractTest.java |
| backend/src/test/java/Travel_Planner/Travel_Planner/NotificationStorageRefactorTest.java | preservesPublicAdminContractWithOnlyOnePersistedType; compilesFortyNineColumnsCompositeKeyAndAllNotificationQueriesWithoutDatabase | NotificationStorageContractTest.java |
| backend/src/test/java/Travel_Planner/Travel_Planner/TravelPlannerApplicationTests.java | contextLoads | TravelPlannerApplicationIT.java |
| frontend/mobile/test/activity_location_model_test.dart | Phase 1 - Activity Location Data Models | activity_location_model_test.dart |
| frontend/mobile/test/email_verification_test.dart | Email Verification Mobile Tests (Phase 1) | email_verification_test.dart |
| frontend/mobile/test/features/itinerary/day_picker_test.dart | Phase 6A.2 - DayPickerBottomSheet Widget Tests; Phase 6A.2 - ItineraryPickerBottomSheet Schedule Mode Tests; Phase 6A.2 - LocationPickerSheet Schedule as Activity Integration; Phase 6A.2 - ActivityFormBottomSheet Location Prefill Tests | day_picker_test.dart |
| frontend/mobile/test/features/itinerary/itinerary_picker_test.dart | Phase 6A.1 - LocationSearchResult Type Classification Helpers; Phase 6A.1 - ItineraryPickerBottomSheet Widget Tests; Phase 6A.1 - LocationPickerSheet Save Place Actions Integration | itinerary_picker_test.dart |
| frontend/mobile/test/features/itinerary/location_activity_mapper_test.dart | Phase 6A.2 - LocationActivityMapper Unit Tests | location_activity_mapper_test.dart |
| frontend/mobile/test/features/itinerary/phase_6a_e2e_integration_test.dart | Phase 6A.3 - E2E Integration: Flow A (Save Place to Itinerary); Phase 6A.3 - E2E Integration: Flow B (Schedule as Activity); Phase 6A.3 - E2E Integration: LocationPickerSheet Integration & Lifecycle; Phase 6A.3 - E2E Integration: Coexistence and Independence | itinerary_place_selection_test.dart |
| frontend/mobile/test/features/messaging/messaging_share_phase2_test.dart | Phase 2: In-App Content Sharing via Messaging Model & Integration Tests | message_share_contract_test.dart |
| frontend/mobile/test/features/social/community_feed_test.dart | Phase 6B - PostModel serialization; Phase 6B - CommunityFeedNotifier; Phase 6B - PostCardWidget; Phase 6B - ReportPostDialog; Phase 6B - CommunityFeedScreen; Phase 6B - PostCommentsSheet; Phase 6B - CreatePostScreen | community_feed_test.dart |
| frontend/mobile/test/features/social/post_share_count_test.dart | Post Share Count & UI Tests | post_share_count_test.dart |
| frontend/mobile/test/google_sign_in_test.dart | Google Sign-In Mobile Tests (Phase 3) | google_sign_in_test.dart |
| frontend/mobile/test/itinerary_clone_test.dart | Phase 5 - Itinerary Clone Model & Serialization Tests; Phase 5 - ItineraryCrudRepository.cloneItinerary Tests; Phase 5 - ItineraryDetailScreen Clone UI Widget Tests | itinerary_clone_test.dart |
| frontend/mobile/test/itinerary_map_test.dart | Phase 5 - ItineraryMapHelper Coordinate Validation Tests; Phase 5 - Marker Generation & Sequence Logic Tests; Phase 5 - Missing-Coordinate Calculation Tests; Phase 5 - ItineraryMapPreviewCard Widget Tests; Phase 5 - ItineraryMapScreen Full-Screen Widget Tests; Phase 5 - ItineraryDetailScreen Map Integration Tests | itinerary_map_test.dart |
| frontend/mobile/test/itinerary_route_test.dart | Phase 6 - Route Models Tests; Phase 6 - NavigationLauncherHelper Deep Links Tests; Phase 6 - RouteRepository Tests; Phase 6 - ItineraryMapScreen Route Widget Tests; Multi-Day Route Visualization Across All Days Tests | itinerary_route_test.dart |
| frontend/mobile/test/itinerary_saved_places_test.dart | Phase 4 - Itinerary-Scoped Saved Places Models | itinerary_saved_places_test.dart |
| frontend/mobile/test/location_picker_test.dart | Phase 4 - CustomLocationResult Model; Phase 4 - LocationPickerSheet Widget Tests; Phase 4 - ActivityFormBottomSheet Location Integration Tests; Phase 4 - ActivityTimelineItem Custom Location Display; Phase 4 - Location Result Types | location_picker_test.dart |
| frontend/mobile/test/map_smoke_test.dart | Phase 0 - Map Constants Verification; Phase 0 - Tile Provider Configuration Separation & Attribution Metadata; Phase 0 - Camera Centering Priority Hierarchy; Phase 0 - Mandatory Map Attribution Safety; Phase 0 - Non-Blocking Behavior & Extensibility | map_smoke_test.dart |
| frontend/mobile/test/map_view_test.dart | Phase 3 - AppMapView Widget Rendering & Camera Configuration; Phase 3 - AppMapView Layer Composition & Overlays; Phase 3 - Mandatory Attribution Compliance; Phase 3 - MapMarkerBuilder Unit & Widget Tests; Phase 3 - Lifecycle, Memory Safety & Layout Constraints | map_view_test.dart |
| frontend/mobile/test/mobile_ui_updates_test.dart | Requirement 1 & 2: Avatar & Notification on AppBars; Requirement 3: Profile Update Avatar Position; Requirement 4: Hide Save and Favorite Icons on Own Itineraries | profile_navigation_and_itinerary_actions_test.dart |
| frontend/mobile/test/password_reset_test.dart | Password Reset & Change Password Mobile Tests (Phase 2 & 3-Step Refactor) | password_reset_test.dart |
| frontend/mobile/test/widget_test.dart | LoginScreen renders logo, fields and action buttons | login_screen_test.dart |
| frontend/web/test/admin_admin_areas_phase4_test.dart | Phase 4 Administrative Areas (IDs 5.6 - 5.9) | admin_administrative_areas_screen_test.dart |
| frontend/web/test/admin_audit_logs_phase5_test.dart | Phase 5 Audit Logs UI Tests | admin_audit_logs_screen_test.dart |
| frontend/web/test/admin_dashboard_phase2_test.dart | Admin Dashboard Phase 2 – Operational Workspaces & Real Data Tests; Admin Shell Responsive Viewport Tests | admin_dashboard_screen_test.dart |
| frontend/web/test/admin_dashboard_v2_test.dart | Phase 7 Dashboard v2 Tests (IDs 7.7 - 7.8) | admin_dashboard_summary_analytics_test.dart |
| frontend/web/test/admin_itineraries_phase3_test.dart | Phase 3 Admin Itineraries Screen & Dialogs Tests | admin_itineraries_screen_test.dart |
| frontend/web/test/admin_media_phase4_test.dart | AdminMediaScreen Phase 4 Enterprise Tests | admin_media_screen_test.dart |
| frontend/web/test/admin_moderation_phase3_test.dart | AdminPostsScreen Phase 3 Enterprise Tests; AdminReportsScreen Phase 3 Enterprise Tests; Independent Navigation & Route Mapping Tests | admin_posts_and_reports_screen_test.dart |
| frontend/web/test/admin_moderation_test.dart | Phase 6B.5 - Moderation Models Serialization; Phase 6B.5 - ModerationRepository API Client Tests; Phase 6B.5 - AdminModerationScreen Widget Tests | admin_moderation_test.dart |
| frontend/web/test/admin_phase6_final_consistency_test.dart | Admin Design System Phase 6 – Final Consistency & Remaining Pages Tests | admin_shell_and_account_layout_test.dart |
| frontend/web/test/admin_places_phase5_test.dart | AdminPlacesScreen Phase 5 Enterprise Tests | admin_places_screen_test.dart |
| frontend/web/test/admin_refinement_visual_verification_test.dart | Admin UI Refinement & Overflow Verification Suite | admin_refinement_visual_verification_test.dart |
| frontend/web/test/admin_settings_phase6_test.dart | Phase 6 System Settings UI Tests (IDs 7.4 - 7.6) | admin_settings_screen_test.dart |
| frontend/web/test/admin_users_phase2_test.dart | Phase 2 Admin Users Screen & Dialogs Tests | admin_users_screen_test.dart |
| frontend/web/test/login_flow_integration_test.dart | 1. Empty submission shows validation errors; 2. Invalid credentials show error SnackBar without crash; 3. ADMIN login transitions to AdminShell with active sidebar; 4. Non-ADMIN user is rejected with permission error and remains unauthenticated; 5. Session restore on app launch preserves authenticated ADMIN state | login_flow_integration_test.dart |
| frontend/web/test/widget_test.dart | Web LoginScreen renders portal title, inputs and buttons; Web LoginScreen renders 45:55 wave split desktop layout without overflow; Web LoginScreen renders vertical wave header layout cleanly on narrow viewports | login_screen_test.dart |

## Exact body duplication review

Three pairs have identical normalized bodies: Mobile/Web ApiClient instance 401 callback, global 401 fallback callback, and empty/null map-key handling (see inventory exact_body_duplicate_candidates). They import separate application implementations and protect both clients. KEEP in each app; MERGE would lose independent implementation coverage unless a shared production library is introduced, which is outside this audit. No within-application exact body duplicate was identified.
