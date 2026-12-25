#!/usr/bin/env bash
#
# Drives and reads the Rolabox debug build on a connected emulator, for the QA agent (qa/README.md) and for anyone
# checking a card by hand. The wheel's parts are found by their test tags in the screen's tree, so no coordinates are
# hard-coded, except the wheel's turn, a swipe in screen percentages, as in .maestro/common/turn-clockwise.yaml.
#
#   qa/tools/device.sh screen                  the screen as text (the device's header, rows, Now Playing, any dialog)
#   qa/tools/device.sh press center            center | menu | previous | next | playpause
#   qa/tools/device.sh hold menu               a long press (MENU held goes straight to the main menu)
#   qa/tools/device.sh turn down 3             wheel steps: down (clockwise) or up (counterclockwise), default 1
#   qa/tools/device.sh tap-text 'Don’t allow'  taps the first element whose whole text or description matches the regex
#   qa/tools/device.sh player                  the app's media session: state, position and what's playing
#   qa/tools/device.sh notification            the app's notifications, unredacted
#   qa/tools/device.sh mark                    the device's time now: pass it to `crashes`
#   qa/tools/device.sh crashes '<time>'        crashes and ANRs of the app in logcat since that time
#   qa/tools/device.sh reset                   a fresh install's state (pm clear), launched past Sign in, no account
#   qa/tools/device.sh reset-signin            a fresh install's state, launched on Sign in
#   qa/tools/device.sh launch                  brings the app back as tapping its icon does (no clear, no force-stop)
#   qa/tools/device.sh swipe-away              swipes the app away in Recents, as a user closes it
#   qa/tools/device.sh force-stop              stops the app, as "Force stop" in its App info does
#   qa/tools/device.sh home | back             the system's Home and Back
#   qa/tools/device.sh shade open|close        the notification shade
#   qa/tools/device.sh add-songs               copies the qa songs onto the device, as a user adds music (for a run
#                                              prepared with no songs). About 20 s, and the app must be opened again
#   qa/tools/device.sh screenshot qa/runs/<run>/<name>.png
#   qa/tools/device.sh dump                    the raw tree, from `uiautomator dump`
#   qa/tools/device.sh adb <args>              any other adb command, with the SDK's adb (it may not be on the PATH)
#
# State changes a user makes in Settings, for exploring a charter about that state only. Each prints a STATE CHANGE
# line, which the report names:
#   qa/tools/device.sh airplane on|off
#   qa/tools/device.sh font-scale 1.3|reset    the system's font size (largest on a Pixel is 1.3)
#   qa/tools/device.sh rotate landscape|portrait|auto
#
# With several devices connected, set ANDROID_SERIAL. When local.properties has the QA account (.maestro/README.md,
# "Account flows"), what this prints from the screen, logcat or adb shows <qa-email>, <qa-password> and
# <qa-app-check-secret> in place of the account's values, so the agent and its report never hold them.
set -euo pipefail

cd "$(dirname "$0")/../.."
source .maestro/sdk.sh
source .maestro/songs.sh

package=com.eduardoflores.rolabox.debug
activity=com.eduardoflores.rolabox.MainActivity

if [[ -z "${ANDROID_SERIAL:-}" ]]; then
    serials="$("$adb" devices | awk '$2 == "device" { print $1 }')"
    [[ -n "$serials" ]] || fail "No device is connected. Start Rolabox_API_34."
    [[ "$(wc -l <<<"$serials")" -eq 1 ]] || fail "Several devices are connected. Set ANDROID_SERIAL to one of: $(xargs <<<"$serials")"
    export ANDROID_SERIAL="$serials"
fi

adb_() { "$adb" "$@"; }

