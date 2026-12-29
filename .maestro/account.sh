#!/usr/bin/env bash
#
# Runs the account flows, tagged `account`, with the QA account (ADR-009). They run only on the developer's machine:
# CI has no credentials and a placeholder Firebase config.
#
#   .maestro/account.sh test <maestro test arguments>   .maestro/account.sh test .maestro --include-tags account
#   .maestro/account.sh gate <gate.sh arguments>        .maestro/account.sh gate .maestro/<flow>.yaml
#   .maestro/account.sh check <file or folder>...       only the leak check, on output written elsewhere
#
# The account is read from the git-ignored local.properties: rolabox.qa.email, rolabox.qa.password and
# rolabox.qa.appCheckDebugSecret (README, "App Check"). The debug app's Firebase ids come from app/google-services.json.
# They reach the flows as environment variables: Maestro gives every flow the variables whose names start with MAESTRO_,
# so the values are never on a command line, and never shown by ps, the terminal or an agent's transcript.
#
#   MAESTRO_QA_EMAIL, MAESTRO_QA_PASSWORD, MAESTRO_QA_APP_CHECK_SECRET   the account; never in a log or a report
#   MAESTRO_QA_API_KEY, MAESTRO_QA_APP_ID, MAESTRO_QA_PROJECT_ID         the debug app's ids, which every APK carries
#
# The leak check. Maestro writes the text a flow types into its own records, commands.json and maestro.log, and the
# typed email into the screen hierarchy it saves when a step fails. So after the run, every file of Maestro's output (its
# --test-output-dir, --debug-output and --output, gate.sh's --out, and what it keeps in ~/.maestro/tests) that holds one
# of the three account values has it replaced by <qa-email>, <qa-password> or <qa-app-check-secret>, in place. What
# Maestro and gate.sh print is redacted the same way. The run fails when a value shows up anywhere else: in the device's
# log while the flows ran, in what was printed, or, with `check`, in any file given, such as a QA run's report. Maestro's
# driver on the device can log a screen element's text, so its log tag is muted for the run; setup.sh mutes the SDKs'.
# Screenshots aren't read: one taken on Sign in shows the email.
set -uo pipefail

cd "$(dirname "$0")/.."
source .maestro/sdk.sh

export MAESTRO_DISABLE_UPDATE_CHECK=true MAESTRO_CLI_NO_ANALYTICS=1

usage="Usage: account.sh test <maestro test arguments> | gate <gate.sh arguments> | check <file or folder>..."
mode="${1:-}"
(($# > 0)) && shift
case "$mode" in
test | gate | check) ;;
*) fail "$usage" ;;
esac

# One key of local.properties. The value is never printed.
property() {
    sed -n "s/^[[:space:]]*$1[[:space:]]*=[[:space:]]*//p" local.properties 2>/dev/null | tail -1 | sed 's/[[:space:]]*$//'
}

MAESTRO_QA_EMAIL="$(property 'rolabox\.qa\.email')"
MAESTRO_QA_PASSWORD="$(property 'rolabox\.qa\.password')"
MAESTRO_QA_APP_CHECK_SECRET="$(property 'rolabox\.qa\.appCheckDebugSecret')"
missing=""
[[ -n "$MAESTRO_QA_EMAIL" ]] || missing+=" rolabox.qa.email"
[[ -n "$MAESTRO_QA_PASSWORD" ]] || missing+=" rolabox.qa.password"
[[ -n "$MAESTRO_QA_APP_CHECK_SECRET" ]] || missing+=" rolabox.qa.appCheckDebugSecret"
# The leak check has nothing to look for on a machine without the account.
if [[ "$mode" == check && -z "$MAESTRO_QA_EMAIL$MAESTRO_QA_PASSWORD$MAESTRO_QA_APP_CHECK_SECRET" ]]; then
    echo "account.sh: local.properties has no QA account, so there's nothing to check."
    exit 0
