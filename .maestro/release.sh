#!/usr/bin/env bash
#
# Runs the flows tagged `release` on a release build, before each production release (ADR-009, README "Flows on a
# release build"). R8 minifies only the release build, so a keep rule it lacks breaks Hilt, Room, Firebase or Media3
# there and nowhere else. This replaces the release smoke test that was done by hand.
#
#   .maestro/release.sh                     builds the release APK, then runs every flow tagged `release` (run.sh)
#   .maestro/release.sh gate <flow.yaml>    builds it, sets up the running emulator, then runs the 10-run gate there
#
# The APK is signed with the upload key from ~/.gradle/gradle.properties (ADR-008), and the run stops if it's signed
# with the debug key. It runs only on an emulator, never on a phone: the Play build there has the release build's id,
# so a flow would clear its data, and the install would fail on its other signing key. The flows get the release
# build's id as MAESTRO_APP_ID, and common/start-no-account.yaml then selects "Use offline without an account", since a
# release build has no test hook. setup.sh uninstalls the debug build, so the launcher shows one Rolabox.
#
# Settings: AVD, HEADLESS and FIXTURES as for run.sh. APK=<path> runs a release APK built before, such as one of an
# earlier tag, instead of building one.
set -euo pipefail

cd "$(dirname "$0")/.."
source .maestro/sdk.sh

export MAESTRO_DISABLE_UPDATE_CHECK=true MAESTRO_CLI_NO_ANALYTICS=1
export MAESTRO_APP_ID=com.eduardoflores.rolabox

mode="${1:-run}"
case "$mode" in
run) ;;
gate) [[ -n "${2:-}" ]] || fail "Usage: release.sh [gate <flow.yaml>]" ;;
*) fail "Usage: release.sh [gate <flow.yaml>]" ;;
esac

if [[ -n "${ANDROID_SERIAL:-}" && "$ANDROID_SERIAL" != emulator-* ]]; then
    fail "$ANDROID_SERIAL isn't an emulator. Release flows run only on an emulator: on a phone they'd clear the Play build's data."
fi

apk="${APK:-}"
if [[ -z "$apk" ]]; then
    echo "Building the release APK"
    ./gradlew --quiet :app:assembleRelease
    apk=app/build/outputs/apk/release/app-release.apk
fi
[[ -f "$apk" ]] || fail "There's no APK at $apk. Without the rolaboxUpload* properties the release build isn't signed (ADR-008)."

# A release signed with the debug key installs and runs, but it isn't the build that ships.
apksigner="$(ls -d "$sdk"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1)"
[[ -x "$apksigner" ]] || fail "apksigner wasn't found in $sdk/build-tools."
if "$apksigner" verify --print-certs "$apk" | grep -q 'CN=Android Debug'; then
    fail "$apk is signed with the debug key. Set the four rolaboxUpload* properties in ~/.gradle/gradle.properties (ADR-008)."
fi
export APK="$apk"

if [[ "$mode" == run ]]; then
    .maestro/run.sh .maestro --include-tags release --exclude-tags quarantine
    exit
fi

# The gate runs on the emulator that's running, as gate.sh does, set up here with the release build.
if [[ -z "${ANDROID_SERIAL:-}" ]]; then
    serials="$("$adb" devices | awk '$1 ~ /^emulator-/ && $2 == "device" { print $1 }')"
    [[ -n "$serials" ]] || fail "No emulator is running. Start one, such as Rolabox_API_34."
    [[ "$(wc -l <<<"$serials")" -eq 1 ]] || fail "Several emulators are running. Set ANDROID_SERIAL to one of: $(xargs <<<"$serials")"
    ANDROID_SERIAL="$serials"
fi
export ANDROID_SERIAL
.maestro/setup.sh "${FIXTURES:-qa}"
.maestro/gate.sh --out "build/maestro-gate/release-$(basename "${2%.*}")" "$2"
