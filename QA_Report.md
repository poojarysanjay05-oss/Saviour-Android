# Saviour Android — QA Report
**Role:** Senior QA Engineer  
**Date:** July 2, 2026  
**Scope:** Full pre-release review — functionality, UI/UX, accessibility, performance, security, copy  
**Severity legend:** 🔴 Critical · 🟠 High · 🟡 Medium · 🟢 Low

---

## Part 1 — Functional Bugs

---

### 🔴 CRIT-001 — SMS Review Queue Lost on App Kill

**Description:** `SmsExpenseDraft` objects live exclusively in `SaviourApplication._smsReviewFlow` (a `MutableStateFlow<List>`). They are never persisted to disk. If the user receives an SMS, backgrounds the app, and Android kills the process before they open the review screen, all pending drafts are silently dropped.

**Steps to Reproduce:**
1. Enable SMS detection.
2. Trigger a transaction SMS.
3. Background the app for several minutes until Android reclaims memory.
4. Re-open the app.

**Expected:** Review card awaiting user action.  
**Actual:** Review queue is empty; the expense is never recorded.

**Suggested Fix:** Persist `SmsExpenseDraft` to SharedPreferences or Room when enqueued; remove on accept/skip/dismiss.

---

### 🔴 CRIT-002 — SMS Deduplication Hash Has Collision Risk

**File:** `SMSReceiver.kt` — `markProcessedOrDuplicate()`

**Description:** The SMS fingerprint is `"${body.length}:${body.hashCode()}"`. Java `String.hashCode()` is a 32-bit integer and can collide. Two different SMSes from different banks that happen to share the same length and hash value will be treated as duplicates, and the second will silently be dropped.

**Suggested Fix:** Use SHA-256 of the full body (hex-encoded) as the fingerprint, or at minimum include the sender address in the fingerprint.

---

### 🟠 HIGH-001 — TransactionsScreen Does Not Recompute Filtered List on Edit

**File:** `TransactionsScreen.kt`

```kotlin
val filteredExpenses = remember(store.expenses.size, period) { ... }
```

**Description:** The `remember` key is `store.expenses.size`. Updating an existing expense (title, amount, category, date) does not change the list size, so the filtered + grouped display is stale until the user changes the period filter or re-navigates.

**Steps to Reproduce:**
1. Open Transactions → Today filter.
2. Tap an expense → Edit amount → Save.
3. The card still shows the old amount until you tap another filter segment.

**Expected:** List refreshes immediately on update.  
**Suggested Fix:** Key the `remember` on a content-sensitive signal, e.g. `store.expenses.sumOf { it.createdAtEpochMs }` or use `derivedStateOf` / collect the list directly.

---

### 🟠 HIGH-002 — Date Picker Precision Mismatch Causes Spurious "Has Changes"

**File:** `EditExpenseSheet.kt`

**Description:** `selectedDate` is initialised from `Date(expense.createdAtEpochMs)` (preserves the original time-of-day). If the user opens the date picker, it shows the correct calendar day but selects it at UTC midnight. Confirming the same day writes a different epoch (midnight UTC vs. the original time), making `selectedDate.time != expense.createdAtEpochMs` true. The Save button lights up and—if tapped—silently overwrites the original timestamp, shifting the expense to a different time on the same day and potentially a different day for timezones east of UTC.

**Suggested Fix:** When saving, preserve the original time components (hour, minute, second) and only update the date part.

---

### 🟠 HIGH-003 — Swipe-Delete on TransactionsScreen Has No Confirmation

**File:** `TransactionsScreen.kt` — `SwipeableTransactionCard`

**Description:** Swiping left to reveal the delete (red circle) button and tapping it calls `store.removeExpense(expense)` directly with no confirmation dialog. The edit action opens `EditExpenseSheet` inside a bottom sheet (reversible), but delete is irreversible.

**Suggested Fix:** Show an `AlertDialog` identical to the one in `EditExpenseSheet` before deleting.

---

### 🟠 HIGH-004 — BudgetEditSheet Opens as Nested ModalBottomSheet

**File:** `BudgetSettingsScreen.kt`

