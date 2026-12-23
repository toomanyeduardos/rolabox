#!/usr/bin/env bash
#
# Runs flows from start to finish: starts an emulator if it isn't running, sets it up with setup.sh, runs the flows,
# and shuts the emulator down at the end, whether the flows pass or fail. An emulator that was already running is used
# and left running, with its animation settings put back.
#
#   .maestro/run.sh                                     every flow in .maestro but the account flows
#   .maestro/run.sh --include-tags smoke                the smoke suite
#   .maestro/run.sh .maestro/bug-185-shuffle-without-permission.yaml
#
# The arguments go to `maestro test`; with none, it runs .maestro without the flows tagged `account`, which need the QA
# account and run through account.sh (README, "Account flows"). Settings:
#   AVD=Rolabox_API_30   the emulator to use, started if it isn't running. Without it, the one emulator that's running,
#                        or else Rolabox_API_34
#   HEADLESS=1           start it without a window
#   FIXTURES=broken      the set of songs setup.sh pushes (default qa). The flows need the qa set
set -euo pipefail

cd "$(dirname "$0")/.."
source .maestro/sdk.sh

avd="${AVD:-}"
boot_timeout_seconds=300

command -v maestro >/dev/null || fail "Maestro wasn't found. See .maestro/README.md."
emulator="$sdk/emulator/emulator"
[[ -x "$emulator" ]] || emulator="$(command -v emulator)" || fail "The emulator wasn't found. Set ANDROID_HOME."

running_emulators() {
    "$adb" devices | awk '$1 ~ /^emulator-/ && $2 == "device" { print $1 }'
}

serial_of() {
    local serial
    for serial in $(running_emulators); do
        if [[ "$("$adb" -s "$serial" emu avd name 2>/dev/null | head -1 | tr -d '\r')" == "$1" ]]; then
            echo "$serial"
            return
        fi
    done
}

started=""
log=""
animation_scales=(animator_duration_scale transition_animation_scale window_animation_scale)
saved_scales=()

# setup.sh turns the animations off. A device this run didn't start, such as a phone, gets its own values back.
restore_animations() {
    ((${#saved_scales[@]} > 0)) || return 0
    local i
    for i in "${!animation_scales[@]}"; do
        if [[ "${saved_scales[$i]}" == null ]]; then
            "$adb" shell settings delete global "${animation_scales[$i]}" >/dev/null 2>&1 || true
        else
            "$adb" shell settings put global "${animation_scales[$i]}" "${saved_scales[$i]}" >/dev/null 2>&1 || true
        fi
    done
}

shut_down() {
    [[ -n "$started" ]] || { restore_animations; return 0; }
    echo "Shutting down $started"
    "$adb" -s "$started" emu kill >/dev/null 2>&1 || true
    for _ in $(seq 30); do
        "$adb" devices | grep -q "^$started" || break
        sleep 1
    done
    rm -f "$log"
}
trap shut_down EXIT

if [[ -n "${ANDROID_SERIAL:-}" ]]; then
    "$adb" -s "$ANDROID_SERIAL" get-state >/dev/null 2>&1 || fail "$ANDROID_SERIAL isn't connected."
elif [[ -n "$avd" && -n "$(serial_of "$avd")" ]]; then
    ANDROID_SERIAL="$(serial_of "$avd")"
    echo "Using $avd ($ANDROID_SERIAL), which was already running, and leaving it running"
elif [[ -z "$avd" && -n "$(running_emulators)" ]]; then
    [[ "$(running_emulators | wc -l)" -eq 1 ]] ||
        fail "Several emulators are running. Set ANDROID_SERIAL to one of: $(running_emulators | xargs)"
    ANDROID_SERIAL="$(running_emulators)"
    echo "Using $ANDROID_SERIAL, which was already running, and leaving it running"
else
    avd="${avd:-Rolabox_API_34}"
    "$emulator" -list-avds | grep -qx "$avd" || fail "There's no emulator named $avd. Set AVD to one of: $("$emulator" -list-avds | xargs)"
    # The emulator's console port names its adb serial, so it's picked here rather than by the emulator.
    port=5554
    while "$adb" devices | grep -q "^emulator-$port"; do port=$((port + 2)); done
    log="$(mktemp -t rolabox-emulator)"
    window=()
    [[ "${HEADLESS:-}" == 1 ]] && window=(-no-window)
    echo "Starting $avd"
    # Nothing is saved to its quick-boot snapshot, which saves disk space and writing a few GB on every run.
    "$emulator" -avd "$avd" -port "$port" -no-snapshot-save -no-boot-anim -no-audio ${window[@]+"${window[@]}"} >"$log" 2>&1 &
    started="emulator-$port"
    ANDROID_SERIAL="$started"
    deadline=$((SECONDS + boot_timeout_seconds))
    until [[ "$("$adb" -s "$started" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; do
        kill -0 $! 2>/dev/null || fail "$avd stopped while starting. Its output: $(tail -5 "$log")"
        ((SECONDS < deadline)) || fail "$avd hadn't started after $boot_timeout_seconds s."
        sleep 2
    done
    echo "$avd started as $started"
fi
export ANDROID_SERIAL

if [[ -z "$started" ]]; then
    for scale in "${animation_scales[@]}"; do
        saved_scales+=("$("$adb" shell settings get global "$scale" | tr -d '\r')")
    done
fi

.maestro/setup.sh "${FIXTURES:-qa}"

if (($# == 0)); then set -- .maestro --exclude-tags account; fi
maestro --device "$ANDROID_SERIAL" test "$@"
