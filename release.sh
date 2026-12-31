#!/usr/bin/env bash
# Publishes one file as a release, and tries again when GitHub answers with an error.
# Usage: release.sh <tag> <file> <title> <notes> [--latest=false]
tag=$1 file=$2 title=$3 notes=$4
shift 4

for attempt in 1 2 3 4 5; do
  if gh release view "$tag" >/dev/null 2>&1; then
    # An earlier try got half way: finish that release instead of making a second one.
    gh release upload "$tag" "$file" --clobber &&
      gh release edit "$tag" --draft=false "$@" && exit 0
  else
    gh release create "$tag" "$file" --target "$GITHUB_SHA" --title "$title" --notes "$notes" "$@" && exit 0
  fi
  echo "Publishing $tag failed (try $attempt of 5)."
  [ "$attempt" -lt 5 ] && sleep $((attempt * 15))
done
exit 1
