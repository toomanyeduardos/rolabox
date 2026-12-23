#!/usr/bin/env bash
#
# Readies an emulator for a QA agent run, before the agent starts: picks the device (starting Rolabox_API_34 if none
# is running), builds and installs the debug build and pushes the qa fixtures (.maestro/setup.sh), and writes what
# the run needs to qa/runs/<run>/run.env. finish.sh puts the device back afterwards.
#
#   .claude/skills/rolabox-qa/scripts/prepare.sh <run name>     e.g. 2026-12-18-1432-playback-08
#
# Settings: AVD=Rolabox_API_30 to use another emulator, ANDROID_SERIAL to pick one of several running devices,
# FIXTURES=clean|broken|formats|large to push another set (default qa) or none for no songs, APK=<path> to install that build instead of
# building the working tree's, such as a build of another branch, with the working tree on main, and OPEN_MUSIC=no
# to leave the app unopened after setup (see .maestro/setup.sh).
set -euo pipefail

cd "$(dirname "$0")/../../../.."
source .maestro/sdk.sh

run="${1:?Give the name of the run, such as 2026-12-18-1432-playback-08.}"
[[ "$run" =~ ^[A-Za-z0-9._-]+$ ]] || fail "A run's name has only letters, digits, dots, dashes and underscores."
dir="qa/runs/$run"
mkdir -p "$dir/flows"
# Flows the writer agent drafts here use the saved flows' shared steps by the same path, common/..., so a draft that
# passes the gate is copied into .maestro/ unchanged. The guard resolves the link, so nothing is written through it.
ln -sfn ../../../../.maestro/common "$dir/flows/common"

emulator="$sdk/emulator/emulator"
[[ -x "$emulator" ]] || emulator="$(command -v emulator || true)"

running() { "$adb" devices | awk '$2 == "device" { print $1 }'; }

avd_of() { "$adb" -s "$1" emu avd name 2>/dev/null | head -1 | tr -d '\r'; }

started=""
if [[ -n "${ANDROID_SERIAL:-}" ]]; then
    "$adb" -s "$ANDROID_SERIAL" get-state >/dev/null 2>&1 || fail "$ANDROID_SERIAL isn't connected."
    serial="$ANDROID_SERIAL"
else
    wanted="${AVD:-}"
    serial=""
    for s in $(running); do
        if [[ -z "$wanted" || "$(avd_of "$s")" == "$wanted" ]]; then
            [[ -z "$serial" ]] || fail "Several devices are running. Set ANDROID_SERIAL to one of: $(running | xargs)"
            serial="$s"
        fi
    done
    if [[ -z "$serial" ]]; then
        wanted="${wanted:-Rolabox_API_34}"
        [[ -x "$emulator" ]] || fail "The emulator wasn't found. Set ANDROID_HOME."
        "$emulator" -list-avds | grep -qx "$wanted" || fail "There's no emulator named $wanted."
        port=5554
        while "$adb" devices | grep -q "^emulator-$port"; do port=$((port + 2)); done
        echo "Starting $wanted, which finish.sh shuts down at the end of the run"
        "$emulator" -avd "$wanted" -port "$port" -no-snapshot-save -no-boot-anim -no-audio >"$dir/emulator.log" 2>&1 &
        serial="emulator-$port"
        started="$serial"
        deadline=$((SECONDS + 300))
        until [[ "$("$adb" -s "$serial" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; do
            ((SECONDS < deadline)) || fail "$wanted hadn't started after 300 s."
            sleep 2
        done
    fi
fi
export ANDROID_SERIAL="$serial"

setting() { "$adb" shell settings get "$1" "$2" | tr -d '\r'; }

# What the run may change, so finish.sh can put it back.
{
    echo "ANDROID_SERIAL=$serial"
    echo "AVD=$(avd_of "$serial")"
    echo "API=$("$adb" shell getprop ro.build.version.sdk | tr -d '\r')"
    echo "STARTED_EMULATOR=$started"
    for scale in animator_duration_scale transition_animation_scale window_animation_scale; do
        echo "SAVED_global_$scale=$(setting global "$scale")"
    done
    echo "SAVED_system_font_scale=$(setting system font_scale)"
    echo "SAVED_system_accelerometer_rotation=$(setting system accelerometer_rotation)"
    echo "SAVED_system_user_rotation=$(setting system user_rotation)"
    echo "SAVED_global_airplane_mode_on=$(setting global airplane_mode_on)"
} >"$dir/run.env"

.maestro/setup.sh "${FIXTURES:-qa}" >"$dir/setup.log" 2>&1 || {
    tail -20 "$dir/setup.log" >&2
    fail "setup.sh failed. Its output is in $dir/setup.log."
}

if [[ -n "${APK:-}" ]]; then
    # The working tree didn't make this build, so it is named by its file's hash, not by Git.
    build="APK $(shasum "$APK" | cut -c1-8)"
else
    build="$(git rev-parse --short HEAD)"
    [[ -z "$(git status --porcelain --untracked-files=no -- . ':!qa' ':!.claude')" ]] || build="$build with uncommitted changes"
fi
{
    echo "BUILD=\"$build\""
    echo "FIXTURES=${FIXTURES:-qa}"
    echo "MARK=\"$("$adb" shell "date '+%m-%d %H:%M:%S.000'" | tr -d '\r')\""
} >>"$dir/run.env"

cat "$dir/run.env" | grep -v '^SAVED_'
echo "Ready: $dir"
