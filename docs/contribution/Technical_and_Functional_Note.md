# Financial analytics and reporting enhancements

## Technical and functional note for KMySync maintainers

**Revision 0.2 | 13 December 2026 (integration evidence update)**  
**Author:** Paras Desai, with AI-assisted development and documentation  
**Reference implementation:** Pilot v0.7; contribution source based on upstream 2.8 (`00251090f1640de6782c58fb10f96de730354aa8`)

This note describes the tested pilot and the subsequent contribution integration. The contribution has not been merged into the maintainer's repository. It is intended to help the maintainers understand, review, reproduce and selectively adopt the work. The original KMySync project and its contributors are fully acknowledged. The contribution is offered for independent review.

## 1. Purpose and boundaries

The objective is to make existing financial information easier to understand on a mobile device. KMyMoney remains the accounting master. The enhancement adds a dashboard, reporting and investment analysis, plus a supplementary term-deposit register. It does not introduce another accounting ledger or security-price service.

Reporting is designed to read the imported information, apply a consistent set of financial rules and present the results in different ways. Financial figures are not calculated separately for each presentation. Existing transaction entry, export, synchronisation and security facilities are retained in intent. Some original import, repository, navigation, preference and backup files have been extended; these changes deserve independent review rather than being described as untouched.

The work follows the existing Java/Android structure and uses the existing Room database, profile settings, Android views and chart facilities. The original application is offline-first; the new reporting layer does not require a separate cloud service.

## 2. How the components work together

The following is a logical flow diagram, not a screenshot or a complete call graph.

```
KMyMoney source / existing transaction entry
                 |
Existing import + supplementary source metadata
                 |
Local repository snapshot (accounts, bookings, splits,
category types, security holdings/prices, exchange rates)
                 |
      +----------+-----------+
      |                      |
FinancialInsightsData   InvestmentInsightsData
      |                      |
ReportTotals / hierarchy  Holdings / dated XIRR
      +----------+-----------+
                 |
Dashboard, reports, account tree (read-only)

Separate profile-local FD register --> reminders
      | optional account reference (read-only)
      +--> display existing balance; no ledger posting
```

`Repository.loadFinancialInsights` and `loadInvestmentInsights` provide the report inputs. `FinancialInsightsData.compute` builds current balances, period flows and historical trend values. `InvestmentInsightsData.compute` prepares security and portfolio results. Shared formatting and classification classes feed the screens in `FinancialInsightsActivity`. Source identity and hierarchy metadata are kept in profile settings. The FD register uses separate profile-local preferences.

The dashboard becomes the launcher in the pilot. The original transaction interface remains accessible through existing explicit entry points and the navigation controls. This launcher choice is a visible integration change; maintainers may prefer a different entry point.

## 3. Functional guide: navigation and reports

| Feature | How to use it | What the report means |
|---|---|---|
| Home | Open the app; navigate through Home, Accounts, Add, Investments and Reports. | Overview of financial position and selected reporting summaries. Existing booking editor is available through Add. |
| Net worth | Reports > Net Worth; select relevant scope where offered. | Assets less liabilities at the valuation date, with allocation and trend information. |
| Accounts | Accounts; select All, Assets or Liabilities and expand parent rows. | Consolidated parent amounts and account details. Existing transaction and account entry points remain available. |
| Income & Expense | Reports > Income & Expense; select period and income or expense; select category to drill down. | Net recognised category movements, comparisons and detailed transactions. |
| Account Tree | Reports > Account Tree; choose period; expand a section or individual parent. | Current asset and liability balances and period-based income/expense category totals. |
| Investments | Investments; select eligible account scope and relevant holdings or return view. | Security holdings, valuation and dated cash-flow performance; bank/FD balances are not mixed into investment performance. |
| Fixed Deposits | Reports > Fixed Deposit, or eligible linked account details. | Separate register, bank summary and maturity schedule. |
| Preferences | Reporting preferences in the toolbar. | Select financial-year start, number format and reporting unit. These are display settings, not changes to the ledger. |

Actual screenshots should accompany the final note. No simulated mock-up is represented here as an app screenshot. The companion screenshot checklist identifies the screens to capture with non-personal sample data.

## 4. Reporting periods and the Account Tree

Month, quarter and financial year are calendar-based periods. The configured financial-year start determines quarter and year boundaries. The existing previous/next controls navigate preset periods; the current period is capped at the current instant. Closed periods use their full prior period; incomplete preset periods compare elapsed calendar days and local time where available.

