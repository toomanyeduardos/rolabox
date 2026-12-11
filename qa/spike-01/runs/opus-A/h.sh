#!/bin/zsh
ADB=~/Library/Android/sdk/platform-tools/adb
P=com.eduardoflores.rolabox
D=/Users/eduardo/Documents/Code/Android/Projects/Rolabox/qa/spike-01/runs/opus-A
dump() { $ADB shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; $ADB shell cat /sdcard/ui.xml > $D/ui.xml; python3 - $D/ui.xml <<'PY'
import sys,re
s=open(sys.argv[1]).read()
for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?resource-id="([^"]*)"[^>]*?package="([^"]*)"[^>]*?checked="([^"]*)"[^>]*?bounds="([^"]*)"',s):
    t,r,p,c,b=m.groups()
    if t or c=="true" or r: print(("[X] " if c=="true" else "    ")+repr(t),r,p.split('.')[-1],b)
PY
}
down() { $ADB shell input swipe 491 1444 636 1457 400; }
up() { $ADB shell input swipe 636 1457 491 1444 400; }
center() { $ADB shell input tap 540 1720; }
menu() { $ADB shell input tap 540 1450; }
pp() { $ADB shell input tap 540 2005; }
"$@"
