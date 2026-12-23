package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.FileOutputStream;

/**
 * 主菜单：开始对战、设置。
 */
public class MainActivity extends Activity {

    public static final String PREFS = "wz_prefs";
    public static final String KEY_NAME = "wz_name";
    public static final String KEY_NUM = "wz_num";
    public static final String KEY_MODE = "wz_mode";
    private Button marketBtn;

    @Override
    protected void onResume() {
        super.onResume();
        if (marketBtn != null) {
            marketBtn.setText("市场 · 五中币 " + Store.coins(this));
        }
        if (modeBtn != null) {
            modeBtn.setText("玩法模式：" + modeName());
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        applyOrientation();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xFF0F0F1A);
        int pad = dp(24);
        root.setPadding(pad, pad, pad, pad);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        int iconSize = dp(96);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(iconSize, iconSize);
        ilp.bottomMargin = dp(16);
        root.addView(icon, ilp);

        TextView title = new TextView(this);
        title.setText("五中装备牌");
        title.setTextColor(0xFFE94560);
        title.setTextSize(28);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.bottomMargin = dp(40);
        root.addView(title, tlp);

        Button start = makeButton("开始对战");
        start.setBackgroundColor(0xFFE94560);
        start.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openTrainMode = false; showNumPick(); }
        });
        root.addView(start, btnParams());

        Button online = makeButton("联机对战");
        online.setBackgroundColor(0xFF9B59B6);
        online.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Toast.makeText(MainActivity.this, "局域网对战开发中，敬请期待", Toast.LENGTH_LONG).show();
            }
        });
        root.addView(online, btnParams());

        Button train = makeButton("训练场");
        train.setBackgroundColor(0xFFE67E22);
        train.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openTrainMode = true; showNumPick(); }
        });
        root.addView(train, btnParams());

        Button market = makeButton("市场 · 五中币 " + Store.coins(this));
        marketBtn = market;
        market.setBackgroundColor(0xFFD4A017);
        market.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new android.content.Intent(MainActivity.this, MarketActivity.class));
            }
        });
        root.addView(market, btnParams());

        Button mode = makeButton("玩法模式：" + modeName());
        modeBtn = mode;
        mode.setBackgroundColor(0xFF2E86C1);
        mode.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new android.content.Intent(MainActivity.this, ModeActivity.class));
            }
        });
        root.addView(mode, btnParams());

        Button settings = makeButton("设置");
        settings.setBackgroundColor(0xFF444466);
        settings.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showSettings(); }
        });
        root.addView(settings, btnParams());

        TextView ver = new TextView(this);
        ver.setText("1.8");
        ver.setTextColor(0xFF888899);
        ver.setTextSize(12);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = dp(40);
        ver.setGravity( Gravity.LEFT);
        root.addView(ver, vlp);

        TextView tag = new TextView(this);
        tag.setText("正式版");
        tag.setTextColor(0xFF888899);
        tag.setTextSize(12);
        tag.setGravity(Gravity.RIGHT);
        root.addView(tag, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    private boolean openTrainMode = false;

    private Button modeBtn;

    /** 玩法模式：0=经典，1=极寒 */
    static int modeOf(android.content.Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_MODE, 0);
    }

    private String modeName() {
        return modeOf(this) == 1 ? "极寒" : "经典";
    }

    private void showModePick() {
        final String[] items = { "经典模式（原版规则）", "极寒模式（冻手/雪球/雪人）" };
        new AlertDialog.Builder(this)
            .setTitle("玩法模式")
            .setItems(items, new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface dialog, int which) {
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(KEY_MODE, which).apply();
                    if (modeBtn != null) modeBtn.setText("玩法模式：" + modeName());
                    Toast.makeText(MainActivity.this,
                            which == 1 ? "已切换极寒模式" : "已切换经典模式", Toast.LENGTH_SHORT).show();
                }
            })
            .show();
    }

    private void showNumPick() {
        final String[] items = {"2 人对战", "3 人对战", "4 人对战"};
        final int[] nums = {2, 3, 4};
        new AlertDialog.Builder(this)
            .setTitle("选择对战人数")
            .setItems(items, new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface dialog, int which) {
                    getSharedPreferences(PREFS, MODE_PRIVATE)
                        .edit().putInt(KEY_NUM, nums[which]).apply();
                    Intent it = new Intent(MainActivity.this, GameActivity.class);
                    it.putExtra("num", nums[which]);
                    it.putExtra("open_train", openTrainMode);
                    it.putExtra("fresh", true);
                    startActivity(it);
                }
            })
            .show();
    }

    private void showSettings() {
        final SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(16));

        TextView nameLab = new TextView(this);
        nameLab.setText("名字：");
        nameLab.setTextColor(0xFFCCCCDD);
        root.addView(nameLab);

        final EditText input = new EditText(this);
        input.setHint("输入你的名字");
        input.setText(sp.getString(KEY_NAME, ""));
        root.addView(input);

        TextView avLab = new TextView(this);
        avLab.setText("\n选头像：");
        avLab.setTextColor(0xFFCCCCDD);
        root.addView(avLab);

        final String[] emojis = {"😀","😎","🤖","👻","🐱","🐼","🦊","🐸","🦁","🐲","👽","🎃"};
        final String curAvatar = sp.getString("wz_avatar", "😀");
        final LinearLayout avRow = new LinearLayout(this);
        avRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] avViews = new TextView[emojis.length];
        for (int i = 0; i < emojis.length; i++) {
            final TextView tv = new TextView(this);
            tv.setText(emojis[i]);
            tv.setTextSize(20);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(8), dp(6), dp(8), dp(6));
            tv.setBackgroundColor(emojis[i].equals(curAvatar) ? 0xFFE94560 : 0xFF222233);
            final int fi = i;
            tv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    sp.edit().putString("wz_avatar", emojis[fi]).apply();
                    for (int k = 0; k < emojis.length; k++)
                        avViews[k].setBackgroundColor(k == fi ? 0xFFE94560 : 0xFF222233);
                }
            });
            avViews[i] = tv;
            avRow.addView(tv);
        }
        root.addView(avRow);

        Button pickImg = new Button(this);
        pickImg.setText("从相册选头像");
        pickImg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    Intent i = new Intent(Intent.ACTION_PICK);
                    i.setType("image/*");
                    startActivityForResult(i, 200);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "打不开相册", Toast.LENGTH_SHORT).show();
                }
            }
        });
        root.addView(pickImg);

        final boolean musicOn = !"off".equals(sp.getString("wz_music", "on"));
        final boolean sfxOn = !"off".equals(sp.getString("wz_sound", "on"));
        final Button musicBtn = new Button(this);
        musicBtn.setText("背景音乐：" + (musicOn ? "开" : "关"));
        musicBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean now = !musicBtn.getText().toString().contains("开");
                musicBtn.setText("背景音乐：" + (now ? "开" : "关"));
                sp.edit().putString("wz_music", now ? "on" : "off").apply();
            }
        });
        root.addView(musicBtn);
        final Button sfxBtn = new Button(this);
        sfxBtn.setText("音效：" + (sfxOn ? "开" : "关"));
        sfxBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean now = !sfxBtn.getText().toString().contains("开");
                sfxBtn.setText("音效：" + (now ? "开" : "关"));
                sp.edit().putString("wz_sound", now ? "on" : "off").apply();
            }
        });
        root.addView(sfxBtn);

        final boolean curPortrait = "portrait".equals(sp.getString("wz_orientation", "landscape"));
        final Button oriBtn = new Button(this);
        oriBtn.setText("屏幕方向：" + (curPortrait ? "竖屏" : "横屏"));
        oriBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean nowPortrait = !curPortrait;
                oriBtn.setText("屏幕方向：" + (nowPortrait ? "竖屏" : "横屏"));
                sp.edit().putString("wz_orientation", nowPortrait ? "portrait" : "landscape").apply();
                applyOrientation();
                Toast.makeText(MainActivity.this, "已切换，重新进入对局生效", Toast.LENGTH_SHORT).show();
            }
        });
        root.addView(oriBtn);

        // 外接键盘模式开关
        final boolean kbOn = sp.getBoolean("wz_keyboard", false);
        final Button kbBtn = new Button(this);
        kbBtn.setText("外接键盘模式：" + (kbOn ? "开" : "关"));
        kbBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean now = !kbBtn.getText().toString().contains("开");
                kbBtn.setText("外接键盘模式：" + (now ? "开" : "关"));
                sp.edit().putBoolean("wz_keyboard", now).apply();
            }
        });
        root.addView(kbBtn);

        // 按键说明
        android.widget.TextView help = new android.widget.TextView(this);
        help.setTextSize(12);
        help.setTextColor(0xFF666666);
        help.setText("按键说明（开启键盘模式后）：\n"
            + "数字键 1~9  选对应位置手牌\n"
            + "空格/Enter  确认出牌 / 出选中防御牌\n"
            + "ESC         取消 / 不防 / 不出\n"
            + "← →         左右选手牌\n"
            + "↑ ↓         切换目标\n"
            + "R           重新开始\n"
            + "T           训练场\n"
            + "W           仓库取牌\n"
            + "P           暂停");
        root.addView(help);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(root);
        new AlertDialog.Builder(this)
            .setTitle("设置")
            .setView(sv)
            .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface dialog, int which) {
                    String n = input.getText().toString().trim();
                    sp.edit().putString(KEY_NAME, n).apply();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 200 && res == RESULT_OK && data != null && data.getData() != null) {
            try {
                Uri uri = data.getData();
                InputStream is = getContentResolver().openInputStream(uri);
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (is != null) is.close();
                // 压缩到96x96以内
                bmp = scaleBitmap(bmp, 96);
                FileOutputStream fos = openFileOutput("wz_avatar.png", MODE_PRIVATE);
                bmp.compress(Bitmap.CompressFormat.PNG, 90, fos);
                fos.flush(); fos.close();
                getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("wz_avatar_img", true).apply();
                Toast.makeText(this, "头像已保存", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "图片读取失败", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private Bitmap scaleBitmap(Bitmap src, int maxDim) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= maxDim && h <= maxDim) return src;
        float scale = (float) maxDim / Math.max(w, h);
        return Bitmap.createScaledBitmap(src, (int)(w*scale), (int)(h*scale), true);
    }

    public static void applyOrientation(Activity act) {
        SharedPreferences sp = act.getSharedPreferences(PREFS, MODE_PRIVATE);
        boolean portrait = "portrait".equals(sp.getString("wz_orientation", "landscape"));
        act.setRequestedOrientation(portrait
                ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
    }

    private void applyOrientation() { applyOrientation(this); }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        return b;
    }

    private LinearLayout.LayoutParams btnParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        lp.bottomMargin = dp(16);
        return lp;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
