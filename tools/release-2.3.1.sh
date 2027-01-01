#!/usr/bin/env bash
# Run from the verification branch with GitHub CLI and GitLab SSH access.
# Requires fdroidserver, apksigcopier, JDK 17, Android SDK 36 and build-tools 35.
set -euo pipefail
repo=JaredTweed/QuietNight
source_sha=8f3e8d5b8a63159ec845aa6acbccb0ea51073e50
app=dev.jaredtweed.quietnight
tag=quietnight-v2.3.1
apk=QuietNight-2.3.1.apk
here=$(cd "$(dirname "$0")/.." && pwd)
recipe=metadata/$app.yml
for tool in git gh fdroid apksigcopier jq sha256sum curl; do command -v "$tool" >/dev/null; done
export PATH="${ANDROID_HOME:?Set ANDROID_HOME}/build-tools/35.0.0:$PATH"
test -x "$ANDROID_HOME/build-tools/35.0.0/apksigner"
gh auth status --hostname github.com >/dev/null
command -v aapt2 >/dev/null
work=$(mktemp -d)
echo "Working directory retained at $work"
cd "$work"
git clone --depth 1 --branch "$app" git@gitlab.com:JaredTweed/fdroiddata.git data
git clone https://github.com/$repo.git source
git -C source merge-base --is-ancestor "$source_sha" origin/main || { echo "Release commit missing from main."; exit 1; }
git -C source checkout --detach "$source_sha"
cmp "source/fdroid/$recipe" "data/$recipe" || { echo "Submission changed. Review before updating."; exit 1; }
cp "$here/fdroid/$recipe" "data/$recipe"
grep -Fxq "    commit: $source_sha" "data/$recipe"
cd data
fdroid lint "$app"
cd ../source
if ! git show-ref --verify --quiet "refs/tags/$tag"; then
    gh api --method POST "repos/$repo/git/refs" -f ref="refs/tags/$tag" -f sha="$source_sha"
    git fetch origin "refs/tags/$tag:refs/tags/$tag"
fi
test "$(git rev-parse "$tag^{commit}")" = "$source_sha"
cd ../data
# Before publication a missing reference may cause a nonzero exit. Accept only
# a completed APK from this fresh checkout for comparison. Require a full pass
# after publication before pushing the recipe.
build() {
    fdroid build --stop --test --scan-binary --refresh-scanner --no-tarball "$app:58"
}
if ! build > "$work/build.log" 2>&1; then
    tail -40 "$work/build.log"
    url="https://github.com/$repo/releases/download/$tag/$apk"
    test "$(curl -sSL -o /dev/null -w '%{http_code}' "$url")" = 404
    grep -Fq "$url" "$work/build.log"
    grep -Eq "Downloading Binaries from .* failed|404" "$work/build.log"
fi
rebuilt="$work/data/tmp/${app}_58.apk"
test -s "$rebuilt"
cd "$work"
for attempt in {1..30}; do
    run=$(gh run list -R "$repo" --workflow fdroid-repro-build.yml --event push --commit "$source_sha" --json headBranch,databaseId --jq '.[] | select(.headBranch=="quietnight-v2.3.1") | .databaseId' | head -1)
    [[ -n "$run" ]] && break
    sleep 5
done
test -n "$run" || { echo "No tagged build found. Check Actions and retry."; exit 1; }
if [[ $(gh run view "$run" -R "$repo" --json status --jq .status) != completed ]]; then
    gh run watch -R "$repo" "$run" --exit-status
fi
test "$(gh run view "$run" -R "$repo" --json conclusion --jq .conclusion)" = success
gh run download -R "$repo" "$run" -n quiet-night-unsigned-release -D ci
mapfile -t files < <(find ci -name '*.apk')
test "${#files[@]}" = 1
cmp "${files[0]}" "$rebuilt"
aapt2 dump badging "$rebuilt" > badging
grep -Fq "package: name='$app' versionCode='58' versionName='2.3.1'" badging
if ! gh release view "$tag" -R "$repo" >/dev/null 2>&1; then
    digest=$(sha256sum "$rebuilt" | cut -d' ' -f1)
    test "$digest" = fcf382415d6b4d5866de210ef0fe984f66bd889df53baf5a65e0b8e8a34e5f12
    test "$(gh api "repos/$repo/commits/main" --jq .sha)" = "$source_sha"
    if [[ -z "${SIGN_RUN_ID:-}" ]]; then
        start=$(date -u +%FT%TZ)
        gh workflow run sign-release.yml -R "$repo" --ref main -f run_id="$run" -f rebuilt_sha256="$digest"
        for attempt in {1..30}; do
            SIGN_RUN_ID=$(gh run list -R "$repo" --workflow sign-release.yml --event workflow_dispatch \
              --commit "$source_sha" --branch main --json createdAt,databaseId \
              | jq -r --arg start "$start" '[.[] | select(.createdAt >= $start)] | if length == 1 then .[0].databaseId else empty end')
            [[ -n "$SIGN_RUN_ID" ]] && break
            sleep 5
        done
    fi
    [[ "$SIGN_RUN_ID" =~ ^[0-9]+$ ]]
    echo "Review signing for unsigned run $run and digest $digest at https://github.com/$repo/actions/runs/$SIGN_RUN_ID"
    gh run watch "$SIGN_RUN_ID" -R "$repo" --exit-status
    gh api "repos/$repo/actions/runs/$SIGN_RUN_ID" | jq -e --arg sha "$source_sha" \
      '.head_sha == $sha and .head_branch == "main" and .path == ".github/workflows/sign-release.yml" and .conclusion == "success"' >/dev/null
    gh run download "$SIGN_RUN_ID" -R "$repo" -n signed-release -D signed
    cp "signed/$apk" "$apk"
    apksigner verify --print-certs "$apk" > signer
    grep -Fxq "Signer #1 certificate SHA-256 digest: f90cc5f530bc227418eb1d0a016a790b052e6591a5c038a9979ab6e5544a4e2f" signer
    apksigcopier compare --unsigned "$apk" "$rebuilt"
    cp source/fdroid/release-signing-certificate.pem .
    sha256sum "$apk" release-signing-certificate.pem > SHA256SUMS
    gh release create "$tag" -R "$repo" --verify-tag --title "Quiet Night 2.3.1" \
        --notes-file source/fastlane/metadata/android/en-US/changelogs/58.txt \
        "$apk" release-signing-certificate.pem SHA256SUMS
fi
curl -fLsS --retry 3 "https://github.com/$repo/releases/download/$tag/$apk" -o public.apk
if test -f "$apk"; then cmp "$apk" public.apk; fi
apksigcopier compare --unsigned public.apk "$rebuilt"
apksigner verify --print-certs public.apk > cert
grep -Fq "Signer #1 certificate SHA-256 digest: f90cc5f530bc227418eb1d0a016a790b052e6591a5c038a9979ab6e5544a4e2f" cert
sha256sum public.apk "$rebuilt"
cd data
mv "$rebuilt" ../first-build.apk
build
cmp ../first-build.apk "$rebuilt"
git add -- "$recipe"
git commit -m "Update Quiet Night to 2.3.1 (58)" -- "$recipe"
git push origin "HEAD:refs/heads/$app"
echo 'Check the pipeline at https://gitlab.com/fdroid/fdroiddata/-/merge_requests/54381'
