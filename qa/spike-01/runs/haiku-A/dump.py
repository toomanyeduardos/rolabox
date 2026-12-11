import subprocess, xml.etree.ElementTree as ET, re, sys
ADB = "/Users/eduardo/Library/Android/sdk/platform-tools/adb"
subprocess.run([ADB, "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
xml = subprocess.run([ADB, "shell", "cat", "/sdcard/ui.xml"], capture_output=True, text=True).stdout
root = ET.fromstring(xml[xml.index("<?xml") if "<?xml" in xml else 0:])
for n in root.iter("node"):
    t = n.get("text", ""); c = n.get("checked") == "true"; cd = n.get("content-desc", "")
    if t or cd or c:
        print(("[CHECKED] " if c else "") + repr(t) + (" desc=" + repr(cd) if cd else "") + " " + n.get("bounds", "") + " " + n.get("package", ""))
