#!/usr/bin/env bash
#
# The 10-run gate (ADR-009): runs one flow again and again, and stops at the first run that fails. A new or changed
# flow counts only once it passes 10 runs in a row, run apart from the attempts that wrote it, whoever wrote it.
#
#   .maestro/gate.sh .maestro/playback-05-resume.yaml
#   .maestro/gate.sh --runs 3 --out qa/runs/<run>/gate/playback-05 qa/runs/<run>/flows/playback-05-resume.yaml
#
#   --runs n     how many runs in a row must pass (default 10)
#   --out dir    where each run's Maestro output and log go (default build/maestro-gate/<flow>). It's emptied first
#
# It runs on the device that's connected, which must already be set up: .maestro/setup.sh, or the QA skill's
# prepare.sh. With several devices connected, set ANDROID_SERIAL. A flow tagged `permission` passes the gate on
# Rolabox_API_30 too, in a second gate run there. A flow tagged `account` signs in with the QA account, so it's gated
# through `.maestro/account.sh gate <flow>`, which hands it the account and checks for leaks; here it's refused.
#
# It prints one line per run and a last line that starts with "gate: passed" or "gate: failed", and writes the same
# lines to <out>/gate.txt. A failed run keeps its log, Maestro's output (with the screenshot of the failure) and the
# device's logcat in <out>/run-<n>/. It exits 0 only when every run passed.
set -uo pipefail

cd "$(dirname "$0")/.."
source .maestro/sdk.sh

# No update notice in the logs, and no usage analytics.
export MAESTRO_DISABLE_UPDATE_CHECK=true MAESTRO_CLI_NO_ANALYTICS=1

runs=10
out=""
flow=""
while (($# > 0)); do
    case "$1" in
    --runs)
        runs="${2:-}"
        shift 2
        ;;
    --out)
        out="${2:-}"
        shift 2
        ;;
    -*) fail "Unknown option $1. Usage: gate.sh [--runs n] [--out dir] <flow.yaml>" ;;
    *)
        [[ -z "$flow" ]] || fail "One flow at a time. Usage: gate.sh [--runs n] [--out dir] <flow.yaml>"
        flow="$1"
        shift
        ;;
    esac
done

[[ -n "$flow" ]] || fail "Usage: gate.sh [--runs n] [--out dir] <flow.yaml>"
[[ -f "$flow" ]] || fail "There's no flow at $flow."
# A tag of the flow's config section: a line `- <tag>` under `tags:`, before the `---`.
if awk '/^---/ { exit } /^tags:/ { t = 1; next } t && /^[[:space:]]*-[[:space:]]*account[[:space:]]*(#.*)?$/ { f = 1 }
        /^[^[:space:]]/ { t = 0 } END { exit !f }' "$flow" && [[ "${ROLABOX_ACCOUNT_RUN:-}" != 1 ]]; then
    fail "$flow is an account flow. Gate it with .maestro/account.sh gate $flow (ADR-009 rule 30)."
fi
[[ "$runs" =~ ^[1-9][0-9]*$ ]] || fail "--runs takes a whole number above 0."
command -v maestro >/dev/null || fail "Maestro wasn't found. See .maestro/README.md."

name="$(basename "$flow")"
name="${name%.*}"
out="${out:-build/maestro-gate/$name}"
rm -rf "$out"
mkdir -p "$out"

if [[ -z "${ANDROID_SERIAL:-}" ]]; then
    serials="$("$adb" devices | awk '$2 == "device" { print $1 }')"
    [[ -n "$serials" ]] || fail "No device is connected. Start an emulator and set it up with .maestro/setup.sh."
    [[ "$(wc -l <<<"$serials")" -eq 1 ]] || fail "Several devices are connected. Set ANDROID_SERIAL to one of: $(xargs <<<"$serials")"
    ANDROID_SERIAL="$serials"
fi
export ANDROID_SERIAL
avd="$("$adb" emu avd name 2>/dev/null | head -1 | tr -d '\r')"
api="$("$adb" shell getprop ro.build.version.sdk | tr -d '\r')"
device="${avd:-$ANDROID_SERIAL}, API $api"

report() {
    echo "$*"
    echo "$*" >>"$out/gate.txt"
}

duration() {
    printf '%dm %02ds' $(($1 / 60)) $(($1 % 60))
}

report "gate: $flow, $runs runs in a row, on $device"
started=$SECONDS
times=()
for ((run = 1; run <= runs; run++)); do
    dir="$out/run-$run"
    mkdir -p "$dir"
    "$adb" logcat -c >/dev/null 2>&1 || true
    run_started=$SECONDS
    maestro --device "$ANDROID_SERIAL" test --test-output-dir "$dir/maestro" "$flow" >"$dir/maestro.log" 2>&1
    status=$?
    took=$((SECONDS - run_started))
    if ((status != 0)); then
        "$adb" logcat -d -v threadtime >"$dir/logcat.txt" 2>&1 || true
        report "run $run: failed after $(duration "$took")"
        report "gate: failed at run $run of $runs: $((run - 1)) passed in a row first. Total $(duration $((SECONDS - started))). The failing run's log, Maestro output and logcat are in $dir/"
        exit 1
    fi
    times+=("$took")
    # A passing run's output isn't needed, and screenshots add up over 10 runs.
    rm -rf "$dir"
    report "run $run: passed in $(duration "$took")"
done

fastest="$(printf '%s\n' "${times[@]}" | sort -n | head -1)"
slowest="$(printf '%s\n' "${times[@]}" | sort -n | tail -1)"
report "gate: passed $runs of $runs on $device in $(duration $((SECONDS - started))), runs took $(duration "$fastest") to $(duration "$slowest")"
