import sys
def sub(p, old, new):
    s = open(p, encoding="utf-8").read()
    if s.count(old) != 1:
        print("PATCHFAIL", p, old); sys.exit(1)
    open(p, "w", encoding="utf-8").write(s.replace(old, new))
sub("app/build.gradle", "versionCode 25", "versionCode 26")
sub("app/build.gradle", "versionName '0.17.0'", "versionName '0.18.0'")
sub("app/src/main/java/com/yusufmawj/app/MainActivity.java", '"YusufMawj 0.17.0\\n\\n"', '"YusufMawj 0.18.0\\n\\n"')
open("fastlane/metadata/android/en-US/changelogs/26.txt", "w").write("Fixed Trending and Music trends showing 0 videos. Clear Loading, Offline and Error states with a Retry button. Trending and Music fall back to a labelled search because YouTube removed those lists.\n")
print("BUMPED")
