#!/bin/bash
ADB=~/Library/Android/sdk/platform-tools/adb
case "$1" in
 down) for i in $(seq 1 ${2:-1}); do $ADB shell input swipe 491 1444 636 1457 400; sleep 0.3; done;;
 up) for i in $(seq 1 ${2:-1}); do $ADB shell input swipe 636 1457 491 1444 400; sleep 0.3; done;;
 center) $ADB shell input tap 540 1720;;
 menu) $ADB shell input tap 540 1450;;
 next) $ADB shell input tap 812 1720;;
 prev) $ADB shell input tap 268 1720;;
 pp) $ADB shell input tap 540 2005;;
 dump) $ADB shell uiautomator dump /sdcard/u.xml >/dev/null; $ADB shell cat /sdcard/u.xml | python3 -c '
import sys,re
x=sys.stdin.read()
import xml.etree.ElementTree as E
r=E.fromstring(x)
def w(n,sel=False):
  s = sel or n.get("checked")=="true"
  t=n.get("text") or n.get("content-desc")
  if t: print(("* " if s else "  ")+t+"   ["+n.get("bounds")+"]")
  for c in n: w(c,s)
w(r)';;
 ms) $ADB shell dumpsys media_session | grep -E "state=|description=" | head -6;;
 *) $ADB "$@";;
esac
