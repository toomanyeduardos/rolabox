#!/usr/bin/env python3
"""The QA agent's limits (ADR-009), checked before each of its tool calls.

The `rolabox-qa` subagent, which checks and explores, and the `rolabox-qa-flows` subagent, which drafts flows, run
this as a PreToolUse hook (.claude/agents/). It reads the tool call as
JSON on stdin and refuses it with exit code 2 and a reason on stderr. It allows nothing by itself: a call it lets
through still goes through Claude Code's own permissions.

- Write and Edit: only the agent's own run folder, qa/runs/. The skill that started it copies its results into
  qa/findings.md and qa/explore-log.md, and copies a drafted flow into .maestro/ once it passes the 10-run gate.
  Paths are resolved, so the link to .maestro/common/ in a run's flows/ folder is no way in. Never the playbook, which the developer changes in a pull request, and never
  the app's code.
- Bash: only the commands in ALLOWED, with no command substitution, no redirect outside qa/runs/, and no change to
  the device's permissions or settings except through qa/tools/device.sh's named state changes.

.claude/hooks/rolabox-qa-guard-test.sh checks it, and CI runs that test.
"""

import json
import os
import re
import shlex
import sys

WRITABLE_FILES = set()
WRITABLE_DIRS = ("qa/runs/",)

# The first word of each command in a pipeline or list.
ALLOWED = {
    "adb",
    "maestro",
    "qa/tools/device.sh",
    "cat",
    "head",
    "tail",
    "grep",
    "ls",
    "wc",
    "sort",
    "uniq",
    "cut",
    "tr",
    "jq",
    "sleep",
    "date",
    "echo",
    "printf",
    "mkdir",
    "diff",
    "true",
    "test",
    "[",
    "git",
}

READ_ONLY_GIT = {"log", "show", "rev-parse", "status", "diff", "describe", "branch"}

# Ways to change the device that a user couldn't take, or that change its permissions or settings. device.sh's
# airplane, font-scale and rotate are the user-reachable state changes for a charter, and print what they did.
FORBIDDEN_ON_DEVICE = [
    (r"\bpm\s+(grant|revoke|reset-permissions|set-permission-flags|disable\S*|enable|hide|unhide|uninstall|suspend)\b",
     "changes the app's permissions or packages"),
    (r"\bsettings\s+(put|delete|reset)\b", "changes the device's settings"),
    (r"\bappops\b|\bcmd\s+appops\b", "changes the app's permissions (app ops)"),
    (r"\bcmd\s+(connectivity|wifi|statusbar\s+(disable|send-disable))\b|\bsvc\s+", "changes the device's network or system UI"),
    (r"\badb(\s+-s\s+\S+)?\s+(install|install-multiple|uninstall|root|unroot|remount|disable-verity|reboot)\b",
     "changes what's installed or the device itself"),
    (r"\bcmd\s+package\s+(grant|revoke|reset-permissions|set-permission-flags|disable\S*|enable|hide|suspend|uninstall)\b",
     "changes the app's permissions or packages"),
    (r"\bcontent\s+(insert|update|delete)\b", "writes to a content provider, such as the settings"),
    (r"\bsetprop\b|\bwm\s+(size|density)\s+(reset\b|-d\b|\d)|\bcmd\s+(uimode|locale|overlay|role|device_config)\b",
     "changes the device's settings"),
    (r"\bdumpsys\s+(deviceidle|battery)\s+(force|set|unplug|reset|enable|disable)", "changes the device's power state"),
    (r"\bmonkey\b", "sends random input"),
]

# Maestro commands that change permissions or settings. Without `permissions: { all: unset }`, launchApp grants every
# permission, which is the shortcut the spike's agents took with pm grant.
FORBIDDEN_IN_FLOWS = [
    (r"\bsetPermissions\b|\bgrant\b|\ballow\s*$", "grants or sets permissions"),
    (r"\b(setAirplaneMode|toggleAirplaneMode|setLocation|setOrientation)\b", "changes the device's settings"),
]


ROOT = ""


def relative(path, root):
    """The path from the repository's root, or None when it is outside the repository."""
    full = os.path.realpath(os.path.join(root, os.path.expanduser(path)))
    if full != root and not full.startswith(root + os.sep):
        return None
    return os.path.relpath(full, root).replace(os.sep, "/")


def writable(path):
    rel = relative(path, ROOT)
    return rel is not None and (rel in WRITABLE_FILES or rel.startswith(WRITABLE_DIRS))


def deny(reason):
    print(f"Refused by the QA agent's limits (ADR-009 rule 10): {reason}", file=sys.stderr)
    sys.exit(2)


def check_write(payload):
    tool_input = payload.get("tool_input") or {}
    path = tool_input.get("file_path") or tool_input.get("notebook_path") or ""
    if not path or not writable(path):
        deny(
            f"{payload.get('tool_name')} on {path or 'no path'}. The agent writes only in its run folder, qa/runs/<run>/. "
            "Playbook changes go in the report as proposals; the app's code is never edited."
        )


SEPARATORS = {";", "&&", "||", "|", "|&", "&", "\n", ";;", "(", ")"}
REDIRECTS = {">", ">>", ">|", "&>", "&>>", "<>"}


def tokens(command):
    """The command's words and operators, outside quotes. A line break is an operator: it starts a new command."""
    lexer = shlex.shlex(command, posix=True, punctuation_chars=True)
    lexer.whitespace = " \t\r"
    lexer.commenters = ""
    try:
        return list(lexer)
    except ValueError:
        deny(f"a command it couldn't read: {command}")


