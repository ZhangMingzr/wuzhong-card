package wz.card.com;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertNotNull;

/**
 * 护栏：src/main 下每个继承 Activity 的类，必须在 AndroidManifest.xml 里声明。
 * 漏声明在 Robolectric 里 buildActivity 照样能跑，真机 startActivity 直接
 * ActivityNotFoundException 闪退，所以单独守一道。
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ActivityManifestTest {

    static File srcDir() {
        File f = new File("src/main/java/wz/card/com");
        if (f.isDirectory()) return f;
        return new File("android/app/src/main/java/wz/card/com");
    }

    @Test
    public void everyActivityDeclared() throws Exception {
        File dir = srcDir();
        assertNotNull("找不到源码目录: " + dir.getAbsolutePath(), dir.listFiles());
        List<String> acts = new ArrayList<>();
        for (File f : dir.listFiles()) {
            String n = f.getName();
            if (!n.endsWith("Activity.java")) continue;
            acts.add("wz.card.com." + n.substring(0, n.length() - 5));
        }
        assertNotNull(acts);
        Context c = RuntimeEnvironment.getApplication();
        List<String> missing = new ArrayList<>();
        for (String cn : acts) {
            ComponentName comp = new ComponentName(c, cn);
            try {
                c.getPackageManager().getActivityInfo(comp, 0);
            } catch (Exception e) {
                missing.add(cn);
            }
        }
        System.out.println("ACTIVITIES=" + acts.size() + " MISSING=" + missing);
        org.junit.Assert.assertTrue("这些 Activity 没在 AndroidManifest.xml 声明: " + missing,
                missing.isEmpty());
    }
}
