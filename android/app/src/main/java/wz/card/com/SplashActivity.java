package wz.card.com;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * 冷启动画面：纯黑底 + 居中的五中校徽。
 * 时序：淡入 520ms → 停留 620ms → 淡出 300ms 后进主菜单；点屏幕可立即跳过。
 * 只有冷启动走这里，从对局退回来是直接回 MainActivity，不会再闪一次。
 */
public class SplashActivity extends Activity {

    private static final long FADE_IN = 520L;
    private static final long HOLD = 620L;
    private static final long FADE_OUT = 300L;

    private final Handler handler = new Handler();
    private ImageView badge;
    private View root;
    private boolean leaving;

    private final Runnable leave = new Runnable() {
        @Override public void run() { go(); }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 启动页跟随和主菜单同一套方向设置，避免主菜单起来时再转一次
        MainActivity.applyOrientation(this);
        Fullscreen.apply(this);

        FrameLayout box = new FrameLayout(this);
        root = box;
        box.setBackgroundColor(Color.BLACK);

        badge = new ImageView(this);
        badge.setImageResource(R.drawable.wz_badge);
        badge.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int d = (int) (getResources().getDisplayMetrics().heightPixels * 0.26f);
        d = Math.max(d, dp(180));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(d, d);
        lp.gravity = Gravity.CENTER;
        box.addView(badge, lp);

        setContentView(box);

        // 淡入 + 轻微放大
        badge.setAlpha(0f);
        badge.setScaleX(0.93f);
        badge.setScaleY(0.93f);
        badge.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(FADE_IN)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .start();

        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { go(); }
        });

        handler.postDelayed(leave, FADE_IN + HOLD);
    }

    /** 淡出校徽 → 切主菜单（两边同时淡） */
    private void go() {
        if (leaving) return;
        leaving = true;
        handler.removeCallbacks(leave);
        badge.animate().alpha(0f).scaleX(1.03f).scaleY(1.03f)
                .setDuration(FADE_OUT).start();
        // withEndAction 是 API 16 才有的方法，4.0/4.0.3 调不到会闪退；
        // 改用 postDelayed 延迟淡出时长后切屏，老系统也兼容。
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                // 本机还没有真账号 → 先走注册/登录引导；老用户直接进主菜单
                Class<?> next = AccountManager.needWelcome(SplashActivity.this)
                        ? WelcomeActivity.class : MainActivity.class;
                startActivity(new Intent(SplashActivity.this, next));
                overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                finish();
            }
        }, FADE_OUT);
    }

    @Override
    public void onBackPressed() {
        go();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
