import sys
P = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(P, encoding="utf-8").read()
a = 'String t = "YusufMawj 0.20.0\\n\\n"'
if s.count(a) != 1:
    print("PATCHFAIL anchor", s.count(a)); sys.exit(1)
b = ('String vn = "";\n        try { vn = " " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }\n'
     '        String t = "YusufMawj" + vn + "\\n\\n"')
s = s.replace(a, b)
open(P, "w", encoding="utf-8").write(s)
print("about version now read from package")
