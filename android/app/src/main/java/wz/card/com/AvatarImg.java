package wz.card.com;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.File;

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
}
