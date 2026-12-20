"""Draws the agent pipeline diagrams used by docs/agentic-workflow.md:

    python3 docs/images/pipeline.py docs/images

writes pipeline-crash.svg, pipeline-feature.svg and pipeline-systems.svg. The PNG copies, for
documents that cannot show SVG, are screenshots at 2x from headless Chrome:
"Google Chrome" --headless=new --force-device-scale-factor=2 --window-size=W,H --screenshot=X.png file://.../X.svg Colors mark who acts:
purple = Claude agent, yellow = the owner, gray = a GitHub Actions workflow that is not an agent,
blue = an outside system. The right-hand column names the Pipeline checklist step each one updates.
"""
import os
import sys

FONT = "Helvetica, Arial, sans-serif"
FILL = {"agent": "#ece6ff", "you": "#fff3c4", "workflow": "#eeeeee", "external": "#e3f0ff", "planned": "#ffffff"}
STROKE = {"agent": "#5b3fc4", "you": "#b08900", "workflow": "#666666", "external": "#2f6db5", "planned": "#999999"}
ACTOR = {"agent": "Claude agent", "you": "You", "workflow": "GitHub Actions", "external": "Outside system"}


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


class Svg:
    def __init__(self, w, h):
        self.w, self.h, self.out = w, h, []

    def text(self, x, y, s, size=14, bold=False, anchor="start", color="#222", italic=False):
        style = ' font-style="italic"' if italic else ""
        self.out.append(f'<text x="{x}" y="{y}" text-anchor="{anchor}" font-family="{FONT}" font-size="{size}" '
                        f'font-weight="{"bold" if bold else "normal"}" fill="{color}"{style}>{esc(s)}</text>')

    def rect(self, x, y, w, h, fill, stroke, rx=8, width=1.6, dash=None):
        d = f' stroke-dasharray="{dash}"' if dash else ""
        self.out.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{fill}" stroke="{stroke}" stroke-width="{width}"{d}/>')

    def line(self, pts, color="#333", dash=None, head=True, width=1.6):
        d = f' stroke-dasharray="{dash}"' if dash else ""
        m = ' marker-end="url(#arrow)"' if head else ""
        path = "M" + " L".join(f"{x},{y}" for x, y in pts)
        self.out.append(f'<path d="{path}" fill="none" stroke="{color}" stroke-width="{width}"{d}{m}/>')

    def save(self, path):
        head = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{self.w}" height="{self.h}" viewBox="0 0 {self.w} {self.h}">'
                '<defs><marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="8" markerHeight="8" orient="auto-start-reverse">'
                '<path d="M0,0 L10,5 L0,10 z" fill="#333"/></marker></defs>'
                f'<rect width="{self.w}" height="{self.h}" fill="#ffffff"/>')
        with open(path, "w") as f:
            f.write(head + "".join(self.out) + "</svg>\n")


