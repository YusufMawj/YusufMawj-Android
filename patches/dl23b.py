import sys
M = "app/src/main/java/com/yusufmawj/app/MainActivity.java"
s = open(M, encoding="utf-8").read()
old = '''        status.setText(recs.isEmpty() && activeCount == 0
                ? "No downloads yet. / \\u0644\\u0627 \\u062A\\u0648\\u062C\\u062F \\u062A\\u0646\\u0632\\u064A\\u0644\\u0627\\u062A \\u0628\\u0639\\u062F."'''
new = '''        status.setText(recs.isEmpty() && activeCount == 0
                ? "No downloads yet."'''
if s.count(old) != 1: print("PATCHFAIL status"); sys.exit(1)
s = s.replace(old, new)
old2 = 'subLabels.add("No downloads yet. / \\u0644\\u0627'
if s.count(old2) != 1: print("PATCHFAIL label"); sys.exit(1)
s = s.replace(old2, 'subLabels.add("\\u0644\\u0627 \\u062A\\u0648\\u062C\\u062F \\u062A\\u0646\\u0632\\u064A\\u0644\\u0627\\u062A \\u0628\\u0639\\u062F / No downloads yet. \\u0644\\u0627', 1) if False else s
# simpler: replace label literal wholesale
i = s.index('subLabels.add("No downloads yet. / ')
j = s.index(');', i)
s = s[:i] + 'subLabels.add("\\u0644\\u0627 \\u062A\\u0648\\u062C\\u062F \\u062A\\u0646\\u0632\\u064A\\u0644\\u0627\\u062A \\u0628\\u0639\\u062F  /  No downloads (list is empty)"' + s[j:]
open(M, "w", encoding="utf-8").write(s)
print("dl23b applied")
