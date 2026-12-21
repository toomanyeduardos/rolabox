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
- The QA account (.maestro/README.md, "Account flows"): its email, password and App Check secret are in local.properties,
  which the agent never reads, by Read, Grep or Bash, by name, glob, recursive grep or variable. It reaches the account
  only through .maestro/account.sh, which hands it to Maestro and redacts it, and reads the screen through
  qa/tools/device.sh, which redacts it too, never through uiautomator itself.

.claude/hooks/rolabox-qa-guard-test.sh checks it, and CI runs that test.
"""

import fnmatch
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
    ".maestro/account.sh",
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


# The files that hold the QA account, and the words that name it or its keys.
SECRET_FILE = "local.properties"
SECRET_WORDS = re.compile(r"local\.properties|MAESTRO_QA_|rolabox\.qa\.|appCheckDebugSecret|rolabox-qa\.xml|\buiautomator\b")
ACCOUNT_SH_MODES = {"test", "gate", "check"}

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


def deny(reason, rule=10):
    print(f"Refused by the QA agent's limits (ADR-009 rule {rule}): {reason}", file=sys.stderr)
    sys.exit(2)


def secret_files():
    """Every local.properties the agent could reach: the repository's, whether or not it's there (CI has none, and its
    test of these limits must match a developer's machine), and those of the worktrees."""
    found = [os.path.join(ROOT, SECRET_FILE)]
    worktrees = os.path.join(ROOT, ".claude", "worktrees")
    if os.path.isdir(worktrees):
        found += [os.path.join(worktrees, w, SECRET_FILE) for w in os.listdir(worktrees)]
    return found


def is_secret(path):
    """Whether the path, resolved, is a local.properties."""
    return os.path.basename(os.path.realpath(os.path.join(ROOT, os.path.expanduser(path)))) == SECRET_FILE


def holds_secret(folder):
    """Whether a local.properties is somewhere under the folder, so a search through it would read one."""
    full = os.path.realpath(os.path.join(ROOT, os.path.expanduser(folder)))
    return any(f == full or f.startswith(full.rstrip(os.sep) + os.sep) for f in secret_files())


def deny_secret(what):
    deny(
        f"{what}. The QA account's email, password and App Check secret are in local.properties, which the agent never "
        "reads. Sign in with .maestro/account.sh test .maestro/common/start-signed-in.yaml (qa/playbook.md), and read the "
        "screen with qa/tools/device.sh, which shows <qa-email> in place of the email.",
        rule=31,
    )


def check_read(payload):
    tool_input = payload.get("tool_input") or {}
    tool = payload.get("tool_name")
    for key in ("file_path", "path", "glob", "pattern"):
        value = tool_input.get(key) or ""
        if tool == "Grep" and key == "pattern":
            continue
        if SECRET_FILE in value or (key in ("file_path", "path") and value and is_secret(value)):
            deny_secret(f"{tool} on {value}")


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


GLOB = re.compile(r"[*?\[]")
RECURSIVE = {"grep": re.compile(r"^(-[A-Za-z]*[rR][A-Za-z]*|--recursive|--dereference-recursive|--directories=recurse)$"),
             "diff": re.compile(r"^(-[A-Za-z]*r[A-Za-z]*|--recursive)$")}


def check_secrets(command, commands):
    """Refuses every way a command could read local.properties or name the QA account."""
    found = SECRET_WORDS.search(command)
    if found:
        deny_secret(f"a command that names {found.group(0)}")
    variable = re.search(r"\$(?!ANDROID_SERIAL\b|\{ANDROID_SERIAL\})\{?[A-Za-z_]\w*", command)
    if variable:
        deny(f"expanding {variable.group(0)}. Only $ANDROID_SERIAL is expanded; write paths out.")
    # The shell's own words, in which a pattern such as l[o]cal stays one word, as the shell expands it.
    try:
        shell_words = shlex.split(command)
    except ValueError:
        shell_words = command.split()
    for arg in shell_words:
        if arg.startswith("-"):
            continue
        if is_secret(arg):
            deny_secret(f"a command on {arg}")
        folder, pattern = os.path.split(arg)
        if (GLOB.search(arg) and fnmatch.fnmatch(SECRET_FILE, pattern or "*")
                and (GLOB.search(folder) or holds_secret(folder or "."))):
            deny_secret(f"the pattern {arg}, which could match local.properties")
    for words in commands:
        if not words:
            continue
        name = os.path.basename(words[0])
        args = words[1:]
        if name in RECURSIVE and any(RECURSIVE[name].match(a) for a in args):
            operands = [a for a in args if not a.startswith("-")]
            # grep's first operand is its pattern, unless -e or -f gave it.
            if name == "grep" and not any(re.match(r"^(-[A-Za-z]*[ef]|--regexp|--file)", a) for a in args):
                operands = operands[1:]
            if not operands or any(holds_secret(f) for f in operands):
                deny_secret(f"{name} through a folder that holds local.properties (give it one below the repository's root)")


def check_account_sh(args):
    if not args or args[0] not in ACCOUNT_SH_MODES:
        deny(f".maestro/account.sh {' '.join(args[:1])}. It takes test, gate or check (.maestro/README.md, \"Account flows\").")
    check_maestro(args[1:])


def account_flow(path):
    """Whether the file is a flow tagged `account`, in its config section before `---`."""
    full = os.path.join(ROOT, path)
    if not (path.endswith((".yaml", ".yml")) and os.path.isfile(full)):
        return False
    with open(full, encoding="utf-8", errors="replace") as flow:
        config = flow.read().split("\n---", 1)[0]
    return re.search(r"^tags:\s*\n(?:\s*-.*\n)*?\s*-\s*account\s*(#.*)?$", config, re.MULTILINE) is not None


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
    commands = simple_commands(tokens(command))
    check_secrets(command, [c[next((i for i, w in enumerate(c) if not re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*=.*", w)), len(c)):]
                            for c in commands])
    for words in commands:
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
        elif program.endswith(("device.sh", "account.sh")):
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
            for arg in args:
                if account_flow(arg):
                    deny(f"maestro on {arg}, an account flow. Run it with .maestro/account.sh test {arg}, which hands it "
                         "the QA account and checks for leaks.", rule=30)
        if name == ".maestro/account.sh":
            check_account_sh(args)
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
    elif tool in ("Read", "Grep", "Glob"):
        check_read(payload)
    sys.exit(0)


if __name__ == "__main__":
    # Exit code 2 refuses the call; any other failure would let it through, so the guard fails closed.
    try:
        main()
    except SystemExit:
        raise
    except Exception as error:  # noqa: BLE001
        deny(f"the guard couldn't check this call ({type(error).__name__}: {error}).")
