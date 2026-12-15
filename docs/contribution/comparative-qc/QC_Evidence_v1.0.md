# Comparative accounting QC — supporting evidence, v1.0
15 December 2026 · PR #18

This companion to the [final comparative assessment](../Comparative_Functional_Assessment_2026-12-15_v1.0.md) makes the test inputs, observed amounts, result classifications and reproduction procedure available for review. All inputs are synthetic. No personal financial data is used.

## Reproduce the native tests

The [exact Java harness](ComparativeAccountingQCTest.java) is the unchanged test source used in the private validation run (Git blob SHA `3bb628b8d379d62358ada53de9a18f072adb76e1`). It contains all 30 ordered fixture definitions, expected-value derivation, the native import/export calls and the result-recording logic.

Check out each of the following revisions in a separate disposable workspace:

| Label | Repository | Commit |
|---|---|---|
| B | PerFermat/KMySync | 00251090f1640de6782c58fb10f96de730354aa8 |
| U | PerFermat/KMySync | 1ed0c6e12ebadaf425a0378f9ceaa29435f801c1 |
| P | paras03/KMySync | 6b8bdc868a23a51937cb34b55e65c9bc5fd57a1e |

Use Java 17, Android SDK platform 36 and build-tools 35.0.0; initialize submodules recursively. Copy the harness into `app/src/test/java/de/spahr/ausgaben/export/ComparativeAccountingQCTest.java` in each disposable checkout. Execute:

```bash
bash gradlew --no-daemon :app:testFullDebugUnitTest --tests 'de.spahr.ausgaben.export.ComparativeAccountingQCTest'
bash gradlew --no-daemon :app:testFullDebugUnitTest
```

Save the first run's JUnit XML from `app/build/test-results/` before running the full suite. The comparison XML contains the QC and EXPORT_QC records with observed rows, amounts, and exception details. The harness reports differences rather than asserting that each implementation is correct; a successful Gradle run is not equivalent to all financial checks matching.

## Native result register

M = matches independent source expectation; D = deviation; S = partial scope (not scored as a full-scope category test). Columns are B/U/P. Amounts are integer minor units, with ledger balances in account currency and projected category totals in transaction currency.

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


## Actual import outputs: deviations and partial-scope cases

The register above supplies expected account and category values for all 30 cases. For every M entry, observed numeric values match those expected. The following compact transcription of the native output records supplies the non-matching amounts and the partial-scope outputs. Unless shown below, all native ledger balances equal the expected movements in the register.

| Test | B — actual balances | U — actual balances | P — actual balances |
|---|---|---|---|
| T13 | Bank=-600000, Loan=800000 | Bank=-600000, Loan=800000 | Bank=-1000000, Loan=800000 |
| T14 | Bank=-6000 | Bank=-6000 | Bank=-10000 |
| T25 | Bank=-5000, Cash=-2000 | Bank=-5000, Cash=-2000 | Bank=0, Cash=-2000 |

For the next table, **M** means the projected category map equals the expected map, **empty** means no projected category amounts, and parentheses give unclassified ledger accounts. Partial-scope rows intentionally show actual amounts rather than a pass/fail conclusion. All other full-scope cases have matching category maps and no unclassified accounts.

| Test | B — projected categories | U — projected categories | P — projected categories |
|---|---|---|---|
| T05 | empty (Bank, Loan) | M | M |
| T06 | Power=8000, Rent=70000 | M | M |
| T07 | empty (Bank, Cash) | M | M |
| T08 | empty (Asset, Cash) | M | M |
| T09 | empty (Bank, Cash) | M | M |
| T10 | Fee=4000, Interest=-4000 | M | M |
| T11 | Interest=-1600000, TDS=160000 | M | M |
| T12 | Interest=-1600000, TDS=160000 | M | M |
| T13 | empty (Bank, Loan) | M | M |
| T14 | empty (Bank) | M | M |
| T15 | empty (Bank, Cash, Savings) | empty (Bank, Cash, Savings) | M |
| T16 | empty (Bank, Cash, Savings) | M | M |
| T17 | empty (Bank) | empty (Bank) | M |
| T18 | empty (Bank, Cash) | empty (Bank, Cash) | M |
| T19 | empty (ABank, ZBank) | M | M |
| T20 | empty (Bank, Foreign) | M | M |
| T21 | empty (ForeignA, ForeignB) | M | empty |
| T22 | empty (Bank, Foreign) | empty (Foreign) | M |
| T23 | empty (Cash) | Rent=50000 | empty |
| T24 | empty (Bank) | empty | Rent=50000 |
| T25 | empty (Bank, Cash) | M | M |
| T26 | empty (Bank, FD, TDSReceivable) | M | M |
| T27 | empty (Bank, Cash) | M | M |
| T29 | empty (Bank, Loan) | M | M |
| T30 | Rent=21000 | M | M |

