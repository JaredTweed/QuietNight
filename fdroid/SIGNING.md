# Developer-signed reproducible releases

Quiet Night uses a developer release certificate so the same verified APK can be distributed through GitHub and F-Droid. F-Droid rebuilds the tagged source and verifies the signed reference APK before publication. The `Binaries` URL and `AllowedAPKSigningKeys` fingerprint are pinned in the build recipe. The public certificate is `release-signing-certificate.pem`.

Certificate SHA-256:

`f90cc5f530bc227418eb1d0a016a790b052e6591a5c038a9979ab6e5544a4e2f`

## Private signing material

The GitHub Actions environment `release-signing` holds the original PKCS12 keystore in `QUIET_NIGHT_KEYSTORE_BASE64` and its password in `QUIET_NIGHT_KEYSTORE_PASSWORD`. Only the main branch can deploy to this environment. JaredTweed reviews deployments. Approve only the expected signing workflow after checking its source, commit and inputs. Never print secrets or include them in artifacts.

A new computer needs access to the GitHub account to trigger signing. Keep GitHub recovery codes and a separate encrypted backup of the original keystore off this computer, with its password in a password manager. GitHub's secrets API does not return stored values. Never replace a lost key with a newly generated one.

## Release procedure

1. Bump the version and changelog, complete app checks, and publish a new immutable `quietnight-vVERSION` source tag. Never move a published tag or replace a published APK.
2. Download that tag's unsigned APK from the GitHub release-build workflow.
3. Pin the same full source commit in the F-Droid recipe and obtain an independent clean F-Droid rebuild. Keep source and binary scanners enabled.
   With the reference URL already configured, the first F-Droid build can finish compiling and scanning before failing to download the unpublished reference. Its unsigned APK remains in `tmp/`. Compare that APK to GitHub CI before signing, then rerun the full F-Droid verification once the reference is public.

4. Compute `sha256sum /path/to/fdroid-rebuilt-unsigned.apk`. Open [Sign Quiet Night release](https://github.com/JaredTweed/QuietNight/actions/workflows/sign-release.yml) and select **Run workflow** on `main`. Enter the numeric run ID from the tagged unsigned build URL and the independent rebuild's lowercase SHA-256. Review and approve the pending deployment. Download the `signed-release` artifact and extract its APK to `.fdroid-release/`. The workflow checks the tagged build, digest, application ID and signing certificate. It leaves publication to the maintainer.

5. Verify signature copying with `apksigcopier` 1.1.1 and Android `apksigner` on the PATH:

```sh
apksigcopier compare --unsigned \
  .fdroid-release/QuietNight-2.3.0.apk /path/to/fdroid-rebuilt-unsigned.apk
```

6. Publish `QuietNight-VERSION.apk`, the public certificate, and checksums as assets of the existing matching GitHub source tag. Confirm the public download's SHA-256 matches the verified signed artifact. The F-Droid reference URL is `https://github.com/JaredTweed/QuietNight/releases/download/quietnight-v%v/QuietNight-%v.apk`.
7. Check the F-Droid pipeline's actual reproducibility result before reporting success. Do not work around a mismatch by disabling checks or substituting the reference binary for the source rebuild.

See [F-Droid's reproducibility documentation](https://f-droid.org/docs/Reproducible_Builds/) and [the signing-tool compatibility notes](https://github.com/obfusk/apksigcopier#what-about-signatures-made-by-apksigner-from-build-tools--3500-rc1).

## Offline fallback

The encrypted PKCS12 keystore is stored outside the repository at `~/.local/share/quietnight/signing/release.p12`, alias `quietnight-release`. Its directory has mode 0700 and the file has mode 0600. The password is stored in the desktop Secret Service keyring with attributes `application=quietnight` and `purpose=release-signing`. The key is RSA-4096 with a 10,000-day certificate validity.

Use Python 3.11+, JDK 17, Android SDK build-tools 35.0.0, and `secret-tool` to sign locally. For example:

```sh
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
python3 tools/sign_release.py \
  --reference /path/to/github-ci-unsigned.apk \
  --reproduced /path/to/fdroid-rebuilt-unsigned.apk \
  --output .fdroid-release/QuietNight-2.3.0.apk
```

The helper refuses different unsigned bytes, debug application IDs, already signed inputs, an incorrect certificate, and replacement of an existing output. It uses `apksigner --alignment-preserved true`: build-tools 35 otherwise rewrites ZIP alignment padding and prevents signature copying. The complete APK is verified before it is atomically made available at the output path. Passwords are passed through a process environment variable, never command-line arguments or output.
