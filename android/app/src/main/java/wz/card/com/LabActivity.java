package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 实验室：自定义模组（整合包）。
 *   整合包列表（开关启用/关闭、新建、导入、导出、删除）
 *   → 包内牌列表（新建牌、点开编辑）
 *   → 单张牌编辑（相册传贴图、名字、星级、类型、数值、效果、一局张数）
 */
public class LabActivity extends Activity {

    private static final int REQ_IMG = 1001;
    private static final int REQ_EXPORT = 1002;
    private static final int REQ_IMPORT = 1003;
    private static final int REQ_BG = 1004;
    private static final int REQ_SFX = 1005;

    private static final int VIEW_PACKS = 0;
    private static final int VIEW_PACK = 1;
    private static final int VIEW_CARD = 2;
    private static final int VIEW_RULES = 3;
    private static final int VIEW_ART = 4;
    private static final int VIEW_MODES = 5;
    private static final int VIEW_MODE_EDIT = 6;

    private int view = VIEW_PACKS;
    private LinearLayout content;
    private ScrollView scroll;

    private String curPackId = "";
    private String curCardId = "";
    private String pendingExportPack = "";
    /** 编辑中的草稿（点保存才写回整合包） */
    private Mods.Card draft;
    /** 编辑中的自定义模式 */
    private Mods.Mode draftMode;

    @Override
    protected void onResume() {
        super.onResume();
        MenuMusic.ensure(this);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Fullscreen.apply(this);
        MainActivity.applyOrientation(this);
        Mods.appCtx = getApplicationContext();
        NetManager.appCtx = getApplicationContext();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.BG);

