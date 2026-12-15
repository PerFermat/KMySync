# KMySync — Comparative functional assessment

**Version 1.0 | 15 December 2026 | Technical discussion report for PR #18**

## 1. Purpose and conclusion

Following the recent upstream accounting changes, we compared the common baseline, the upstream implementation and our proposed contribution using identical synthetic accounting transactions. The intention is to preserve the integrity of source transactions and account balances, which is the foundation for reliable analytical reports, while retaining the simplest maintainable implementation.

The findings support a complementary approach: retain the upstream native transaction management and export protection; adopt the contribution's account-level split aggregation and multi-account transfer handling; and reconcile the category attribution, detection and foreign currency rules. In particular, the native export results show that the upstream protection is important for our own contribution as well. We welcome the maintainer's views before making any integration changes.

This is the final comparative report for discussion of the tested revisions, not certification of a merged application. The combined implementation has not been developed or tested.

## 2. Revisions and test methodology

| Revision | Exact commit |
|---|---|
| B — common baseline | `00251090f1640de6782c58fb10f96de730354aa8` |
| U — upstream revision | `1ed0c6e12ebadaf425a0378f9ceaa29435f801c1` |
| P — submitted contribution | `6b8bdc868a23a51937cb34b55e65c9bc5fd57a1e` |

Thirty balanced synthetic KMyMoney XML fixtures were processed by the original `KmyDocument` and `KmyImporter.bookingsForAccounts` code on each revision using Android/Robolectric SDK 34, Gradle `:app:testFullDebugUnitTest`, Java 17 and Android build SDK 36. Six fixtures were additionally subjected to 13 account-side note-only export attempts per revision through `KmyExporter.build`, followed by re-import. Source commits were verified from each run's `source-sha.txt`. No production code was changed for these tests.

The independent expected account balance movement is the sum of the source account splits in native currency. Expected category totals are taken from the original transaction values, not from the amount of the bank movement. A common projection of the imported `Booking`, `BookingSplit` and `AnalysisExtra` rows compares categories across revisions without assuming that any revision's presentation is authoritative. Foreign currency projections use fixed fixture rates (80 or 81 INR/USD). This is a test of imported representation, not direct execution of every native reporting screen or SQL aggregation. T23/T24 deliberately select only one participating account and are assessed separately, not scored as full-category totals.

The export test compares the source and output sequence of split account, value, shares, action, reconciliation attributes, price, bank ID and number, then checks re-imported balances. An unwritten note is not a successful round trip even if the original file remains intact. The harness directly exercises the exporter rather than the complete editing UI; it does not independently prove that every UI path permits the simulated edit or that all XML attributes are preserved.

All amounts in the evidence tables are integer minor units (100 = one currency unit). A positive category value denotes expense or income reversal; a negative category value denotes income or expense refund according to the source category type. The FD/TDS fixtures test classification as supplied; T26 separately represents TDS as a receivable asset. They do not prescribe tax accounting. Fixtures with duplicate or zero splits are synthetic robustness cases; whether every arrangement can be generated through the KMyMoney UI has not been independently established.

## 3. Native test results

| Check | B | U | P |
|---|---:|---:|---:|
| Account balance movements matched | 27/30 | 27/30 | 30/30 |
| Full-scope category projection matched | 5/28 | 24/28 | 27/28 |
| Export accounting split sequence preserved | 1/13 | 13/13 | 7/13 |
| Note written successfully | 12/13 | 12/13 | 6/13 |
| Source balances matched after export/re-import (including no-write attempts) | 1/13 | 11/13 | 7/13 |
| Successful note write + split preservation + correct re-import | 0/13 | 10/13 | 0/13 |

Both JUnit comparison methods completed without execution errors on every revision. Their purpose was to collect differences, not to assert that all observed accounting results were correct. The 90 import runs and 39 export attempts are deliberately selected scenarios, not a statistical estimate of overall quality.

### Regression suites

| Revision | Recorded tests (including 2 comparison methods) | Passed | Skipped | Failures/errors |
|---|---:|---:|---:|---:|
| Baseline | 1,949 | 1,936 | 13 | 0/0 |
| Upstream | 1,958 | 1,945 | 13 | 0/0 |
| Contribution | 2,074 | 2,061 | 13 | 0/0 |

