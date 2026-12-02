import sys
P = "app/build.gradle"
s = open(P, encoding="utf-8").read()
if s.count("versionCode 29") != 1 or s.count("versionName '0.21.0'") != 1:
    print("PATCHFAIL anchors", s.count("versionCode 29"), s.count("versionName '0.21.0'")); sys.exit(1)
s = s.replace("versionCode 29", "versionCode 30").replace("versionName '0.21.0'", "versionName '0.21.1'")
open(P, "w", encoding="utf-8").write(s)
print("version bumped to 0.21.1 / 30")
