# Verification of Quiet Night 2.3.0 for F-Droid

- Application ID `dev.jaredtweed.quietnight`, version 2.3.0, version code 57.
- Immutable source tag `quietnight-v2.3.0` at `41fe821545e2ca1aba411929b13466c97f60c8f2`.
- Signed reference and checksums are attached to the [GitHub release](https://github.com/JaredTweed/QuietNight/releases/tag/quietnight-v2.3.0).

## Exact-source verification

F-Droid Server 2.4.5 rebuilt the pinned source using its `gradlew-fdroid` helper, OpenJDK 17, Android SDK 36, and Gradle 8.11.1. Metadata rewrite and lint passed, and source and binary scanners ran without exemptions.

```sh
fdroid build --stop --test --scan-binary --refresh-scanner --no-tarball dev.jaredtweed.quietnight:57
```

The local run reported one successful build and confirmed that the published reference APK matched the rebuild and used the allowed certificate. The independent unsigned APK matched the [GitHub tagged build](https://github.com/JaredTweed/QuietNight/actions/runs/47850794049) byte for byte. Signature copying also verified using `apksigcopier` 1.1.1 and Android `apksigner`.

| Artifact | SHA-256 |
| --- | --- |
| Unsigned APK | `34fa56e72b50aac07243c8ba5878209aa787e03ebfaa35002d9f3a09da938a9e` |
| Signed APK | `f3cd79e418c76068751c756c2cb72b51ce0c35b7ee21362b1ff2fd9907c42b26` |
| Signing certificate | `f90cc5f530bc227418eb1d0a016a790b052e6591a5c038a9979ab6e5544a4e2f` |

## Regression and listing checks

- [Android CI](https://github.com/JaredTweed/QuietNight/actions/runs/47850794275) passed all 166 regression tests. Local debug lint reported zero errors and 79 warnings for the code used in the release.
- The version-code 57 changelog and all four refreshed listing screenshots passed the metadata checker. The offline time-zone city lookup still matches the pinned IANA tzdb source.
- The matching debug implementation was installed and opened on a Pixel 8 Pro before the release version bump. App preferences and the pre-existing accessibility setting were verified after the phone checks.

## Submission review

The [open merge request !54381](https://gitlab.com/fdroid/fdroiddata/-/merge_requests/54381) points to the new release and its screenshots. The [GitLab pipeline](https://gitlab.com/JaredTweed/fdroiddata/-/pipelines/3164946618) passed all nine F-Droid checks for the updated recipe, including verification of the developer-signed reference APK. Maintainer review and inclusion approval remain pending.

The earlier [2.2.1 verification record](https://github.com/JaredTweed/QuietNight/blob/46d59b976d6d159231108637106be05f9548ccf8/fdroid/VERIFICATION.md) documents the original overlay touch-through fix.
