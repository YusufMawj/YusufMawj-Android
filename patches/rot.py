p='app/src/androidTest/java/com/yusufmawj/app/ChannelProfileUiTest.java'
s=open(p).read()
a='d.hasObject(By.text("Unsubscribe")) || d.hasObject(By.textContains("Local follow"))'
b='d.hasObject(By.textContains("Channel /")) || d.hasObject(By.text("Unsubscribe"))'
assert a in s
open(p,'w').write(s.replace(a,b))
print("ROT OK")
