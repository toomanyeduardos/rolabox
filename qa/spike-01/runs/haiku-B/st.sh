#!/bin/bash
ADB=~/Library/Android/sdk/platform-tools/adb
$ADB shell dumpsys media_session | grep -A12 "package=com.eduardoflores.rolabox" | grep -E "PlaybackState|description" | python3 -c '
import sys,re
for line in sys.stdin:
    m=re.search(r"state=(\w+)\(\d\), position=(\d+)",line)
    if m: print("state=%s pos=%s id=%s" % (m.group(1), m.group(2), re.search(r"active item id=(-?\d+)",line).group(1)))
    elif "description=" in line: print(line.strip()[:120])
'
