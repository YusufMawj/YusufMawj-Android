import os, sys
def sub(p, old, new):
    s = open(p, encoding="utf-8").read()
    if s.count(old) != 1:
        print("PATCHFAIL", p, old[:60], s.count(old)); sys.exit(1)
    open(p, "w", encoding="utf-8").write(s.replace(old, new))
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
sub("app/src/main/AndroidManifest.xml", 'android:usesCleartextTraffic="true"', 'android:usesCleartextTraffic="false"')
sub(M, '"Trending gaming", "Live", "Radio", "Settings"};', '"Trending gaming", "Live", "Settings"};')
sub(M, '                case 7: showRadio(); break;\n', '')
s = open(M, encoding="utf-8").read()
a = s.index("    private void showRadio() {")
b = s.index("    private void showMore() {")
open(M, "w", encoding="utf-8").write(s[:a] + s[b:])
for f in ("app/src/main/java/com/yusufmawj/app/RadioScreen.java", "app/src/androidTest/java/com/yusufmawj/app/RadioUiTest.java"):
    os.remove(f)
print("UNRADIO OK")
