#!/usr/bin/env bash
# Keeps a "Pipeline" checklist at the top of an issue's or pull request's description up to date,
# so the state of a piece of work is the first thing on its page. Called by the agent, review,
# merge and release workflows.
# Design: docs/agentic-workflow.md, "Following the pipeline".
#
#   pipeline.sh set <number> <step> <state> [text] [url]   update one step on an issue or PR
#   pipeline.sh pr <pr> <step> <state> [text] [url]        the same on a PR and every issue it closes
#   pipeline.sh notify <number> <text> [url]               a new comment that mentions the owner
#   pipeline.sh issues-for-pr <pr>                         issues the PR closes, one per line
#   pipeline.sh pr-for-issue <issue>                       the open agent PR for an issue, if any
#   pipeline.sh pr-for-sha <sha>                           the merged PR of a commit on main, if any
#
# Steps:  reported triage plan build pr ci review approval merged released
# States: pending running waiting done failed skipped
#
# The checklist sits between two HTML-comment markers; the rest of the description is left as
# written. It carries its own state as base64 JSON in the opening marker, so each workflow reads
# what the others wrote. Editing a description sends no notification; `notify` is used only when
# the owner has something to do. Needs GITHUB_REPOSITORY, GH_TOKEN, and for notify
# GITHUB_REPOSITORY_OWNER. Times are shown in $PIPELINE_TIMEZONE (default UTC).
set -euo pipefail

REPO="${GITHUB_REPOSITORY:?GITHUB_REPOSITORY is not set}"
MARKER="pipeline-status"
END_MARKER="<!-- /pipeline-status -->"
DOC_URL="${GITHUB_SERVER_URL:-https://github.com}/$REPO/blob/main/docs/agentic-workflow.md#following-the-pipeline"
export TZ="${PIPELINE_TIMEZONE:-UTC}"

# Which steps a new checklist lists before any of them has happened.
template() {
  case "$1" in
    crash)    echo '["reported","triage","build","pr","ci","review","merged","released"]' ;;
    feature)  echo '["plan","build","pr","ci","review","merged","released"]' ;;
    research) echo '["plan"]' ;;
    agent-pr) echo '["build","ci","review","merged","released"]' ;;
    pr)       echo '["ci","review","merged","released"]' ;;
    *)        echo '["build","pr","ci","review","merged","released"]' ;;
  esac
}

