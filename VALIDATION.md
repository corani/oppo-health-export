# Phone validation

## December 14, 2026: version 0.2.1 display fix

APK SHA-256: 49558b0403db0f33af1bcff7e0e46b5cfe5d74666c190d626d8bb77967b3b454

The saved JSON and Markdown for manual-1797216182097 both contained the two December 7 sleep sessions. The fixed-height result field inside the page ScrollView made later content difficult to reach. The result now uses wrap-content height so the page has one scrollable result area.

Build, signing verification, and existing parser checks passed. Installed on the phone and visually verified that Session 1 (4h43), Session 2 (2h16), and the complete overview are visible through ordinary page scrolling. Existing saved results were retained; no collection was rerun for this display-only change.

## December 14, 2026: version 0.2.0, schema version 2

Updated on the connected PJD110 with OPPO Health 6.11.11_ef2b993_261127. APK installed in place with existing history and accessibility authorization retained.

APK SHA-256: 58e1c223ed4e4febb9be9abe9369c89d07165276264908e5642df0ac38e33362

| Check | Result |
| --- | --- |
| Android build, signing verification, parser checks | Passed: split sessions, naps, deduplication, stage minutes, source-unavailable versus unread, zero values, date boundaries |
| December 7 split-night panel, final build | Complete; both 23:51-04:37 (283 min) and 05:04-07:28 (136 min) retained separately, with all stage minutes and displayed percentages; overview retained; 11 daily readings unchanged |
| December 13 inline sessions and missing HR | Complete after scrolling fix; 525-minute staged sleep plus OPPO-labeled 109-minute nap retained separately; walking-heartrate is "-" and listed as unavailable, not missing |
| Failed-read output | A page-loading failure produced explicit "-" values with missing fields and failed state, distinct from confirmed source absence |
| Scrolling termination | Ignores changing recommendation text; stops after the session section and required readings; waits briefly for a rebuilding date control |

December 7's final-build request was agent-327dda69eef142be; December 13's successful scrolling-fix request was agent-35785498ed004417. The final build additionally adds a bounded wait for the date control when entering a screen; the collection/parsing behavior is unchanged from the successful December 13 run.

Night aggregation belongs to the skill. December 7 combines to 419 sleep minutes and 40 awake minutes including its 27-minute gap. The user also confirmed December 13's nearby OPPO-labeled nap belongs to the same sleep: 634 sleep minutes, 24 known awake minutes including its 23-minute gap, and the available 7/62/31 percentages retained without a daily-note annotation.

## November 30, 2026: version 0.1.0

Tested on November 30, 2026, on the connected PJD110 running Android 16, with OPPO Health 6.11.11_ef2b993_261127.

APK tested at that time: build/health-export.apk, version 0.1.0.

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
