package wz.card.com;

import java.io.File;

public class ImpAcc {
    public static void main(String[] a) throws Exception {
        AccSync.Res r = AccSync.importZip(new File(a[0]), null);
        System.out.println("ok=" + r.ok + " 新账号=" + r.newId + " 新建=" + r.created);
        System.out.println(r.message);
        System.exit(0);
    }
}
