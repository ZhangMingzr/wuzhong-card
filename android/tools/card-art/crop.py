from PIL import Image
import os

ATT="/home/user/.doubao/agent_mode/workspace/.sessions/38449319190660098/attachments"
OUT="wuzhong-native/app/src/main/res/drawable"

# 每张条带从左到右对应的新牌 id
sheets = [
    ("attachment_1795196018_0", ["jiandao","dianzixiangpi","baimianleishan","zhuojiaozhanfu"]),
    ("attachment_1795196018_1", ["jita","shiyangdefengshan","haoshuangpichi","xiaofengshan"]),
    ("attachment_1795196018_2", ["xuekuai","huidianrenbi","bingliuzi","cilei"]),
    ("attachment_1795196018_3", ["shiyongxiaosuda","qianglijiaobang","gaojichizi","zubizhachongcong"]),
    ("attachment_1795196018_4", ["xiaoyangtang","dayangtang","datongbinghongcha","dalianqishuizha"]),
]

RATIO=160/241
for fname, ids in sheets:
    im=Image.open(os.path.join(ATT,fname)).convert("RGB")
    W,H=im.size
    cw=W/4
    for i,cid in enumerate(ids):
        box=(int(i*cw),0,int((i+1)*cw),H)
        col=im.crop(box)
        cw2,ch2=col.size
        tw=int(ch2*RATIO)
        if tw<cw2:
            x0=(cw2-tw)//2
            col=col.crop((x0,0,x0+tw,ch2))
        col=col.resize((160,241), Image.LANCZOS)
        col.save(os.path.join(OUT,cid+".webp"), "WEBP", quality=82)
        print("saved", cid)
