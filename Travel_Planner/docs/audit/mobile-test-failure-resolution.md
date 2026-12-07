# Mobile Flutter Test Failure Resolution

**Date:** 2026-12-07  
**Scope:** Flutter Mobile tests and the related test/source changes made during remediation.  
**Audit baseline:** [`flutter-test-failure-analysis.md`](flutter-test-failure-analysis.md)

## Outcome

| Run | Passed | Failed | Total | Result |
|---|---:|---:|---:|---|
| Before remediation (audit) | 583 | 69 | 652 | Failed |
| Final full suite | 652 | 0 | 652 | **Passed** |

Command run from `frontend/mobile`: `flutter test --reporter expanded` (exit code 0). The test count is unchanged; no tests were deleted, skipped, disabled, or excluded.

## Resolved causes

| Failure cluster | Root cause / evidence | Resolution | Priority / impact |
|---|---|---|---|
| Feed post layout overflow | `FeedPostItem` was rendered without the intended card margin in the profile/feed wrapper, causing the constrained test viewport to report a bottom `RenderFlex` overflow. | Added the same horizontal/vertical card margin through the compatibility `PostCardWidget` wrapper. Kept overflow/layout checks active. | P1 — genuine layout defect affecting feed/profile rendering. |
| Chat header overflow | Long handle/status content could exceed the header row's horizontal constraints (the audit reproduced an approximately 14px overflow). | Constrained the flexible status/handle text in `chat_screen.dart`; retained the header content and its ellipsis behavior. | P1 — genuine responsive-layout defect. |
| Saved places inferred from activity locations | The itinerary detail screen used activity-linked places as fallback even after the saved-place endpoint returned an authoritative empty result. | Added a loaded-state marker to the detail notifier; after success (including empty response) or failure, the endpoint state is authoritative. Activity relationships are no longer conflated with saved-place membership. | P1 — genuine state/data presentation defect. |
| Itinerary/detail UI assumptions | Tests expected day sections and actions in the wrong tab or as inline controls. The current screen places days under **Hoạt động**, and owner edit/delete/clone actions in the AppBar options sheet; activity saved-place actions are in the activity options sheet. | Reworked tests to navigate the actual tabs and action sheets, preserving checks for owner/viewer access, visible actions, and API effects. Corrected exact current icons and localized labels. | P1/P2 — contract-based test corrections; business behavior remains tested. |
| Saved-place, community, profile, and post assertions | Assertions assumed singleton labels/count widgets or old fallback copy. Current UI includes repeated labels and contextual engagement summaries such as `2 bình luận` and `1 bình luận • 5 lượt chia sẻ`; the share action is a separate `Chia sẻ` control. | Used semantic/contextual finders and the current localized summary/action; retained checks for count values and callbacks. The profile-handle test now verifies the normalized repository payload (`@danh.travel2` → `danh.travel2`) after successful save. | P2 — corrected stale finders/copy without dropping behavior assertions. |
| Messaging confirmation tests | Tests searched for a `TextButton` confirmation although `AppDialog` renders the confirm action as a `FilledButton`. | Updated the finder to target the actual confirmation control; continued to assert no block before confirmation and one block afterward. | P2 — test implementation mismatch; block flow remains covered. |
| Collection and itinerary-list notifications | Existing UI update test explicitly specifies a notification affordance and navigation on the itinerary list; collection AppBar test also expected the notification icon, but both screens lacked it. | Added the existing `NotificationBellButton` and navigation to `NotificationsScreen` to both AppBars, matching the app's established Explore-screen pattern. Avatar/profile navigation remains intact. | P1 — implemented the explicit UI behavior instead of weakening the tests. |
| Initial saved/favorited detail actions | Tests inspected icon color while the cover header was expanded; overlay icons deliberately render white and the active-state pink tint is used after collapse. The former amber/red expectations did not match the shared `AppHeaderIconButton` contract. | Tests now collapse the header before asserting the filled action icons use the active pink tint (`#FA3E62`) and retain the state tooltips (`Bỏ lưu` / `Bỏ yêu thích`). | P2 — corrected the test setup to verify the intended active visual state, not only presence/copy. |

## Files changed

**Application source**
- `frontend/mobile/lib/features/messaging/presentation/screens/chat_screen.dart` — constrained header layout.
- `frontend/mobile/lib/features/social/presentation/widgets/post_card_widget.dart` — feed-card margin.
- `frontend/mobile/lib/features/itinerary/presentation/itinerary_detail_notifier.dart` and `frontend/mobile/lib/features/itinerary/presentation/screens/itinerary_detail_screen.dart` — authoritative saved-place loaded state.
- `frontend/mobile/lib/features/collection/presentation/screens/collection_screen.dart` and `frontend/mobile/lib/features/itinerary/presentation/screens/my_itineraries_screen.dart` — notification bell and route.

**Tests**
- Updated contract/finder/fixture coverage in activity detail, bottom navigation, collection, itinerary overview/detail/clone/day management/edit-delete/list, location picker, messaging, profile handle, post share count, social UI sync, community feed, profile layout/scroll, splash, and mobile UI update tests.
- Test assertions remain meaningful: navigation, action availability, ownership, API call effects, values, and overflow behavior are still checked.

## Verification

- Focused collection + mobile UI update tests: **13/13 passed**.
- Focused inbox block-flow tests: **2/2 passed**.
- Focused profile handle tests after the final assertion correction: **7/7 passed**.
- Final complete Mobile run: **652/652 passed**.
- `flutter analyze` from `frontend/mobile`: **No issues found!**
- No backend, database, API server, runtime configuration, credentials, or dependency changes were made. CARTO tile HTTP 400 output was not addressed by changing runtime configuration; it was not the cause of the Mobile test failures.
