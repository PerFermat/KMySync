# Integration test summary

**13 December 2026 — contributor validation**

This report describes the integration of the reporting enhancements with KMySync 2.8. The public source commit is [15c6913](https://github.com/paras03/KMySync/commit/15c69130592bc0bc61787ded30e08b7e3232c318), based on upstream [0025109](https://github.com/PerFermat/KMySync/commit/00251090f1640de6782c58fb10f96de730354aa8). The integration validation used a private candidate with the same transferred source changes; the public source was assembled from that candidate on the upstream base. Eight key transferred files were independently checked for identical content and Git blob hashes. The public branch itself has not yet undergone a separate CI run.

| Validation | Standard | FOSS |
|---|---:|---:|
| Debug build | Pass | Pass |
| JUnit suites | 297 | 297 |
| Test cases | 2,072 | 2,072 |
| Passed | 2,059 | 2,059 |
| Failures | 0 | 0 |
| Errors | 0 | 0 |
| Skipped | 13 | 13 |

Wear OS debug build: passed. A Wear OS runtime test was not performed.

The counts were calculated from the individual JUnit XML files, not merely the CI success indicator. Both variants contain the same set of test names. The 13 skips per variant relate to the CSV corpus, real GPG files, SQLCipher, SQLite comparison and statement corpus tests. They are not counted as passes. Earlier Pilot v0.7 recorded 2,053 passes, 13 skips and zero failures or errors in 2,066 cases.

## Reproduce locally

Use a disposable test checkout and initialise the submodule. Follow the upstream SDK requirements. The contributor used Java 17, Android platform 36 and build tools 35.0.0.

```sh
git submodule update --init --recursive
./gradlew :app:assembleFullDebug :app:assembleFossDebug :wear:assembleDebug
./gradlew :app:testFullDebugUnitTest :app:testFossDebugUnitTest
```

Review the XML results under app/build/test-results. The committed synthetic test fixtures are intended to make the relevant financial cases repeatable without personal accounting data. Independent checks of foreign currency splits, reporting and source import, transaction write-back on disposable copies, profile backup/restore, notifications, physical display and synchronisation remain important. The contributor has reconciled the earlier pilot against personal KMyMoney records; this does not establish acceptance of the later upstream integration on every device or accounting configuration.

The contribution is offered under the existing project licensing framework, with appreciation for the original maintainers and transparent acknowledgement of AI-assisted development. No private signing credentials or personal financial records are included.