# The QA account's values, from local.properties, as environment variables of the filter below only. A screen read
# while the email is typed in on Sign in shows it. `redact xml` writes the marker escaped, so the tree stays valid XML
# and `screen` prints <qa-email>.
account_value() {
    sed -n "s/^[[:space:]]*rolabox\.qa\.$1[[:space:]]*=[[:space:]]*//p" local.properties 2>/dev/null | tail -1 | sed 's/[[:space:]]*$//'
}
redact() {
    local open="<" close=">"
    [[ "${1:-}" == xml ]] && open="&lt;" close="&gt;"
    QA_O="$open" QA_C="$close" QA_E="$(account_value email)" QA_P="$(account_value password)" QA_A="$(account_value appCheckDebugSecret)" perl -pe '
        BEGIN { %n = (); ($o, $c) = ($ENV{QA_O}, $ENV{QA_C});
                $n{$ENV{QA_E}} = "${o}qa-email$c" if length $ENV{QA_E};
                $n{$ENV{QA_P}} = "${o}qa-password$c" if length $ENV{QA_P};
                $n{$ENV{QA_A}} = "${o}qa-app-check-secret$c" if length $ENV{QA_A} }
        for my $v (keys %n) { s/\Q$v\E/$n{$v}/g }'
}

# The screen's tree as XML. uiautomator fails while the screen moves, so it's tried again. It can fail and still exit
# with 0, so the last read is deleted first and a new file must be there: an old screen is never printed as the new one.
dump_xml() {
    local attempt file=/sdcard/rolabox-qa.xml
    for attempt in 1 2 3 4 5; do
        if adb_ shell "rm -f $file && uiautomator dump $file && test -s $file" >/dev/null 2>&1; then
            adb_ exec-out cat "$file" | redact xml
            return
        fi
        sleep 1
    done
    fail "uiautomator couldn't read the screen after 5 tries."
}

# Reads the tree on stdin. Modes: screen, find-id <id>, find-text <regex>.
parse() {
    python3 -I -c '
import re, sys, xml.etree.ElementTree as ET

mode, arg = sys.argv[1], (sys.argv[2] if len(sys.argv) > 2 else None)
root = ET.fromstring(sys.stdin.read())
nodes = list(root.iter("node"))

def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2

if mode == "find-id":
    for node in nodes:
        if node.get("resource-id") == arg:
            print(*center(node))
            sys.exit(0)
    sys.exit(f"Nothing on the screen has the id {arg}.")

if mode == "find-text":
    pattern = re.compile(arg)
    for node in nodes:
        for value in (node.get("text") or "", node.get("content-desc") or ""):
            if value and pattern.fullmatch(value):
                print(*center(node))
                sys.exit(0)
    sys.exit(f"Nothing on the screen has a text or description that matches {arg!r}.")

# mode == "screen"
parent = {child: node for node in nodes for child in node}

def label_of(row):
    # The label, then any other text in the row, such as the value of a setting: "Shuffle · Songs".
    label = next((c.get("text") or "" for c in row.iter("node") if c.get("resource-id") == "device_row_label"), None)
    others = [c.get("text") or c.get("content-desc") for c in row.iter("node")
              if c.get("resource-id") != "device_row_label" and (c.get("text") or c.get("content-desc"))]
    return " · ".join(([label] if label is not None else []) + others)

shown = set()
packages = sorted({n.get("package") for n in nodes if n.get("package")})
print("packages: " + ", ".join(packages))
for node in nodes:
    rid = node.get("resource-id") or ""
    if rid == "device_row":
        mark = "▶" if node.get("checked") == "true" else " "
        print(f"row {mark} {label_of(node)}")
        shown.update(node.iter("node"))
    elif rid and rid.startswith(("device_", "now_playing_")) and rid != "device_display" and node not in shown:
        text = node.get("text") or node.get("content-desc") or ""
        if text:
            print(f"{rid}: {text}")
            shown.add(node)
# Anything else with text: a system dialog, the shade, Sign in, Settings.
for node in nodes:
    if node in shown:
        continue
    rid = (node.get("resource-id") or "").split("/")[-1]
    if rid.startswith("wheel_"):
        continue
    text = node.get("text") or ""
    desc = node.get("content-desc") or ""
    if text or desc:
        extra = f" [{rid}]" if rid else ""
        clickable = " (clickable)" if node.get("clickable") == "true" else ""
        print(f"text: {text or desc}{extra}{clickable}")
' "$@"
}

