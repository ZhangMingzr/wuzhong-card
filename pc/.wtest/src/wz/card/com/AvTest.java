package wz.card.com;

import java.io.File;

public class AvTest {
    public static void main(String[] a) throws Exception {
        AccSync.Res r = AccSync.importZip(new File(a[0]), null);
        System.out.println("导入 ok=" + r.ok + " " + r.newId);
        System.out.println("消息 " + r.message.replace("\n", " | "));
        java.awt.image.BufferedImage av = Store.avatarImage();
        System.out.println("头像图 " + (av == null ? "没有" : av.getWidth() + "x" + av.getHeight()));
        System.out.println("表情 " + Store.pref("wz_avatar", "-"));
        System.out.println("昵称 " + Store.pref("wz_name", "-") + " 币 " + Store.coins());
        if (a.length > 1) {
            File z = new File(a[1]);
            AccSync.exportPlain(z);
            System.out.println("导出到 " + z.length() + " 字节");
        }
    }
}
