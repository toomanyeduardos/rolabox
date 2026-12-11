export PATH=$PATH:~/Library/Android/sdk/platform-tools
dump(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | python3 -c "
import sys,re
x=sys.stdin.read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0)
    t=re.search(r' text=\"([^\"]*)\"',n).group(1); c=re.search(r'checked=\"(\w+)\"',n).group(1); b=re.search(r'bounds=\"([^\"]*)\"',n).group(1)
    d=re.search(r'content-desc=\"([^\"]*)\"',n).group(1)
    if t or d or c=='true': print(('*' if c=='true' else ' '),t,'|',d,b)
"; }
down(){ adb shell input swipe 491 1444 636 1457 400; sleep 0.5; }
up(){ adb shell input swipe 636 1457 491 1444 400; sleep 0.5; }
ctr(){ adb shell input tap 540 1720; sleep 1; }
menu(){ adb shell input tap 540 1450; sleep 1; }
next(){ adb shell input tap 812 1720; sleep 1; }
prev(){ adb shell input tap 268 1720; sleep 1; }
pp(){ adb shell input tap 540 2005; sleep 1; }
ms(){ adb shell dumpsys media_session | grep -E "state=|description=" | head -5; }
sel(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | python3 -c "
import sys,re
x=sys.stdin.read()
ns=re.findall(r'<node [^>]*>',x)
rows=[]
for n in ns:
    b=re.search(r'bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',n); t=re.search(r' text=\"([^\"]*)\"',n).group(1)
    c=re.search(r'checked=\"(\w+)\"',n).group(1)
    rows.append((c,t,int(b.group(2))))
s=[r for r in rows if r[0]=='true']
if not s: print('NONE'); sys.exit()
y=s[0][2]
print(next(t for c,t,yy in rows if yy==y and t))
"; }
go(){ # go to row with text $1 (down only after going to top)
  for i in 1 2 3 4 5 6; do up; done
  for i in $(seq 1 30); do s=$(sel); [ "$s" = "$1" ] && return 0; down; done; echo "notfound $1"; }