fi
[[ -z "$missing" ]] || fail "local.properties has no$missing. See .maestro/README.md, \"Account flows\"."
export MAESTRO_QA_EMAIL MAESTRO_QA_PASSWORD MAESTRO_QA_APP_CHECK_SECRET

# Everything this script writes that holds a value lives here, readable only by the user, and goes when it ends.
work="$(umask 077 && mktemp -d)" || fail "Couldn't make a temporary folder."
logcat_pid=""
stop_logcat() {
    [[ -n "$logcat_pid" ]] || return 0
    kill "$logcat_pid" 2>/dev/null
    wait "$logcat_pid" 2>/dev/null
    logcat_pid=""
}
maestro_log_muted=""
cleanup() {
    stop_logcat
    # Maestro's driver logs as it did before the run.
    [[ -n "$maestro_log_muted" ]] && "$adb" shell setprop log.tag.Maestro "''" >/dev/null 2>&1
    rm -rf "$work"
}
trap cleanup EXIT
printf '%s\n' "$MAESTRO_QA_EMAIL" "$MAESTRO_QA_PASSWORD" "$MAESTRO_QA_APP_CHECK_SECRET" >"$work/values"

# Replaces the values with their names, in the text it reads.
redact() {
    perl -pe 'BEGIN { %n = ($ENV{MAESTRO_QA_EMAIL} => "<qa-email>", $ENV{MAESTRO_QA_PASSWORD} => "<qa-password>",
                            $ENV{MAESTRO_QA_APP_CHECK_SECRET} => "<qa-app-check-secret>") }
              for my $v (keys %n) { s/\Q$v\E/$n{$v}/g }'
}

leaks=0

redacted=0

# Redacts the values in every file under the paths that holds one, and names each file. With `fail`, that's a leak.
check_paths() {
    local how="$1" path file
    shift
    for path in "$@"; do
        [[ -e "$path" ]] || continue
        while IFS= read -r file; do
            redact <"$file" >"$work/redacted" && cat "$work/redacted" >"$file"
            if [[ "$how" == fail ]]; then
                echo "account.sh: LEAK: $file held a QA account value. It's redacted now." >&2
                leaks=1
            else
                redacted=$((redacted + 1))
            fi
        done < <(grep -rlIF -f "$work/values" "$path" 2>/dev/null)
    done
}

