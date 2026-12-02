import sys
def sub(p, old, new, cnt=1):
    s = open(p, encoding="utf-8").read()
    if s.count(old) != cnt:
        print("PATCHFAIL", p, old[:60], s.count(old)); sys.exit(1)
    open(p, "w", encoding="utf-8").write(s.replace(old, new))
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
sub("app/src/main/AndroidManifest.xml", 'android:usesCleartextTraffic="false"', 'android:usesCleartextTraffic="true"')
sub(M, '"Trending gaming", "Live", "Settings"};', '"Trending gaming", "Live", "Radio", "Settings"};')
sub(M, '                case 6: loadKiosk("live", "Live"); break;\n                default: showSettings();',
'''                case 6: loadKiosk("live", "Live"); break;
                case 7: showRadio(); break;
                default: showSettings();''')
sub(M, "    private void showMore() {", '''    private void showRadio() {
        new RadioScreen(this, prefs, new RadioScreen.Host() {
            @Override
            public String cc() {
                return contentCountry();
            }

            @Override
            public void pickCountry(Runnable after) {
                showCountryPicker(after);
            }
        }).show();
    }

    private void showMore() {''')
print("RADIO OK")
