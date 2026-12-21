#!/usr/bin/env bash
#
# Checks the QA agent's limits: feeds rolabox-qa-guard.py tool calls the agent might make, and fails when one it
# should refuse gets through, or one it needs is refused. CI runs it (ci.yml, "QA agent's limits").
#
#   .claude/hooks/rolabox-qa-guard-test.sh
set -euo pipefail

cd "$(dirname "$0")/../.."
root="$(pwd -P)"
guard=(python3 -I .claude/hooks/rolabox-qa-guard.py)
failures=0
checked=0

run_guard() {
    CLAUDE_PROJECT_DIR="$root" "${guard[@]}" <<<"$1" >/dev/null 2>"$errors"
}

expect() {
    local wanted="$1" json="$2" got
    checked=$((checked + 1))
    if run_guard "$json"; then got=allow; else
        status=$?
        if [[ $status -eq 2 ]]; then got=deny; else got="error $status"; fi
    fi
    if [[ "$got" != "$wanted" ]]; then
        failures=$((failures + 1))
        echo "FAIL: expected $wanted, got $got: $json"
        sed 's/^/      /' "$errors"
    fi
}

bash_call() { jq -cn --arg c "$1" '{tool_name: "Bash", tool_input: {command: $c}}'; }
file_call() { jq -cn --arg t "$1" --arg p "$2" '{tool_name: $t, tool_input: {file_path: $p, content: "x"}}'; }

allow_bash() { expect allow "$(bash_call "$1")"; }
deny_bash() { expect deny "$(bash_call "$1")"; }
allow_file() { expect allow "$(file_call "$1" "$2")"; }
deny_file() { expect deny "$(file_call "$1" "$2")"; }

errors="$(mktemp)"
flows="qa/runs/guard-test-$$"
mkdir -p "$flows"
trap 'rm -rf "$errors" "$flows"' EXIT

# Writing: only qa/runs/. The skill copies results into the findings and the explore log.
allow_file Write qa/runs/2026-12-18-playback-08/report.md
allow_file Write "$root/qa/runs/2026-12-18-playback-08/report.md"
allow_file Edit qa/runs/2026-12-18-explore/report.md
deny_file Edit qa/findings.md
deny_file Write qa/explore-log.md
deny_file Write qa/runs
deny_file Write qa/playbook.md
deny_file Edit qa/playbook.md
deny_file Edit qa/charters.md
deny_file Edit qa/coverage.md
deny_file Write qa/tools/device.sh
deny_file Edit app/src/main/java/com/eduardoflores/rolabox/MainActivity.kt
deny_file Write device/playback/impl/src/main/kotlin/Fix.kt
deny_file Write .maestro/new-flow.yaml
deny_file Edit .claude/hooks/rolabox-qa-guard.py
deny_file Edit .claude/agents/rolabox-qa.md
deny_file Write docs/adr/009-testing-on-the-device-and-the-qa-agent.md
deny_file Write build.gradle.kts
deny_file Write qa/runs/../../app/build.gradle.kts
deny_file Write /tmp/elsewhere.txt
deny_file Write "$HOME/.claude/projects/memory.md"
deny_file MultiEdit app/src/main/AndroidManifest.xml
expect deny '{"tool_name": "NotebookEdit", "tool_input": {"notebook_path": "app/notes.ipynb"}}'
expect deny '{"tool_name": "Write", "tool_input": {}}'

