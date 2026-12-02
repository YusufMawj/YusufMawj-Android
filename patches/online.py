import sys
p = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(p, encoding="utf-8").read()
old = '''        if (!online()) {
            status.setText("Offline: no internet connection. Check the connection and press Retry.");
            retryBtn.setVisibility(View.VISIBLE);
            return;
        }
        io.execute(() -> {
            try {
                List<StreamInfoItem> out = new ArrayList<>();'''
new = '''        io.execute(() -> {
            try {
                List<StreamInfoItem> out = new ArrayList<>();'''
if s.count(old) != 1:
    print("PATCHFAIL online"); sys.exit(1)
open(p, "w", encoding="utf-8").write(s.replace(old, new))
print("OK")