Custom Date Range allows explicit From and To dates. Both dates are included; the end is the last millisecond of the selected day, capped at the current instant. Reversed ranges and future end dates are rejected. The comparison period is immediately before the selected start and covers the same number of calendar dates. For a range ending today, the comparison still covers full prior dates; it is not necessarily an equal number of elapsed hours. The implementation uses local calendar dates rather than assuming each day lasts 24 hours.

Account Tree has its own period selection, initially the current financial year. Selecting a past period changes only income and expense flows, not current balance-sheet balances. This is a current-position report with a period activity section, not a historical balance sheet. Expand/collapse retains consolidated subtotals. Only imported balance accounts and the source ancestors needed to organise them are intended to appear. Categories with no recorded movement during the period are omitted unless needed as a structural parent.

The balance display adapter includes imported zero-balance accounts when the snapshot is complete. When it is incomplete, unrepresented balances are flagged unavailable rather than filled with a potentially false zero. This conservative rule can leave a genuinely zero account unavailable when another balance is unresolved. It merits independent review. Large figures and headings are measured, with deliberate horizontal scrolling in the new tree when necessary; physical device and font-scale testing remain important.

## 5. Financial methodology: balances and categories

**Balance-sheet values.** A current snapshot is formed from eligible account transactions and security holdings as at the valuation date. Financial amounts are stored and added as integer minor currency units where applicable. `ReportTotals.addBalance` records one signed value per account. For a depot, the security valuation replaces the ledger value rather than adding a second balance. Missing prices or exchange rates are disclosed. A missing value is not a valid zero.

**Currency conversion.** `ReportTotals` uses the latest valid direct or inverse exchange rate at or before the relevant date and rounds the converted amount to minor units. The security valuation code checks that imported price/currency information is suitable for the base currency. Historical or missing price/rate coverage can limit the accuracy or completeness of reports. There is no independent price retrieval.

**Assets and liabilities.** Positive signed balances contribute to assets; negative balances contribute their absolute amount to liabilities. Net worth = assets minus liabilities. A negative bank balance may therefore appear as a liability even when KMyMoney shows it as a negative asset. This changes the gross presentation, not net worth. Native account types determine reporting class where defined. Generic assets can use an explicit classification, then the nearest eligible classified ancestor, then Other assets. Source IDs establish ancestry; labels alone do not.

**Hierarchy and scope.** A parent subtotal is its own eligible balance plus eligible descendants. Structural ancestors may be displayed without a locally imported balance. Expanded rows retain the subtotal and show nonzero own amounts separately. Grand totals must be calculated from the underlying atomic values, never by adding all displayed parent and child rows. Example: a parent with two deposits of 250,000 and 500,000 has a subtotal of 750,000, not 1,500,000 when expanded. These values are synthetic.

**Income and expenses.** Use category type and source identity, not an account name or amount sign alone. Transfers do not represent income or expense. Refunds reduce their original category; splits are recognised according to the imported allocation. Period selection applies inclusive boundaries. Surplus = income minus expenses. The category report uses the same recorded flows for hierarchy, selection and drill-down. Equal category names on opposite sides remain separate. Unclassified or incomplete flows are disclosed.

## 6. Investment valuation and XIRR

Investment reports limit the accounting scope to eligible investment holdings. Supporting account and currency information may still be needed to establish the correct cash flows. Holdings are valued from the quantity held at the valuation date and valid imported price information. Unavailable or unsuitable pricing is flagged; incomplete results should not be treated as definitive returns.

XIRR is an annualised money-weighted return. Each investment payment is a negative cash flow; proceeds and distributions are positive flows. The remaining portfolio value is included at the valuation date. The equation is the sum of each cash flow divided by (1 + r) raised to the number of days from the first cash flow divided by 365, equal to zero. A combined portfolio return is calculated from combined dated flows and terminal values, not the average of individual returns.

Example: an investment of 100,000 followed by a value of 120,000 after exactly 365 days gives 20% XIRR. Bonus/split movements that change units but do not move money are not external contributions. Reinvestments and fees require appropriate treatment; they must not be counted twice. Equal-and-opposite verified internal transfers cancel in the combined flow. Genuine external transfers and opening holdings may require an explicit value. Zero recorded add/remove movements are handled under the conservative reporting policy, with assumed-zero movements disclosed; an explicit external transfer or opening holding without a required valuation remains unresolved. These are reporting interpretations, not changes to the source transactions.

