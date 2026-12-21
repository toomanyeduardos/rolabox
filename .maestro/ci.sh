#!/usr/bin/env bash
#
# Runs flows in CI, on the emulator that the device-tests workflow started (ADR-009). It sets the emulator up with
# setup.sh, runs the flows, and keeps logcat and Maestro's output in build/maestro/, which the workflow uploads when
# a run fails.
#
#   .maestro/ci.sh smoke <base>   the smoke suite, then every flow changed since the commit <base> that isn't smoke.
#                                 A change to a file in .maestro/common/ runs every flow, since any of them may use it.
#   .maestro/ci.sh full           every flow
#   .maestro/ci.sh permission     the flows tagged `permission`
#
# Quarantined flows never run, and neither do the account flows: they sign in with the QA account, whose credentials
# CI doesn't have (README, "Account flows"). A flow tagged `account` and also `smoke` or `permission` fails the run
# before any flow starts, and so does a flow tagged `release` that is also tagged `account` or names a test hook, since
# a release build has neither (README, "Flows on a release build"). Every set runs to the end, and the script fails if
# any flow failed.
set -uo pipefail

cd "$(dirname "$0")/.."
source .maestro/sdk.sh

# No update notice in the logs (the version is pinned), and no usage analytics sent from CI.
export MAESTRO_DISABLE_UPDATE_CHECK=true MAESTRO_CLI_NO_ANALYTICS=1

mode="${1:-}"
out=build/maestro
rm -rf "$out"
mkdir -p "$out"

# A flow's tags, from its config section: the lines `- <tag>` under `tags:`, before the `---`.
tags_of() {
    awk '/^---/ { exit }
         /^tags:/ { in_tags = 1; next }
         in_tags && /^[[:space:]]*-/ { sub(/^[[:space:]]*-[[:space:]]*/, ""); sub(/[[:space:]]*(#.*)?$/, ""); print; next }
         /^[^[:space:]]/ { in_tags = 0 }' "$1"
}

# The flows changed since $1, which aren't smoke (the smoke run has them), quarantined or account flows. "all" when a
# shared step changed.
changed_flows() {
    local changed file
    changed="$(git diff --name-only --diff-filter=d "$1"...HEAD -- .maestro)" || fail "Couldn't compare with $1."
    if grep -q '^\.maestro/common/' <<<"$changed"; then
        echo all
        return
    fi
    for file in $(grep -E '^\.maestro/[^/]+\.ya?ml$' <<<"$changed"); do
        tags_of "$file" | grep -qxE 'smoke|quarantine|account' || echo "$file"
    done
}

# Every set leaves the account flows out. One that also has a tag that CI includes is a mistake, so it stops the run.
for file in .maestro/*.yaml; do
    if tags_of "$file" | grep -qx account && tags_of "$file" | grep -qxE 'smoke|permission'; then
        fail "$file is tagged account and $(tags_of "$file" | grep -xE 'smoke|permission' | head -1): account flows never run in CI (ADR-009 rule 30)."
    fi
    # A release build has no test hook and no QA account, so a release flow that needs either can't run on one.
    if tags_of "$file" | grep -qx release; then
        tags_of "$file" | grep -qx account &&
            fail "$file is tagged release and account: a release build can't use the QA account (ADR-009 rule 35)."
        grep -q 'rolabox_testhook' "$file" &&
            fail "$file is tagged release and names a test hook, which a release build doesn't have (ADR-009 rule 35)."
    fi
done

failed=0

# Runs one set of flows, with its own report and output folder.
run_set() {
    local name="$1"
    shift
    echo "::group::Flows: $name"
    maestro --device "$ANDROID_SERIAL" test --format junit --output "$out/$name-report.xml" \
        --test-output-dir "$out/$name" "$@" || failed=1
    echo "::endgroup::"
}

case "$mode" in
smoke)
    base="${2:-}"
    [[ -n "$base" ]] || fail "smoke needs the commit to compare with."
    flows="$(changed_flows "$base")" || exit 1
    ;;
full | permission) ;;
*) fail "Usage: ci.sh smoke <base> | full | permission" ;;
esac

if [[ -z "${ANDROID_SERIAL:-}" ]]; then
    ANDROID_SERIAL="$("$adb" devices | awk '$1 ~ /^emulator-/ && $2 == "device" { print $1; exit }')"
    [[ -n "$ANDROID_SERIAL" ]] || fail "No emulator is running."
fi
export ANDROID_SERIAL

# The whole run's logcat, from before the app is installed, for crashes and ANRs.
"$adb" logcat -c || true
"$adb" logcat -v threadtime >"$out/logcat.txt" 2>&1 &
logcat_pid=$!
trap 'kill "$logcat_pid" 2>/dev/null || true' EXIT

# A system app on CI's freshly booted emulator sometimes stops responding, and Android's "isn't responding" dialog
# then covers every app until it's dismissed, so no flow can see the screen. Android shows no such dialog with this
# setting. A crash of Rolabox still fails its flow, and still shows in logcat.
"$adb" shell settings put global hide_error_dialogs 1 || fail "Couldn't turn off Android's error dialogs."

echo "::group::Setup"
.maestro/setup.sh qa || fail "setup.sh failed: the flows didn't run."
echo "::endgroup::"

case "$mode" in
smoke)
    run_set smoke .maestro --include-tags smoke --exclude-tags quarantine,account
    if [[ "$flows" == all ]]; then
        echo "A shared step in .maestro/common/ changed, so every flow runs."
        run_set changed .maestro --exclude-tags smoke,quarantine,account
    elif [[ -n "$flows" ]]; then
        echo "Flows this pull request adds or changes:"
        echo "$flows"
        # shellcheck disable=SC2086 # one flow per word; flow names have no spaces
        run_set changed $flows
    else
        echo "This pull request adds or changes no flow outside smoke."
    fi
    ;;
full)
    run_set full .maestro --exclude-tags quarantine,account
    ;;
permission)
    run_set permission .maestro --include-tags permission --exclude-tags quarantine,account
    ;;
esac

exit "$failed"
