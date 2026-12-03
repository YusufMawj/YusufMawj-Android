import sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()
a = 'tbFeed.setText("Feed");'
if s.count(a) != 1: print("PATCHFAIL tbFeed"); sys.exit(1)
s = s.replace(a, 'tbFeed.setText("Feed list");')
open(M, "w", encoding="utf-8").write(s)
G = "app/build.gradle"
g = open(G, encoding="utf-8").read()
if g.count("versionCode 33") != 1 or g.count("'0.24.0'") != 1: print("PATCHFAIL gradle"); sys.exit(1)
g = g.replace("versionCode 33", "versionCode 34").replace("'0.24.0'", "'0.24.1'")
open(G, "w", encoding="utf-8").write(g)
open("VERSION", "w").write("0.24.1\n")
print("dl24b applied")
