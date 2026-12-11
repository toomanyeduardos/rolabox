#!/bin/bash
ADB=~/Library/Android/sdk/platform-tools/adb
$ADB shell uiautomator dump /sdcard/b.xml >/dev/null 2>&1
$ADB shell cat /sdcard/b.xml | python3 -c '
import sys,re
x=sys.stdin.read()
rows=[]; texts=[]
for m in re.finditer(r"<node [^>]*>", x):
    n=m.group(0)
    t=re.search(r"text=\"([^\"]*)\"",n).group(1)
    c=re.search(r"checked=\"([^\"]*)\"",n).group(1)
    b=tuple(map(int,re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"",n).groups()))
    if c=="true": rows.append(b)
    if t: texts.append((t,b))
for t,b in texts:
    cy=(b[1]+b[3])//2; cx=(b[0]+b[2])//2
    sel=any(r[0]<=cx<=r[2] and r[1]<=cy<=r[3] for r in rows)
    print(("[SEL] " if sel else "      ")+t)
'
