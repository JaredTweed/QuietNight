# F-Droid inclusion submission

Submitted 2026-10-26 in [New app: Quiet Night (!54381)](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/54381).

Updated to version 2.3.0 on 2026-12-07. The recipe pins the full SHA of `quietnight-v2.3.0`. F-Droid publication awaits maintainer review. The submitted description follows.

## Abstract for new app inclusion

### Functions and usage

Quiet Night combines a touch-through evening screen filter with fine media-volume control. Screen tint/dimming and Quiet steps have independent controls. The screen filter supports Always, Custom, and offline sunset-to-sunrise schedules. A trusted accessibility overlay can include notifications and Quick Settings. Sunset defaults to the phone time zone's reference city, with optional one-shot location or manual coordinates for greater accuracy.

Quiet steps provide six 5 dB reductions below Android's usual audible media minimum, followed by mute, with optional Bluetooth audible-floor calibration. Holding volume-down for two seconds mutes media even with the app in the background when the trusted service is enabled. Other keys are ignored immediately; key events are not recorded, normal key handling continues, and key filtering is requested only while Quiet steps is enabled. The service requests no content events, screen retrieval, gesture injection, screenshot capability, or floating accessibility button.

Scheduled filters can fade in over up to 60 minutes; Instant remains the default. Fade progress follows the scheduled start across wake and service restarts. The interface shows calculated sunset/sunrise times and labels custom schedule starts according to the selected fade duration.

Version 2.3.0 applies the same Material styling to the home screen, menus, dialogs, and license notices. Custom schedules use a Material time picker, and the coordinate fields show validation messages inline. The audio controls verify attenuation before restoring an audible headset volume, and scheduled filters handle delayed or stale alarm callbacks more reliably. The ordinary-overlay touch-through fix from version 2.2.1 remains included.

The app has no internet permission, advertising, analytics, accounts, billing, or non-free runtime dependencies.

<img src="https://raw.githubusercontent.com/JaredTweed/QuietNight/quietnight-v2.3.0/docs/quiet-night/home.png" width="205" alt="Quiet Night home"> <img src="https://raw.githubusercontent.com/JaredTweed/QuietNight/quietnight-v2.3.0/docs/quiet-night/schedule.png" width="205" alt="Custom schedule"> <img src="https://raw.githubusercontent.com/JaredTweed/QuietNight/quietnight-v2.3.0/docs/quiet-night/sunset.png" width="205" alt="Automatic sunset schedule"> <img src="https://raw.githubusercontent.com/JaredTweed/QuietNight/quietnight-v2.3.0/docs/quiet-night/audio.png" width="205" alt="Quiet media steps">

### Purpose and differentiation

This is maintained by Jared Tweed as an independent GPL-3.0-only application derived from Granular Volume / Quiet Dial. It addresses evening light and media volume that remains too loud at Android's lowest step. Beyond the original volume controller, it adds scheduled display tint/dimming, system-UI filtering, offline solar timing without mandatory device-location access, independent screen/audio controls, background held-key mute, and a minimal Material interface with a themed icon. It has a distinct package ID, name, icon, issue tracker, privacy policy, and current listing. Upstream attribution is retained.

Source: https://github.com/JaredTweed/QuietNight

Release: **2.3.0 (57)**, immutable tag `quietnight-v2.3.0`, source `41fe821545e2ca1aba411929b13466c97f60c8f2`.

### Maintenance-history disclosure

The inherited source history starts on 2026-06-26, while this fork's development began on 2026-10-23. The maintainer uses and tests the application on their phone, including the background hold-to-mute behavior. We do not claim a three-month fork history, an established public user base, or an already approved policy exception. Please assess eligibility under Quality Control point 6; if additional maintenance history or usage evidence is required, please advise. The policy checkbox below is left open for that assessment.

## Checklist

### Policy

* [ ] The app complies with the inclusion criteria, including Quality Control point 6 — see the history disclosure above; reviewer assessment is requested.
* [x] The maintainer of this independent application, Jared Tweed, has explicitly authorized this submission and developer-signed reproducible builds. Original authorship is preserved in the GPL source and notices.
* [x] The upstream repository includes `en-US` Fastlane summary, description, icon, four current screenshots, and a code-57 changelog. README screenshots were updated before this release was tagged.

### Docs