These counts come from the JUnit XML test-suite records of the full-flavor regression run. Skipped tests are not counted as passed; they include CSV/statement corpus, GPG, SQLCipher and SQLite comparison cases. U includes nine `KmyMischbuchungTest` checks. P includes `XirrTest`, `XirrSelectionTest`, `DemergerXirrTest`, `CorporateActionPolicyTest`, `KmyCorporateActionTest`, `FinancialInsightsDataTest`, `InvestmentInsightsDataTest` and reporting hierarchy/source-import tests; those named classes recorded no failures or skips. Earlier standalone execution of hash-verified `Xirr.java` also passed ten checks, including positive, negative, zero and non-conventional cash flows. These are tests of P, not the proposed combined implementation.

## 4. Recommendations with evidence

### A. Adopt the upstream implementation

| ID / Component | Evidence and rationale | Proposed adoption |
|---|---|---|
| A1 — `KmyExporter`, `KmyMischbuchung` | E05/E06/E08/E13/E16/E20: U preserved the tested accounting split sequence in 13/13 attempts; P preserved 7/13 only because those seven notes were not written. For E05 Bank, P changed Loan +800,000 to +1,000,000; U retained +800,000. E06 Bank: P changed Cash −500 to +38,500; U retained −500. | Retain upstream source-transaction patching (notes/tags), not transaction reconstruction. Preserve existing reconciliation protection. Address foreign signature and repeated split re-import gaps under C4. |
| A2 — `Booking.mixedSplit`, `AppDatabase`, `Repository`, `BookingEditActivity` | E05/E06/E08 demonstrate that an apparently harmless note write can change the ledger if mixed transactions are reconstructed. Source review identifies upstream dedicated schema flag and editing/deletion restrictions. Native regression and migration classes passed; the comparative harness itself bypassed UI restrictions. | Adopt dedicated mixed transaction state and upstream structural editing/deletion protection. Do not use reporting markers as a substitute for this state. Validate UI locks and migration on the integrated candidate. |
| A3 — original-account attribution in `KmyMischbuchung.besitzer` | T07/T19/T28: both recover category totals, but U attributes them to Cash/ZBank/Cash as the first eligible source account, P to Bank/ABank/Bank. T08 U retains refund on Cash; P attaches to Asset. T23 Cash-only: U retains 50,000 expense, P has none; T24 Bank-only produces the opposite. | Prefer the upstream initiating-account convention for ordinary domestic mixed transactions; treat first-in-file as a convention to confirm, not proven KMyMoney UI metadata. Keep explicit reporting completeness and currency safeguards under C2/C3. |

### B. Suggest adopting the contribution's implementation

| ID / Component | Evidence and rationale | Proposed adoption |
|---|---|---|
| B1 — `KmyImporter.toBooking` aggregation | T13: expected Bank −1,000,000; B/U −600,000, P −1,000,000. T14: expected −10,000; B/U −6,000, P −10,000. T25: expected Bank 0; B/U −5,000, P 0. U preserves raw splits during E13 export but re-import still misses 400,000. | Sum all source splits belonging to the same account ID using native units; retain source identity and individual original splits for safe export. Do not count duplicate splits as distinct accounts. |
| B2 — `KmyImporter` pure multi-account transfers | T15: all balance movements correct; B/U show three unclassified rows while P classifies them as transfers with no income or expense. T18: P correctly projects zero category flow, but marks a mixed owner/peer for zero fee. | Retain P's multi-account transfer recognition, with a separate classification for unsupported complex transfers to protect export. Handle zero-value categories consistently under C1. |
| B3 — reporting and XIRR (`FinancialInsightsData`, `InvestmentInsightsData`, `Xirr`, account hierarchy/report selection) | Native P regression records: `XirrTest` 2, `XirrSelectionTest` 3, `DemergerXirrTest` 2, `InvestmentInsightsDataTest` 10, `FinancialInsightsDataTest` 2, `Wp0SourceImportTest` 5, all passed. Ten earlier standalone XIRR checks passed. No competing XIRR implementation was part of U's change. T05/T11/T26 illustrate the need for correct ledger/category separation. | Preserve P's approved reporting functions, account hierarchy, investment scope, corporate action handling, XIRR method and v0.7 design. Adapt the read-only data projection to the agreed native representation; do not add unrelated features. |

### C. Combine specific elements of both implementations