tap_id() {
    local xy
    xy="$(dump_xml | parse find-id "$1")"
    # shellcheck disable=SC2086
    adb_ shell input tap $xy
}

screen_size() {
    adb_ shell wm size | awk -F'[ x]' '/size/ { w = $(NF-1); h = $NF } END { print w, h }' | tr -d '\r'
}

turn() {
    local direction="${1:-down}" steps="${2:-1}" w h x1 y1 x2 y2 i
    read -r w h <<<"$(screen_size)"
    x1=$((w * 45 / 100)) y1=$((h * 65 / 100)) x2=$((w * 59 / 100)) y2=$((h * 66 / 100))
    for ((i = 0; i < steps; i++)); do
        case "$direction" in
            down) adb_ shell input swipe "$x1" "$y1" "$x2" "$y2" 400 ;;
            up) adb_ shell input swipe "$x2" "$y2" "$x1" "$y1" 400 ;;
            *) fail "turn takes down or up, not $direction." ;;
        esac
        sleep 0.3
    done
}

state_change() { echo "STATE CHANGE: $*"; }

command="${1:-}"
shift || true
case "$command" in
    screen) dump_xml | parse screen ;;
    dump) dump_xml ;;
    press)
        case "${1:-}" in
            center | menu | previous | next) tap_id "wheel_$1" ;;
            playpause) tap_id wheel_play_pause ;;
            *) fail "press takes center, menu, previous, next or playpause." ;;
        esac
        ;;
    hold)
        [[ "${1:-}" == menu ]] || fail "hold takes menu."
        xy="$(dump_xml | parse find-id wheel_menu)"
        read -r x y <<<"$xy"
        adb_ shell input swipe "$x" "$y" "$x" "$y" 1200
        ;;
    turn) turn "$@" ;;
    tap-text)
        [[ -n "${1:-}" ]] || fail "tap-text takes a regex."
        xy="$(dump_xml | parse find-text "$1")"
        # shellcheck disable=SC2086
        adb_ shell input tap $xy
        ;;
    player)
        adb_ shell dumpsys media_session | tr -d '\r' | awk -v pkg="$package" '
            /^    [^ ].*\(userId=/ { insession = 0 }
            /package=/ { insession = index($0, "package=" pkg) > 0 }
            insession && /(package=|active=|state=|metadata:|description=|position=|queueTitle=)/ { print }
        '
        ;;
    notification)
        adb_ shell dumpsys notification --noredact | tr -d '\r' | awk -v pkg="$package" '
            /NotificationRecord\(/ { show = index($0, "pkg=" pkg) > 0 }
            show { print }
        ' | grep -E 'NotificationRecord|android\.(title|text|subText|template)|actions=|^ +\[[0-9]+\] "|mediaSession' || true
        ;;
    mark) adb_ shell "date '+%m-%d %H:%M:%S.000'" | tr -d '\r' ;;
    crashes)
        [[ -n "${1:-}" ]] || fail "crashes takes the time that mark printed."
        # Only the app's: the crash buffer has every process's crashes, such as uiautomator's when two screen reads
        # overlap. A crash's lines share its process's PID, the third field, and one of them names the app.
        {
            adb_ logcat -d -b crash -T "$1" 2>/dev/null
            adb_ logcat -d -T "$1" 2>/dev/null | grep -F "ANR in $package" || true
        } | tr -d '\r' | awk -v pkg="$package" '
            /^--------- beginning of/ { next }
            { line[++n] = $0; pid[n] = $3 }
            index($0, "Process: " pkg ",") || index($0, ">>> " pkg " <<<") { app[$3] = 1 }
            END { for (i = 1; i <= n; i++) if (app[pid[i]] || index(line[i], "ANR in " pkg)) print line[i] }
        ' | redact | grep . || echo "No crash or ANR since $1."
        ;;
    reset | reset-signin)
        adb_ shell pm clear "$package" >/dev/null
        args=()
        [[ "$command" == reset ]] && args=(--ez rolabox_testhook_no_account true)
        # Right after pm clear, Android sometimes kills the new launch while it removes the old task, and the screen
        # stays empty (.maestro/README.md, traps). So the launch doesn't wait, and is tried again until the app shows.
        shown=""
        for attempt in 1 2 3; do
            # The launcher's intent, as `launch` sends, so a later `launch` finds this task, as an icon tap would.
            adb_ shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$package/$activity" \
                ${args[@]+"${args[@]}"} >/dev/null 2>&1 || true
            for _ in $(seq 15); do
                sleep 1
                # Ready when the main menu's rows, or Sign in, are on the screen, so the next input isn't lost.
                if dump_xml 2>/dev/null | grep -qE 'resource-id="(device_row|sign_in_offline)"'; then shown=1; break 2; fi
            done
            adb_ shell am force-stop "$package"
        done
        [[ -n "$shown" ]] || fail "The app didn't show after pm clear and 3 launches."
        sleep 3 # the first turn of the wheel right after a launch is often lost; 3 s was enough in 6 of 6 tries
        echo "Cleared $package and launched it$([[ "$command" == reset ]] && echo ' past Sign in, with no account' || echo ' on Sign in')."
        ;;
    # The launcher's intent, so an app still running comes back where it was (its task is brought to the front), and
    # a stopped one starts. monkey -p, the usual way, sometimes left the launcher or another app in front.
    launch) adb_ shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER \
        -n "$package/$activity" >/dev/null 2>&1 ;;
    swipe-away)
        adb_ shell input keyevent KEYCODE_APP_SWITCH
        sleep 1.5
        read -r w h <<<"$(screen_size)"
        adb_ shell input swipe $((w / 2)) $((h / 2)) $((w / 2)) $((h / 20)) 300
        sleep 1
        adb_ shell input keyevent KEYCODE_HOME
        ;;
    force-stop) adb_ shell am force-stop "$package" ;;
    home) adb_ shell input keyevent KEYCODE_HOME ;;
    back) adb_ shell input keyevent KEYCODE_BACK ;;
    shade)
        case "${1:-}" in
            open) adb_ shell cmd statusbar expand-notifications ;;
            close) adb_ shell cmd statusbar collapse ;;
            *) fail "shade takes open or close." ;;
        esac
        ;;
    add-songs)
        (($(indexed) == 0)) || fail "The device already has the fixture songs. add-songs is for a run prepared with none."
        push_songs qa
        state_change "the qa songs added"
        ;;
    screenshot)
        [[ "${1:-}" == qa/runs/*.png ]] || fail "screenshot takes a path qa/runs/<run>/<name>.png."
        mkdir -p "$(dirname "$1")"
        adb_ exec-out screencap -p >"$1"
        echo "$1"
        ;;
    airplane)
        case "${1:-}" in
            on) adb_ shell cmd connectivity airplane-mode enable ;;
            off) adb_ shell cmd connectivity airplane-mode disable ;;
            *) fail "airplane takes on or off." ;;
        esac
        state_change "airplane mode $1"
        ;;
    font-scale)
        case "${1:-}" in
            reset) adb_ shell settings delete system font_scale >/dev/null ;;
            [0-9]*) adb_ shell settings put system font_scale "$1" ;;
            *) fail "font-scale takes a number, such as 1.3, or reset." ;;
        esac
        state_change "font scale $1"
        ;;
    rotate)
        case "${1:-}" in
            portrait) adb_ shell settings put system accelerometer_rotation 0 && adb_ shell settings put system user_rotation 0 ;;
            landscape) adb_ shell settings put system accelerometer_rotation 0 && adb_ shell settings put system user_rotation 1 ;;
            auto) adb_ shell settings put system accelerometer_rotation 1 ;;
            *) fail "rotate takes landscape, portrait or auto." ;;
        esac
        state_change "rotation $1"
        ;;
    adb) adb_ "$@" | redact ;;
    "" | -h | --help) sed -n '2,/^set -euo/p' "$0" | sed '$d' | sed 's/^# \{0,1\}//' ;;
    *) fail "Unknown command $command. Run it with --help." ;;
esac