* [x] Read CONTRIBUTING.md, the metadata reference, repository templates, and the Quick Start Guide.
* [x] The build recipe follows the Gradle module template: `subdir: android/app`, `gradle: [fdroid]`, no output override or scanner exemptions.

### Merge Request Setup

* [x] The title uses `New app: Quiet Night`.
* [x] The fork is public and the app-specific source branch is not protected.
* [x] This request adds only one app and only its YAML metadata file.
* [x] No existing Quiet Night fdroiddata merge request was found. No related RFP issue is being closed.

### Metadata

* [x] The file is `metadata/dev.jaredtweed.quietnight.yml`, valid YAML with LF line endings.
* [x] Descriptions, screenshots, icon, and changelog remain in the upstream app repository.
* [x] The release is tagged and automatic updates are scoped to `quietnight-v*`, excluding inherited upstream tags for another application ID.
* [x] AuthorName, source, issue tracker/contact route, and changelog links are present.
* [x] Only the latest version is included; there are no disabled builds.
* [x] The commit field contains the complete 40-character source hash.
* [x] No external source repositories or srclibs are required. Runtime dependencies are FLOSS artifacts from Google Maven and Maven Central. IANA city data is public domain, pinned, and generated offline.
* [x] R8/resource shrinking are enabled and encrypted AGP dependency information is disabled.
* [x] Developer-signed reproducible builds are enabled. `Binaries` selects the [signed 2.3.0 reference APK](https://github.com/JaredTweed/QuietNight/releases/download/quietnight-v2.3.0/QuietNight-2.3.0.apk), and `AllowedAPKSigningKeys` pins certificate SHA-256 `f90cc5f530bc227418eb1d0a016a790b052e6591a5c038a9979ab6e5544a4e2f`. The protected [signing workflow](SIGNING.md) uses GitHub environment secrets. Debug builds retain their separate `.debug` application ID.
* [x] ABI splitting is not needed: the optimized APK is approximately 2.4 MB and the app contains no ABI-specific native code.

### Build and pipeline evidence

* [x] F-Droid Server 2.4.5 metadata rewrite and lint passed locally.
* [x] A clean checkout of the exact public source commit passed `fdroid build --stop --test --scan-binary --refresh-scanner --no-tarball dev.jaredtweed.quietnight:57`: **one build succeeded**, with source and APK scanners enabled and no bypasses.
* [x] All 166 app regression tests passed. The [exact-source Android CI](https://github.com/JaredTweed/QuietNight/actions/runs/47850794275) and [tagged release build](https://github.com/JaredTweed/QuietNight/actions/runs/47850794049) passed. App lint has no errors; 79 warnings are disclosed in the verification notes.
* [x] Locally verified the original developer signature against the independent F-Droid rebuild. All nine [GitLab submission checks](https://gitlab.com/JaredTweed/fdroiddata/-/pipelines/3164946618) passed for version 2.3.0, including the independent rebuild and reference APK signature verification.
* [ ] F-Droid maintainer review and CI-produced APK/device review remain pending.

### APK report notes

The APK report's minor findings reflect disclosed, optional features: `SYSTEM_ALERT_WINDOW` is the ordinary-app overlay fallback; coarse/fine location are requested only for an explicit one-time accuracy upgrade (the default time-zone mode needs neither); and the accessibility-service intent is for trusted system-UI filtering and the opt-in service's scoped volume-key shortcut, without screen content retrieval or recorded keys. In 2.3.0, `WRITE_SETTINGS` is retained solely to recover a pending brightness transaction from an older version; new installs never request it and overlay dimming does not write system brightness. Exact-alarm access is only the older-Android/app-overlay scheduling fallback.

Build verification: https://github.com/JaredTweed/QuietNight/blob/main/fdroid/VERIFICATION.md

The clean unsigned APK SHA-256 is `34fa56e72b50aac07243c8ba5878209aa787e03ebfaa35002d9f3a09da938a9e`. The tagged GitHub CI artifact has exactly the same unsigned SHA-256. Copying the developer signature onto this independent clean F-Droid rebuild verifies using `apksigcopier` 1.1.1 and Android `apksigner`. The signed APK SHA-256 is `f3cd79e418c76068751c756c2cb72b51ce0c35b7ee21362b1ff2fd9907c42b26`. Inclusion approval remains pending.
