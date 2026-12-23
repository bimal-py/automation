#!/bin/sh
# Releases a new AutoPost version in one go:
#   ./release.sh 1.0.1
# 1. tags v1.0.1 and pushes the tag (GitHub Actions builds, signs and publishes the APK),
# 2. waits for that build,
# 3. updates the APK name in the README's install help (adb install AutoPost-x.y.z.apk) and pushes that.
# The README's "Download APK" buttons link releases/latest/download/AutoPost.apk, so they never need changing.
# Run it from this folder with everything committed and pushed to main
# (any local branch is fine, as long as it is the same commit as GitHub's main).
set -e

version="$1"
case "$version" in
  [0-9]*.[0-9]*.[0-9]*) ;;
  *) echo "usage: ./release.sh 1.2.3"; exit 1 ;;
esac
tag="v$version"
repo="bimal-py/automation"

cd "$(dirname "$0")"
git diff --quiet && git diff --cached --quiet || { echo "Commit or stash your changes first."; exit 1; }
git fetch -q origin main
[ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || {
  echo "This commit is not what GitHub's main has. Push it first: git push origin HEAD:main"; exit 1; }

echo "Tagging $tag and starting the release build..."
git tag -a "$tag" -m "AutoPost $version"
git push -q origin "$tag"

sleep 10
run=$(gh run list -R "$repo" --workflow android-release.yml --branch "$tag" --limit 1 --json databaseId --jq '.[0].databaseId')
echo "Building: https://github.com/$repo/actions/runs/$run"
gh run watch "$run" -R "$repo" --exit-status > /dev/null || { echo "The build failed: see the link above. The README was not changed."; exit 1; }

echo "Release published. Updating the APK name in the README..."
sed -i '' -E "s#releases/download/v[0-9][^/]*/AutoPost-[0-9][^\")]*\\.apk#releases/download/$tag/AutoPost-$version.apk#g" README.md
sed -i '' -E "s#adb install AutoPost-[0-9][0-9.]*[0-9]\\.apk#adb install AutoPost-$version.apk#g" README.md
git commit -q -am "README: install help for $tag"
git push -q origin HEAD:main
branch=$(git branch --show-current)
[ -z "$branch" ] || [ "$branch" = "main" ] || git push -q origin "HEAD:$branch"
echo "Done: https://github.com/$repo/releases/tag/$tag"