| ID / Component | Evidence and rationale | Proposed combination and acceptance criteria |
|---|---|---|
| C1 — mixed detection and zero splits (`KmyMischbuchung.gemischt` + P account aggregation) | T14 has only one distinct ledger account but U marks mixed because it counts two split rows. T17 U excludes the zero account correctly from mixed detection but loses the 10,000 expense in fallback; P recovers it with unnecessary mixed markers. T18 U leaves both rows unclassified, P produces zero category flow. T29 both recover 2,000 interest with a zero-value account. T25 exposes offsetting repeated splits. | Use U's nonzero-category/non-security guard and P's grouping by distinct account ID. Distinguish nonzero net ledger movements, repeated rows and structural complexity. For a single active account with categories, retain normal category classification even with zero peers; for category-free transfers, retain transfer classification. Protect complex source shapes against destructive export independently of economic classification. |
| C2 — category representation and scope (`BookingSplit` + source transaction identity/completeness in P) | T05 both correctly recover 200,000 interest; T06 both recover 35,000 rent + 4,000 power once (B doubles). T09, T10, T11/T12, T26 and T30 both match category totals. T23/T24 show that ownership outside the selected scope can hide a category. P peer/owner markers are present in native rows; source review shows `FinancialInsightsData.addFlows` can flag a missing owner, but the comparison does not exercise the resulting UI. | Use U's canonical native category splits on the chosen owner, and P's stable source-transaction identity / completeness logic (not necessarily its existing marker encoding). Do not emit the same category via both native parts and `AnalysisExtra`; keep security-specific extras separate. Preserve source category type and signed reversals. On partial imports, define scope semantics explicitly, flag incomplete totals rather than silently present zero as complete, and prevent duplication on subsequent imports. |
| C3 — foreign currency (`inOwnCurrency` + P source-value/currency validation) | T20 both match fee 2,000 INR, U via 25 USD × 80. T21 U recovers 2,000 INR with all ledger accounts in USD, P emits no category (peer markers). T22 expected fee 1 INR minor unit, U rounds the foreign amount to zero, P retains 1. | Preserve original signed category value and transaction currency alongside account-native balances. Use upstream split-derived conversion where valid and retain exact source amount for reporting rather than silently dropping rounding residuals. Permit valid all-foreign transactions; report missing-rate uncertainty explicitly. Ensure category totals reconcile in reporting currency without changing native balances. |
| C4 — safe identification and export with aggregated balances (`KmyExporter` + P stable source identity) | E13 P Bank note not found after summing splits; U writes note safely but re-import still shows −600,000 instead of −1,000,000. E16 P cannot export notes on three-party transfers; U writes them without changing splits. E20 foreign account note cannot be matched in any revision (notFound=[7]); U Bank side writes safely. | Retain upstream original-XML patching and use source transaction ID plus account identity, with validated unambiguous fallback for legacy rows. Do not match an aggregate amount against one raw split or reconstruct a complex transfer. On ambiguous/missing identity, fail safely without modifying source. Re-run all E tests, add duplicate signatures, edited/reconciled/deleted records and re-import checks. |

No suggestion above implies that the contribution should replace upstream accounting architecture wholesale. The preferred integration is the minimum adjustment necessary to preserve reliable balances, category amounts and source transaction integrity.

## 5. Detailed import result register

For each case below, the balance and category checks are shown in order **B / U / P**. Match = M; deviation = D; partial scope = S. The supporting CSV/XML records contain actual account and category amounts, type/transfer indicators and owner/peer rows for every revision. The table is intentionally not a count of general application quality.

