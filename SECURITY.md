# Security policy

Report security issues privately through [GitHub's vulnerability reporting](https://github.com/JaredTweed/QuietNight/security/advisories/new). Use the [issue tracker](https://github.com/JaredTweed/QuietNight/issues) for ordinary bugs. Reports for this fork should go to Quiet Night's maintainer, not to the upstream Granular Volume author.

The current supported release line is Quiet Night 2.x. The app is offline and has no advertising or analytics SDK. Optional coordinates, settings, and headphone calibration remain on the device. See [PRIVACY.md](PRIVACY.md) for special-access details.

F-Droid verifies developer-signed releases. The manual GitHub Actions workflow uses the protected `release-signing` environment. See the [signing procedure](fdroid/SIGNING.md). No developer signing keystore, password, API token, or service credential is required to build the unsigned release. Do not commit signing keys or use a debug key for a production release.
