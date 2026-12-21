#!/usr/bin/env bash
#
# Puts the device back after a QA agent run: the animation, font, rotation and airplane settings prepare.sh saved,
# whatever the agent changed for a charter, and shuts down the emulator if prepare.sh started it. Prints the crashes
# and ANRs since the run started, as a check on the agent's own, and runs the QA account's leak check on the run's
# folder.
#
#   .claude/skills/rolabox-qa/scripts/finish.sh <run name> [--keep-emulator]
set -euo pipefail

cd "$(dirname "$0")/../../../.."
source .maestro/sdk.sh

run="${1:?Give the name of the run.}"
env_file="qa/runs/$run/run.env"
[[ -f "$env_file" ]] || fail "$env_file isn't there: was the run prepared?"
# shellcheck disable=SC1090
source "$env_file"
export ANDROID_SERIAL

# The QA account's values never stay in a run's folder: the skill checks before it reads the reports, and this is the
# last net, for anything written after. It needs no device, so it runs first.
.maestro/account.sh check "qa/runs/$run" || echo "The leak check found a QA account value (above), now redacted."

if ! "$adb" get-state >/dev/null 2>&1; then
    echo "$ANDROID_SERIAL isn't connected any more; nothing to put back."
    exit 0
fi

# A run whose setup failed has no start time, and nothing ran to crash.
if [[ -n "${MARK:-}" ]]; then
    echo "Crashes and ANRs since the run started ($MARK):"
    qa/tools/device.sh crashes "$MARK" | sed 's/^/  /'
else
    echo "The run didn't get past setup, so there are no crashes to look for."
fi

if [[ "${SAVED_global_airplane_mode_on:-0}" != 1 ]]; then
    "$adb" shell cmd connectivity airplane-mode disable >/dev/null 2>&1 || true
fi

restore() {
    local namespace="$1" name="$2" value="$3"
    if [[ "$value" == null || -z "$value" ]]; then
        "$adb" shell settings delete "$namespace" "$name" >/dev/null 2>&1 || true
    else
        "$adb" shell settings put "$namespace" "$name" "$value" >/dev/null 2>&1 || true
    fi
}

for var in $(compgen -v SAVED_); do
    rest="${var#SAVED_}"
    namespace="${rest%%_*}"
    name="${rest#*_}"
    [[ "$name" == airplane_mode_on ]] && continue
    restore "$namespace" "$name" "${!var}"
done
"$adb" shell cmd statusbar collapse >/dev/null 2>&1 || true
echo "Put back: animations, font size, rotation, airplane mode."

if [[ -n "${STARTED_EMULATOR:-}" && "${2:-}" != --keep-emulator ]]; then
    echo "Shutting down $STARTED_EMULATOR, which prepare.sh started"
    "$adb" -s "$STARTED_EMULATOR" emu kill >/dev/null 2>&1 || true
fi