**Description:** `BudgetSettingsScreen` is itself already shown inside a `SaviourBottomSheet`. When `editingCategory != null`, it opens another `SaviourBottomSheet` (wrapping a `ModalBottomSheet`) on top of the existing one. Android's `ModalBottomSheet` implementation can produce z-ordering glitches, back-gesture conflicts, and state loss when sheets are nested. On some devices the inner sheet renders behind the outer sheet's scrim.

**Suggested Fix:** Pass the editing state up to `MainActivity` and open the budget edit sheet at the top level (alongside, not inside, the budget list sheet).

---

### 🟡 MED-001 — Voice Overlay Hardcodes Gold/Orange Theme Regardless of Active Theme

**File:** `VoiceOverlay.kt`

**Description:** The drifting orbs and transcript text are hard-coded to gold/orange regardless of the active `AppTheme`. In Gen Z (blue) or Light (white) themes, the overlay looks out of place and contradicts the design language.

**Suggested Fix:** Use `LocalSaviourColors.current` / `LocalAppTheme.current` to derive orb colours and accent text at runtime.

---

### 🟡 MED-002 — Empty `EmptyState` Composable Referenced but Not Verified

**File:** `TransactionsScreen.kt`

**Description:** `EmptyState(onNavigateToChat)` is called in the branch `filteredExpenses.isEmpty()`, but the composable definition is not visible in the file (may be in a separate utilities file). If it is missing, this is a compile-time crash; if it exists but shows the wrong copy for the "This Month" or "Today" filters, it creates confusing UX.

**Suggested Fix:** Verify `EmptyState` exists and passes filter context so the message can be "No transactions today" vs. "No transactions yet."

---

### 🟡 MED-003 — `retryFailedSyncs()` Is Never Called Automatically

**File:** `ExpenseStore.kt`

**Description:** `retryFailedSyncs()` exists but there is no timer, `WorkManager` job, or connectivity-change listener that triggers it. Expenses that fail to sync (e.g., during offline use) accumulate in `ExpenseSyncStatus.failed` forever unless the user explicitly triggers a retry — which the UI does not expose.

**Suggested Fix:** Register a `ConnectivityManager` callback or a periodic `WorkManager` task to call `retryFailedSyncs()` when the network comes back online.

---

### 🟡 MED-004 — ChatMessage Expense Attachment `expenseId` Linkage Not Wired

**File:** `Expense.kt` — `ChatMessage.Attachment`

**Description:** `ChatMessage.Attachment` carries `expenseId: String?` described as "links bubble → Expense for edit/delete." No corresponding tap handler in `ChatHomeScreen.kt` appears to use this field to open `EditExpenseSheet`. The UI feature is described but not implemented.

**Suggested Fix:** Implement a tap handler on chat bubbles with `attachment.kind == Kind.expense` to open the edit sheet for that expense.

---

### 🟡 MED-005 — SMS Receiver Runs Inside 10-Second Async Budget With Gemini Call

**File:** `SMSReceiver.kt`

**Description:** The receiver uses `goAsync()` which gives a 10-second processing window. If `SmsParser.parse()` takes the Gemini enrichment path on a slow network, the `goAsync` result can expire before `pending.finish()` is called, causing the OS to kill the processing silently. No error is surfaced to the user.

**Suggested Fix:** Add a hard timeout (e.g., `withTimeout(9_000L)`) around the `SmsParser.parse()` call that falls back to regex-only results on expiry.

---

### 🟢 LOW-001 — `parsedAmount == null` Branch in `hasChanges` Is Dead Code

**File:** `EditExpenseSheet.kt`

```kotlin
val isValid = title.isNotBlank() && parsedAmount != null && parsedAmount.signum() > 0
val hasChanges = title.trim() != expense.title.trim() ||
    parsedAmount == null ||   // ← dead branch
    ...
val canSave = isValid && hasChanges
```

Because `canSave = isValid && hasChanges`, and `isValid` requires `parsedAmount != null`, the `parsedAmount == null` arm of `hasChanges` can never make `canSave = true`. It is harmless but confusing.

---

### 🟢 LOW-002 — `SmsParser` Locale Hard-Coded to `en_IN`

**File:** `SmsReviewScreen.kt` — `formatAmount()`

```kotlin
val fmt = NumberFormat.getNumberInstance(Locale("en", "IN"))
```

