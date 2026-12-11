A=~/Library/Android/sdk/platform-tools/adb
P=com.eduardoflores.rolabox
down(){ $A shell input swipe 491 1444 636 1457 400; sleep 0.5; }
up(){ $A shell input swipe 636 1457 491 1444 400; sleep 0.5; }
ctr(){ $A shell input tap 540 1720; sleep 1; }
menu(){ $A shell input tap 540 1450; sleep 1; }
dump(){ $A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $A exec-out cat /sdcard/u.xml | python3 -c "
import sys,re
x=sys.stdin.read()
for m in re.finditer(r'<node [^>]*>',x):
    n=m.group(0)
    t=re.search(r' text=\"([^\"]*)\"',n).group(1); c=re.search(r'checked=\"(\w+)\"',n); b=re.search(r'bounds=\"([^\"]*)\"',n).group(1); cd=re.search(r'content-desc=\"([^\"]*)\"',n).group(1)
    if t or cd: print(('*' if c and c.group(1)=='true' else ' '),t,'|',cd,b)
"; }
fresh(){ $A shell pm clear $P; $A shell am start -n $P/.MainActivity >/dev/null; sleep 3; }
