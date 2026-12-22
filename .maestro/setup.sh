#!/usr/bin/env bash
#
# Takes an emulator to Music with fixture songs, with no taps by hand: installs the debug build, replaces the
# fixture songs, waits until Android has found them, and opens Music from a fresh install's state.
#
#   .maestro/setup.sh           the qa set: songs of 10 minutes, and one of an hour
#   .maestro/setup.sh broken    another set of :device:library:testing:pushAudioFixtures
#
# APK=<path> installs that build instead of building one, such as a build of another branch; give the path from the
# repository's root, or absolute. With several devices connected, set ANDROID_SERIAL. It works on a phone too: the
# debug build has its own id, so clearing its data never touches the Play build's. It turns the device's animations
# off (below). OPEN_MUSIC=no stops after the songs are found, without opening Music, for a check that starts from a
# fresh install and resets the app itself, or a build that doesn't reach the main menu on its own.
#
# release.sh runs it with APK set to the release build and MAESTRO_APP_ID to that build's id, on an emulator only. It
# then uninstalls the release build already there, which may be signed with another key and would refuse the update,
# and the debug build, so the launcher has one Rolabox for the flows that open the app from it.
set -euo pipefail

cd "$(dirname "$0")/.."

set_name="${1:-qa}"
fixtures=/storage/emulated/0/Music/RolaboxFixtures
timeout_seconds=180

source .maestro/sdk.sh
command -v maestro >/dev/null || fail "Maestro wasn't found. See .maestro/README.md."

# CI runs the version in gradle.properties. Another one may behave differently, so it's named, but not refused.
wanted="$(sed -n 's/^rolabox\.maestroVersion=//p' gradle.properties)"
installed="$(maestro --version 2>/dev/null | tail -1 | tr -d '[:space:]')"
if [[ "$installed" != "$wanted" ]]; then
    echo "Warning: Maestro $installed is installed, and CI runs $wanted (rolabox.maestroVersion in gradle.properties)." >&2
fi

if [[ -z "${ANDROID_SERIAL:-}" ]]; then
    serials="$("$adb" devices | awk '$2 == "device" { print $1 }')"
    [[ -n "$serials" ]] || fail "No device is connected. Start an emulator, or use .maestro/run.sh, which starts one."
    [[ "$(wc -l <<<"$serials")" -eq 1 ]] || fail "Several devices are connected. Set ANDROID_SERIAL to one of: $(xargs <<<"$serials")"
    ANDROID_SERIAL="$serials"
fi
export ANDROID_SERIAL

apk="${APK:-}"
if [[ -n "$apk" ]]; then
    [[ -f "$apk" ]] || fail "There's no APK at $apk."
else
    ./gradlew --quiet :app:assembleDebug
    apk=app/build/outputs/apk/debug/app-debug.apk
fi
release=""
if [[ -n "${MAESTRO_APP_ID:-}" && "$MAESTRO_APP_ID" != com.eduardoflores.rolabox.debug ]]; then
    release="$MAESTRO_APP_ID"
    # On a phone, this would uninstall the Play build and the user's data with it.
    [[ "$ANDROID_SERIAL" == emulator-* ]] || fail "A release build is set up only on an emulator, and $ANDROID_SERIAL isn't one."
    "$adb" uninstall "$release" >/dev/null 2>&1 || true
fi
"$adb" install -r "$apk"
if [[ -n "$release" ]]; then
    "$adb" uninstall com.eduardoflores.rolabox.debug >/dev/null 2>&1 || true
fi

# Animations off, as UI tests usually run. While a song plays the header's record spins, so the screen never stands
# still, and Maestro waits seconds before every tap for it to. The app's reduce-motion path keeps the record and the
# rows still. run.sh puts the old values back when it ends; run on its own, this leaves them off.
for scale in animator_duration_scale transition_animation_scale window_animation_scale; do
    "$adb" shell settings put global "$scale" 0
done

# App Check's debug provider logs its secret each time the app starts. With the QA account's fixed secret
# (rolabox.qa.appCheckDebugSecret), that would put the secret in logcat, which flows, CI and the QA agent keep. Android
# drops every line of a suppressed tag, until the device restarts. The tag is the provider's full class name; if an SDK
# update changes it, the account flows' leak check finds the secret in logcat and fails.
"$adb" shell setprop log.tag.com.google.firebase.appcheck.debug.internal.DebugAppCheckProvider SUPPRESS
# Firebase Auth's SDK logs the email of every email sign-in, which would put the QA account's in logcat. Rolabox logs
# its own sign-in and sync failures under its own tags, so only the SDK's lines go.
"$adb" shell setprop log.tag.FirebaseAuth SUPPRESS

# How many of the fixture songs MediaStore has read. Its scan runs on its own after the push, and until it reaches a
# file it may list it as pending, which Rolabox leaves out.
indexed() {
    "$adb" shell content query --uri content://media/external/audio/media --projection _data:is_music:is_pending |
        grep RolaboxFixtures | grep -c 'is_music=1, is_pending=0' || true
}

deadline=$((SECONDS + timeout_seconds))
wait_or_fail() {
    ((SECONDS < deadline)) || fail "$1 after $timeout_seconds s."
    sleep 1
}

# Every set, not only the one pushed next, so the library holds one set. API 29 goes on listing deleted files until it
# scans their folder again.
"$adb" shell "rm -rf $fixtures && mkdir -p $fixtures"
"$adb" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file://$fixtures" >/dev/null
until (($(indexed) == 0)); do wait_or_fail "Android still lists the old songs"; done

./gradlew --quiet :device:library:testing:pushAudioFixtures -Pset="$set_name"

echo "Waiting for Android to find the songs"
previous=-1
steady=0
deadline=$((SECONDS + timeout_seconds))
while ((steady < 3)); do
    count="$(indexed)"
    if ((count > 0 && count == previous)); then steady=$((steady + 1)); else steady=0; fi
    previous="$count"
    wait_or_fail "Android hadn't finished finding the songs"
done
echo "Android lists $previous songs"

if [[ "${OPEN_MUSIC:-yes}" == no ]]; then
    echo "Not opening Music (OPEN_MUSIC=no)"
else
    maestro --device "$ANDROID_SERIAL" test .maestro/common/open-music.yaml
fi