If the user's device locale is set to anything other than `en_IN`, amounts are still formatted in Indian numbering (lakhs, crores). This is intentional for an India-focused app, but it should be documented and ideally respect a user-level currency preference.

---

## Part 2 — UI Inconsistencies

---

### 🟠 HIGH-005 — ReceiptPreviewCard (Add/Edit) Is Always White Metallic — Not Theme-Aware

**Files:** `AddExpenseScreen.kt`, `EditExpenseSheet.kt` — `ReceiptPreviewCard`

**Description:** The receipt preview card always renders as a white metallic gradient with dark text. In the Gen Z theme (blue background), the white card stands out and looks fine. In the Classic theme (near-black background), the receipt is a harsh white block that breaks the premium dark aesthetic. The card does not adapt to any theme.

**Suggested Fix:** In Classic and Gen Z themes, apply a dark (charcoal) receipt body with white text, matching the SMS review card's behaviour. Only the Light theme should show the white receipt.

---

### 🟠 HIGH-006 — BudgetEditSheet Save Button Has Hardcoded `Color.Black` Text

**File:** `BudgetSettingsScreen.kt`

```kotlin
Text("Save", color = Color.Black, ...)
```

**Description:** The Save button text is always black. When the `SaviourColors.Accent` button background is a dark colour (e.g., in Classic theme where Accent can be near-dark-gold), black text may have insufficient contrast. Use `SaviourColors.onAccent` for guaranteed contrast.

---

### 🟡 MED-006 — LoginScreen "S" Logo Circle Has Hardcoded `Color.Black` Text

**File:** `LoginScreen.kt`

```kotlin
Text("S", color = Color.Black, fontWeight = FontWeight.Bold)
```

**Description:** The "S" logo text is always black. If `SaviourColors.Accent` becomes a dark colour in a future theme, the text will be invisible.

**Suggested Fix:** Use `SaviourColors.onAccent` or `Color.White` (explicitly intentional).

---

### 🟡 MED-007 — Category Selector in EditExpenseSheet Clips at Screen Edge

**File:** `EditExpenseSheet.kt`

**Description:** The category row uses `horizontalScroll` with `Arrangement.spacedBy(8.dp)` but no `contentPadding`. The first and last chips are flush against the edge and get clipped by the parent `padding(start = 20.dp, end = 20.dp)`. The scroll indicator is also invisible, so users may not know there are more categories off-screen.

**Suggested Fix:** Add `contentPadding = PaddingValues(horizontal = 20.dp)` and negative outer padding, or use `LazyRow` with content padding.

---

### 🟡 MED-008 — Swipe Indicators ("ADD" / "SKIP") Overlap Card Content on Short Screens

**File:** `SmsReviewScreen.kt`

**Description:** The ADD and SKIP stamp overlays are positioned at `padding(start = 20.dp, top = 24.dp)` from the card's top. On small-screen devices (< 5.5"), the receipt card header is tall (200 dp) and the stamps may overlap the category icon circle that overhangs the header/body seam.

**Suggested Fix:** Move the stamps below the header, or use `Alignment.TopCenter` with sufficient top offset from the card's bounding box.

---

### 🟡 MED-009 — Lottie Success Animation Circle Is Always Green — Not Theme-Aware

**File:** `SmsReviewScreen.kt` — `SmsReviewSuccessScreen`

**Description:** The success state renders a hardcoded `Color(0xFF3DC86A)` green circle regardless of theme. In Gen Z (blue) theme, this green is jarring and inconsistent.

**Suggested Fix:** Use `SaviourColors.Accent` or a semantically appropriate "success" colour per theme.

---

### 🟢 LOW-003 — Period Toggle Uses `FontWeight.Bold` for Selected State Only

**File:** `TransactionsScreen.kt`

**Description:** The period toggle switches `FontWeight.Bold` ↔ `FontWeight.Medium` when a segment is selected, causing the pill container to resize slightly (different text widths) and creating layout jitter during the animated colour transition.

**Suggested Fix:** Use a fixed `FontWeight.Medium` for both states and convey selection via colour alone, or use `FontWeight.Bold` for both to prevent layout shift.

---

### 🟢 LOW-004 — `TransactionCard` Time Format Is Verbose

**File:** `TransactionsScreen.kt`

