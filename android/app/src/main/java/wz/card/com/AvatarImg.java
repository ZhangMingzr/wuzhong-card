package wz.card.com;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 本地相册头像的压缩编码/解码：联机开局时把小图带给别人，避免传输整张原图。
 */
public final class AvatarImg {

    private AvatarImg() {}

    /** 读取本地 wz_avatar.png，压成 56×56 JPEG 后转 base64；没有图片或失败返回空串。 */
    public static String encodeLocal(Context ctx) {
        try {
            if (!AccountManager.prefs(ctx, MainActivity.PREFS).getBoolean("wz_avatar_img", false)) return "";
            File f = AccountManager.avatarFile(ctx);
            if (f == null || !f.exists()) return "";
            Bitmap src = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (src == null) return "";
            Bitmap small = Bitmap.createScaledBitmap(src, 56, 56, true);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            small.compress(Bitmap.CompressFormat.JPEG, 60, out);
            byte[] bytes = out.toByteArray();
            if (small != src) small.recycle();
            src.recycle();
            return Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Throwable e) {
            return "";
        }
    }

    /** 把 base64 解成位图；失败返回 null。 */
    public static Bitmap decode(String b64) {
        try {
            if (b64 == null || b64.isEmpty()) return null;
            byte[] bytes = Base64.decode(b64, Base64.NO_WRAP);
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        } catch (Throwable e) {
            return null;
        }
    }

    // ===== 训练场：给 AI 从相册换头像 =====

    /** 某个 AI 名字对应的头像文件名（不存在返回 null） */
    public static String aiPhotoName(Context ctx, String aiName) {
        if (aiName == null || aiName.isEmpty()) return null;
        String n = AccountManager.prefs(ctx, MainActivity.PREFS).getString(aiPhotoKey(aiName), null);
        if (n == null || n.isEmpty()) return null;
        return n;
    }

    /** 记下某个 AI 用了哪张头像（按名字存，下次同名 AI 还用它） */
    public static void rememberAiPhoto(Context ctx, String aiName, String fileName) {
        if (aiName == null || aiName.isEmpty()) return;
        android.content.SharedPreferences.Editor e =
                AccountManager.prefs(ctx, MainActivity.PREFS).edit();
        if (fileName == null) e.remove(aiPhotoKey(aiName));
        else e.putString(aiPhotoKey(aiName), fileName);
        e.apply();
    }

    private static String aiPhotoKey(String aiName) { return "wz_ai_avatar_" + aiName; }

    /** 按文件名取 filesDir 里的头像位图；没有返回 null */
    public static Bitmap loadAiPhoto(Context ctx, String fileName) {
        try {
            if (fileName == null || fileName.isEmpty()) return null;
            File f = new File(ctx.getFilesDir(), fileName);
            if (!f.exists()) return null;
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Throwable e) {
            return null;
        }
    }

    /** 把相册选来的图压到 96×96 存进 filesDir，返回文件名；失败返回 null */
    public static String saveAiPhoto(Context ctx, String aiName, InputStream in) {
        try {
            Bitmap src = BitmapFactory.decodeStream(in);
            if (src == null) return null;
            int w = src.getWidth(), h = src.getHeight();
            int max = 96;
            Bitmap small = src;
            if (w > max || h > max) {
                float sc = (float) max / Math.max(w, h);
                small = Bitmap.createScaledBitmap(src, (int) (w * sc), (int) (h * sc), true);
            }
            String fileName = "tz_avatar_" + Math.abs((aiName == null ? "ai" : aiName).hashCode()) + ".png";
            FileOutputStream fos = new FileOutputStream(new File(ctx.getFilesDir(), fileName));
            small.compress(Bitmap.CompressFormat.PNG, 92, fos);
            fos.flush();
            fos.close();
            if (small != src) small.recycle();
            src.recycle();
            return fileName;
        } catch (Throwable e) {
            return null;
        }
    }
}
