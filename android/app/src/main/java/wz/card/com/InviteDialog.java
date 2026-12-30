package wz.card.com;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 好友邀请弹窗（两端口径一致：好友喊你一起打牌，[进他的房]/[先不去]） */
public class InviteDialog {

    private static long lastAt = 0;
    private static String lastCode = "";

    /** 同一个房间 6 秒内只弹一次，防止多个页面重复弹 */
    public static boolean show(final Activity a, String fromName, final String code, int mode,
                               final Runnable onAccept) {
        if (a == null || a.isFinishing()) return false;
        long now = System.currentTimeMillis();
        if (code != null && code.equals(lastCode) && now - lastAt < 6000L) return false;
        lastCode = code;
        lastAt = now;

        final Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(a, 22), dp(a, 20), dp(a, 22), dp(a, 16));
        card.setBackground(UiKit.grad(0xFF1B2636, 0xFF111A26, 16, 0x33A9C6E8, 1, a));

        TextView t = new TextView(a);
        t.setText("好友邀请");
        t.setTextColor(0xFFEAF2FF);
        t.setTextSize(18);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        card.addView(t);

        TextView sub = new TextView(a);
        sub.setText((fromName == null || fromName.length() == 0 ? "好友" : fromName)
                + " 喊你一起打牌\n房间号 " + code + "（" + modeLabel(mode) + "）");
        sub.setTextColor(0xFF9FB2C8);
        sub.setTextSize(13);
        sub.setPadding(0, dp(a, 8), 0, dp(a, 16));
        card.addView(sub);

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView no = btn(a, "先不去", 0x22FFFFFF, 0xFFCBD8E6);
        no.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(a, 42), 1);
        lp1.rightMargin = dp(a, 10);
        row.addView(no, lp1);

        TextView yes = btn(a, "进他的房", 0xFF2D7DF6, 0xFFFFFFFF);
        yes.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                d.dismiss();
                if (onAccept != null) onAccept.run();
            }
        });
        row.addView(yes, new LinearLayout.LayoutParams(0, dp(a, 42), 1));
        card.addView(row);

        d.setContentView(card);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0f);
            w.setLayout(dp(a, 330), LinearLayout.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
        }
        Fullscreen.applyDialog(a, d);
        try { d.show(); } catch (Throwable t2) { return false; }
        return true;
    }

    private static TextView btn(Context c, String text, int bg, int fg) {
        TextView v = new TextView(c);
        v.setText(text);
        v.setTextColor(fg);
        v.setTextSize(14);
        v.setGravity(Gravity.CENTER);
        v.setBackground(UiKit.round(bg, 11, 0x00000000, 0, c));
        return v;
    }

    public static String modeLabel(int m) {
        switch (m) {
            case 1: return "狂轰乱炸";
            case 2: return "排球场";
            case 3: return "河流战争";
            default: return "经典";
        }
    }

    private static int dp(Context c, float v) { return UiKit.dp(c, v); }
}