```kotlin
SimpleDateFormat("d MMMM yyyy 'at' h:mm a", Locale.getDefault())
```

**Description:** The full date + time string ("16 June 2026 at 2:30 PM") is shown in the transaction card below the category name in an 11 sp font. Since transactions are already grouped by date, showing the full date again is redundant. The "at h:mm a" portion is useful, but the "d MMMM yyyy" prefix is repetitive.

**Suggested Fix:** In the grouped list, show only the time ("2:30 PM") since the date header immediately above provides the date.

---

## Part 3 — UX Improvements

---

**Top 10 UX Improvements (priority order):**

1. **Persist SMS review drafts.** (See CRIT-001.) Users should never lose a detected transaction due to a process kill. Store drafts to SharedPreferences or Room immediately on enqueue.

2. **Undo for swipe-delete on Transactions.** Rather than an AlertDialog, show a Snackbar with "Undo" (5-second window). This is faster than confirmation dialogs and matches Material 3 guidance for list-item deletion.

3. **Sync failure indicator.** Expenses in `ExpenseSyncStatus.failed` are silently stuck. Show a small cloud-with-x badge on the affected transaction card, and a global banner when connectivity returns offering to retry.

4. **Empty state context-awareness.** The empty state on the Transactions screen should vary by filter: "No transactions today — tap + to add one" vs. "No transactions this month." Currently there is one generic empty state.

5. **Date picker defaults.** When the date picker opens in EditExpenseSheet, auto-select the expense's original calendar date but preserve the time-of-day on save (see HIGH-002).

6. **Category picker overflow hint.** The horizontal category scroll in both Add and Edit expense screens has no visual overflow affordance. Add a fade-out gradient on the trailing edge.

7. **Back/Next nav in SMS Review only shows when there are multiple drafts.** The buttons currently show for a single-draft queue but are disabled. Hide them entirely with `AnimatedVisibility` when `drafts.size == 1`.

8. **Voice overlay abort.** If the user accidentally opens voice input, they must wait for the animation to play before the Cancel button is responsive. Make Cancel respond to touch immediately on first frame.

9. **Budget alert on first budget breach.** There is no notification when a category spend crosses its monthly budget threshold during the month. Add a proactive push notification ("You've hit your ₹X Food budget for the month").

10. **Onboarding paywall placement.** The subscription/paywall screen appears very early in the onboarding flow. Consider delaying the paywall until the user has added their first expense and experienced value, improving conversion and reducing friction at signup.

---

## Part 4 — Accessibility Recommendations

---

1. **`contentDescription` gaps.** The SMS review card's swipe-left/swipe-right interaction has no semantic action alternative for users with motor impairments. Add `semantics { customActions = listOf(CustomAccessibilityAction("Add expense") { commitAccept(); true }, ...) }`.

2. **Swipe-to-delete is not accessible.** Screen readers cannot reach the Edit/Delete buttons behind the swipe gesture in `TransactionsScreen`. Add `semantics { customActions }` to the foreground card so TalkBack can trigger edit/delete directly.

3. **Minimum touch target.** The Back/Next arrow buttons in `SmsReviewScreen` are `TextButton` with only icon+text, no explicit minimum size. Ensure the touch target is at least 48×48 dp (Material guidance).

4. **Category icon descriptions.** `CategoryIcon` renders an emoji or resource drawable inside a `Box` — verify it carries a `contentDescription` matching the category name (e.g., "Food"). If the `Image` inside has no description, TalkBack reads nothing.

5. **Colour contrast — GenZ theme.** `Color(0xCCFFFFFF)` (80% white) text on `Color(0xFF2B2BF2)` (electric blue) gives a contrast ratio of ~3.9:1. WCAG AA requires 4.5:1 for normal text and 3:1 for large text (≥ 18 sp or 14 sp bold). Fields using 12–14 sp muted text will fail WCAG AA. Increase muted alpha to at least 0.85 (ratio ~5.2:1).

6. **Dynamic font size support.** Hardcoded `sp` sizes respect the system font scale, but several containers use fixed `dp` heights (e.g., the 52 dp delete button, 40 dp period toggle). At maximum font scale these containers will clip text.