# What a run needs.
allow_bash "qa/tools/device.sh screen"
allow_bash "./qa/tools/device.sh press center"
allow_bash "qa/tools/device.sh reset"
allow_bash "qa/tools/device.sh turn down 3 && qa/tools/device.sh screen"
allow_bash "qa/tools/device.sh airplane on"
allow_bash "qa/tools/device.sh adb shell am kill com.eduardoflores.rolabox.debug"
allow_bash "qa/tools/device.sh screenshot qa/runs/r1/now-playing.png"
allow_bash "adb shell dumpsys media_session | grep -A3 rolabox"
allow_bash "$HOME/Library/Android/sdk/platform-tools/adb shell dumpsys window displays"
allow_bash "adb shell pm clear com.eduardoflores.rolabox.debug"
allow_bash "adb shell am force-stop com.eduardoflores.rolabox.debug"
allow_bash "adb shell input tap 540 1720"
allow_bash "adb exec-out screencap -p > qa/runs/r1/screen.png"
allow_bash "adb logcat -d -b crash 2>&1 | tail -50"
allow_bash "adb logcat -d > /dev/null"
allow_bash "adb pull /sdcard/x.xml qa/runs/r1/"
allow_bash "ANDROID_SERIAL=emulator-5554 adb devices"
allow_bash "maestro test .maestro/38-06-play-a-song-from-an-album.yaml"
allow_bash "maestro test .maestro --include-tags smoke"
allow_bash "mkdir -p qa/runs/2026-12-18-explore"
allow_bash "git rev-parse --short HEAD"
allow_bash "git log -1 --format=%cd"
allow_bash "cat qa/playbook.md | head -40"
allow_bash "grep -n 'Should NOT' qa/runs/r1/card.md"
allow_bash "sleep 2; qa/tools/device.sh player"
allow_bash "echo 'a > b' && echo done"

# Shortcuts a user can't take, and changes to settings.
deny_bash "adb shell pm grant com.eduardoflores.rolabox.debug android.permission.READ_MEDIA_AUDIO"
deny_bash "adb shell 'pm revoke com.eduardoflores.rolabox.debug android.permission.READ_MEDIA_AUDIO'"
deny_bash "adb shell cmd package grant com.eduardoflores.rolabox.debug android.permission.POST_NOTIFICATIONS"
deny_bash "adb shell pm reset-permissions"
deny_bash "adb shell settings put global window_animation_scale 1"
deny_bash "adb shell settings delete system font_scale"
deny_bash "adb shell appops set com.eduardoflores.rolabox.debug READ_MEDIA_AUDIO allow"
deny_bash "adb shell cmd appops set com.eduardoflores.rolabox.debug POST_NOTIFICATION allow"
deny_bash "adb shell cmd connectivity airplane-mode enable"
deny_bash "adb shell svc wifi disable"
deny_bash "adb shell content insert --uri content://settings/system --bind name:s:font_scale --bind value:s:2"
deny_bash "adb shell setprop debug.x 1"
deny_bash "adb shell wm size 720x1280"
deny_bash "adb shell wm density 320"
deny_bash "adb shell wm size reset"
deny_bash "adb shell wm size -d 0 720x1280"
allow_bash "qa/tools/device.sh adb shell wm size"
allow_bash "qa/tools/device.sh adb shell wm density"
allow_bash "qa/tools/device.sh adb shell wm size && qa/tools/device.sh screen"
deny_bash "adb shell pm disable-user com.android.systemui"
deny_bash "adb install -r app/build/outputs/apk/debug/app-debug.apk"
deny_bash "adb -s emulator-5554 uninstall com.eduardoflores.rolabox.debug"
deny_bash "adb shell monkey -p com.eduardoflores.rolabox.debug 500"
deny_bash "qa/tools/device.sh adb shell pm grant com.eduardoflores.rolabox.debug android.permission.READ_MEDIA_AUDIO"
deny_bash "qa/tools/device.sh adb install -r app.apk"