## Actual export / re-import balances

The export result register above reports note writing, preservation of accounting split attributes and source balance reconciliation for each attempt. The actual post-export native balance maps from the original comparison records are reproduced here. These are movements from the one-transaction synthetic fixture, not opening or closing account balances.

| Test / edited account | B | U | P |
|---|---|---|---|
| E05 / Bank | Bank=-1000000 | Bank=-1000000, Loan=800000 | Bank=-1000000, Loan=1000000 |
| E05 / Loan | Loan=800000 | Bank=-1000000, Loan=800000 | Bank=-800000, Loan=800000 |
| E06 / Bank | Bank=-38500 | Bank=-38500, Cash=-500 | Bank=-38500, Cash=38500 |
| E06 / Cash | Cash=-500 | Bank=-38500, Cash=-500 | Bank=500, Cash=-500 |
| E08 / Asset | Asset=50000 | Asset=50000, Cash=-45000 | Asset=50000, Cash=-50000 |
| E08 / Cash | Cash=-45000 | Asset=50000, Cash=-45000 | Asset=45000, Cash=-45000 |
| E13 / Bank | Bank=-600000 | Bank=-600000, Loan=800000 | Bank=-1000000, Loan=800000 |
| E13 / Loan | Loan=800000 | Bank=-600000, Loan=800000 | Bank=-1000000, Loan=800000 |
| E16 / Bank | Bank=-10000 | Bank=-10000, Cash=3000, Savings=5000 | Bank=-10000, Cash=3000, Savings=5000 |
| E16 / Cash | Cash=3000 | Bank=-10000, Cash=3000, Savings=5000 | Bank=-10000, Cash=3000, Savings=5000 |
| E16 / Savings | Savings=5000 | Bank=-10000, Cash=3000, Savings=5000 | Bank=-10000, Cash=3000, Savings=5000 |
| E20 / Bank | Bank=8000 | Bank=8000, Foreign=-125 | Bank=8000, Foreign=-125 |
| E20 / Foreign | Bank=8000, Foreign=-125 | Bank=8000, Foreign=-125 | Bank=8000, Foreign=-125 |

No-write diagnostics in the comparison XML: E13 Bank (P), transaction not found; E13 Loan and all three E16 sides (P), missing transfer counterparty; E20 Bank (P), conversion rate unknown; E20 Foreign (B/U/P), transaction not found. These attempts preserved the source but did not successfully update the note. No-write attempts are not counted as successful edits.

## Regression evidence

Counts aggregated from original full-flavor JUnit XML test-suite attributes, including the two comparative harness tests per revision:

| Revision | XML test suites | Tests | Passed (excluding skipped) | Skipped | Failures | Errors |
|---|---:|---:|---:|---:|---:|---:|
| B | 260 | 1949 | 1936 | 13 | 0 | 0 |
| U | 261 | 1958 | 1945 | 13 | 0 | 0 |
| P | 298 | 2074 | 2061 | 13 | 0 | 0 |

The native comparative test ran two methods on each of the three original revisions, executing 30 import cases and 13 account-side export attempts per revision. The final assessment distinguishes this from standalone Java checks and from future integration validation. These counts are not a ranking of app quality. The original full JUnit artifact archive is retained; this public companion contains a compact transcription of the relevant comparative outputs plus the unchanged executable harness, rather than hundreds of unrelated regression XML files. No combined candidate, instrumented device, or live sync test is claimed.

We hope the reproducible evidence assists the maintainer in deciding the best approach for KMySync.
