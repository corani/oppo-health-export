# Health Export

Personal Android app for collecting OPPO Health's daily stats into copyable Obsidian Markdown or JSON. Native Java and Android APIs only; no network permission or third-party runtime dependencies.

## On the phone

Install build/health-export.apk, open Health Export, and enable its accessibility service. Choose an inclusive date range, then Collect. The default is the previous completed Monday through Sunday in the phone's timezone. Keep the phone unlocked and leave OPPO Health in the foreground during collection. Tap the bottom overlay to stop. The app returns to its results screen afterward.

Markdown and JSON switch the output; Copy copies it. Incomplete dates are marked explicitly, and missing values are omitted rather than replaced with zero. The app never edits Obsidian notes.

## Agent control

tools/collect.py starts collection over ADB, polls progress, and writes the result to standard output. Options are --start YYYY-MM-DD, --end YYYY-MM-DD, --adb PATH, --serial SERIAL, --format json|markdown, and --timeout SECONDS. Without dates it uses the previous completed week in the computer's timezone. Pass dates explicitly if the computer and phone have different timezones. Exit status is zero only for a complete collection; partial results are still printed.

The ADB interface is also available directly:

| Operation | Contract |
| --- | --- |
| Start | Explicit broadcast to dev.daniel.healthexport/.ControlReceiver, action dev.daniel.healthexport.COLLECT; string extras start, end, optional unique request_id |
| Stop | Same receiver, action dev.daniel.healthexport.CANCEL |
| Progress | content://dev.daniel.healthexport.results/jobs/REQUEST_ID/status |
| JSON | content://dev.daniel.healthexport.results/jobs/REQUEST_ID/result |
| Markdown | content://dev.daniel.healthexport.results/jobs/REQUEST_ID/markdown |

Read URIs with Android's content read command. The word latest can replace REQUEST_ID for inspection; agents should use their own request ID to avoid mixing runs. Broadcast result code 0 means accepted, 1 means rejected. Existing request IDs are rejected. Only one collection may run at a time.

Status states: running, complete, partial, failed, cancelled, interrupted. Results include per-day completeness, missing fields, errors, source app version, timezone, and timestamps. Before importing, require a complete result and matching date. Failed and cancelled collections retain values gathered so far.

Both exported Android components require android.permission.DUMP, which the ADB shell holds and ordinary apps cannot obtain. Files are in app-private storage. Uninstalling the app deletes them. No Health Connect, database access, cloud transfer, or automatic schedule is involved.

## Field sources

| OPPO screen | Fields |
| --- | --- |
| Steps | steps-count, steps-km, active-cals, climbed-floors |
| Heart rate | sleep-heartrate (Sleep benchmark), resting-heartrate, walking-heartrate |
| SpO2 | spo2-min, spo2-max from the daily range |
| Sleep | sleep-score, sleep-duration, sleep-deep, sleep-light, sleep-rem, sleep-start, sleep-awake, wrist-temp |

Only the main sleep session is used; naps are ignored. If multiple staged sessions exist, the longest is selected. Duration and awake values are minutes, not awakening counts. Stage percentages are copied from OPPO, not recalculated. All three heart rates come from Heart rate. Wrist temperature is the signed Celsius deviation under Sleep / Vital signs, checked against the wrist-temperature graph.

A small offline digit reader recognizes historical sleep scores from gauge screenshots using Android's font templates. It refuses uncertain readings. Other fields use accessibility text. Failed score crops remain privately with the job for troubleshooting; successful screenshots are not saved.

Navigation targets OPPO Health's English interface in portrait orientation. OPPO updates may require selector changes. Dates are checked after navigation. Collections are limited to 366 days and dates within five years; navigating far back takes time. Unrecognized or missing values are never guessed.

## Build and checks

Run build.sh with Java available through JAVA_HOME or mise. It requires Android platform 35 and build-tools 35.0.0. The SDK defaults to ~/.local/share/oppo-android-toolchain/sdk, overridden by OPPO_ANDROID_SDK. Output: build/health-export.apk. Preserve the ignored signing.keystore for future updates with the same signing key.

Compilation uses Android's API stubs. The small compile-only LambdaMetafactory stub supplies a javac intrinsic omitted from android.jar; D8 rewrites lambdas and the stub is never packaged. Parser checks cover nap exclusion, awake minutes, units, zero values, and date boundaries. The DeviceChecks instrumentation runner tests activity launch, a real score-gauge image, and blank-image rejection on the phone.

This is a personal sideloaded app, not an OPPO-supported integration.