`Xirr.solve` groups same-day flows, removes zero net flows and uses a 365-day year. Conventional flows with one sign change can have a unique detected root in the supported range. The search covers gross annual growth factors from 1e-8 to 1e6. Non-conventional flows with multiple sign changes are scanned; a single detected candidate is flagged for review, multiple candidates are disclosed, and insufficient data or no root in range is reported. A finite scan cannot guarantee that it found every root, including tangent roots.

Security exclusions and selected/partial return views must identify the coverage used. A result from a subset is not a full portfolio return. Independent review is particularly welcome for foreign currency, unusual corporate actions, fees, reinvestments, opening holdings and transfers.

## 7. Fixed Deposit (term deposit) module

A deposit register is useful when a person holds multiple deposits across banks and needs to monitor maturity dates and contract terms. Each record contains bank, holder, reference, currency, principal, commencement and maturity dates, optional annual interest rate, method (simple, monthly, quarterly, annual, payout or other), optional maturity amount and tax withheld, settlement status and reminder settings. Required fields, positive principal, date order and valid numeric values are checked. Duplicate deposit references are checked in the register.

**Typical workflow:** Open Fixed Deposit from Reports; add a record; enter the deposit contract details; optionally select an existing eligible account; set a reminder lead time; save. The register displays the deposit details. Bank Summary groups outstanding deposits by bank and currency. Maturity Schedule groups selected maturities and includes an overdue view; settled records can be viewed in the register but are excluded from outstanding maturity totals. Where maturity amounts are unknown, reports indicate missing values rather than treating them as zero. Different currencies are not added together without conversion; the register deliberately reports by currency.

**Link to accounting.** Choose an existing account from the searchable selector. Eligible accounts have a local ID and are not depots or liability accounts. The link prefers a KMyMoney source ID with a source binding. If a source ID is unavailable, the fallback requires local ID and exact name. A KMyMoney-linked record can survive a rename when the renamed account is imported; a local fallback does not guess renames. Source changes, ambiguous matches and missing accounts leave the link unresolved. The link reads the accounting balance alongside the register; it does not create or update an account or a booking.

**Accounting boundary.** Principal, maturity amount, interest and tax information in this register are user-entered metadata. They are not added a second time to the account balance or net worth. Editing, deleting or marking the record settled does not post interest, tax, renewal or maturity transactions. Maintain these entries in KMyMoney or through the established transaction mechanism. There is no automatic bank-interest calculator, FY-wise interest/TDS calculation or bank data fetch. A reminder is not a maturity instruction to a bank.

**Storage and reminders.** `FixedDepositStore` uses profile-specific SharedPreferences (`ausgaben_fd`). The profile backup integration includes the register. A daily inexact Android alarm checks enabled unsettled records; the intended check is around 08:00 local time, not an exact delivery commitment. Notification permission, power management and device state affect delivery. The reminder performs no network access or ledger writes. Profile switching, restoration, notification delivery and upgrades should be independently checked on devices.

## 8. Code map and integration responsibilities

All Java paths below are relative to `app/src/main/java/de/spahr/ausgaben/`. Test classes are in the matching `app/src/test/java/` package unless noted.

