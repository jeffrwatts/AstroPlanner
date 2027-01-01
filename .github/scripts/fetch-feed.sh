#!/usr/bin/env bash
# Downloads one of the app's public data files into feed.json and prints its size, for the Crash
# triage agent (.claude/prompts/crash-triage.md). Only the public bucket, only JSON files, only
# into feed.json: the agent may run this, not curl itself.
#   .github/scripts/fetch-feed.sh photometry/v1/index.json
set -euo pipefail
path="${1:-}"
if ! [[ "$path" =~ ^[A-Za-z0-9_][A-Za-z0-9_./-]*\.json$ ]] || [[ "$path" == *..* ]]; then
  echo "usage: fetch-feed.sh <path in the bucket, ending in .json>, e.g. photometry/v1/index.json" >&2
  exit 2
fi
curl -q -fsS --compressed --max-time 120 -o feed.json "https://storage.googleapis.com/astroplanner-sky-images/$path"
echo "$path: $(wc -c < feed.json | tr -d ' ') bytes, saved as feed.json"
