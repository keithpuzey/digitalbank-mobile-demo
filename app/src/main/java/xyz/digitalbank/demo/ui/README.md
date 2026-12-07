# Digital Bank Android – UI developer guide

Read this before building a feature screen. New code is **Kotlin + ViewBinding + AndroidX ViewModel +
coroutines** (Retrofit `suspend` functions). Do not edit the shared files listed under "Shared (don't edit)"
unless the change is needed by every screen.

## Package layout

| Package | What lives there |
|---|---|
| `xyz.digitalbank.demo.data` | `BankApi` (Retrofit, all v1 endpoints), `BankRepository` (returns `ApiResult`) |
| `xyz.digitalbank.demo.data.model` | API DTOs (Kotlin data classes, JSON names = contract names, `BigDecimal` money, `String` dates) |
| `xyz.digitalbank.demo.ui.common` | `MoneyFormat`, `Tone`, `Dates`, `ApiResult`, `UiState`, `StateView`, component binders, `Nav`, `Destination`/`Tab`, `NotificationLinks` |
| `xyz.digitalbank.demo.ui.shell` | `AppShell` – top app bar, bell badge, profile menu, bottom nav, back handling (used by `MainActivity`) |
| `xyz.digitalbank.demo.ui.home` | `HomeFragment` – navy hero (greeting, total balance, quick actions), account cards, recent activity, pull-to-refresh |
| `xyz.digitalbank.demo.ui.notifications` | `NotificationsFragment` – list, tap = mark read + open linked screen, mark all read, swipe/menu delete |
| `xyz.digitalbank.demo.ui.settings` | `SettingsFragment` – display currency, server URLs, demo data create/delete, version, sign out |
| `xyz.digitalbank.demo.ui.pay` | `PayHubFragment` (tab root); `SendMoneyFragment` (P2P send with review + history); `BillPayFragment` (pay/schedule bills, scheduled list with cancel, history, payees add/delete); `TransferBetweenAccountsFragment` (own-account transfers; `Destination.TRANSFER`) |
| `xyz.digitalbank.demo.ui.plan` | `PlanHubFragment` (tab root); `GoalsFragment` (create, add money, withdraw, delete); `BudgetsFragment` (month picker, budgets CRUD, category donut, trend, top merchants); `RecurringFragment` (detected subscriptions, price increases, "Dispute last charge"); `StatementsFragment` (month/range statement, CSV download/share) |
| `xyz.digitalbank.demo.ui.more` | `CardsFragment` (freeze, usage switches, limits, report lost); `LoansFragment` (my loans, apply with live quote, applications) + `LoanPaymentFragment`, `LoanApplicationDetailFragment`; `DisputesFragment` (list, file, withdraw; `ARG_TRANSACTION_ID` preselects a transaction) |
| `Fragments/`, `Activity/` (Java, legacy) | Login, registration, PIN, Accounts (`ProfileFragment`), Deposit/Withdraw (`TransferFragment`), ATM search, loan calculator… |

All feature screens are implemented and wired into navigation (tiles, profile menu, notification links). Keep the
class names/packages and the `TitledScreen` implementations; put new sub-screens of a feature in the same package.
The legacy `Fragments.TransferFragment` is the "Deposit / Withdraw" screen (`Destination.DEPOSIT_WITHDRAW`).

## Screen template

```kotlin
class GoalsFragment : Fragment(), TitledScreen {
    private var _binding: FragmentGoalsBinding? = null
    private val binding get() = _binding!!
    private val viewModel: GoalsViewModel by viewModels()

    override val screenTitle: CharSequence get() = getString(R.string.title_goals)   // top app bar title

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val state = StateView(binding.goalsState, binding.goalsList)          // <include layout="@layout/component_state">
        collectWhileStarted(viewModel.state) { ui ->
            state.render(ui, EmptySpec(getString(R.string.goals_empty), icon = R.drawable.ic_flag), viewModel::load) { goals -> adapter.submitList(goals) }
        }
        collectWhileStarted(MoneyFormat.currency) { adapter.notifyDataSetChanged() } // re-render amounts on currency change
    }
    override fun onDestroyView() { super.onDestroyView(); _binding = null }
}

class GoalsViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = BankRepository(app)
    val state = MutableStateFlow<UiState<List<Goal>>>(UiState.Loading)
    init { load() }
    fun load() = viewModelScope.launch {
        state.value = when (val r = repository.goals()) {
            is ApiResult.Success -> if (r.data.isEmpty()) UiState.Empty else UiState.Content(r.data)
            is ApiResult.Error -> UiState.Error(r.message)
        }
    }
}
```

## Navigation (`ui.common.Nav`)

All screens are fragments in `MainActivity`'s `fragment_container`; there is no Jetpack Navigation graph.

| To… | Call |
|---|---|
| open a sub-screen / detail (back returns here, top bar shows ←) | `Nav.open(this, GoalDetailFragment().apply { arguments = bundleOf("goalId" to id) })` |
| go back (same as system back) | `Nav.back(this)` |
| switch tab (clears the back stack) | `Nav.openTab(requireActivity(), Tab.PLAN)` |
| open any app screen (tab root first, then the screen) | `Nav.go(requireActivity(), Destination.BILL_PAY)` |
| open a notification `link` | `Nav.openLink(requireActivity(), "/billpay")` |
| Accounts tab with an account selected | `Nav.openAccount(requireActivity(), accountId)` |
| refresh the bell badge after something changed | `Nav.refreshNotificationBadge(activity)` |

- Back at a tab root goes to Home; back on Home exits. Re-selecting a tab returns to its root.
- Optional args: `Nav.ARG_SECTION` (`SendMoneyFragment` gets `Nav.SECTION_HISTORY` when opened from a `/p2p` or
  `/payments` notification – show the history first), `Nav.ARG_TITLE` (title for a fragment without `TitledScreen`).
