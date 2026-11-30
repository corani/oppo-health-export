# Phone validation

Tested on November 30, 2026, on the connected PJD110 running Android 16, with OPPO Health 6.11.11_ef2b993_261127.

Installed APK: build/health-export.apk, version 0.1.0.

SHA-256: ae7bd74e378462db5d1308267f88acd69c2d2dac615ea898cc45eac6e393a209

| Check | Result |
| --- | --- |
| Android build, signing verification, parser tests | Passed |
| Actual activity launch | Passed after replacing unsupported Java file APIs; compilation now uses Android API stubs |
| On-device recognition of a real score-69 gauge crop | Passed; recognition error 0.0122 and separation from next candidate 0.1667 |
| Blank image | Rejected rather than guessed |
| ADB collection, November 29 | Complete; all 17 values match the existing daily note |
| Manual Collect button, default November 23-29 range | Complete; 119 values across 7 days match the existing daily notes, with no missing fields |
| ADB collection, November 22 | Complete; all 17 values match, including 515 main-session sleep minutes; the separate 48-minute nap is ignored |
| Overlapping collection request | Rejected with broadcast result code 1; active collection continued |
| ADB cancellation | Accepted; job reached cancelled and retained its partial result |
| Output retrieval | JSON returned through the shell-protected provider; Markdown displayed in the app |

The final comparisons cover 136 values on 8 distinct dates. Obsidian notes were read for comparison and were not modified. Manual week collection took approximately four minutes on this phone.

The installed build excludes invisible accessibility nodes, clears stale accessibility caches on supported Android versions, checks date transitions, and waits for detail pages to load. These changes fixed incorrect readings from OPPO's hidden views and timing-sensitive navigation during early tests.

Validation is specific to this phone, OPPO version, English interface, and current portrait layout. New app layouts, fonts, or missing records can cause an explicit partial or failed collection. Sleep-score recognition remains confidence-gated; unrecognized values are not filled in.