| ID | Scenario | Expected native account movement | Expected category values | Balance B/U/P | Category B/U/P |
|---|---|---|---|---|---|
| T01 | Ordinary expense | Bank=-10000 | Rent=10000 | M/M/M | M/M/M |
| T02 | Ordinary income | Bank=10000 | Salary=-10000 | M/M/M | M/M/M |
| T03 | Two-account transfer | Bank=-10000, Cash=10000 | — | M/M/M | M/M/M |
| T04 | Ordinary category split | Bank=-10000 | Power=4000, Rent=6000 | M/M/M | M/M/M |
| T05 | Loan principal and interest | Bank=-1000000, Loan=800000 | Interest=200000 | M/M/M | D/M/M |
| T06 | Two-account payment, two expense categories | Bank=-38500, Cash=-500 | Power=4000, Rent=35000 | M/M/M | D/M/M |
| T07 | Smaller initiating account | Bank=-45000, Cash=-5000 | Rent=50000 | M/M/M | D/M/M |
| T08 | Expense refund with asset transfer | Asset=50000, Cash=-45000 | Power=-5000 | M/M/M | D/M/M |
| T09 | Income-category reversal | Bank=-8000, Cash=3000 | Salary=5000 | M/M/M | D/M/M |
| T10 | Offsetting income and expense | Bank=-10000, Cash=10000 | Fee=2000, Interest=-2000 | M/M/M | D/M/M |
| T11 | FD maturity (TDS category) | Bank=10720000, FD=-10000000 | Interest=-800000, TDS=80000 | M/M/M | D/M/M |
| T12 | FD reinvestment (TDS category) | NewFD=10720000, OldFD=-10000000 | Interest=-800000, TDS=80000 | M/M/M | D/M/M |
| T13 | Repeated bank splits with loan | Bank=-1000000, Loan=800000 | Interest=200000 | D/D/M | D/M/M |
| T14 | Repeated bank splits with expense | Bank=-10000 | Rent=10000 | D/D/M | D/M/M |
| T15 | Three-account transfer | Bank=-10000, Cash=3000, Savings=7000 | — | M/M/M | D/D/M |
| T16 | Three-account transfer with fee | Bank=-10000, Cash=3000, Savings=5000 | Fee=2000 | M/M/M | D/M/M |
| T17 | Zero-value ledger split with expense | Bank=-10000, Cash=0 | Rent=10000 | M/M/M | D/D/M |
| T18 | Zero-value expense split with transfer | Bank=-10000, Cash=10000 | — | M/M/M | D/D/M |
| T19 | Equal magnitude, different account order | ABank=-5000, ZBank=-5000 | Rent=10000 | M/M/M | D/M/M |
| T20 | Foreign initiating account; domestic peer | Bank=8000, Foreign=-125 | Fee=2000 | M/M/M | D/M/M |
| T21 | All ledger accounts foreign | ForeignA=-125, ForeignB=100 | Fee=2000 | M/M/M | D/M/D |
| T22 | Foreign rounding of one minor unit | Bank=8099, Foreign=-100 | Fee=1 | M/M/M | D/D/M |
| T23 | Partial scope: Cash only | Cash=-5000 | Rent=50000 | M/M/M | S/S/S |
| T24 | Partial scope: Bank only | Bank=-45000 | Rent=50000 | M/M/M | S/S/S |
| T25 | Offsetting same-account splits | Bank=0, Cash=-2000 | Fee=2000 | D/D/M | D/M/M |
| T26 | FD maturity with TDS receivable | Bank=10720000, FD=-10000000, TDSReceivable=80000 | Interest=-800000 | M/M/M | D/M/M |
| T27 | Income across two accounts | Bank=45000, Cash=5000 | Interest=-50000 | M/M/M | D/M/M |
| T28 | Category first in source order | Bank=-45000, Cash=-5000 | Rent=50000 | M/M/M | M/M/M |
| T29 | Zero ledger split preceding two active accounts | Bank=-10000, Cash=0, Loan=8000 | Interest=2000 | M/M/M | D/M/M |
| T30 | Repeated expense category | Bank=-10000, Cash=-500 | Rent=10500 | M/M/M | D/M/M |

### Export and re-import result register

Each cell shows **note written / accounting splits preserved / source balances matched after re-import**. Y = yes, N = no. E references correspond to the T fixture of the same number. A no-write attempt can still leave source balances intact; this is safe failure, not successful editing.

| ID | Edited account | B | U | P |
|---|---|---|---|---|
| E05 | Bank | Y/N/N | Y/Y/Y | Y/N/N |
| E05 | Loan | Y/N/N | Y/Y/Y | Y/N/N |
| E06 | Bank | Y/N/N | Y/Y/Y | Y/N/N |
| E06 | Cash | Y/N/N | Y/Y/Y | Y/N/N |
| E08 | Asset | Y/N/N | Y/Y/Y | Y/N/N |
| E08 | Cash | Y/N/N | Y/Y/Y | Y/N/N |
| E13 | Bank | Y/N/N | Y/Y/N | N/Y/Y |
| E13 | Loan | Y/N/N | Y/Y/N | N/Y/Y |
| E16 | Bank | Y/N/N | Y/Y/Y | N/Y/Y |
| E16 | Cash | Y/N/N | Y/Y/Y | N/Y/Y |
| E16 | Savings | Y/N/N | Y/Y/Y | N/Y/Y |
| E20 | Bank | Y/N/N | Y/Y/Y | N/Y/Y |
| E20 | Foreign | N/Y/Y | N/Y/Y | N/Y/Y |