- Signed-out screens (Login, Registration, PIN) hide the chrome automatically.

## Data: `BankApi` / `BankRepository`

- `BankRepository(context)` – one function per endpoint returning `ApiResult<T>`:
  `Success(data)` or `Error(message, httpCode)`. `message` is ready to show (backend `message` via `ApiErrors`,
  or a friendly fallback). If `error.isSessionExpired` (401) do nothing – the app already returns to login.
  403 is a normal error.
- Raw API: `RetrofitClient.bankApi(context)` (same OkHttp client/interceptors as the legacy `ServiceApi`:
  Bearer token, token refresh, `X-Client-Platform`/`X-Client-Version`). Functions return `Response<T>`.
- Money-moving calls (`p2pSend`, `schedulePayment`, `contributeToGoal`, `withdrawFromGoal`, `payLoan`, `transfer`)
  take an `Idempotency-Key`: create **one** `BankRepository.newIdempotencyKey()` per user action (e.g. when the
  review step opens) and reuse it if the user retries.
- Statement CSV: `repository.statementCsv(accountId, month = "2026-11")` → `ResponseBody` (stream it, then close).
- Accounts for pickers: `repository.meSummary()` (`accounts`, `category` = CHK/SAV/LON) or `p2pLimits().fundingAccounts`.

## Money (`MoneyFormat`)

API amounts are **USD**. The user picks a display currency in Settings (rates cached in memory, loaded after sign-in).

```kotlin
amountText.text = MoneyFormat.format(goal.savedAmount)        // "€1,135.74" (USD → display currency)
MoneyFormat.formatSigned(txn.amount)                           // "+€23.00" for credits
amountLayout.prefixText = MoneyFormat.current.symbol           // input is typed in the display currency
MoneyFormat.validateInput(text)?.let { amountLayout.error = it; return }
val usd = MoneyFormat.parseInput(text)!!                       // converted back to USD, rounded to cents → send this
```
Collect `MoneyFormat.currency` to re-render when the currency changes. Never format API money with `Money.format`
(legacy, USD only) in new screens.

## Theme, styles and components

Theme: `AppTheme` (Material 3 DayNight, `values/themes.xml`; dark colours in `values-night/colors.xml`).
Use theme attributes (`?attr/colorPrimary`, `?attr/colorOnSurface`, `?attr/colorOnSurfaceVariant`,
`?android:attr/colorBackground`) or the `@color/db_*` / `@color/tone_*` / `@color/brand_*` tokens – never hard-coded hex.

| Need | Use |
|---|---|
| Card (flat, 1dp border, 14dp corners) | `MaterialCardView` (default style `Widget.DigitalBank.Card`); tappable: `Widget.DigitalBank.Card.Tile` |
| Buttons | default `MaterialButton` = primary; `Widget.DigitalBank.Button.Secondary` (outlined), `.Tonal`, `.Text`, `.Danger` |
| Text field | `TextInputLayout` (default style = outlined, 10dp); dropdown: `Widget.DigitalBank.TextInputLayout.Dropdown` |
| Status pill | `TextView` with `style="@style/Widget.DigitalBank.Pill"` (+ `.Success/.Warning/.Danger/.Info/.Primary`) or `pill.showPill(status.label, status.code)` |
| Section title | `style="@style/Widget.DigitalBank.SectionTitle"` or `<include layout="@layout/component_section_header">` + `.bind(title, "See all") { … }` |
| KPI stat tile | `<include layout="@layout/component_stat_tile">` + `binding.x.bind(label, value, icon, tone, sub)` |
| List row (icon bubble, title, subtitle, trailing amount) | `component_list_row` + `ComponentListRowBinding.bind(title, subtitle, icon, tone, amountUsd = …)` |
| Hub tile | `component_hub_tile` + `.bind(title, subtitle, icon, tone) { … }` |
| Empty / loading / error | `<include android:id="@+id/<screen>_state" layout="@layout/component_state">` + `StateView`; stand-alone empty: `component_empty_state` + `bindEmpty(EmptySpec(…))` |
| Tones | `Tone.of("warning" / "FAILED" / "ACTIVE" …)` → `applyPill(textView)` / `applyBubble(imageView)` |
| Dates | `Dates.formatDate("2026-12-07")` → "Dec 7, 2026", `Dates.formatMonth("2026-11")` → "Nov 2026", `Dates.relative(timestamp)` → "5m ago" |
| Icons | `res/drawable/ic_*.xml` (send, receipt, swap_horiz, flag, pie_chart, autorenew, description, report_problem, account_balance, wallet, notifications, check, delete, chevron_right, arrow_upward/downward, add_circle, …) |

Strings for new screens go in your own `res/values/strings_<feature>.xml` (avoids merge conflicts).

## View id convention (Appium / Perfecto)

- Every interactive or important view has a stable **snake_case id prefixed with the screen**:
  `goals_list`, `goals_add_button`, `goal_detail_contribute`, `bill_pay_payee_input`, `send_money_review_confirm`.
- List items: one id per element (`goal_item`, `goal_item_name`, `goal_item_progress`) – the same ids repeat per row.
- Icon-only buttons need a `contentDescription`.
- Never rename or remove an existing id (tests use e.g. `emailInput`, `passwordInput`, `loginBtn`, `checkbox1`,
  `getLocationButton`, `logoutButton`). Shell ids: `nav_home`, `nav_accounts`, `nav_pay`, `nav_plan`, `nav_atms`,
  `toolbar_notifications`, `toolbar_notifications_badge`, `toolbar_profile_menu`, `profile_menu_*`, `logoutButton`.