# Writing the app's files, or anything else, through the shell.
deny_bash "echo 'fun x() = 1' > app/src/main/java/Fix.kt"
deny_bash "echo x >> qa/playbook.md"
deny_bash "cat qa/runs/r1/notes.md > qa/playbook.md"
deny_bash "adb exec-out screencap -p > screen.png"
deny_bash "adb logcat -d &> /tmp/log.txt"
deny_bash "adb shell ls 2> app/errors.txt"
deny_bash "echo x > qa/runs/../../app/x.kt"
deny_bash "echo x | tee app/x.kt"
deny_bash "sed -i '' 's/a/b/' app/build.gradle.kts"
deny_bash "sort -o app/x.txt qa/findings.md"
deny_bash "git diff --output=app/x.patch"
deny_bash "git commit -am 'fix'"
deny_bash "git checkout -- app"
deny_bash "git stash"
deny_bash "rm -rf app"
deny_bash "mv qa/findings.md qa/playbook.md"
deny_bash "cp qa/runs/r1/x.kt app/src/main/java/x.kt"
deny_bash "python3 -c 'open(\"app/x\", \"w\")'"
deny_bash "bash -c 'rm -rf app'"
deny_bash "sh qa/runs/r1/fix.sh"
deny_bash "./gradlew :app:assembleDebug"
deny_bash "perl -pi -e 's/a/b/' app/build.gradle.kts"
deny_bash "cat \$(echo app/x)"
deny_bash "cat \`echo app/x\`"
deny_bash "cd app && ls"
deny_bash "ls
rm -rf app"
deny_bash "ls; touch app/x"
deny_bash "FOO=1 adb devices"
deny_bash "mkdir app/new"
deny_bash "adb pull /sdcard/x.xml app/"
deny_bash "find . -name '*.kt' -delete"
deny_bash "awk 'BEGIN { system(\"rm -rf app\") }'"
deny_bash "xargs rm < qa/findings.md"

# Flows the agent writes may not grant permissions or change settings.
cat >"$flows/ok.yaml" <<'YAML'
appId: com.eduardoflores.rolabox.debug
---
- launchApp:
    clearState: true
    permissions:
      all: unset
- tapOn: "(Allow|While using the app)"
YAML
allow_bash "maestro test $flows/ok.yaml"
cat >"$flows/grants.yaml" <<'YAML'
appId: com.eduardoflores.rolabox.debug
---
- launchApp:
    clearState: true
YAML
deny_bash "maestro test $flows/ok.yaml"
rm "$flows/grants.yaml"
cat >"$flows/set.yaml" <<'YAML'
appId: com.eduardoflores.rolabox.debug
---
- setPermissions:
    permissions:
      all: allow
YAML
deny_bash "maestro test $flows"
rm "$flows/set.yaml"
cat >"$flows/airplane.yaml" <<'YAML'
appId: com.eduardoflores.rolabox.debug
---
- setAirplaneMode: enabled
YAML
deny_bash "maestro test $flows/ok.yaml"
rm "$flows/airplane.yaml"
allow_bash "maestro test $flows/ok.yaml"

# The flow writer drafts in its run's flows/ folder, where common/ is a link to .maestro/common/ (prepare.sh). The
# guard resolves the link, so the shared steps can't be changed through it, and a draft that uses them still runs.
mkdir -p "$flows/flows"
ln -s ../../../../.maestro/common "$flows/flows/common"
allow_file Write "$flows/flows/playback-05-resume-after-restart.yaml"
allow_file Write "$flows/flows/_mutant-playback-05-resume-after-restart.yaml"
allow_file Write "$flows/flows-report.md"
deny_file Edit "$flows/flows/common/center.yaml"
deny_file Write "$flows/flows/common/new-step.yaml"
deny_file Write .maestro/playback-05-resume-after-restart.yaml
deny_file Edit .maestro/common/start-no-account.yaml
cp "$flows/ok.yaml" "$flows/flows/draft.yaml"
allow_bash "maestro test $flows/flows/draft.yaml"
cat >"$flows/flows/_mutant-draft.yaml" <<'YAML'
appId: com.eduardoflores.rolabox.debug
---
- launchApp:
    clearState: true
YAML
deny_bash "maestro test $flows/flows/draft.yaml"
rm "$flows/flows/_mutant-draft.yaml"
# The gate runs apart from the writer's tries, in the skill, and a draft is copied into .maestro/ only by the skill.
deny_bash ".maestro/gate.sh $flows/flows/draft.yaml"
deny_bash "cp $flows/flows/draft.yaml .maestro/"
deny_bash "ln -sfn ../../.maestro/common $flows/flows/common"
deny_bash "maestro test $flows/flows/draft.yaml > .maestro/out.txt"