## 6. Proposed integration and validation after agreement

1. Use the upstream native mixed transaction schema, locks and exporter as the starting point; retain the contribution's reporting and approved interface. Confirm the maintainer's preferred ownership and source ID conventions.
2. Implement B1/B2 and C1–C4 only to the extent agreed. Keep one authoritative category representation and avoid changes to unrelated core functionality.
3. Re-run all T/E scenarios and the complete regression suite on the combined candidate. Require exact ledger and category reconciliation, no destructive edit/export, and correct round-trip results. Add migration from existing databases, partial import/re-import, no-write/error paths, and transaction identity tests. Verify safe UI editing/deletion and actual reporting totals against independent source expectations.
4. Verify investment holdings, corporate actions, irregular-date XIRR, exclusions, account hierarchy, fixed deposits, and the approved v0.7 report/navigation design. Test full and FOSS flavors, and real-device synchronisation against a disposable copy of a KMyMoney file. Do not use live financial data for synthetic testing.
5. Share the revised contribution through PR #18 (or another route preferred by the maintainer) only after the integrated validation is complete. No source modifications to either public revision or existing PR have been made for this assessment.

**Evidence limitations:** The native comparison executed the Android import/export code and re-import with synthetic XML, and the full-flavor unit regression suites. It did not run a merged candidate, live network synchronisation, instrumented device tests, the complete reporting UI, or every schema migration against production data. Some unusual synthetic source patterns may not be generated by KMyMoney's UI. The tests compare selected scenarios, not every possible accounting case. The proposed combination is therefore a recommendation for technical agreement rather than an assertion of implementation readiness.

## 7. Supporting evidence and references

The supporting evidence package is retained and available on request: `native_import_results.csv` (90 rows), `native_export_results.csv` (39 rows), `native_fixture_manifest.csv` (30 ordered input fixtures), original comparison JUnit XML for each pinned revision, original regression JUnit XML records, and standalone source-class test evidence. The fixture manifest transcribes the private harness's ordered inputs; the native output records are unmodified. The exact Java harness and workflow are retained in the contributor's private validation repository and can be made available if useful. CI run reference: 49478289814, private validation on 15 December 2026. Public references below identify the code under discussion.

- [PR #18](https://github.com/PerFermat/KMySync/pull/18)
- [Common baseline to upstream diff](https://github.com/PerFermat/KMySync/compare/00251090...1ed0c6e1)
- [Common baseline to PR contribution diff](https://github.com/paras03/KMySync/compare/00251090...6b8bdc86)
- [Upstream mixed transaction helper](https://github.com/PerFermat/KMySync/blob/1ed0c6e1/app/src/main/java/de/spahr/ausgaben/export/KmyMischbuchung.java), [importer](https://github.com/PerFermat/KMySync/blob/1ed0c6e1/app/src/main/java/de/spahr/ausgaben/export/KmyImporter.java), [exporter](https://github.com/PerFermat/KMySync/blob/1ed0c6e1/app/src/main/java/de/spahr/ausgaben/export/KmyExporter.java), [mixed transaction tests](https://github.com/PerFermat/KMySync/blob/1ed0c6e1/app/src/test/java/de/spahr/ausgaben/export/KmyMischbuchungTest.java)
- [Contribution importer](https://github.com/paras03/KMySync/blob/6b8bdc86/app/src/main/java/de/spahr/ausgaben/export/KmyImporter.java), [financial reporting projection](https://github.com/paras03/KMySync/blob/6b8bdc86/app/src/main/java/de/spahr/ausgaben/db/FinancialInsightsData.java), [XIRR](https://github.com/paras03/KMySync/blob/6b8bdc86/app/src/main/java/de/spahr/ausgaben/reporting/Xirr.java)

We appreciate the upstream work and would welcome the maintainer's views on retaining the complementary strengths of these approaches in KMySync.