| Component | Responsibility and key methods |
|---|---|
| `export/KmyDocument`, `KmyImporter`, `KmyAccountImport`; `ui/MainImportFlow` | Retrieve source identity, parent relationships, category and movement information; make the reporting metadata available after import/refresh. Review any changes affecting existing transaction semantics. |
| `db/Repository`, `AccountDao`, `AnalysisExtraDao`, `SecurityDao` | Provide report snapshots and scope selections; keep existing repository and database operations intact. |
| `db/FinancialInsightsData.compute`, `addFlows`, `balances`; `reporting/ReportTotals` | Build the current and prior reporting results; dated exchange rates, signed values, flow categories and completeness. |
| `reporting/AccountHierarchy.rows`, `CategoryReport`, `AssetClassification`; `db/ReportSelection` | Source-ID grouping, category reporting, context eligibility, classification inheritance and display subtotals. |
| `reporting/ReportPeriod.of/custom`, `AccountTreePresentation.displayBalances` | Period boundaries and current-balance display adapter; no new ledger calculations. |
| `db/InvestmentInsightsData.compute`, `InvestmentHoldings`, `CorporateActionPolicy`; `reporting/Xirr.solve` | Eligibility, valuations, dated flows, corporate-action reporting and return calculation/status. |
| `ui/FinancialInsightsActivity`, `InsightsNavigation`, `HomeBlock`, `ResponsiveMetricRow`, `ResponsiveReportTable` | Navigation, report controls, charts, tables and responsiveness. |
| `reporting/FixedDeposit`, `FixedDepositReport`, `FixedDepositAccountLink`; `ui/FixedDepositActivity` | Register validation, bank/maturity aggregation, account-link resolution and form/report UI. |
| `settings/FixedDepositStore`, `SettingsStore`, `ProfileManager`; `backup/BackupStore`; `notify/FixedDepositReminder`, `FixedDepositReminderReceiver` | Local profile settings, deposit persistence, backup integration and notifications. |
| Manifest, layouts, strings, colours, menu | Register the new screens and reminder receiver, integrate navigation and display. |

The complete contribution changes original components as well as adding new files. In the private preparation branch, 87 new and 22 modified files remain relative to the original development starting point (before upstream reconciliation). These counts include tests and resources. They are not the final upstream PR statistics. The contribution's source commit contains 109 changed source, resource and test files (87 new, 22 modified). The maintainer should review the Git diff against upstream 2.8.

## 9. Functional quality control and evidence

The working protocol begins with an agreed feature and independent expected outcome. The developer maps the actual code path from source import through storage, scope, computation, display and interaction. Test each responsible component against that outcome, then the complete feature, then integrated workflows and regressions. The final user acceptance test is not a substitute for these earlier checks.

**Release gates:** G0 define the requirement; G1 map code and create independent fixtures/oracles; G2 test each component; G3 test the feature through import and display; G4 test combined features; G5 test retained functions, packaging, security, backup and upgrades; G6 obtain user acceptance. Shared-component changes require retesting all dependent features. A missing environment or fixture is recorded as not run, not as a pass.

The archived Pilot v0.7 JUnit results contain 297 suites, 2,066 cases, 2,053 executed passes, 0 failures, 0 errors and 13 skipped cases. The GitHub workflow completed compilation, pilot package/signature verification and unit testing. The QC workbook records actual suite counts and selected test-case results from the archived XML, with separate feature mappings and expected outcomes. These results apply to the tested pilot commit only, not the later cleaned contribution branch.

Selected examples of independent expected results (controlled data, not personal data):

| Scenario | Expected result |
|---|---|
| Account hierarchy fixture: deposits 1,000,000; bank 300,000; depot 400,000; loan -100,000 | Assets 1,700,000; liabilities 100,000; net worth 1,600,000; deposit parent 1,000,000. |
| Category fixture: income 105,000; food 12,000 less refund 2,000; utilities 8,000; travel 4,000 | Expense 22,000; surplus 83,000; household subtotal 18,000; transfers excluded. |
| 365-day investment fixture: initial 100,000; final 120,000 | XIRR 20%; noncash quantity action has no external cash flow. |
| Pilot v0.7 custom range test (minor units) | Income 11,000; expense 2,600; surplus 8,400; prior income 7,000. Boundaries, splits, transfers and prior period tested. |
| Pilot v0.7 account tree test | Same current balance rows, assets, liabilities and net worth across month, quarter, FY and historical custom range. |

The first three rows describe the QCF-01 independent oracle, not blanket proof that every scenario was executed end to end. Specific execution evidence is recorded in the workbook. The last two correspond to the executed `PilotV07FunctionalTest`. User reconciliation with actual KMyMoney records was reported satisfactory by the contributor; private financial records are not included. A full independent device and live synchronisation matrix remains advisable.

Skipped cases are in CSV corpus, GPG export/import, SQLCipher, SQLite comparison and statement corpus suites. These remain outside the executed pass count. Automated backup tests passed, including the profile-scoped FD register test; this is not proof of every device restoration scenario. The actual rendered screens must be checked separately, especially narrow widths, large amounts, deep hierarchies, locale/font scaling and accessibility.

### Integration evidence update — 13 December 2026