7. **Alert dialog theme.** The `AlertDialog` in `EditExpenseSheet` passes `containerColor = SaviourColors.PanelElevated`. Verify the dialog renders correctly in all three themes, especially the GenZ theme where `PanelElevated` is deep blue.

---

## Part 5 — Performance Optimisations

---

1. **`remember(store.expenses.size)` anti-pattern.** Found in at least two screens. Replace with `remember(store.expenses.toList())` or use `derivedStateOf` to derive stable computations that recompose only when the underlying data changes content, not just size.

2. **`CategoryColorStore.color()` called per frame in `graphicsLayer`.** The SMS review screen calls `categoryColorStore.color(draft.category, SaviourColors)` at composition time — which is fine — but confirm it is not called inside any `graphicsLayer {}` block (which runs on the render thread every frame).

3. **Lottie `IterateForever` outside visible scope.** The Lottie animation in `SmsReviewSuccessScreen` runs `LottieConstants.IterateForever`. Ensure it is paused/released when the screen leaves composition (the `rememberLottieComposition` lifecycle should handle this, but verify on older APIs).

4. **`ExpenseSuggestionService.showSuggestionNotification()` called on IO dispatcher.** Confirmed — this is correct. Ensure `dequeueSmsReviewByContent()` (called in `SilentAddReceiver`) also updates the StateFlow on a non-main dispatcher and that the `update {}` lambda is fast (it's a simple `filterNot`, so it is).

5. **Nested `LazyColumn` inside `BudgetSettingsScreen`.** The `BudgetSettingsScreen` uses `LazyColumn` to display categories. When shown inside a `ModalBottomSheet` (which itself is inside a `LazyColumn` on the parent screen), ensure the sheet has a fixed or bounded height, otherwise Compose may fail to measure the inner lazy list.

6. **`remember { computeSuggestion(...) }` runs on composition thread.** In `BudgetEditSheet`, `computeSuggestion` iterates 3 months of all expenses. With hundreds of transactions this runs synchronously on the main thread at sheet open time. Move to `LaunchedEffect` + `state`.

---

## Part 6 — Security Observations

---

1. **SMS body logged at DEBUG level.** `SMSReceiver` logs `"SMS body: $fullBody"` at `Log.d`. SMS bodies can contain OTPs and sensitive financial details. Debug logs are visible to other apps with `READ_LOGS` permission on non-production builds and via adb on production. Remove or redact before release.

2. **SharedPreferences for SMS fingerprints is unencrypted.** The `seenSmsHashes` set in `saviour_prefs` is plain SharedPreferences. While fingerprints alone are low-sensitivity, using `EncryptedSharedPreferences` for all app prefs is Android best-practice.

3. **No certificate pinning.** Network calls through `SyncService` and `AIService` (Gemini) presumably go over HTTPS, but without certificate pinning a MITM attacker on a user's network could intercept or tamper with expense data. Consider pinning for the Firestore endpoint.

4. **Google Sign-In token not scoped in code review.** Verify the Google OAuth scope requested is limited to `email` and `profile`. Requesting broader scopes (e.g., `gmail.readonly`) without explicit user need is a privacy risk and App Store rejection risk.

5. **`UUID.randomUUID()` for expense IDs.** This is cryptographically random and correct. No issues.

---

## Part 7 — Copy & Microcopy

---

1. **"Swipe right to add as expense >>"** in `SmsReviewScreen` — the chevrons `>>` look like placeholder text. Use a proper arrow icon (`→`) or the `ArrowForward` icon already imported.

2. **"All caught up! New expenses will appear as they're detected."** — Good copy, but "as they're detected" implies real-time which may not happen if notifications are disabled. Consider: "New expenses will appear here when detected from your SMS."

3. **BudgetEditSheet placeholder "0"** — shown as placeholder text in the amount field. Consider "Enter amount" or "e.g. 5000" for clarity.

4. **"No budget" in BudgetListRow** — should be "Set a budget" (actionable) since tapping the row opens the edit sheet anyway.

5. **Login tagline** loaded from `R.string.login_tagline` — not reviewable in code, but ensure it is short enough to fit 2 lines on a 360 dp wide screen without ellipsis.

6. **"Monthly budget" subtitle in BudgetEditSheet** — capitalise consistently or lowercase consistently. Currently "Monthly budget" (mixed case) while the title is "Edit Budget" (title case).

---

## Part 8 — Features That Feel Incomplete

---

1. **Chat bubble → expense tap-to-edit** (`ChatMessage.Attachment.expenseId`) — field exists, handler not implemented.

2. **`TransactionType.income`** — The data model supports income transactions, but the Add Expense UI only allows expenses. The income type appears in filters conceptually but there's no way to log income from the app UI.

3. **Custom category Firestore sync** — `CategoryStore` persists custom categories to SharedPreferences locally. There is no evidence of syncing custom categories to Firestore, so they would be lost if the user reinstalls or switches devices.

4. **`pendingBillReminder`** in `ExpenseStore` — the field is set, but it's unclear from the reviewed code where the UI presents the bill reminder banner and what happens if the user dismisses it without acting on it.

5. **`trackedCategoryIds`** in `ExpenseStore` — tracked but not surfaced in the UI reviewed. Likely used for the MoneyCoach budget tracking, but no UI was found to add/remove tracked categories.

6. **Subscription state** — `SubscriptionScreen` and `PaywallSheet` exist, but the reviewed code doesn't show a `isProUser` gate on any feature (AI chat, SMS detection, etc.). Unclear which features are paywalled and whether the gate is enforced server-side.

7. **Voice input end-to-end** — `VoiceOverlay` captures a transcript, but the flow for submitting the transcript to the AI and handling the parsed expense was not observable in the reviewed screens. Ensure the submit path handles empty transcripts gracefully.

8. **`SyncService.saveCategoryBudget()`** — budgets are saved via SyncService, but it's unclear if they are fetched back on fresh install. If `replaceExpensesFromCloud()` does not restore budgets, the user loses their budget settings on reinstall.

---

## Part 9 — Platform / Device Issues

---

1. **`systemBarsPadding()` vs. `statusBarsPadding()`** — `SmsReviewScreen` uses `systemBarsPadding()` (covers both status and navigation bars). Other screens use `statusBarsPadding()`. The inconsistency means the SMS review screen may have extra bottom padding on gesture-nav devices, or miss navigation bar insets on button-nav devices. Audit all screens for consistent inset handling.

2. **`navigationBarsPadding()` in `BudgetSettingsScreen`** — applied at the root `Column`, but the `BudgetEditSheet` nested inside does not add this padding. On 3-button nav devices the Save/Remove buttons may be partially obscured.

3. **`imePadding()`** — `EditExpenseSheet` and `BudgetEditSheet` both have `BasicTextField` inputs but neither applies `imePadding()`. The keyboard will overlap the Save button when it appears.

4. **Date picker UTC/local mismatch** — `rememberDatePickerState(initialSelectedDateMillis = selectedDate.time)` passes a local-timezone epoch to a picker that works in UTC. On devices in UTC+5:30 (India), a transaction at 11 PM will appear to be dated the following day in the picker.

---

## Summary Scorecard

| Area | Score | Notes |
|---|---|---|
| Functional correctness | 6/10 | SMS persistence, edit recomposition, date picker bugs |
| UI consistency | 7/10 | Receipt card theming, hardcoded colours |
| UX & flows | 7/10 | Missing undo, no overflow affordances, paywall timing |
| Accessibility | 5/10 | Swipe actions inaccessible, contrast failures in GenZ muted text |
| Performance | 8/10 | Minor issues; `computeSuggestion` on main thread |
| Security | 6/10 | SMS logging, unencrypted prefs, no cert pinning |
| Feature completeness | 6/10 | Income, chat-bubble edit, category sync, subscription gate |
| Copy & microcopy | 7/10 | Minor issues throughout |

### Overall Production Readiness: **6.5 / 10**

The app has a strong visual foundation and a well-architected Compose codebase. The SMS expense detection flow is innovative and the receipt card UI is polished. The main blockers for production release are:

- SMS draft persistence (CRIT-001) — data loss
- TransactionsScreen stale edit state (HIGH-001) — data display correctness
- Swipe-delete without confirmation (HIGH-003) — destructive action safeguard
- Accessibility gaps on swipe interactions (screen reader users cannot use core flows)
- Incomplete features shipped without gates (income, chat-to-edit, category sync)

Addressing the 🔴 and 🟠 items would bring this to ~8/10 and production-ready for a soft launch.