def flow(path, title, subtitle, steps, loops, back_label):
    """steps: (kind, title, [detail lines], checklist). loops: (from index, to index, label)."""
    box_x, box_w, box_h, gap, top = 200, 520, 92, 34, 110
    h = top + len(steps) * (box_h + gap) + 60
    s = Svg(1000, h)
    s.text(40, 44, title, size=24, bold=True)
    s.text(40, 72, subtitle, size=15, color="#555")
    s.text(40, 100, "Who acts", size=13, bold=True, color="#555")
    s.text(box_x, 100, "What happens", size=13, bold=True, color="#555")
    s.text(840, 100, "Checklist step", size=13, bold=True, color="#555")
    centers = []
    for i, (kind, name, details, step) in enumerate(steps):
        y = top + i * (box_h + gap)
        centers.append(y)
        # actor tag
        s.rect(40, y + 28, 140, 36, FILL[kind], STROKE[kind], rx=18, width=1.4)
        s.text(110, y + 51, ACTOR[kind], size=13, bold=True, anchor="middle", color=STROKE[kind])
        # main box
        s.rect(box_x, y, box_w, box_h, FILL[kind], STROKE[kind], width=2.4 if kind == "you" else 1.6)
        s.text(box_x + 16, y + 28, name, size=16, bold=True)
        for j, d in enumerate(details):
            s.text(box_x + 16, y + 52 + j * 19, d, size=13, color="#333")
        if step:
            s.rect(840, y + 28, 140, 36, "#ffffff", "#999", rx=6, width=1.2)
            s.text(910, y + 51, step, size=12.5, anchor="middle")
        if i < len(steps) - 1:
            s.line([(box_x + box_w / 2, y + box_h), (box_x + box_w / 2, y + box_h + gap - 2)])
    for a, b, text in loops:
        ya, yb = centers[a] + box_h / 2, centers[b] + box_h / 2
        x = box_x + box_w + 28 if a > b else box_x - 12
        s.line([(box_x + box_w, ya), (x, ya), (x, yb), (box_x + box_w + 2, yb)], color="#b3261e", dash="6 4")
        for k, part in enumerate(text.split("\n")):
            s.text(x + 6, (ya + yb) / 2 - 4 + k * 15, part, size=12, color="#b3261e", bold=True)
    # back to the start
    yl = centers[-1] + box_h / 2
    s.line([(box_x, yl), (box_x - 10, yl), (box_x - 10, centers[0] + box_h / 2), (box_x - 2, centers[0] + box_h / 2)],
           color="#2f6db5", dash="3 4")
    s.text(box_x - 16, centers[0] + box_h + 22, back_label, size=12, color="#2f6db5", anchor="end", bold=True)
    s.save(path)


def crash(path):
    flow(path, "A crash in the field", "From a crash on a phone to a fixed build on the Play internal track",
         [
             ("external", "A phone crashes", ["A tester's phone, or a Google Play pre-launch test device",
                                              "running a release build. Sentry's SDK sends the crash."], None),
             ("external", "Sentry files a GitHub issue", ["Alert rule: new issue in environment \"release\" creates an",
                                                         "issue labeled crash, as sentry[bot]."], "Reported"),
             ("agent", "Crash triage", ["The workflow fetches the Sentry event; the agent finds the cause",
                                        "and posts it. Not fixable: needs-human, and you are told."], "Triage"),
             ("agent", "Builder (fix mode)", ["Branch agent/issue-N: failing test first, then the fix,",
                                              "./gradlew check, then a pull request that says \"Fixes #N\"."], "Build, Pull request"),
             ("workflow", "CI", ["Build, unit tests, lint and an unsigned release bundle (R8)",
                                 "on every push to the pull request."], "CI"),
             ("agent", "Reviewer", ["Reads the diff against CLAUDE.md and the ADRs, read-only.",
                                    "Its verdict sets the agent-review status that gates merging."], "Review"),
             ("you", "You merge", ["The checklist says \"Ready: waiting for you to merge\".",
                                   "(Agent fixes merge themselves once AGENT_AUTO_MERGE is on.)"], "Merged"),
             ("workflow", "Release", ["Signed bundle, R8 mapping to Sentry, upload to the internal",
                                      "track. You get a notification with the version code."], "Released"),
         ],
         [(5, 3, "changes:\nup to 3\nrounds")],
         "next crash")


def feature(path):
    flow(path, "A feature request", "From an idea to a build on the Play internal track",
         [
             ("you", "You describe the idea", ["A GitHub issue form (label feature), or a Claude",
                                               "conversation that files the issue for you."], None),
             ("agent", "Planner", ["Restates the request, asks questions, writes a plan and",
                                   "classifies it as an iteration or an architectural change."], "Plan"),
             ("you", "You answer and approve the plan", ["Reply on the issue (the Planner updates the plan),",
                                                         "then add the agent:build label."], "Build (waiting)"),
             ("agent", "Builder (implement mode)", ["Branch agent/issue-N, the change with tests, ./gradlew check,",
                                                    "a pull request that follows the PR template."], "Build, Pull request"),
             ("workflow", "CI", ["Build, unit tests, lint and an unsigned release bundle (R8)."], "CI"),
             ("agent", "Reviewer", ["Approves, or requests changes and sends the Builder back.",
                                    "Marks the change architectural or not."], "Review"),
             ("you", "You approve (architectural changes only)", ["New repository, data source, module, workflow, schema...:",
                                                                  "you review the PR, in Android Studio if you like."], "Owner approval"),
             ("you", "You merge", ["\"Ready: waiting for you to merge\"."], "Merged"),
             ("workflow", "Release", ["Signed bundle to the internal track; you are notified."], "Released"),
         ],
         [(5, 3, "changes:\nup to 3\nrounds")],
         "try it, comment to iterate")