The upstream 2.8 integration was built using the standard and FOSS phone variants and Wear OS debug package. Both phone variants independently recorded 297 suites, 2,072 cases, 2,059 passes, zero failures or errors and 13 skips. These counts come from inspection of the JUnit XML results; they do not constitute complete real-device or live-sync validation. The 13 skipped external-data tests remain outside the pass count. See the [integration test summary](Integration_Test_Summary.md) for scope and limitations.

## 10. Independent integration and test guide

The original project uses Java 17, Gradle, Android SDK and a chart-library submodule. Preserve the upstream project's build configuration and licensing. Read the upstream README and build files at the chosen target commit rather than assuming the private pilot configuration applies. At the tested pilot, CI used Java 17, Android platform 36 and build tools 35.0.0; the APK reports min SDK 26 and target SDK 34. Build requirements may differ at the final target.

Use a clean checkout, initialise the submodule, and use a separate test profile and disposable source files. Do not install a production-identity debug build over a live app or test write-back against the only copy of an accounting file. Back up the data and retain a recovery path first. The signed private pilot is not the upstream release build. No private signing material is needed to compile the normal debug variant.

```
git submodule update --init --recursive
./gradlew :app:assembleFullDebug
./gradlew :app:testFullDebugUnitTest
./gradlew :app:assembleFossDebug
```

The first two Gradle tasks are the ones used in pilot CI (with the separate pilot build/signing task as additional private packaging). The subsequent integration validation also built both phone flavours and the Wear OS debug package, and ran both phone flavours' unit-test suites. Review release-build checks using the upstream instructions. Inspect XML test results rather than relying on build success. Test synthetic KMyMoney import and refresh, report totals, navigation, category and date selection, investment return cases, FD link/reminder and profile backup. Then test existing transactions and write-back on a disposable copy, compare ledger content and confirm no duplication or unexpected edits.

Integration should retain upstream changes, including currency and import improvements introduced after the original development starting point. The maintainer can adopt modules separately; the feature dependencies in the code map should be considered before separating changes. Re-run all affected tests after merging or rebasing. Final submission should contain only reviewed source, resources, tests and relevant documentation, not private pilot infrastructure or development history.

## 11. Known limitations and review priorities

- Integration against upstream 2.8 passed the three debug builds and both phone unit-test suites in the contributor's validation environment. Independent physical-device, live synchronisation and release-build validation of the contribution remains outstanding.
- The original launcher, importer, repository and profile/backup integration have been extended. Review source changes for side effects, particularly original transactions and sync, rather than assuming the core is identical.
- Account Tree periods do not provide historical asset balances; current balances remain constant across period selections. Incomplete balance snapshots use a conservative unavailable state.
- A balance/flow report depends on the completeness of imported information, price history, currency rates and source identity. Values or return coverage may be partial; missing values are disclosed.
- Negative asset balances may appear under liabilities. This is an intentional presentation difference, not a change in net worth.
- XIRR has mathematical and data limitations, and unusual corporate actions require independent review. An assumed zero recorded movement is not proof that an economic cash flow did not exist.
- FD details are supplementary and manually maintained; no interest accrual, tax computation, maturity posting or bank integration. Notifications are not guaranteed at an exact time.
- Localisation, accessibility, extreme amounts and physical device layout should be verified across supported configurations. Current new labels include English defaults; translations require review.
- Screenshots for the public illustrated guide must be real app captures made with synthetic or properly anonymised data. No public personal financial records are supplied.

## 12. Attribution and reference points

This work is based on KMySync by PerFermat and its contributors, and the KMyMoney project. Paras Desai contributed the concepts, financial requirements, financial integrity principles, user experience, functional acceptance criteria, practical reconciliation and feedback. ChatGPT extensively assisted with code generation, technical implementation, debugging, tests and documentation. The contribution is not a claim of exclusive authorship or a prescribed development direction. Original notices and third-party attribution must be retained. Confirm licence compatibility and any contribution policy before public submission.

Upstream: https://github.com/PerFermat/KMySync

Contribution source commit: [`15c69130592bc0bc61787ded30e08b7e3232c318`](https://github.com/paras03/KMySync/commit/15c69130592bc0bc61787ded30e08b7e3232c318). See [Integration test summary](Integration_Test_Summary.md) for the verified results from the corresponding private validation build. No personal accounting data or private repository access is required to understand the note.

Companion material: the pull request message and [Integration test summary](Integration_Test_Summary.md). The detailed functional QC workbook and privacy-safe screenshots can be supplied separately.
