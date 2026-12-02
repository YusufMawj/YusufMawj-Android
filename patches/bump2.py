import sys
def sub(p, old, new):
    s = open(p, encoding="utf-8").read()
    if s.count(old) != 1:
        print("PATCHFAIL", p, old); sys.exit(1)
    open(p, "w", encoding="utf-8").write(s.replace(old, new))
sub("app/build.gradle", "versionCode 26", "versionCode 27")
sub("app/build.gradle", "versionName '0.18.0'", "versionName '0.19.0'")
sub("app/src/main/java/com/yusufmawj/app/MainActivity.java", '"YusufMawj 0.18.0\\n\\n"', '"YusufMawj 0.19.0\\n\\n"')
open("fastlane/metadata/android/en-US/changelogs/27.txt", "w").write("Channel profile: tap a channel name in Search, Feed, Subscriptions or the player to open its page with banner, avatar, subscribers, description and newest videos, with Subscribe / Unsubscribe.\n")
print("BUMPED")