def systems(path):
    s = Svg(1010, 840)
    s.text(40, 44, "Systems and triggers", size=24, bold=True)
    s.text(40, 72, "What starts each step, and which credential it uses", size=15, color="#555")

    def node(x, y, w, h, kind, title, lines, dash=None):
        s.rect(x, y, w, h, FILL[kind], STROKE[kind], dash=dash)
        s.text(x + 14, y + 26, title, size=15, bold=True)
        for j, l in enumerate(lines):
            s.text(x + 14, y + 48 + j * 18, l, size=12.5, color="#333")

    def lbl(x, y, t, anchor="middle"):
        s.text(x, y, t, size=11.5, color="#444", anchor=anchor, italic=True)

    # GitHub in the middle
    s.rect(300, 190, 400, 520, "#fafafa", "#222", rx=14, width=1.8)
    s.text(316, 216, "GitHub (jeffrwatts/AstroPlanner)", size=15, bold=True)
    node(320, 230, 360, 74, "workflow", "Issues and labels", ["crash, feature, bug, research, chore,", "agent:build, needs-human"])
    node(320, 318, 360, 112, "agent", "Agent workflows (Actions)", ["Planner, Crash triage: an issue is labeled",
                                                                    "Builder: agent:build, @agent, or dispatched",
                                                                    "Reviewer: CI finished on a PR (workflow_run)",
                                                                    "Environment \"agent\": Claude token, Sentry read"])
    node(320, 444, 360, 74, "workflow", "Pull requests", ["Opened by claude[bot] (Claude GitHub App)", "Ruleset on main: CI + agent-review"])
    node(320, 532, 360, 74, "workflow", "CI and status workflows", ["CI on every PR and every push to main", "Pipeline checklist, merged, notifications"])
    node(320, 620, 360, 74, "workflow", "Release workflow", ["Push to main with CI green (workflow_run)", "Environment \"play-internal\": signing, Play"])
    for y in (304, 430, 518, 606):
        s.line([(500, y), (500, y + 12)])

    # left column
    node(40, 100, 220, 76, "external", "Phones", ["Testers on the internal track;", "Play pre-launch test devices"])
    node(40, 215, 220, 92, "external", "Sentry", ["Crash reports; R8 mappings", "from each release; alert rule", "files crash issues"])
    node(40, 444, 220, 74, "you", "You", ["Mac: Claude Code, Android Studio", "Phone: GitHub Mobile, Claude app"])
    s.line([(150, 176), (150, 213)]); lbl(158, 199, "crash event", "start")
    s.line([(260, 267), (318, 267)]); lbl(289, 259, "files issue")
    s.line([(260, 481), (318, 481)]); lbl(289, 473, "decides")

    # right column
    node(740, 318, 240, 112, "agent", "Anthropic", ["Claude Code runs inside each", "agent job, on your Claude plan", "(CLAUDE_CODE_OAUTH_TOKEN);", "agents act as claude[bot]"])
    node(740, 620, 240, 74, "external", "Google Play", ["Internal track to testers;", "pre-launch report on devices"])
    node(740, 730, 240, 74, "planned", "Apple (planned)", ["App Store Connect,", "TestFlight"], dash="6 4")
    s.line([(680, 374), (738, 374)]); lbl(709, 366, "runs")
    s.line([(680, 657), (738, 657)]); lbl(709, 649, "uploads")
    s.line([(860, 694), (860, 728)], color="#999", dash="6 4"); lbl(868, 716, "later", "start")
    s.save(path)


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "."
    crash(os.path.join(out, "pipeline-crash.svg"))
    feature(os.path.join(out, "pipeline-feature.svg"))
    systems(os.path.join(out, "pipeline-systems.svg"))