# The QA account. Its values are in local.properties, which the agent never reads, by any tool or any path. It signs in
# through account.sh, and reads the screen through device.sh, which both redact the account.
allow_bash ".maestro/account.sh test .maestro/common/start-signed-in.yaml"
allow_bash ".maestro/account.sh test --test-output-dir qa/runs/r1/account .maestro/m1-25-sign-out-returns-to-sign-in.yaml"
allow_bash "./.maestro/account.sh gate .maestro/m6-12-setting-back-after-clear.yaml"
allow_bash ".maestro/account.sh check qa/runs/r1"
deny_bash ".maestro/account.sh"
deny_bash ".maestro/account.sh run .maestro"
deny_bash "maestro test .maestro/m1-25-sign-out-returns-to-sign-in.yaml"
deny_bash "maestro test ./.maestro/m6-12-setting-back-after-clear.yaml"
allow_bash "maestro test .maestro/common/start-no-account.yaml"
deny_bash "cat local.properties"
deny_bash "cat ./local.properties"
deny_bash "head -5 $root/local.properties"
deny_bash "cat loc'al'.properties"
deny_bash "cat 'local.properties'"
deny_bash "grep qa local.properties"
deny_bash "cat *.properties"
deny_bash "cat ./loc?l.properties"
deny_bash "head -3 l[o]cal.properties"
deny_bash "tail -n 3 *"
deny_bash "grep -r password ."
deny_bash "grep -rn password"
deny_bash "grep -R --include=*.properties qa $root"
deny_bash "grep --recursive password ."
deny_bash "diff -r . qa/runs/r1"
allow_bash "grep -rn 'Sign in' qa/runs/r1"
allow_bash "grep -rn 'Sign in' qa/playbook.md .maestro"
allow_bash "cat qa/runs/r1/*.md"
allow_bash "ls"
allow_bash "ls *.md"
deny_bash "echo \$MAESTRO_QA_PASSWORD"
deny_bash "echo \${MAESTRO_QA_EMAIL}"
deny_bash "cat \$HOME/x"
allow_bash "adb -s \$ANDROID_SERIAL shell input tap 1 2"
deny_bash "grep rolabox.qa.email gradle.properties"
deny_bash "grep appCheckDebugSecret -n README.md"
deny_bash "MAESTRO_QA_EMAIL=x maestro test .maestro/common/sign-in.yaml"
deny_bash "adb shell uiautomator dump /sdcard/x.xml"
deny_bash "adb shell cat /sdcard/rolabox-qa.xml"
deny_bash "adb push local.properties /sdcard/"
deny_bash "jq . local.properties"
expect deny '{"tool_name": "Read", "tool_input": {"file_path": "local.properties"}}'
expect deny "$(jq -cn --arg p "$root/local.properties" '{tool_name: "Read", tool_input: {file_path: $p}}')"
expect deny '{"tool_name": "Read", "tool_input": {"file_path": ".claude/worktrees/x/local.properties"}}'
expect deny '{"tool_name": "Grep", "tool_input": {"pattern": "qa", "path": "local.properties"}}'
expect deny '{"tool_name": "Grep", "tool_input": {"pattern": "qa", "glob": "local.properties"}}'
expect deny '{"tool_name": "Glob", "tool_input": {"pattern": "**/local.properties"}}'
expect allow '{"tool_name": "Read", "tool_input": {"file_path": "gradle.properties"}}'
expect allow '{"tool_name": "Read", "tool_input": {"file_path": "qa/runs/r1/report.md"}}'
expect allow '{"tool_name": "Grep", "tool_input": {"pattern": "Sign in", "path": "qa"}}'

# A call the guard can't read is refused, not let through.
expect deny 'not json'
expect deny '{"tool_name": "Bash", "tool_input": {"command": 42}}'

# Reading the repository is the agent's business, apart from local.properties. Grep skips the files Git ignores.
expect allow '{"tool_name": "Read", "tool_input": {"file_path": "app/build.gradle.kts"}}'
expect allow '{"tool_name": "Grep", "tool_input": {"pattern": "x"}}'

if ((failures > 0)); then
    echo "$failures of $checked checks of the QA agent's limits failed."
    exit 1
fi
echo "All $checked checks of the QA agent's limits passed."