def simple_commands(words):
    """Splits the tokens into simple commands, checking each redirect on the way."""
    commands, current, i = [], [], 0
    while i < len(words):
        word = words[i]
        if word in SEPARATORS:
            commands.append(current)
            current = []
        elif word in REDIRECTS:
            target = words[i + 1] if i + 1 < len(words) else ""
            if target != "/dev/null" and not output_file(target):
                deny(f"a redirect to {target or 'nothing'}. Output files go in qa/runs/<run>/.")
            i += 1
        elif word in (">&", "<&"):
            target = words[i + 1] if i + 1 < len(words) else ""
            if not target.isdigit() and target != "-":
                deny(f"a redirect to {target}. Output files go in qa/runs/<run>/.")
            i += 1
        elif word in ("<", "<<", "<<<"):
            i += 1
        elif re.fullmatch(r"[<>&|;()]+", word):
            deny(f"the shell operator {word!r}.")
        else:
            current.append(word)
        i += 1
    commands.append(current)
    # A file descriptor written before a redirect, such as the 2 of 2>&1, is read as a word: drop it.
    return [[w for w in c] for c in commands if c]


def output_file(path):
    rel = relative(path, ROOT)
    return rel is not None and rel.startswith(WRITABLE_DIRS)


def check_maestro(args):
    """Flows the agent wrote, in qa/runs/, are read for shortcuts. The saved flows in .maestro/ are reviewed."""
    for arg in args:
        rel = relative(arg, ROOT)
        if rel is None or not rel.startswith(WRITABLE_DIRS):
            continue
        path = os.path.join(ROOT, rel)
        folder = path if os.path.isdir(path) else os.path.dirname(path)
        for name in sorted(os.listdir(folder)) if os.path.isdir(folder) else []:
            if not name.endswith((".yaml", ".yml")):
                continue
            with open(os.path.join(folder, name), encoding="utf-8", errors="replace") as flow:
                text = flow.read()
            for pattern, what in FORBIDDEN_IN_FLOWS:
                if re.search(pattern, text, re.MULTILINE):
                    deny(f"the flow {name}, which {what}. A flow the agent runs leaves permissions unset.")
            if len(re.findall(r"\blaunchApp\b", text)) > len(re.findall(r"\ball:\s*unset\b", text)):
                deny(
                    f"the flow {name}, whose launchApp grants every permission. Launch with "
                    "permissions: { all: unset }, or use .maestro/common/start-no-account.yaml."
                )


def check_bash(payload):
    command = (payload.get("tool_input") or {}).get("command") or ""
    if "`" in command or "$(" in command or "<(" in command or ">(" in command:
        deny("command or process substitution. Run each command on its own and read its output.")
    for pattern, what in FORBIDDEN_ON_DEVICE:
        if re.search(pattern, command):
            deny(
                f"a command that {what}. The only state change allowed is pm clear (qa/tools/device.sh reset). "
                "A state a user can't reach is inconclusive, and the report names what blocked it."
            )
    for words in simple_commands(tokens(command)):
        while words and re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*=.*", words[0]):
            if not words[0].startswith("ANDROID_SERIAL="):
                deny(f"setting {words[0].split('=')[0]}. Only ANDROID_SERIAL may be set.")
            words = words[1:]
        if not words:
            continue
        program, args = words[0], words[1:]
        name = program
        if os.path.basename(program) == "adb":
            name = "adb"
        elif program.endswith("device.sh"):
            name = relative(program, ROOT) or program
        if name not in ALLOWED:
            deny(f"{program}. The agent runs only: {', '.join(sorted(ALLOWED))}.")
        if name == "git" and (not args or args[0] not in READ_ONLY_GIT or any(a.startswith("--output") for a in args)):
            deny(f"git {' '.join(args[:1])}. The agent only reads Git: {', '.join(sorted(READ_ONLY_GIT))}.")
        if name in ("sort", "diff") and any(a == "-o" or a.startswith(("-o", "--output")) for a in args):
            deny(f"{name} writing a file. Redirect its output into qa/runs/<run>/ instead.")
        if name == "mkdir":
            for path in [a for a in args if not a.startswith("-")]:
                if not output_file(path.rstrip("/") + "/x"):
                    deny(f"mkdir {path}. Folders go in qa/runs/.")
        if name == "maestro":
            check_maestro(args)
        if name == "adb" and "pull" in args:
            destination = args[-1]
            if not output_file(destination) and not output_file(destination.rstrip("/") + "/x"):
                deny(f"adb pull to {destination}. Files go in qa/runs/<run>/.")


def main():
    global ROOT
    payload = json.load(sys.stdin)
    ROOT = os.path.realpath(os.environ.get("CLAUDE_PROJECT_DIR") or payload.get("cwd") or os.getcwd())
    tool = payload.get("tool_name") or ""
    if tool in ("Write", "Edit", "MultiEdit", "NotebookEdit"):
        check_write(payload)
    elif tool == "Bash":
        check_bash(payload)
    sys.exit(0)


if __name__ == "__main__":
    # Exit code 2 refuses the call; any other failure would let it through, so the guard fails closed.
    try:
        main()
    except SystemExit:
        raise
    except Exception as error:  # noqa: BLE001
        deny(f"the guard couldn't check this call ({type(error).__name__}: {error}).")