# Reads the issue or pull request JSON (from the issues API) on stdin.
kind_of() {
  local item labels number
  item=$(cat)
  if [ "$(jq -r '.pull_request != null' <<< "$item")" = true ]; then
    number=$(jq -r .number <<< "$item")
    case "$(gh api "repos/$REPO/pulls/$number" --jq .head.ref)" in
      agent/*) echo agent-pr ;;
      *) echo pr ;;
    esac
    return
  fi
  labels=$(jq -r '[.labels[].name] | join(" ")' <<< "$item")
  case " $labels " in
    *" crash "*) echo crash ;;
    *" research "*) echo research ;;
    *" feature "*) echo feature ;;
    *) echo task ;;
  esac
}

render() {
  jq -r --arg doc "$DOC_URL" '
    def name: {reported: "Reported", triage: "Triage", plan: "Plan", build: "Build",
      pr: "Pull request", ci: "CI", review: "Review", approval: "Owner approval",
      merged: "Merged", released: "Released to Play internal"}[.];
    def icon: {running: "🔄", waiting: "⏸️", done: "✅", failed: "❌", skipped: "➖"}[.] // "⏳";
    . as $state
    | ["reported", "triage", "plan", "build", "pr", "ci", "review", "approval", "merged", "released"]
    | map(select(. as $s | ($state.template | index($s)) != null or $state.steps[$s] != null))
    | map(. as $s | ($state.steps[$s] // {}) as $e
        | "- " + (($e.state // "pending") | icon) + " **" + ($s | name) + "**"
          + (if ($e.text // "") != "" then ": " + $e.text else "" end)
          + (if ($e.url // "") != "" then " · [details](" + $e.url + ")" else "" end)
          + (if $e.at then " · " + ($e.at | strflocaltime("%b %d %H:%M %Z")) else "" end))
    | "<!-- '"$MARKER"' " + ($state | tojson | @base64) + " -->\n"
      + "**Pipeline**\n\n" + join("\n")
      + "\n\n<sub>Kept up to date by the agent workflows. [How to read this](" + $doc + ")</sub>\n\n---\n"
      + "'"$END_MARKER"'"
  '
}

one_line() {
  local text="${1//$'\r'/ }"
  text="${text//$'\n'/ }"
  text="${text//<!--/<!-}"
  [ "${#text}" -le 300 ] || text="${text:0:297}..."
  printf '%s' "$text"
}

cmd_set() {
  local number="$1" step="$2" state="$3" text url item json block
  text=$(one_line "${4:-}")
  url="${5:-}"
  item=$(gh api "repos/$REPO/issues/$number")
  json=$(jq -r '(.body // "") | capture("<!-- '"$MARKER"' (?<s>[A-Za-z0-9+/=]+) -->").s // empty | @base64d' <<< "$item")
  if [ -z "$json" ]; then
    json=$(jq -cn --argjson t "$(template "$(kind_of <<< "$item")")" '{template: $t, steps: {}}')
  fi
  json=$(jq -c --arg step "$step" --arg state "$state" --arg text "$text" --arg url "$url" \
    '.steps[$step] = {state: $state, text: $text, url: $url, at: now}' <<< "$json")
  block=$(render <<< "$json")
  # Replace the block at the top, or put a new one above the description.
  jq -n --arg block "$block" --arg end "$END_MARKER" --arg start "<!-- $MARKER " \
    --argjson item "$item" '
      ($item.body // "") as $body
      | ($body | split($end)) as $parts
      | {body: (if ($parts | length) > 1
          then ($parts[0] | split($start)[0]) + $block + ($parts[1:] | join($end))
          else $block + "\n\n" + $body end)}' \
    | gh api -X PATCH "repos/$REPO/issues/$number" --input - > /dev/null
}

cmd_issues_for_pr() {
  gh pr view "$1" --repo "$REPO" --json closingIssuesReferences \
    --jq '.closingIssuesReferences[].number'
}

cmd_pr() {
  local pr="$1" issue
  cmd_set "$@"
  for issue in $(cmd_issues_for_pr "$pr"); do
    cmd_set "$issue" pr done "#$pr" "${GITHUB_SERVER_URL:-https://github.com}/$REPO/pull/$pr"
    cmd_set "$issue" "${@:2}"
  done
}

cmd_notify() {
  local owner="${GITHUB_REPOSITORY_OWNER:?GITHUB_REPOSITORY_OWNER is not set}" body
  body="@$owner $(one_line "$2")"
  [ -z "${3:-}" ] || body+=" · [details]($3)"
  gh api "repos/$REPO/issues/$1/comments" -f body="$body" > /dev/null
}

cmd_pr_for_issue() {
  gh pr list --repo "$REPO" --state open --json number,headRefName \
    --jq "[.[] | select(.headRefName | startswith(\"agent/issue-$1-\"))][0].number // empty"
}

cmd_pr_for_sha() {
  gh api "repos/$REPO/commits/$1/pulls" --jq '[.[] | select(.merged_at != null)][0].number // empty'
}

command="${1:-}"
shift || true
case "$command" in
  set) cmd_set "$@" ;;
  pr) cmd_pr "$@" ;;
  notify) cmd_notify "$@" ;;
  issues-for-pr) cmd_issues_for_pr "$@" ;;
  pr-for-issue) cmd_pr_for_issue "$@" ;;
  pr-for-sha) cmd_pr_for_sha "$@" ;;
  *) echo "usage: see the header of $0" >&2; exit 2 ;;
esac
