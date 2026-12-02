import sys
def sub(p, old, new):
    s = open(p, encoding="utf-8").read()
    if s.count(old) != 1:
        print("PATCHFAIL", p, old); sys.exit(1)
    open(p, "w", encoding="utf-8").write(s.replace(old, new))
sub("app/build.gradle", "versionCode 27", "versionCode 28")
sub("app/build.gradle", "versionName '0.19.0'", "versionName '0.20.0'")
sub("app/src/main/java/com/yusufmawj/app/MainActivity.java", '"YusufMawj 0.19.0\\n\\n"', '"YusufMawj 0.20.0\\n\\n"')
open("fastlane/metadata/android/en-US/changelogs/28.txt", "w").write("Trending by country: pick the country on the Live / Music / Gaming / Trending page (Arabic and English names), remembered between sessions. The page names the country; search-based lists are labelled as search, not official YouTube trending.\n")
print("BUMPED")
