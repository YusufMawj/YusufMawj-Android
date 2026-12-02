import sys
P = "app/build.gradle"
s = open(P, encoding="utf-8").read()
if s.count("versionCode 28") != 1 or s.count("versionName '0.20.0'") != 1:
    print("PATCHFAIL anchors", s.count("versionCode 28"), s.count("versionName '0.20.0'")); sys.exit(1)
s = s.replace("versionCode 28", "versionCode 29").replace("versionName '0.20.0'", "versionName '0.21.0'")
open(P, "w", encoding="utf-8").write(s)
print("version bumped to 0.21.0 / 29")