        scroll = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(26));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        showPacks();
    }

    // ================= 整合包列表 =================
    private void showPacks() {
        view = VIEW_PACKS;
        curPackId = "";
        curCardId = "";
        content.removeAllViews();

        content.addView(header("实验室", "自定义模组 · 自己画的牌也能上桌", null));

        LinearLayout tip = card();
        tip.addView(label("一个「整合包」就是一套自己画的牌。开着开关，这些牌就会洗进对局牌堆；关了或者卸载，它们就从牌堆里退出去。", UiKit.DIM, 12));
        content.addView(tip);

        LinearLayout modeCard = card();
        LinearLayout modeHead = new LinearLayout(this);
        modeHead.setOrientation(LinearLayout.HORIZONTAL);
        modeHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView modeTitle = label("自定义玩法模式", UiKit.TEXT, 15);
        modeTitle.setTypeface(Typeface.DEFAULT_BOLD);
        modeHead.addView(modeTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Mods.Mode curMode = Mods.currentMode(this);
        modeHead.addView(label(curMode == null ? "还没建" : "当前：" + curMode.name, 0xFF9FD0F0, 11));

        modeCard.addView(modeHead);
        modeCard.addView(label("人数、血量、手牌上限、用哪套牌、每几回合掉血，全自己定；建好的每个模式单独一个开关，开了就在主菜单单独占一格。",
                UiKit.DIM, 12));
        Button openModes = pill("管理我的模式（" + Mods.modes(this).size() + "）", 0xFF7C4DFF, 0xFFFFFFFF);
        openModes.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showModes(); }
        });
        LinearLayout.LayoutParams omlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        omlp.topMargin = dp(8);
        modeCard.addView(openModes, omlp);
        content.addView(modeCard);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        Button add = pill("＋ 新建整合包", 0xFF7C4DFF, 0xFFFFFFFF);
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { askNewPack(); }
        });
        bar.addView(add);
        Button imp = pill("导入整合包", 0x22FFFFFF, UiKit.TEXT);
        imp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickImport(); }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.leftMargin = dp(10);
        bar.addView(imp, ilp);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(4);
        blp.bottomMargin = dp(10);
        content.addView(bar, blp);

        List<Mods.Pack> packs = Mods.packs(this);
        if (packs.isEmpty()) {
            LinearLayout e = card();
            e.addView(label("还没有整合包。点「新建整合包」开始画第一张牌。", UiKit.FAINT, 12));
            content.addView(e);
        }
        for (final Mods.Pack p : packs) {
            LinearLayout c = card();
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView nm = label(p.name, UiKit.TEXT, 16);
            nm.setTypeface(Typeface.DEFAULT_BOLD);
            head.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

            Switch sw = new Switch(this);
            sw.setChecked(p.enabled);
            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                public void onCheckedChanged(CompoundButton b, boolean on) {
                    p.enabled = on;
                    Mods.save(LabActivity.this);
                    Toast.makeText(LabActivity.this, on ? "「" + p.name + "」已加入对局" : "「" + p.name + "」已卸下",
                            Toast.LENGTH_SHORT).show();
                }
            });
            head.addView(sw);
            c.addView(head);

            String sub = p.cards.size() + " 张牌 · " + (p.enabled ? "已启用" : "已关闭");
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(2);
            c.addView(label(sub, p.enabled ? UiKit.GREEN : UiKit.FAINT, 11), slp);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            Button edit = pill("编辑牌", 0x337C4DFF, 0xFFCDBFFF);
            edit.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    curPackId = p.id;
                    showPack();
                }
            });
            row.addView(edit);

            Button exp = pill("导出", 0x22FFFFFF, UiKit.TEXT);
            exp.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { exportPack(p); }
            });
            row.addView(right(exp));

            Button ren = pill("重命名", 0x22FFFFFF, UiKit.TEXT);
            ren.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { askRenamePack(p); }
            });
            row.addView(right(ren));

            Button del = pill("删除", 0x33D94A4A, 0xFFFFB0B0);
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { askDeletePack(p); }
            });
            row.addView(right(del));

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(9);
            c.addView(row, rlp);

            content.addView(c);
        }
    }

    private void askNewPack() {
        final EditText et = input("例如：我的神奇牌");
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("给整合包起个名字")
                .setView(et)
                .setPositiveButton("创建", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String n = et.getText().toString().trim();
                        if (n.length() == 0) n = "我的整合包";
                        Mods.Pack p = Mods.newPack(LabActivity.this, n);
                        curPackId = p.id;
                        showPack();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        Fullscreen.applyDialog(this, d);
        d.show();
    }

    private void askRenamePack(final Mods.Pack p) {
        final EditText et = input(p.name);
        et.setText(p.name);
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("改整合包名字")
                .setView(et)
                .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        String n = et.getText().toString().trim();
                        if (n.length() > 0) p.name = n;
                        Mods.save(LabActivity.this);
                        showPacks();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        Fullscreen.applyDialog(this, d);
        d.show();
    }

    private void askDeletePack(final Mods.Pack p) {
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("删除整合包")
                .setMessage("「" + p.name + "」和里面 " + p.cards.size() + " 张牌都会删掉，牌面的图也一起清掉，删了找不回来。")
                .setPositiveButton("删除", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        Mods.deletePack(LabActivity.this, p);
                        showPacks();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        Fullscreen.applyDialog(this, d);
        d.show();
    }

    // ================= 包内牌列表 =================
    private void showPack() {
        view = VIEW_PACK;
        content.removeAllViews();
        final Mods.Pack p = Mods.byIdPack(this, curPackId);
        if (p == null) { showPacks(); return; }

        content.addView(header(p.name, p.cards.size() + " 张牌 · " + (p.enabled ? "已启用" : "已关闭，不进对局"),
                new Runnable() {
                    public void run() { showPacks(); }
                }));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        Button add = pill("＋ 新建一张牌", 0xFF7C4DFF, 0xFFFFFFFF);
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Mods.Card c = new Mods.Card();
                c.id = "mod_" + p.id + "_" + Long.toString(System.currentTimeMillis(), 36);
                c.name = "新牌";
                c.stars = 1;
                c.type = "attack";
                c.val = 1;
                c.copies = 2;
                c.text = "";
                draft = c;
                curCardId = c.id;
                showCard(true);
            }
        });
        bar.addView(add);

        Button exp = pill("导出这个整合包", 0x22FFFFFF, UiKit.TEXT);
        exp.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { exportPack(p); }
        });
        bar.addView(right(exp));

        LinearLayout bar2 = new LinearLayout(this);
        bar2.setOrientation(LinearLayout.HORIZONTAL);
        Button rules = pill("玩法规则", 0x22FFFFFF, UiKit.TEXT);
        rules.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showRules(p); }
        });
        bar2.addView(rules);
        Button art = pill("底图 / 音效", 0x22FFFFFF, UiKit.TEXT);
        art.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showArt(p); }
        });
        bar2.addView(right(art));
        LinearLayout.LayoutParams b2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        b2lp.bottomMargin = dp(8);
        content.addView(bar2, b2lp);

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.bottomMargin = dp(8);
        content.addView(bar, blp);

        if (p.cards.isEmpty()) {
            LinearLayout e = card();
            e.addView(label("这个整合包还是空的。点「＋ 新建一张牌」，贴上你画的牌面、填好名字和数值就能用。", UiKit.FAINT, 12));
            content.addView(e);
            return;
        }

        // 卡片网格：格子固定宽（约 120dp），按屏宽算一行几个，图按 3:4 不变形
        int screenDp = (int) (getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density);
        int cellW = 120;
        int gap = 8;
        int perRow = Math.max(2, (screenDp - 32) / (cellW + gap));
        LinearLayout rowBox = null;
        for (int i = 0; i < p.cards.size(); i++) {
            if (i % perRow == 0) {
                rowBox = new LinearLayout(this);
                rowBox.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(8);
                content.addView(rowBox, rlp);
            }
            final Mods.Card cd = p.cards.get(i);
            rowBox.addView(cardCell(p, cd, cellW), cellLp(cellW, gap));
        }
        return;
    }


    private LinearLayout.LayoutParams cellLp(int cellW, int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(cellW),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(gap);
        return lp;
    }

    private View cardCell(final Mods.Pack p, final Mods.Card cd, int cellW) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(6), dp(6), dp(6), dp(7));
        c.setBackground(UiKit.grad(0xFF18222F, 0xFF121A25, 10, 0x22A9C6E8, 1, this));

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(UiKit.round(0xFFFAF8F2, 6, 0x22334055, 1, this));
        iv.setPadding(dp(1), dp(1), dp(1), dp(1));
        Bitmap b = Mods.bitmap(this, cd.id);
        if (b != null) iv.setImageBitmap(b);
        else iv.setBackground(UiKit.round(0x22FFFFFF, 6, 0x44FFFFFF, 1, this));
        c.addView(iv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(cellW * 4 / 3)));

        TextView nm = label(cd.name, UiKit.TEXT, 12);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(5);
        c.addView(nm, nlp);

        String star = "";
        for (int i = 0; i < Math.max(1, Math.min(5, cd.stars)); i++) star += "★";
        c.addView(label(star + "  " + typeName(cd.type), UiKit.GOLD, 10));

        c.setClickable(true);
        c.setFocusable(true);
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                draft = copyOf(cd);
                curCardId = cd.id;
                showCard(false);
            }
        });
        return c;
    }

    private Mods.Card copyOf(Mods.Card c) {
        Mods.Card d = new Mods.Card();
        d.id = c.id; d.name = c.name; d.text = c.text; d.type = c.type; d.ele = c.ele;
        d.stars = c.stars; d.val = c.val; d.copies = c.copies;
        d.trueDmg = c.trueDmg; d.sweep = c.sweep; d.destroyHand = c.destroyHand;
        d.steal = c.steal; d.control = c.control; d.multiHit = c.multiHit; d.allOthers = c.allOthers;
        d.blockPhys = c.blockPhys; d.blockMagic = c.blockMagic; d.reflectVal = c.reflectVal; d.disarm = c.disarm;
        d.price = c.price;
        d.heal = c.heal; d.draw = c.draw; d.invincible = c.invincible; d.antiCtrl = c.antiCtrl; d.killOne = c.killOne;
        d.sweepCount = c.sweepCount; d.aoe = c.aoe; d.allInclusive = c.allInclusive; d.drawOnHit = c.drawOnHit;
        d.half = c.half; d.quarter = c.quarter; d.ctrlTurns = c.ctrlTurns;
        d.reflectMagicVal = c.reflectMagicVal; d.destroyOnDef = c.destroyOnDef; d.reflectAll = c.reflectAll;
        d.keepDef = c.keepDef; d.transferAll = c.transferAll; d.physBlockVal = c.physBlockVal; d.wolfExecute = c.wolfExecute;
        d.sleep = c.sleep; d.selfDodge = c.selfDodge; d.copySkill = c.copySkill; d.stealCard = c.stealCard;
        d.takeBack = c.takeBack; d.extraPlays = c.extraPlays; d.delayedGas = c.delayedGas;
        d.clearControl = c.clearControl; d.hpScramble = c.hpScramble; d.maxHpSet = c.maxHpSet; d.selfCtrl = c.selfCtrl;
        return d;
    }

    // ================= 编辑一张牌 =================
    private void showCard(final boolean isNew) {
        view = VIEW_CARD;
        content.removeAllViews();
        final Mods.Pack p = Mods.byIdPack(this, curPackId);
        if (p == null || draft == null) { showPacks(); return; }

        content.addView(header(isNew ? "新建一张牌" : "编辑牌", "贴图从相册选 · 数值效果自己定", new Runnable() {
            public void run() { draft = null; showPack(); }
        }));

        final FrameLayout picBox = new FrameLayout(this);
        picBox.setBackground(UiKit.round(0xFF0B131C, 12, 0x33A9C6E8, 1, this));
        final ImageView pic = new ImageView(this);
        pic.setScaleType(ImageView.ScaleType.FIT_CENTER);
        picBox.addView(pic, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(190)));
        Bitmap b = Mods.bitmap(this, draft.id);
        if (b != null) pic.setImageBitmap(b);
        TextView picTip = label(b != null ? "点这里换一张图" : "点这里从相册选牌面（竖版最好）", 0xFFCBD8E6, 12);
        picTip.setGravity(Gravity.CENTER);
        picTip.setBackground(UiKit.round(0x66000000, 8, 0, 0, this));
        FrameLayout.LayoutParams ptp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ptp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        ptp.bottomMargin = dp(8);
        picBox.addView(picTip, ptp);
        picBox.setClickable(true);
        picBox.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickImage(); }
        });
        content.addView(picBox);

        // 名字
        content.addView(fieldTitle("牌名"));
        final EditText name = input("比如：飞盘");
        name.setText(draft.name);
        content.addView(name);

        // 星级
        content.addView(fieldTitle("星级（0-5，显示在卡面角上；0 星在市场上是 0 元白送）"));
        final int[] stars = {Math.max(0, Math.min(5, draft.stars))};
        final LinearLayout starRow = new LinearLayout(this);
        starRow.setOrientation(LinearLayout.HORIZONTAL);
        final List<TextView> starViews = new ArrayList<TextView>();
        for (int i = 1; i <= 5; i++) {
            final int idx = i;
            TextView s = new TextView(this);
            s.setText("★");
            s.setTextSize(24);
            s.setGravity(Gravity.CENTER);
            s.setTextColor(idx <= stars[0] ? UiKit.GOLD : 0xFF3A4557);
            s.setPadding(dp(4), dp(2), dp(4), dp(2));
            s.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    stars[0] = idx;
                    for (int k = 0; k < starViews.size(); k++) {
                        starViews.get(k).setTextColor(k < idx ? UiKit.GOLD : 0xFF3A4557);
                    }
                }
            });
            starViews.add(s);
            starRow.addView(s, new LinearLayout.LayoutParams(dp(36), dp(36)));
        }
        TextView zeroStar = new TextView(this);
        zeroStar.setText("0★");
        zeroStar.setTextSize(12);
        zeroStar.setGravity(Gravity.CENTER);
        zeroStar.setTextColor(0xFF9FD0F0);
        zeroStar.setBackground(UiKit.round(0xFF1A2433, 8, 0x66A9C6E8, 1, this));
        zeroStar.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                stars[0] = 0;
                for (int k = 0; k < starViews.size(); k++) starViews.get(k).setTextColor(0xFF3A4557);
                Toast.makeText(LabActivity.this, "星级：0★（市场 0 元）", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams zlp = new LinearLayout.LayoutParams(dp(44), dp(32));
        zlp.leftMargin = dp(8);
        starRow.addView(zeroStar, zlp);
        content.addView(starRow);

        // 类型
        content.addView(fieldTitle("类型"));
        final String[] type = {draft.type};
        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        final Button[] typeBtns = new Button[3];
        String[] names = {"攻击牌", "防御牌", "功能牌"};
        String[] keys = {"attack", "def", "func"};
        for (int i = 0; i < 3; i++) {
            final String key = keys[i];
            final int idx = i;
            Button tb = pill(names[i], 0x22FFFFFF, UiKit.TEXT);
            tb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    type[0] = key;
                    for (int k = 0; k < typeBtns.length; k++)
                        paintPill(typeBtns[k], key.equals(keys[k]));
                    Toast.makeText(LabActivity.this, "类型：" + typeName(key), Toast.LENGTH_SHORT).show();
                }
            });
            typeBtns[i] = tb;
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            if (i < 2) tlp.rightMargin = dp(8);
            typeRow.addView(tb, tlp);
        }
        content.addView(typeRow, matchWide());

        // 数值 + 元素
        content.addView(fieldTitle("数值（攻击=伤害值 / 防御=格挡点）"));
        final EditText val = input("1");
        val.setText(String.valueOf(draft.val));
        val.setInputType(InputType.TYPE_CLASS_NUMBER);
        content.addView(val);

        content.addView(fieldTitle("伤害类型（物理/魔法会被对应防御挡住，真伤谁也挡不住）"));
        final String[] ele = {"true".equals(draft.ele) || draft.trueDmg ? "true" : draft.ele};
        LinearLayout eleRow = new LinearLayout(this);
        final Button[] eleBtns = new Button[3];
        String[] eleNames = {"物理", "魔法", "真伤"};
        final String[] eleKeys = {"phys", "magic", "true"};
        for (int i = 0; i < 3; i++) {
            final String key = eleKeys[i];
            final int idx = i;
            Button eb = pill(eleNames[i], 0x22FFFFFF, UiKit.TEXT);
            eb.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    ele[0] = key;
                    for (int k = 0; k < eleBtns.length; k++)
                        paintPill(eleBtns[k], key.equals(eleKeys[k]));
                    Toast.makeText(LabActivity.this,
                            "伤害类型：" + ("phys".equals(key) ? "物理" : "magic".equals(key) ? "魔法" : "真伤（无视防御）"),
                            Toast.LENGTH_SHORT).show();
                }
            });
            eleBtns[i] = eb;
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(0, dp(46), 1f);
            if (i < 2) elp.rightMargin = dp(8);
            eleRow.addView(eb, elp);
        }
        content.addView(eleRow, matchWide());

        // 效果勾选
        content.addView(fieldTitle("附加效果（可多选）"));
        final List<CheckBox> atkBoxes = new ArrayList<CheckBox>();
        final List<String> atkKeys = new ArrayList<String>();
        LinearLayout atkBox = new LinearLayout(this);
        atkBox.setOrientation(LinearLayout.VERTICAL);
        addCheck(atkBox, atkBoxes, atkKeys, "扫走对方一张手牌", "sweep", draft.sweep);
        addCheck(atkBox, atkBoxes, atkKeys, "命中后打碎对方一张手牌", "destroyHand", draft.destroyHand);
        addCheck(atkBox, atkBoxes, atkKeys, "命中后偷对方一张牌", "steal", draft.steal);
        addCheck(atkBox, atkBoxes, atkKeys, "命中后控制对方一回合", "control", draft.control);
        addCheck(atkBox, atkBoxes, atkKeys, "连打两次", "multiHit", draft.multiHit);
        addCheck(atkBox, atkBoxes, atkKeys, "对除自己外所有人造成伤害", "allOthers", draft.allOthers);
        content.addView(atkBox);

        final List<CheckBox> defBoxes = new ArrayList<CheckBox>();
        final List<String> defKeys = new ArrayList<String>();
        LinearLayout defBox = new LinearLayout(this);
        defBox.setOrientation(LinearLayout.VERTICAL);
        addCheck(defBox, defBoxes, defKeys, "完全免疫物理伤害", "blockPhys", draft.blockPhys);
        addCheck(defBox, defBoxes, defKeys, "完全免疫魔法伤害", "blockMagic", draft.blockMagic);
        addCheck(defBox, defBoxes, defKeys, "被动：打碎来袭的牌", "disarm", draft.disarm);
        content.addView(defBox);
        content.addView(fieldTitle("反打（防御成功后反伤多少，0=不反打）"));
        final EditText reflect = input("0");
        reflect.setInputType(InputType.TYPE_CLASS_NUMBER);
        reflect.setText(String.valueOf(draft.reflectVal));
        content.addView(reflect);

        final List<CheckBox> funcBoxes = new ArrayList<CheckBox>();
        final List<String> funcKeys = new ArrayList<String>();
        LinearLayout funcBox = new LinearLayout(this);
        funcBox.setOrientation(LinearLayout.VERTICAL);
        addCheck(funcBox, funcBoxes, funcKeys, "本回合免疫所有伤害", "invincible", draft.invincible);
        addCheck(funcBox, funcBoxes, funcKeys, "本回合无法被控制", "antiCtrl", draft.antiCtrl);
        addCheck(funcBox, funcBoxes, funcKeys, "直接杀死一个人（防不住）", "killOne", draft.killOne);
        funcBoxes.get(funcBoxes.size() - 1).setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (!on) return;
                // 直接杀人是功能牌效果：勾上就把类型切到功能牌，免得类型停在攻击牌看不懂
                type[0] = "func";
                for (int k = 0; k < typeBtns.length; k++) paintPill(typeBtns[k], "func".equals(keys[k]));
                Toast.makeText(LabActivity.this, "直接杀人是功能牌效果，类型已自动切到功能牌", Toast.LENGTH_SHORT).show();
            }
        });
        content.addView(funcBox);
        content.addView(fieldTitle("回血 / 摸牌（功能牌填，其它牌填 0）"));
        LinearLayout hd = new LinearLayout(this);
        hd.setOrientation(LinearLayout.HORIZONTAL);
        final EditText heal = input("0");
        heal.setInputType(InputType.TYPE_CLASS_NUMBER);
        heal.setText(String.valueOf(draft.heal));
        hd.addView(heal, new LinearLayout.LayoutParams(0, dp(40), 1));
        final EditText draw = input("0");
        draw.setInputType(InputType.TYPE_CLASS_NUMBER);
        draw.setText(String.valueOf(draft.draw));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, dp(40), 1);
        dlp.leftMargin = dp(8);
        hd.addView(draw, dlp);
        content.addView(hd);

        // ===== 攻击牌进阶 =====
        content.addView(fieldTitle("攻击牌进阶（不填就按上面的基础伤害算）"));
        LinearLayout adv = new LinearLayout(this);
        adv.setOrientation(LinearLayout.HORIZONTAL);
        final EditText sweepN = numBox(adv, "扫几张", draft.sweepCount, true);
        final EditText aoeN = numBox(adv, "分裂段数", draft.aoe, true);
        final EditText hitDrawN = numBox(adv, "命中摸牌", draft.drawOnHit, false);
        final EditText ctrlN = numBox(adv, "控几回合", draft.ctrlTurns, false);
        content.addView(adv);
        final List<CheckBox> atk2Boxes = new ArrayList<CheckBox>();
        final List<String> atk2Keys = new ArrayList<String>();
        LinearLayout atk2 = new LinearLayout(this);
        atk2.setOrientation(LinearLayout.VERTICAL);
        addCheck(atk2, atk2Boxes, atk2Keys, "全场所有人（连自己一起打）", "allInclusive", draft.allInclusive);
        addCheck(atk2, atk2Boxes, atk2Keys, "伤害＝对方当前血的一半（无视点数）", "half", draft.half);
        addCheck(atk2, atk2Boxes, atk2Keys, "伤害＝对方当前血的四分之一", "quarter", draft.quarter);
        content.addView(atk2);

        // ===== 防御牌进阶 =====
        content.addView(fieldTitle("防御牌进阶"));
        LinearLayout dadv = new LinearLayout(this);
        dadv.setOrientation(LinearLayout.HORIZONTAL);
        final EditText reflectMagicN = numBox(dadv, "挡魔法反打", draft.reflectMagicVal, true);
        final EditText physBlockN = numBox(dadv, "永久物防+N", draft.physBlockVal, false);
        content.addView(dadv);
        final List<CheckBox> def2Boxes = new ArrayList<CheckBox>();
        final List<String> def2Keys = new ArrayList<String>();
        LinearLayout def2 = new LinearLayout(this);
        def2.setOrientation(LinearLayout.VERTICAL);
        addCheck(def2, def2Boxes, def2Keys, "防御时把来袭的牌打碎", "destroyOnDef", draft.destroyOnDef);
        addCheck(def2, def2Boxes, def2Keys, "把伤害原样弹回给对方", "reflectAll", draft.reflectAll);
        addCheck(def2, def2Boxes, def2Keys, "把伤害转给自选的另一个人", "transferAll", draft.transferAll);
        addCheck(def2, def2Boxes, def2Keys, "残血被动：直接斩杀来袭的人", "wolfExecute", draft.wolfExecute);
        content.addView(def2);

        // ===== 功能牌进阶 =====
        content.addView(fieldTitle("功能牌进阶"));
        LinearLayout fadv = new LinearLayout(this);
        fadv.setOrientation(LinearLayout.HORIZONTAL);
        final EditText selfDodgeN = numBox(fadv, "免伤回合", draft.selfDodge, true);
        final EditText copyN = numBox(fadv, "复制几张", draft.copySkill, false);
        final EditText extraN = numBox(fadv, "额外出牌", draft.extraPlays, false);
        content.addView(fadv);
        LinearLayout fadv2 = new LinearLayout(this);
        fadv2.setOrientation(LinearLayout.HORIZONTAL);
        final EditText gasN = numBox(fadv2, "延迟全伤", draft.delayedGas, true);
        final EditText maxHpN = numBox(fadv2, "血上限=N", draft.maxHpSet, false);
        final EditText selfCtrlN = numBox(fadv2, "自控回合", draft.selfCtrl, false);
        content.addView(fadv2);
        final List<CheckBox> func2Boxes = new ArrayList<CheckBox>();
        final List<String> func2Keys = new ArrayList<String>();
        LinearLayout func2 = new LinearLayout(this);
        func2.setOrientation(LinearLayout.VERTICAL);
        addCheck(func2, func2Boxes, func2Keys, "这回合谁都不能打我", "sleep", draft.sleep);
        addCheck(func2, func2Boxes, func2Keys, "偷对方一张随机手牌", "stealCard", draft.stealCard);
        addCheck(func2, func2Boxes, func2Keys, "拿回自己上一张打出的牌", "takeBack", draft.takeBack);
        addCheck(func2, func2Boxes, func2Keys, "化解自己身上所有控制", "clearControl", draft.clearControl);
        addCheck(func2, func2Boxes, func2Keys, "把对方血量随机压到当前以下（防不住）", "hpScramble", draft.hpScramble);
        content.addView(func2);

        // 上架价格：按星级自动算，不用手填
        content.addView(fieldTitle("市场售价（自动）"));
        TextView priceHint = new TextView(this);
        priceHint.setText("这牌自动上架，价格＝星级 ×10 五中币，卖一张给一半。0 星就是 0 元，白送。");
        priceHint.setTextSize(11);
        priceHint.setTextColor(0xFF9FD0F0);
        priceHint.setPadding(dp(2), dp(2), dp(2), dp(6));
        content.addView(priceHint);

        // 一局张数
        content.addView(fieldTitle("一局里放几张（1-6）"));
        final EditText copies = input("2");
        copies.setInputType(InputType.TYPE_CLASS_NUMBER);
        copies.setText(String.valueOf(draft.copies));
        content.addView(copies);

        // 效果文字
        content.addView(fieldTitle("牌面上的效果说明（可留空）"));
        final EditText text = input("比如：命中后对方下回合不能出牌");
        text.setText(draft.text == null ? "" : draft.text);
        content.addView(text);

        // 保存 / 删除
        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        Button save = pill("保存这张牌", 0xFF27AE60, 0xFFFFFFFF);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String n = name.getText().toString().trim();
                if (n.length() == 0) {
                    Toast.makeText(LabActivity.this, "牌名不能空着", Toast.LENGTH_SHORT).show();
                    return;
                }
                draft.name = n;
                draft.stars = stars[0];
                draft.type = type[0];
                draft.ele = ele[0];
                draft.trueDmg = "true".equals(ele[0]);
                draft.val = parseInt(val.getText().toString(), 1);
                draft.reflectVal = parseInt(reflect.getText().toString(), 0);
                draft.heal = parseInt(heal.getText().toString(), 0);
                draft.draw = parseInt(draw.getText().toString(), 0);
                draft.copies = Math.max(1, Math.min(6, parseInt(copies.getText().toString(), 2)));
                draft.text = text.getText().toString().trim();
                draft.sweepCount = Math.max(1, Math.min(9, parseInt(sweepN.getText().toString(), 1)));
                draft.aoe = Math.max(0, Math.min(9, parseInt(aoeN.getText().toString(), 0)));
                draft.drawOnHit = Math.max(0, Math.min(9, parseInt(hitDrawN.getText().toString(), 0)));
                draft.ctrlTurns = Math.max(0, Math.min(3, parseInt(ctrlN.getText().toString(), 0)));
                draft.reflectMagicVal = Math.max(0, Math.min(9, parseInt(reflectMagicN.getText().toString(), 0)));
                draft.physBlockVal = Math.max(0, Math.min(9, parseInt(physBlockN.getText().toString(), 0)));
                draft.selfDodge = Math.max(0, Math.min(5, parseInt(selfDodgeN.getText().toString(), 0)));
                draft.copySkill = Math.max(0, Math.min(3, parseInt(copyN.getText().toString(), 0)));
                draft.extraPlays = Math.max(0, Math.min(3, parseInt(extraN.getText().toString(), 0)));
                draft.delayedGas = Math.max(0, Math.min(9, parseInt(gasN.getText().toString(), 0)));
                draft.maxHpSet = Math.max(0, Math.min(99, parseInt(maxHpN.getText().toString(), 0)));
                draft.selfCtrl = Math.max(0, Math.min(3, parseInt(selfCtrlN.getText().toString(), 0)));
                applyChecks(draft, atkKeys, atkBoxes);
                applyChecks(draft, atk2Keys, atk2Boxes);
                applyChecks(draft, defKeys, defBoxes);
                applyChecks(draft, def2Keys, def2Boxes);
                applyChecks(draft, funcKeys, funcBoxes);
                applyChecks(draft, func2Keys, func2Boxes);

                Mods.Pack pk = Mods.byIdPack(LabActivity.this, curPackId);
                if (pk == null) { showPacks(); return; }
                boolean exists = false;
                for (int i = 0; i < pk.cards.size(); i++) {
                    if (pk.cards.get(i).id.equals(draft.id)) { pk.cards.set(i, draft); exists = true; break; }
                }
                if (!exists) pk.cards.add(draft);
                Mods.save(LabActivity.this);
                Toast.makeText(LabActivity.this, "已保存「" + draft.name + "」", Toast.LENGTH_SHORT).show();
                draft = null;
                showPack();
            }
        });
        ops.addView(save, new LinearLayout.LayoutParams(0, dp(46), 1f));
        Button del = pill("删掉这张", 0x33D94A4A, 0xFFFFB0B0);
        del.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Mods.Pack pk = Mods.byIdPack(LabActivity.this, curPackId);
                if (pk != null) {
                    for (int i = pk.cards.size() - 1; i >= 0; i--)
                        if (pk.cards.get(i).id.equals(draft.id)) pk.cards.remove(i);
                    Mods.save(LabActivity.this);
                }
                try { Mods.imgFile(LabActivity.this, curPackId, draft.id).delete(); } catch (Throwable ignored) { }
                draft = null;
                showPack();
            }
        });
        LinearLayout.LayoutParams dlp2 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        dlp2.leftMargin = dp(8);
        ops.addView(del, dlp2);
        content.addView(ops, matchWide());

        // 按类型显示对应区块
        final LinearLayout atkRef = atkBox, defRef = defBox, funcRef = funcBox;
        paintPill(typeBtns[0], "attack".equals(draft.type));
        paintPill(typeBtns[1], "def".equals(draft.type));
        paintPill(typeBtns[2], "func".equals(draft.type));
        paintPill(eleBtns[0], "phys".equals(ele[0]));
        paintPill(eleBtns[1], "magic".equals(ele[0]));
        paintPill(eleBtns[2], "true".equals(ele[0]));
        // 表单实时写进草稿：中途选相册图会重建界面，填过的内容不能丢
        final android.text.TextWatcher watcher = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s2, int a, int b2, int c2) { }
            public void onTextChanged(CharSequence s2, int a, int b2, int c2) { }
            public void afterTextChanged(android.text.Editable e) {
                draft.name = name.getText().toString();
                draft.val = parseInt(val.getText().toString(), 1);
                draft.reflectVal = parseInt(reflect.getText().toString(), 0);
                draft.heal = parseInt(heal.getText().toString(), 0);
                draft.draw = parseInt(draw.getText().toString(), 0);
                draft.copies = Math.max(1, Math.min(6, parseInt(copies.getText().toString(), 2)));
                draft.text = text.getText().toString();
                draft.stars = stars[0];
                draft.type = type[0];
                draft.ele = ele[0];
                draft.trueDmg = "true".equals(ele[0]);
                draft.sweepCount = Math.max(1, Math.min(9, parseInt(sweepN.getText().toString(), 1)));
                draft.aoe = Math.max(0, Math.min(9, parseInt(aoeN.getText().toString(), 0)));
                draft.drawOnHit = Math.max(0, Math.min(9, parseInt(hitDrawN.getText().toString(), 0)));
                draft.ctrlTurns = Math.max(0, Math.min(3, parseInt(ctrlN.getText().toString(), 0)));
                draft.reflectMagicVal = Math.max(0, Math.min(9, parseInt(reflectMagicN.getText().toString(), 0)));
                draft.physBlockVal = Math.max(0, Math.min(9, parseInt(physBlockN.getText().toString(), 0)));
                draft.selfDodge = Math.max(0, Math.min(5, parseInt(selfDodgeN.getText().toString(), 0)));
                draft.copySkill = Math.max(0, Math.min(3, parseInt(copyN.getText().toString(), 0)));
                draft.extraPlays = Math.max(0, Math.min(3, parseInt(extraN.getText().toString(), 0)));
                draft.delayedGas = Math.max(0, Math.min(9, parseInt(gasN.getText().toString(), 0)));
                draft.maxHpSet = Math.max(0, Math.min(99, parseInt(maxHpN.getText().toString(), 0)));
                draft.selfCtrl = Math.max(0, Math.min(3, parseInt(selfCtrlN.getText().toString(), 0)));
            }
        };
        name.addTextChangedListener(watcher);
        val.addTextChangedListener(watcher);
        reflect.addTextChangedListener(watcher);
        heal.addTextChangedListener(watcher);
        draw.addTextChangedListener(watcher);
        copies.addTextChangedListener(watcher);
        text.addTextChangedListener(watcher);

        // 说明：三类的效果一次性全展开，按类型填自己能用的那几项即可
    }

    private void applyChecks(Mods.Card c, List<String> keys, List<CheckBox> boxes) {
        for (int i = 0; i < keys.size() && i < boxes.size(); i++) {
            boolean on = boxes.get(i).isChecked();
            String k = keys.get(i);
            if ("trueDmg".equals(k)) c.trueDmg = on;
            else if ("sweep".equals(k)) c.sweep = on;
            else if ("destroyHand".equals(k)) c.destroyHand = on;
            else if ("steal".equals(k)) c.steal = on;
            else if ("control".equals(k)) c.control = on;
            else if ("multiHit".equals(k)) c.multiHit = on;
            else if ("allOthers".equals(k)) c.allOthers = on;
            else if ("blockPhys".equals(k)) c.blockPhys = on;
            else if ("blockMagic".equals(k)) c.blockMagic = on;
            else if ("disarm".equals(k)) c.disarm = on;
            else if ("invincible".equals(k)) c.invincible = on;
            else if ("antiCtrl".equals(k)) c.antiCtrl = on;
            else if ("killOne".equals(k)) c.killOne = on;
            else if ("allInclusive".equals(k)) c.allInclusive = on;
            else if ("half".equals(k)) c.half = on;
            else if ("quarter".equals(k)) c.quarter = on;
            else if ("destroyOnDef".equals(k)) c.destroyOnDef = on;
            else if ("reflectAll".equals(k)) c.reflectAll = on;
            else if ("keepDef".equals(k)) c.keepDef = on;
            else if ("transferAll".equals(k)) c.transferAll = on;
            else if ("wolfExecute".equals(k)) c.wolfExecute = on;
            else if ("sleep".equals(k)) c.sleep = on;
            else if ("stealCard".equals(k)) c.stealCard = on;
            else if ("takeBack".equals(k)) c.takeBack = on;
            else if ("clearControl".equals(k)) c.clearControl = on;
            else if ("hpScramble".equals(k)) c.hpScramble = on;
        }
    }

    /** 一排数字输入框（每个占等宽，hint 当标题） */
    private EditText numBox(LinearLayout row, String hint, int v, boolean first) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(UiKit.FAINT);
        e.setTextColor(UiKit.TEXT);
        e.setTextSize(12);
        e.setSingleLine(true);
        e.setGravity(Gravity.CENTER);
        e.setIncludeFontPadding(false);
        e.setPadding(dp(4), 0, dp(4), 0);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(v));
        e.setBackground(UiKit.round(0xFF09111A, 9, 0x3DA9C6E8, 1, this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(38), 1f);
        if (!first) lp.leftMargin = dp(6);
        row.addView(e, lp);
        return e;
    }

    private void addCheck(LinearLayout box, List<CheckBox> store, List<String> keys,
                          String title, String key, boolean checked) {
        CheckBox cb = new CheckBox(this);
        cb.setText(title);
        cb.setTextSize(13);
        cb.setTextColor(UiKit.TEXT);
        cb.setChecked(checked);
        cb.setPadding(dp(2), dp(2), dp(2), dp(2));
        box.addView(cb);
        store.add(cb);
        keys.add(key);
    }

    // ================= 玩法规则 =================
    private void showRules(final Mods.Pack p) {
        view = VIEW_RULES;
        content.removeAllViews();
        content.addView(header("玩法规则 · " + p.name, "只在自定义玩法模式生效 · 不填就用模式默认", new Runnable() {
            public void run() { showPack(); }
        }));

        LinearLayout tip = card();
        tip.addView(label("规则跟着整合包走：包开着、进「自定义」模式才生效，经典/极寒/三国这些标准模式不吃这套设置。联机对局也不认。", UiKit.DIM, 12));
        content.addView(tip);

        content.addView(fieldTitle("所有人起始血量（0 = 模式默认，1-99 自己定）"));
        final EditText hp = input("0");
        hp.setInputType(InputType.TYPE_CLASS_NUMBER);
        hp.setText(String.valueOf(p.startHp));
        content.addView(hp);

        content.addView(fieldTitle("每回合手牌上限加几张（默认 10 张，-9 ~ +20）"));
        final EditText bonus = input("0");
        bonus.setInputType(InputType.TYPE_CLASS_NUMBER);
        bonus.setText(String.valueOf(p.handBonus));
        content.addView(bonus);

        content.addView(fieldTitle("开局发几张牌（0 = 模式默认）"));
        final EditText start = input("0");
        start.setInputType(InputType.TYPE_CLASS_NUMBER);
        start.setText(String.valueOf(p.startHand));
        content.addView(start);

        final boolean[] noStore = {p.noStore};
        CheckBox cb = new CheckBox(this);
        cb.setText("本局禁用仓库（开局不能从仓库取牌）");
        cb.setTextSize(13);
        cb.setTextColor(UiKit.TEXT);
        cb.setChecked(p.noStore);
        cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { noStore[0] = on; }
        });
        content.addView(cb);

        Button save = pill("保存规则", 0xFF27AE60, 0xFFFFFFFF);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                p.startHp = Math.max(0, Math.min(99, parseInt(hp.getText().toString(), 0)));
                p.handBonus = Math.max(-9, Math.min(20, parseInt(bonus.getText().toString(), 0)));
                p.startHand = Math.max(0, Math.min(30, parseInt(start.getText().toString(), 0)));
                p.noStore = noStore[0];
                Mods.save(LabActivity.this);
                Toast.makeText(LabActivity.this, "规则已保存", Toast.LENGTH_SHORT).show();
                showPack();
            }
        });
        content.addView(save, matchWide());
    }

    // ================= 底图 / 音效 =================
    private void showArt(final Mods.Pack p) {
        view = VIEW_ART;
        content.removeAllViews();
        content.addView(header("底图 / 音效 · " + p.name, "换个战场、换声出手音", new Runnable() {
            public void run() { showPack(); }
        }));

        content.addView(fieldTitle("战场底图（铺满整个战场，建议横版大图）"));
        final FrameLayout box = new FrameLayout(this);
        box.setBackground(UiKit.round(0xFF0B131C, 12, 0x33A9C6E8, 1, this));
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        box.addView(iv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
        boolean hasBg = Mods.hasBg(this, p.id);
        if (hasBg) {
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeFile(Mods.bgFile(this, p.id).getAbsolutePath());
            if (b != null) iv.setImageBitmap(b);
        }
        TextView hint = label(hasBg ? "已设置（点下面可换）" : "还没设置，点下面选一张", 0xFFCBD8E6, 12);
        hint.setGravity(Gravity.CENTER);
        hint.setBackground(UiKit.round(0x66000000, 8, 0, 0, this));
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(8);
        box.addView(hint, hlp);
        content.addView(box);

        LinearLayout bgBar = new LinearLayout(this);
        bgBar.setOrientation(LinearLayout.HORIZONTAL);
        Button pickBg = pill("选战场底图", 0x22FFFFFF, UiKit.TEXT);
        pickBg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickFile("image/*", REQ_BG); }
        });
        bgBar.addView(pickBg);
        Button clearBg = pill("清掉", 0x22FFFFFF, UiKit.TEXT);
        clearBg.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Mods.clearBg(LabActivity.this, p.id);
                showArt(p);
            }
        });
        bgBar.addView(right(clearBg));
        content.addView(bgBar, matchWide());

        content.addView(fieldTitle("出手音效（每次有人出牌放一次，mp3 / ogg / wav，2MB 内）"));
        final boolean hasSfx = Mods.hasSfx(this, p.id);
        TextView st = label(hasSfx ? "已设置：出牌会放这个音" : "还没设置，出牌播原来的打击音", hasSfx ? 0xFF9BE59B : UiKit.FAINT, 12);
        content.addView(st);

        LinearLayout sBar = new LinearLayout(this);
        sBar.setOrientation(LinearLayout.HORIZONTAL);
        Button pickSfx = pill("选音频", 0x22FFFFFF, UiKit.TEXT);
        pickSfx.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickFile("audio/*", REQ_SFX); }
        });
        sBar.addView(pickSfx);
        Button testSfx = pill("试听", 0x22FFFFFF, UiKit.TEXT);
        testSfx.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!Mods.hasSfx(LabActivity.this, p.id)) {
                    Toast.makeText(LabActivity.this, "还没选音频", Toast.LENGTH_SHORT).show();
                    return;
                }
                Mods.playPackSfx();
            }
        });
        sBar.addView(right(testSfx));
        Button clearSfx = pill("清掉", 0x22FFFFFF, UiKit.TEXT);
        clearSfx.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Mods.clearSfx(LabActivity.this, p.id);
                showArt(p);
            }
        });
        sBar.addView(right(clearSfx));
        content.addView(sBar, matchWide());
    }

    // ================= 自定义玩法模式 =================
    private void showModes() {
        view = VIEW_MODES;
        content.removeAllViews();
        content.addView(header("自定义玩法模式", "自己定人数、血量、牌库和回合事件", new Runnable() {
            public void run() { showPacks(); }
        }));

        LinearLayout tip = card();
        tip.addView(label("每个模式右边各有一个开关：打开就加到主菜单，主菜单底部单独多出一格（建几个开几个，互不合并）；"
                + "关掉就从主菜单撤掉，模式本身还在，随时能再打开。玩法模式页同样会按开关列出每个模式。", UiKit.DIM, 12));
        content.addView(tip);

        Button add = pill("＋ 新建一个模式", 0xFF7C4DFF, 0xFFFFFFFF);
        add.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Mods.Mode m = Mods.newMode(LabActivity.this, "我的模式" + (Mods.modes(LabActivity.this).size()));
                Mods.setCurrentMode(LabActivity.this, m);
                draftMode = m;
                showModeEdit(m);
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.bottomMargin = dp(10);
        content.addView(add, alp);

        Mods.Mode cur = Mods.currentMode(this);
        List<Mods.Mode> all = Mods.modes(this);
        if (all.isEmpty()) {
            LinearLayout e = card();
            e.addView(label("还没建过模式。点上面的「新建一个模式」，人数、血量随便你填。", UiKit.FAINT, 12));
            content.addView(e);
        }
        for (final Mods.Mode m : all) {
            LinearLayout c = card();
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView nm = label(m.name, UiKit.TEXT, 16);
            nm.setTypeface(Typeface.DEFAULT_BOLD);
            head.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (cur != null && cur.id.equals(m.id))
                head.addView(label("当前", 0xFF7CFF9B, 12));
            Switch msw = new Switch(this);
            msw.setChecked(m.visible);
            msw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                public void onCheckedChanged(CompoundButton b, boolean on) {
                    m.visible = on;
                    Mods.saveModes(LabActivity.this);
                    Toast.makeText(LabActivity.this,
                            on ? "「" + m.name + "」已加到主菜单" : "「" + m.name + "」已从主菜单撤掉",
                            Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.leftMargin = dp(6);
            head.addView(msw, mlp);
            c.addView(head);

            LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            stlp.topMargin = dp(2);
            c.addView(label(m.visible ? "已加到主菜单 · 在主菜单单独占一格" : "已从主菜单撤掉 · 只能在这里设为当前",
                    m.visible ? UiKit.GREEN : UiKit.FAINT, 11), stlp);

            String src = m.packOnly ? "只用整合包" : "全部普通牌";
            String drain = m.drainEvery > 0 ? "每" + m.drainEvery + "回合全场-" + m.drainHp : "无回合事件";
            String extra = (m.dmgBonus != 0 ? " · 伤害" + (m.dmgBonus > 0 ? "+" : "") + m.dmgBonus : "")
                    + (m.drawPerTurn > 0 ? " · 每回合多摸" + m.drawPerTurn : "")
                    + (m.noRefill ? " · 不补牌" : "")
                    + (m.suddenRound > 0 ? " · 第" + m.suddenRound + "回合起每回合-" + m.suddenHp : "")
                    + " · AI" + (m.aiLevel == 3 ? "困难" : m.aiLevel == 2 ? "普通" : "简单");
            c.addView(label(m.players + " 人 · 每人 " + m.hp + " 血 · 手牌上限 " + m.handCap
                    + " · 开局 " + m.startHand + " 张 · " + src + " · " + drain + (m.noStore ? " · 禁仓库" : "") + extra,
                    UiKit.DIM, 11));

            LinearLayout ops = new LinearLayout(this);
            ops.setOrientation(LinearLayout.HORIZONTAL);
            Button edit = pill("编辑", 0x22FFFFFF, UiKit.TEXT);
            edit.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { draftMode = m; showModeEdit(m); }
            });
            ops.addView(edit);
            Button use = pill("设为当前", 0x22FFFFFF, UiKit.TEXT);
            use.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Mods.setCurrentMode(LabActivity.this, m);
                    Toast.makeText(LabActivity.this, "当前模式改成「" + m.name + "」", Toast.LENGTH_SHORT).show();
                    showModes();
                }
            });
            ops.addView(right(use));
            Button dels = pill("删掉", 0x33D94A4A, 0xFFFFB0B0);
            dels.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Mods.deleteMode(LabActivity.this, m);
                    showModes();
                }
            });
            ops.addView(right(dels));
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            olp.topMargin = dp(6);
            c.addView(ops, olp);
            content.addView(c);
        }
    }

    private void showModeEdit(final Mods.Mode m) {
        view = VIEW_MODE_EDIT;
        content.removeAllViews();
        content.addView(header("编辑模式", "改完点最下面保存", new Runnable() {
            public void run() { showModes(); }
        }));

        content.addView(fieldTitle("模式名字"));
        final EditText name = input("比如：六人血战");
        name.setText(m.name);
        content.addView(name);

        content.addView(fieldTitle("人数（2-6，含你自己）"));
        final EditText players = input("4");
        players.setInputType(InputType.TYPE_CLASS_NUMBER);
        players.setText(String.valueOf(m.players));
        content.addView(players);

        content.addView(fieldTitle("所有人起始血量（1-99）"));
        final EditText hp = input("10");
        hp.setInputType(InputType.TYPE_CLASS_NUMBER);
        hp.setText(String.valueOf(m.hp));
        content.addView(hp);

        content.addView(fieldTitle("手牌上限 / 开局发牌"));
        LinearLayout hc = new LinearLayout(this);
        hc.setOrientation(LinearLayout.HORIZONTAL);
        final EditText cap = input("10");
        cap.setInputType(InputType.TYPE_CLASS_NUMBER);
        cap.setText(String.valueOf(m.handCap));
        hc.addView(cap, new LinearLayout.LayoutParams(0, dp(40), 1));
        final EditText startHand = input("10");
        startHand.setInputType(InputType.TYPE_CLASS_NUMBER);
        startHand.setText(String.valueOf(m.startHand));
        LinearLayout.LayoutParams shp = new LinearLayout.LayoutParams(0, dp(40), 1);
        shp.leftMargin = dp(8);
        hc.addView(startHand, shp);
        content.addView(hc);

        content.addView(fieldTitle("牌库"));
        final boolean[] packOnly = {m.packOnly};
        final String[] packId = {m.packId == null ? "" : m.packId};
        final List<Mods.Pack> packs = Mods.packs(this);
        final Button srcBtn = pill(sourceLabel(packOnly[0], packId[0]), 0x22FFFFFF, UiKit.TEXT);
        srcBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                // 在「全部普通牌」和各个整合包之间轮流切换
                int idx = 0;
                if (packOnly[0]) {
                    for (int i = 0; i < packs.size(); i++) if (packs.get(i).id.equals(packId[0])) idx = i + 1;
                }
                idx = (idx + 1) % (packs.size() + 1);
                if (idx == 0) { packOnly[0] = false; packId[0] = ""; }
                else { packOnly[0] = true; packId[0] = packs.get(idx - 1).id; }
                srcBtn.setText(sourceLabel(packOnly[0], packId[0]));
            }
        });
        content.addView(srcBtn);

        final boolean[] noStore = {m.noStore};
        CheckBox cbNoStore = new CheckBox(this);
        cbNoStore.setText("本局禁用仓库");
        cbNoStore.setTextSize(13);
        cbNoStore.setTextColor(UiKit.TEXT);
        cbNoStore.setChecked(m.noStore);
        cbNoStore.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { noStore[0] = on; }
        });
        content.addView(cbNoStore);

        content.addView(fieldTitle("回合事件：每几回合全场掉血（0 = 不要）"));
        LinearLayout dr = new LinearLayout(this);
        dr.setOrientation(LinearLayout.HORIZONTAL);
        final EditText every = input("0");
        every.setInputType(InputType.TYPE_CLASS_NUMBER);
        every.setText(String.valueOf(m.drainEvery));
        dr.addView(every, new LinearLayout.LayoutParams(0, dp(40), 1));
        final EditText dmg = input("1");
        dmg.setInputType(InputType.TYPE_CLASS_NUMBER);
        dmg.setText(String.valueOf(m.drainHp));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0, dp(40), 1);
        dlp.leftMargin = dp(8);
        dr.addView(dmg, dlp);
        content.addView(dr);

        content.addView(fieldTitle("突然死亡：第几回合起每回合全场掉血（0 = 不要）"));
        LinearLayout sd = new LinearLayout(this);
        sd.setOrientation(LinearLayout.HORIZONTAL);
        final EditText suddenRound = input("0");
        suddenRound.setInputType(InputType.TYPE_CLASS_NUMBER);
        suddenRound.setText(String.valueOf(m.suddenRound));
        sd.addView(suddenRound, new LinearLayout.LayoutParams(0, dp(40), 1));
        final EditText suddenHp = input("1");
        suddenHp.setInputType(InputType.TYPE_CLASS_NUMBER);
        suddenHp.setText(String.valueOf(m.suddenHp));
        LinearLayout.LayoutParams sdlp = new LinearLayout.LayoutParams(0, dp(40), 1);
        sdlp.leftMargin = dp(8);
        sd.addView(suddenHp, sdlp);
        content.addView(sd);

        content.addView(fieldTitle("AI 难度"));
        final int[] ai = {Math.max(1, Math.min(3, m.aiLevel))};
        LinearLayout aiRow = new LinearLayout(this);
        aiRow.setOrientation(LinearLayout.HORIZONTAL);
        final Button[] aiBtns = new Button[3];
        String[] aiNames = {"简单", "普通", "困难"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Button b = pill(aiNames[i], 0x22FFFFFF, UiKit.TEXT);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    ai[0] = idx + 1;
                    for (int k = 0; k < aiBtns.length; k++) paintPill(aiBtns[k], k == idx);
                }
            });
            aiBtns[i] = b;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            if (i < 2) lp.rightMargin = dp(6);
            aiRow.addView(b, lp);
        }
        content.addView(aiRow, matchWide());

        content.addView(fieldTitle("全场伤害加成（-3 ~ +5，0 = 不加）"));
        final EditText dmgBonus = input("0");
        dmgBonus.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        dmgBonus.setText(String.valueOf(m.dmgBonus));
        content.addView(dmgBonus);

        content.addView(fieldTitle("开局自带物理防御 / 每回合多摸几张"));
        LinearLayout pb = new LinearLayout(this);
        pb.setOrientation(LinearLayout.HORIZONTAL);
        final EditText phys = input("0");
        phys.setInputType(InputType.TYPE_CLASS_NUMBER);
        phys.setText(String.valueOf(m.physBlockStart));
        pb.addView(phys, new LinearLayout.LayoutParams(0, dp(40), 1));
        final EditText drawPer = input("0");
        drawPer.setInputType(InputType.TYPE_CLASS_NUMBER);
        drawPer.setText(String.valueOf(m.drawPerTurn));
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(0, dp(40), 1);
        pblp.leftMargin = dp(8);
        pb.addView(drawPer, pblp);
        content.addView(pb);

        content.addView(fieldTitle("牌堆里不要哪些牌"));
        final boolean[] noRefill = {m.noRefill};
        final boolean[] noDef = {m.noDef};
        final boolean[] noControl = {m.noControl};
        final boolean[] noHeal = {m.noHeal};
        final boolean[] noTrue = {m.noTrue};
        CheckBox cbRefill = new CheckBox(this);
        cbRefill.setText("关闭自动补牌（手牌打光就真没牌了）");
        cbRefill.setTextSize(13); cbRefill.setTextColor(UiKit.TEXT); cbRefill.setChecked(m.noRefill);
        cbRefill.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { noRefill[0] = on; }
        });
        content.addView(cbRefill);
        CheckBox cbDef = new CheckBox(this);
        cbDef.setText("不放纯防御牌（谁也别想挡）");
        cbDef.setTextSize(13); cbDef.setTextColor(UiKit.TEXT); cbDef.setChecked(m.noDef);
        cbDef.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { noDef[0] = on; }
        });
        content.addView(cbDef);
        CheckBox cbCtrl = new CheckBox(this);
        cbCtrl.setText("不放控制牌");
        cbCtrl.setTextSize(13); cbCtrl.setTextColor(UiKit.TEXT); cbCtrl.setChecked(m.noControl);
        cbCtrl.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { noControl[0] = on; }
        });
        content.addView(cbCtrl);
        CheckBox cbHeal = new CheckBox(this);
        cbHeal.setText("不放回血牌");
        cbHeal.setTextSize(13); cbHeal.setTextColor(UiKit.TEXT); cbHeal.setChecked(m.noHeal);
        cbHeal.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { noHeal[0] = on; }
        });
        content.addView(cbHeal);
        CheckBox cbTrue = new CheckBox(this);
        cbTrue.setText("不放真伤牌（都能挡）");
        cbTrue.setTextSize(13); cbTrue.setTextColor(UiKit.TEXT); cbTrue.setChecked(m.noTrue);
        cbTrue.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean on) { noTrue[0] = on; }
        });
        content.addView(cbTrue);

                Button save = pill("保存模式", 0xFF27AE60, 0xFFFFFFFF);
        save.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String n = name.getText().toString().trim();
                m.name = n.length() == 0 ? "我的模式" : n;
                m.players = Math.max(2, Math.min(6, parseInt(players.getText().toString(), 4)));
                m.hp = Math.max(1, Math.min(99, parseInt(hp.getText().toString(), 10)));
                m.handCap = Math.max(3, Math.min(100, parseInt(cap.getText().toString(), 10)));
                m.startHand = Math.max(1, Math.min(40, parseInt(startHand.getText().toString(), 10)));
                m.packOnly = packOnly[0];
                m.packId = packId[0];
                m.noStore = noStore[0];
                m.drainEvery = Math.max(0, Math.min(20, parseInt(every.getText().toString(), 0)));
                m.drainHp = Math.max(1, Math.min(9, parseInt(dmg.getText().toString(), 1)));
                m.suddenRound = Math.max(0, Math.min(50, parseInt(suddenRound.getText().toString(), 0)));
                m.suddenHp = Math.max(1, Math.min(9, parseInt(suddenHp.getText().toString(), 1)));
                m.aiLevel = ai[0];
                m.dmgBonus = Math.max(-3, Math.min(5, parseInt(dmgBonus.getText().toString(), 0)));
                m.physBlockStart = Math.max(0, Math.min(9, parseInt(phys.getText().toString(), 0)));
                m.drawPerTurn = Math.max(0, Math.min(5, parseInt(drawPer.getText().toString(), 0)));
                m.noRefill = noRefill[0];
                m.noDef = noDef[0];
                m.noControl = noControl[0];
                m.noHeal = noHeal[0];
                m.noTrue = noTrue[0];
                Mods.saveModes(LabActivity.this);
                Mods.setCurrentMode(LabActivity.this, m);
                Toast.makeText(LabActivity.this, "模式已保存，主菜单选「自定义」就能开", Toast.LENGTH_LONG).show();
                showModes();
            }
        });
        paintPill(aiBtns[ai[0] - 1], true);
        content.addView(save, matchWide());
    }

    private String sourceLabel(boolean packOnly, String packId) {
        if (!packOnly || packId == null || packId.length() == 0) return "牌库：全部普通牌（点一下换）";
        Mods.Pack p = Mods.byIdPack(this, packId);
        return "牌库：只用整合包「" + (p == null ? "已删除" : p.name) + "」（点一下换）";
    }

    private void pickFile(String mime, int req) {
        try {
            Intent it = new Intent(Intent.ACTION_GET_CONTENT);
            it.setType(mime);
            it.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(it, req);
        } catch (Throwable t) {
            Toast.makeText(this, "打不开文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    // ================= 相册 / 导出 / 导入 =================
    private void pickImage() {
        try {
            Intent it = new Intent(Intent.ACTION_GET_CONTENT);
            it.setType("image/*");
            it.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(it, REQ_IMG);
        } catch (Throwable t) {
            Toast.makeText(this, "打不开相册", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportPack(Mods.Pack p) {
        pendingExportPack = p.id;
        String fname = safeName(p.name) + ".wzmod";
        if (Build.VERSION.SDK_INT >= 19) {
            try {
                Intent it = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                it.addCategory(Intent.CATEGORY_OPENABLE);
                it.setType("application/zip");
                it.putExtra(Intent.EXTRA_TITLE, fname);
                startActivityForResult(it, REQ_EXPORT);
                return;
            } catch (Throwable ignored) { }
        }
        // 老系统：直接写进应用外部目录
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) dir = new File(getFilesDir(), "export");
            dir.mkdirs();
            File out = new File(dir, fname);
            FileOutputStream fo = new FileOutputStream(out);
            Mods.exportPack(this, p, fo);
            fo.close();
            Toast.makeText(this, "已导出到 " + out.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, "导出失败：" + t, Toast.LENGTH_LONG).show();
        }
    }

    private void pickImport() {
        try {
            Intent it = new Intent(Intent.ACTION_GET_CONTENT);
            it.setType("*/*");
            it.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(it, REQ_IMPORT);
        } catch (Throwable t) {
            Toast.makeText(this, "打不开文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        if (req == REQ_IMG) {
            if (draft == null) return;
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                boolean ok = Mods.saveCardImage(this, curPackId, draft.id, in);
                try { if (in != null) in.close(); } catch (Throwable ignored) { }
                if (ok) {
                    Toast.makeText(this, "牌面已更新", Toast.LENGTH_SHORT).show();
                    showCard(false);
                } else {
                    Toast.makeText(this, "这张图读不出来，换一张试试", Toast.LENGTH_SHORT).show();
                }
            } catch (Throwable t) {
                Toast.makeText(this, "图片读取失败", Toast.LENGTH_SHORT).show();
            }
        } else if (req == REQ_BG) {
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                boolean ok = Mods.savePackBg(this, curPackId, in);
                try { if (in != null) in.close(); } catch (Throwable ignored) { }
                Toast.makeText(this, ok ? "战场底图已换" : "这张图读不出来", Toast.LENGTH_SHORT).show();
                Mods.Pack p = Mods.byIdPack(this, curPackId);
                if (p != null) showArt(p);
            } catch (Throwable t) {
                Toast.makeText(this, "图片读取失败", Toast.LENGTH_SHORT).show();
            }
        } else if (req == REQ_SFX) {
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                boolean ok = Mods.savePackSfx(this, curPackId, in);
                try { if (in != null) in.close(); } catch (Throwable ignored) { }
                Toast.makeText(this, ok ? "出手音效已设置" : "这个音频读不出来", Toast.LENGTH_SHORT).show();
                Mods.Pack p = Mods.byIdPack(this, curPackId);
                if (p != null) showArt(p);
            } catch (Throwable t) {
                Toast.makeText(this, "音频读取失败", Toast.LENGTH_SHORT).show();
            }
        } else if (req == REQ_EXPORT) {
            Mods.Pack p = Mods.byIdPack(this, pendingExportPack);
            if (p == null) return;
            try {
                OutputStream os = getContentResolver().openOutputStream(uri);
                boolean ok = Mods.exportPack(this, p, os);
                try { if (os != null) os.close(); } catch (Throwable ignored) { }
                Toast.makeText(this, ok ? "整合包已导出，发给同学就行" : "导出失败", Toast.LENGTH_SHORT).show();
            } catch (Throwable t) {
                Toast.makeText(this, "导出失败：" + t, Toast.LENGTH_SHORT).show();
            }
        } else if (req == REQ_IMPORT) {
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                Mods.Pack p = Mods.importPack(this, in);
                try { if (in != null) in.close(); } catch (Throwable ignored) { }
                if (p != null) {
                    Toast.makeText(this, "已导入「" + p.name + "」，" + p.cards.size() + " 张牌", Toast.LENGTH_LONG).show();
                    showPacks();
                } else {
                    Toast.makeText(this, "这不是整合包文件（.wzmod）", Toast.LENGTH_LONG).show();
                }
            } catch (Throwable t) {
                Toast.makeText(this, "导入失败：" + t, Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ================= 小部件 =================
    private LinearLayout header(String title, String sub, final Runnable back) {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, dp(4), 0, dp(8));

        TextView b = new TextView(this);
        b.setText("‹");
        b.setTextColor(UiKit.TEXT);
        b.setTextSize(26);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, 0, dp(6), 0);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (back != null) back.run();
                else finish();
            }
        });
        top.addView(b, new LinearLayout.LayoutParams(dp(28), dp(36)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t = label(title, UiKit.TEXT, 19);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(t);
        if (sub != null) col.addView(label(sub, UiKit.DIM, 11));
        top.addView(col);
        return top;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(12), dp(10), dp(12), dp(10));
        c.setBackground(UiKit.grad(0xFF18222F, 0xFF121A25, 12, 0x22A9C6E8, 1, this));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView fieldTitle(String s) {
        TextView v = label(s, UiKit.DIM, 11);
        v.setPadding(dp(2), dp(10), 0, dp(4));
        return v;
    }

    private TextView label(String s, int color, float size) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextColor(color);
        v.setTextSize(size);
        v.setIncludeFontPadding(false);
        return v;
    }

    private Button pill(String s, int bg, int fg) {
        Button v = new Button(this);
        v.setText(s);
        v.setTextColor(fg);
        v.setTextSize(13f);
        v.setAllCaps(false);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(14), 0, dp(14), 0);
        v.setMinHeight(dp(44));
        v.setMinimumHeight(dp(44));
        v.setMinWidth(0);
        v.setMinimumWidth(0);
        v.setIncludeFontPadding(false);
        if (android.os.Build.VERSION.SDK_INT >= 21) v.setStateListAnimator(null);
        v.setBackground(UiKit.round(bg, 11, 0x55A9C6E8, 1, this));
        v.setClickable(true);
        v.setFocusable(true);
        UiKit.elevation(v, dp(1));
        return v;
    }

    private void paintPill(Button v, boolean on) {
        v.setBackground(UiKit.round(on ? 0xFF7C4DFF : 0xFF1A2433, 11,
                on ? 0x66FFFFFF : 0x66A9C6E8, 1, this));
        v.setTextColor(on ? 0xFFFFFFFF : 0xFFCFDCEA);
    }

    private LinearLayout.LayoutParams matchWide() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        return lp;
    }

    private View right(View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        v.setLayoutParams(lp);
        return v;
    }

    private EditText input(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(UiKit.FAINT);
        e.setTextColor(UiKit.TEXT);
        e.setTextSize(14);
        e.setSingleLine(true);
        e.setIncludeFontPadding(false);
        e.setPadding(dp(12), 0, dp(12), 0);
        e.setBackground(UiKit.round(0xFF09111A, 9, 0x3DA9C6E8, 1, this));
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        lp.topMargin = dp(2);
        e.setLayoutParams(lp);
        return e;
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Throwable t) { return def; }
    }

    private static String safeName(String s) {
        if (s == null || s.trim().length() == 0) return "整合包";
        return s.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private static String typeName(String t) {
        if ("def".equals(t)) return "防御";
        if ("func".equals(t)) return "功能";
        return "攻击";
    }

    private int dp(float v) { return UiKit.dp(this, v); }

    @Override
    public void onBackPressed() {
        if (view == VIEW_CARD) { draft = null; showPack(); return; }
        if (view == VIEW_RULES || view == VIEW_ART) { showPack(); return; }
        if (view == VIEW_MODE_EDIT) { showModes(); return; }
        if (view == VIEW_MODES) { showPacks(); return; }
        if (view == VIEW_PACK) { showPacks(); return; }
        super.onBackPressed();
    }
}