if [[ "$mode" == check ]]; then
    (($# > 0)) || fail "$usage"
    check_paths fail "$@"
    ((leaks == 0)) && echo "account.sh: no QA account value found."
    exit "$leaks"
fi

# The debug app's ids, from the client whose package is the debug build's.
ids="$(python3 -I - app/google-services.json <<'EOF'
import json, sys
config = json.load(open(sys.argv[1]))
for client in config["client"]:
    if client["client_info"]["android_client_info"]["package_name"] == "com.eduardoflores.rolabox.debug":
        print(config["project_info"]["project_id"], client["client_info"]["mobilesdk_app_id"], client["api_key"][0]["current_key"])
EOF
)" || fail "Couldn't read app/google-services.json. The account flows need the real Firebase config (README)."
read -r MAESTRO_QA_PROJECT_ID MAESTRO_QA_APP_ID MAESTRO_QA_API_KEY <<<"$ids"
[[ -n "${MAESTRO_QA_API_KEY:-}" ]] || fail "app/google-services.json has no client for com.eduardoflores.rolabox.debug."
export MAESTRO_QA_PROJECT_ID MAESTRO_QA_APP_ID MAESTRO_QA_API_KEY

command -v maestro >/dev/null || fail "Maestro wasn't found. See .maestro/README.md."

# Without a device, adb's logcat below would wait for one forever, in silence.
if [[ -n "${ANDROID_SERIAL:-}" ]]; then
    "$adb" -s "$ANDROID_SERIAL" get-state >/dev/null 2>&1 || fail "$ANDROID_SERIAL isn't connected."
else
    serials="$("$adb" devices | awk '$2 == "device" { print $1 }')"
    [[ -n "$serials" ]] || fail "No device is connected. Start an emulator and run .maestro/setup.sh, then run this again."
    [[ "$(wc -l <<<"$serials")" -eq 1 ]] || fail "Several devices are connected. Set ANDROID_SERIAL to one of: $(xargs <<<"$serials")"
    ANDROID_SERIAL="$serials"
fi
export ANDROID_SERIAL

# Where the run writes, to check afterwards: the folders named in the arguments, and for `test`, folders of its own in
# place of ~/.maestro when none is named.
args=("$@")
outputs=()
debug_output="" test_output=""
for ((i = 0; i < ${#args[@]}; i++)); do
    case "${args[i]}" in
    --debug-output | --test-output-dir | --output | --out) outputs+=("${args[i + 1]:-}") ;;
    --debug-output=* | --test-output-dir=* | --output=* | --out=*) outputs+=("${args[i]#*=}") ;;
    esac
    [[ "${args[i]}" == --debug-output* ]] && debug_output=set
    [[ "${args[i]}" == --test-output-dir* ]] && test_output=set
done
if [[ "$mode" == test ]]; then
    [[ -n "$debug_output" ]] || { args=(--debug-output build/maestro-account/debug "${args[@]}"); outputs+=(build/maestro-account/debug); }
    [[ -n "$test_output" ]] || { args=(--test-output-dir build/maestro-account/test "${args[@]}"); outputs+=(build/maestro-account/test); }
    rm -rf build/maestro-account
else
    # gate.sh's own default, build/maestro-gate/<flow>.
    outputs+=(build/maestro-gate)
fi
touch "$work/started"

# Maestro's driver on the device sometimes logs a screen element with its text, which can be the typed email, so its
# log is muted for the run. setup.sh mutes the SDKs' own tags that would log the account.
"$adb" shell setprop log.tag.Maestro SUPPRESS >/dev/null 2>&1 && maestro_log_muted=yes

# The device's log for the whole run. gate.sh clears it before each run, so it's read as it's written.
"$adb" logcat -c >/dev/null 2>&1 || true
"$adb" logcat -v threadtime >"$work/logcat" 2>/dev/null &
logcat_pid=$!

if [[ "$mode" == test ]]; then
    maestro --device "$ANDROID_SERIAL" test "${args[@]}" 2>&1 | redact | tee "$work/printed"
else
    ROLABOX_ACCOUNT_RUN=1 .maestro/gate.sh "${args[@]}" 2>&1 | redact | tee "$work/printed"
fi
status="${PIPESTATUS[0]}"

stop_logcat
if grep -qF -f "$work/values" "$work/logcat"; then
    echo "account.sh: LEAK: the device's log held a QA account value, in these lines (redacted). Its log is cleared." >&2
    grep -F -f "$work/values" "$work/logcat" | redact | cut -c1-300 | head -20 >&2
    "$adb" logcat -c >/dev/null 2>&1 || true
    leaks=1
fi
# What was printed was redacted on the way, so it's checked by the names it was given.
if grep -qE '<qa-(email|password|app-check-secret)>' "$work/printed"; then
    echo "account.sh: LEAK: Maestro or gate.sh printed a QA account value, shown redacted above." >&2
    leaks=1
fi
check_paths quiet "${outputs[@]}"
while IFS= read -r dir; do
    check_paths quiet "$dir"
done < <(find "$HOME/.maestro/tests" -mindepth 1 -maxdepth 1 -newer "$work/started" 2>/dev/null)

((redacted == 0)) || echo "account.sh: redacted the QA account in $redacted files of Maestro's output."
if ((leaks != 0)); then
    echo "account.sh: failed: a QA account value was written where it shouldn't be (above)." >&2
    exit 1
fi
exit "$status"
