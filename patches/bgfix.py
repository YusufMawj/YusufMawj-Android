import sys
P = "app/build.gradle"
s = open(P, encoding="utf-8").read()
a = "    implementation 'androidx.media3:media3-session:1.3.1'\n"
if s.count(a) != 1 or "androidx.media:media:" in s:
    print("PATCHFAIL anchor", s.count(a)); sys.exit(1)
s = s.replace(a, a + "    implementation 'androidx.media:media:1.7.0'\n")
open(P, "w", encoding="utf-8").write(s)
print("added androidx.media:media for MediaSessionCompat token")
