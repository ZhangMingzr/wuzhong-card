package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 市场（交易行）：左分类 / 中网格 / 右详情的横屏三栏布局，参照暗区突围交易行。
 * 市场价 = 星数 × 10，出售价 = 市场价 - 5。
 */
public class MarketActivity extends Activity {

    /** 市场不可购买（雪球/雪块/冰溜子是极寒专属） */
    private static final String[] MARKET_HIDDEN = { "xueqiu", "xuekuai", "bingliuzi", "jiangzhuang", "tuankan", "xiwobaiban" };

    /** 上上批（清洁系列 6 张）：和本批一样保留置顶与「新上架」角标，撤批由用户说了算 */
    private static final String[] PREV_IDS = {
        "xieshuazi", "mabu", "shiyiyangdemabu", "shuipen", "matong", "yizi"
    };

    /** 本批新增的牌：市场里排在最前面，并在牌图右上角挂「新」角标；上一批旧牌不再挂角标 */
    private static final String[] NEW_IDS = {
        // 2026-12-16 新批 53 张（手绘稿「新牌 2026-12-14」）：顶替上一批占据市场置顶位；
        // 「一车荆禹博」重复稿作废不录，冻硬的奶茶是虚拟牌不进市场
        "qingtongjue", "quqibaobaolong2", "xianka", "xueshenghui", "simujieding",
        "guangbokongzhiqi", "shiyiyangdeshanzi", "mingzigaizhang", "shubao", "xiaojingyushuaipao",
        "luntai", "xiaochao", "zhuangxuedemiantao", "diaogouchi", "zhengguan", "bandeng",
        "miehuoqi", "qixiaoxiaoqi", "shiyiyangdecilei", "jingyinerjipro", "xianglongzhapian",
        "paizhuozi", "sibangxiechoushui", "men", "jiaodai", "shanzipro", "liuzhongzhanqi",
        "shengqidejingboyu", "tieshixinqiu", "tianruidemaozi", "xiangpao", "chengnanlaohu",
        "huangjinzhujieshe", "chaojizhifeiji", "zhifeiji", "fenkeng", "mixuebingbingnaicha",
        "tangzhi", "luzhang", "zuhefangbaodun", "shiyiyangdepaocaoyinyue", "chaojimianshoutao",
        "cileipro", "shouji", "fangzhajinyuapp", "wawayu", "meidianzhongbiao", "wawayu2",
        "tuolaji", "qiche", "chaojixiaosuda", "diansanlun", "sanzhuangxiaosuda"
    };

    private static final String[] CAT_NAMES = { "全部", "攻击", "防御", "功能", "新上架", "MOD" };
    private static final String[] BAND_NAMES = { "不限价", "≤20", "21-40", "40+" };
    private static final String[] SORT_NAMES = { "综合", "价格↑", "价格↓", "星级" };

    private static final int C_BG = 0xFF0A0D14;
    private static final int C_PANEL = 0xFF121822;
    private static final int C_PANEL2 = 0xFF1A2130;
    private static final int C_STROKE = 0x26FFFFFF;
    private static final int C_ORANGE = 0xFFF07A18;
    private static final int C_GOLD = 0xFFF5C065;
    private static final int C_TEXT = 0xFFEAF0FA;
    private static final int C_DIM = 0xFF8A94A6;

    /** 0 买牌 / 1 卖牌 / 2 仓库 */
    private int tab = 0;
    /** 卖牌/仓库页当前看的是不是大秦专属仓库 */
    private boolean qinWare = false;
    private int cat = 0;
    private int starFilter = 0;
    private int band = 0;
    private int sortMode = 0;
    private String kw = "";
    private CardDef sel;
    private int qty = 1;
    /** 回写数量框时压住输入监听，避免自动改字触发递归 */
    private boolean qtySyncing = false;
    /** 买/卖完重建网格时保住原来的滚动位置，别弹回最顶 */
    private boolean keepGridScroll = false;
    /** 卖空的牌从列表消失时，选中位挪到它原来的位置附近，别跳回第一张 */
    private int pendingSelIndex = -1;
    /** 最近一次真实滚动到的位置：换 adapter 会把 GridView 归零，靠它还原 */
    private int lastFirst = 0, lastTop = 0;
    private ScrollView gridScroll;
    private LinearLayout gridRows;
    private LinearLayout sortHead;
    private final java.util.ArrayList<View> cellViews = new java.util.ArrayList<View>();
    /** 当前详情这张牌是不是「只能拿团刊换」（换一张要几个团刊，0 表示正常用五中币买） */
    private int qtyTradeIn = 0;
    /** 换 tab / 换筛选 / 改排序 / 改搜索时才允许回到顶部，其余刷新一律原地保留 */
    private boolean resetScroll;
    /** 还原目标的网格首位那张牌的 id（按牌找位置，比按下标稳，卖牌后下标会整体前移） */
    private String lastTopId;

    private TextView coinView, countView, dailyBtn;
    private GridView grid;
    private LinearLayout tabRow, leftRail, detail;
    private final TextView[] tabViews = new TextView[3];
    private EditText searchBox;

    private final List<CardDef> shopAll = new ArrayList<CardDef>();
    private final List<CardDef> baseList = new ArrayList<CardDef>();
    private final List<CardDef> viewList = new ArrayList<CardDef>();
    private final Map<String, Integer> whCounts = new LinkedHashMap<String, Integer>();

    private View buildTopBar() {
        LinearLayout top = new LinearLayout((Context)this);
        top.setOrientation(0);
        top.setGravity(16);
        top.setPadding(this.dp(10), this.dp(8), this.dp(12), this.dp(6));
        TextView back = new TextView((Context)this);
        back.setText((CharSequence)"‹");
        back.setTextSize(24.0f);
        back.setTextColor(-1380102);
        back.setGravity(17);
        back.setOnClickListener(new View.OnClickListener(){

            public void onClick(View v) {
                MarketActivity.this.finish();
            }
        });
        top.addView((View)back, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(this.dp(30), this.dp(34)));
        LinearLayout tcol = new LinearLayout((Context)this);
        tcol.setOrientation(1);
        TextView t1 = new TextView((Context)this);
        t1.setText((CharSequence)"市场");
        t1.setTextSize(17.0f);
        t1.setTypeface(Typeface.DEFAULT_BOLD);
        t1.setTextColor(-1380102);
        tcol.addView((View)t1);
        TextView t2 = new TextView((Context)this);
        t2.setText((CharSequence)"交易行 · 挂单买牌");
        t2.setTextSize(8.0f);
        t2.setTextColor(-7695194);
        tcol.addView((View)t2);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(-2, -2);
        tclp.leftMargin = this.dp(4);
        top.addView((View)tcol, (ViewGroup.LayoutParams)tclp);
        View sp1 = new View((Context)this);
        top.addView(sp1, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(0, this.dp(1), 1.0f));
        this.tabRow = new LinearLayout((Context)this);
        this.tabRow.setOrientation(0);
        String[] tn = new String[]{"买牌", "卖牌", "仓库"};
        for (int i = 0; i < 3; ++i) {
            final int idx = i;
            TextView tv = new TextView((Context)this);
            tv.setText((CharSequence)tn[i]);
            tv.setTextSize(11.0f);
            tv.setGravity(17);
            tv.setOnClickListener(new View.OnClickListener(){

                public void onClick(View v) {
                    if (MarketActivity.this.tab == idx) {
                        return;
                    }
                    MarketActivity.this.tab = idx;
                    MarketActivity.this.qinWare = false;
                    MarketActivity.this.sel = null;
                    MarketActivity.this.qty = 1;
                    MarketActivity.this.refreshReset();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(this.dp(50), this.dp(27));
            lp.rightMargin = this.dp(5);
            this.tabRow.addView((View)tv, (ViewGroup.LayoutParams)lp);
            this.tabViews[i] = tv;
        }
        top.addView((View)this.tabRow);
        View sp2 = new View((Context)this);
        top.addView(sp2, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(0, this.dp(1), 1.0f));
        this.dailyBtn = new TextView((Context)this);
        this.dailyBtn.setText((CharSequence)"每日礼包");
        this.dailyBtn.setTextSize(10.0f);
        this.dailyBtn.setGravity(17);
        this.dailyBtn.setOnClickListener(new View.OnClickListener(){

            public void onClick(View v) {
                MarketActivity.this.claimDaily();
            }
        });
        top.addView((View)this.dailyBtn, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(this.dp(62), this.dp(27)));
        LinearLayout coinChip = new LinearLayout((Context)this);
        coinChip.setOrientation(0);
        coinChip.setGravity(16);
        coinChip.setPadding(this.dp(7), this.dp(3), this.dp(9), this.dp(3));
        coinChip.setBackground((Drawable)this.roundBg(452313189, 8, 1727381605, 1));
        ImageView coinIcon = new ImageView((Context)this);
        coinIcon.setImageResource(R.drawable.biz_coin);
        coinChip.addView((View)coinIcon, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(this.dp(24), this.dp(12)));
        this.coinView = new TextView((Context)this);
        this.coinView.setTextSize(11.0f);
        this.coinView.setTypeface(Typeface.DEFAULT_BOLD);
        this.coinView.setTextColor(-671643);
        this.coinView.setGravity(17);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.leftMargin = this.dp(6);
        coinChip.addView((View)this.coinView, (ViewGroup.LayoutParams)clp);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(-2, this.dp(27));
        chlp.leftMargin = this.dp(6);
        top.addView((View)coinChip, (ViewGroup.LayoutParams)chlp);
        return top;
    }

    private View buildLeftRail() {
        ScrollView sv = new ScrollView((Context)this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackground((Drawable)this.roundBg(-15591390, 10, 0x26FFFFFF, 1));
        this.leftRail = new LinearLayout((Context)this);
        this.leftRail.setOrientation(1);
        this.leftRail.setPadding(this.dp(8), this.dp(8), this.dp(8), this.dp(8));
        sv.addView((View)this.leftRail, (ViewGroup.LayoutParams)new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(this.dp(126), -1);
        lp.rightMargin = this.dp(8);
        sv.setLayoutParams((ViewGroup.LayoutParams)lp);
        return sv;
    }

    private LinearLayout railHeader(String text) {
        LinearLayout wrap = new LinearLayout((Context)this);
        wrap.setOrientation(1);
        TextView tv = new TextView((Context)this);
        tv.setText((CharSequence)text);
        tv.setTextSize(9.0f);
        tv.setTextColor(-7695194);
        wrap.addView((View)tv);
        wrap.setPadding(this.dp(2), this.dp(8), 0, this.dp(3));
        return wrap;
    }

    private View railItem(String label, int count, boolean on, View.OnClickListener click) {
        LinearLayout row = new LinearLayout((Context)this);
        row.setOrientation(0);
        row.setGravity(16);
        row.setPadding(this.dp(7), 0, this.dp(6), 0);
        if (on) {
            row.setBackground((Drawable)this.roundBg(871397912, 6, -1712293352, 1));
        } else {
            row.setBackground((Drawable)this.roundBg(0, 6, 0, 0));
        }
        TextView tv = new TextView((Context)this);
        tv.setText((CharSequence)label);
        tv.setTextSize(11.0f);
        tv.setTextColor(on ? -9810 : -1380102);
        row.addView((View)tv, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(0, -2, 1.0f));
        TextView cnt = new TextView((Context)this);
        cnt.setText((CharSequence)String.valueOf(count));
        cnt.setTextSize(9.0f);
        cnt.setTextColor(on ? -671643 : -7695194);
        row.addView((View)cnt);
        row.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, this.dp(28));
        lp.bottomMargin = this.dp(3);
        row.setLayoutParams((ViewGroup.LayoutParams)lp);
        return row;
    }

    private void buildRailContent() {
        LinearLayout.LayoutParams lp;
        TextView chip;
        int i;
        this.leftRail.removeAllViews();
        if (this.tab != 0) {
            this.leftRail.addView((View)this.railHeader("仓库"));
            LinearLayout whRow = new LinearLayout((Context)this);
            whRow.setOrientation(0);
            String[] wn = new String[]{"普通", "大秦"};
            for (i = 0; i < 2; ++i) {
                final int which = i;   // 0 普通 / 1 大秦
                chip = this.chip(wn[i], i == 1 ? this.qinWare : !this.qinWare);
                chip.setOnClickListener(new View.OnClickListener(){

                    public void onClick(View v) {
                        boolean nq = which == 1;
                        if (MarketActivity.this.qinWare == nq) {
                            return;
                        }
                        MarketActivity.this.qinWare = nq;
                        MarketActivity.this.sel = null;
                        MarketActivity.this.qty = 1;
                        MarketActivity.this.refreshReset();
                    }
                });
                lp = new LinearLayout.LayoutParams(0, this.dp(24), 1.0f);
                lp.rightMargin = i == 1 ? 0 : this.dp(3);
                whRow.addView((View)chip, (ViewGroup.LayoutParams)lp);
            }
            this.leftRail.addView((View)whRow);
        }
        this.leftRail.addView((View)this.railHeader("分类"));
        for (int i2 = 0; i2 < CAT_NAMES.length; ++i2) {
            final int idx = i2;
            this.leftRail.addView(this.railItem(CAT_NAMES[i2], this.catCount(i2), this.cat == i2, new View.OnClickListener(){

                public void onClick(View v) {
                    MarketActivity.this.cat = idx;
                    MarketActivity.this.sel = null;
                    MarketActivity.this.refreshReset();
                }
            }));
        }
        this.leftRail.addView((View)this.railHeader("星级"));
        LinearLayout stars = new LinearLayout((Context)this);
        stars.setOrientation(0);
        String[] sn = new String[]{"全", "1★", "2★", "3★", "4★", "5★"};
        for (i = 0; i < sn.length; ++i) {
            final int idx = i;
            chip = this.chip(sn[i], this.starFilter == i);
            chip.setOnClickListener(new View.OnClickListener(){

                public void onClick(View v) {
                    MarketActivity.this.starFilter = idx;
                    MarketActivity.this.sel = null;
                    MarketActivity.this.refreshReset();
                }
            });
            lp = new LinearLayout.LayoutParams(0, this.dp(22), 1.0f);
            lp.rightMargin = i == sn.length - 1 ? 0 : this.dp(3);
            stars.addView((View)chip, (ViewGroup.LayoutParams)lp);
        }
        this.leftRail.addView((View)stars);
        this.leftRail.addView((View)this.railHeader("价格"));
        LinearLayout bands = new LinearLayout((Context)this);
        bands.setOrientation(0);
        for (int i3 = 0; i3 < BAND_NAMES.length; ++i3) {
            final int idx = i3;
            TextView chip2 = this.chip(BAND_NAMES[i3], this.band == i3);
            chip2.setOnClickListener(new View.OnClickListener(){

                public void onClick(View v) {
                    MarketActivity.this.band = idx;
                    MarketActivity.this.sel = null;
                    MarketActivity.this.refreshReset();
                }
            });
            LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, this.dp(24), 1.0f);
            lp2.rightMargin = i3 == BAND_NAMES.length - 1 ? 0 : this.dp(4);
            bands.addView((View)chip2, (ViewGroup.LayoutParams)lp2);
        }
        this.leftRail.addView((View)bands);
        if (this.tab == 1) {
            TextView sellAll = new TextView((Context)this);
            sellAll.setText((CharSequence)"批量转卖");
            sellAll.setTextSize(10.0f);
            sellAll.setGravity(17);
            sellAll.setTextColor(-4722485);
            sellAll.setBackground((Drawable)this.roundBg(439862379, 8, 1714930795, 1));
            sellAll.setOnClickListener(new View.OnClickListener(){

                public void onClick(View v) {
                    MarketActivity.this.trySellSelected();
                }
            });
            LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(-1, this.dp(28));
            lp3.topMargin = this.dp(10);
            this.leftRail.addView((View)sellAll, (ViewGroup.LayoutParams)lp3);
        }
    }

    private int catCount(int idx) {
        List<CardDef> src = this.tab == 0 ? this.shopAll : this.warehouseCards();
        int n = 0;
        for (CardDef d : src) {
            if (!this.inCat(d, idx)) continue;
            ++n;
        }
        return n;
    }

    private boolean defOnly(CardDef d) {
        boolean any = false;
        for (Skill s : d.skills) {
            if (!"def".equals(s.type)) {
                return false;
            }
            any = true;
        }
        return any;
    }

    private boolean inCat(CardDef d, int idx) {
        if (idx == 5) {
            return d.custom;
        }
        if (d.custom) {
            return false;
        }
        if (idx == 0) {
            return true;
        }
        if (idx == 1) {
            return d.hasAttack();
        }
        if (idx == 2) {
            return this.defOnly(d);
        }
        if (idx == 3) {
            return !d.hasAttack() && !this.defOnly(d);
        }
        return this.isNewCard(d.id);
    }

    private boolean isNewCard(String id) {
        if (id == null) {
            return false;
        }
        for (String n : NEW_IDS) {
            if (!n.equals(id)) continue;
            return true;
        }
        for (String n : PREV_IDS) {
            if (!n.equals(id)) continue;
            return true;
        }
        return false;
    }

    private boolean hiddenFromMarket(CardDef d) {
        if (d == null) {
            return true;
        }
        if (d.qinOnly) {
            return true;
        }
        if (d.sgOnly) {
            return true;
        }
        if (d.virtual) {
            return true;
        }
        for (String h : MARKET_HIDDEN) {
            if (!h.equals(d.id)) continue;
            return true;
        }
        return false;
    }

    private List<CardDef> warehouseCards() {
        ArrayList<CardDef> out = new ArrayList<CardDef>();
        this.whCounts.clear();
        for (Map.Entry<String, Integer> e : Store.warehouse((Context)this, this.qinWare).entrySet()) {
            CardDef d = Store.byId(e.getKey());
            if (d == null || d.custom && !Mods.packEnabledOf(d.id)) continue;
            out.add(d);
            this.whCounts.put(d.id, e.getValue());
        }
        return out;
    }

    private View buildCenter() {
        LinearLayout center = new LinearLayout((Context)this);
        center.setOrientation(1);
        center.setBackground((Drawable)this.roundBg(-15854820, 10, 0x26FFFFFF, 1));
        center.setPadding(this.dp(6), this.dp(6), this.dp(6), this.dp(4));
        LinearLayout head = new LinearLayout((Context)this);
        this.sortHead = head;
        head.setOrientation(0);
        head.setGravity(16);
        for (int i = 0; i < SORT_NAMES.length; ++i) {
            final int idx = i;
            TextView tv = new TextView((Context)this);
            tv.setText((CharSequence)SORT_NAMES[i]);
            tv.setTextSize(9.0f);
            tv.setGravity(17);
            tv.setPadding(this.dp(6), this.dp(3), this.dp(6), this.dp(3));
            tv.setOnClickListener(new View.OnClickListener(){

                public void onClick(View v) {
                    MarketActivity.this.sortMode = idx;
                    MarketActivity.this.refreshReset();
                }
            });
            tv.setTag((Object)("sort" + i));
            head.addView((View)tv);
        }
        View sp = new View((Context)this);
        head.addView(sp, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(this.dp(6), this.dp(1)));
        this.searchBox = new EditText((Context)this);
        this.searchBox.setHint((CharSequence)"搜索牌名");
        this.searchBox.setHintTextColor(-9668986);
        this.searchBox.setTextColor(-1380102);
        this.searchBox.setTextSize(10.0f);
        this.searchBox.setSingleLine(true);
        this.searchBox.setBackground((Drawable)this.roundBg(-15064784, 6, 0x26FFFFFF, 1));
        this.searchBox.setPadding(this.dp(8), 0, this.dp(8), 0);
        this.searchBox.addTextChangedListener(new TextWatcher(){

            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void afterTextChanged(Editable s) {
                MarketActivity.this.kw = s.toString().trim().toLowerCase();
                MarketActivity.this.applyFilters();
                MarketActivity.this.resetScroll = true;
                MarketActivity.this.bindGrid();
                MarketActivity.this.buildDetail();
            }
        });
        head.addView((View)this.searchBox, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(0, this.dp(26), 1.0f));
        center.addView((View)head);
        this.gridScroll = new ScrollView((Context)this);
        this.gridScroll.setVerticalScrollBarEnabled(false);
        this.gridScroll.setFillViewport(true);
        this.gridRows = new LinearLayout((Context)this);
        this.gridRows.setOrientation(1);
        this.gridRows.setPadding(0, this.dp(6), 0, this.dp(2));
        this.gridScroll.addView((View)this.gridRows, (ViewGroup.LayoutParams)new FrameLayout.LayoutParams(-1, -2));
        center.addView((View)this.gridScroll, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(-1, 0, 1.0f));
        this.countView = new TextView((Context)this);
        this.countView.setTextSize(8.5f);
        this.countView.setTextColor(-7695194);
        this.countView.setPadding(this.dp(4), this.dp(2), 0, this.dp(2));
        center.addView((View)this.countView);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1.0f);
        center.setLayoutParams((ViewGroup.LayoutParams)lp);
        return center;
    }

    private View buildRight() {
        ScrollView sv = new ScrollView((Context)this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackground((Drawable)this.roundBg(-15591390, 10, 0x26FFFFFF, 1));
        this.detail = new LinearLayout((Context)this);
        this.detail.setOrientation(1);
        this.detail.setPadding(this.dp(9), this.dp(9), this.dp(9), this.dp(9));
        sv.addView((View)this.detail, (ViewGroup.LayoutParams)new FrameLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(this.dp(196), -1);
        lp.leftMargin = this.dp(8);
        sv.setLayoutParams((ViewGroup.LayoutParams)lp);
        return sv;
    }

    private TextView chip(String text, boolean on) {
        TextView tv = new TextView((Context)this);
        tv.setText((CharSequence)text);
        tv.setTextSize(9.0f);
        tv.setGravity(17);
        tv.setTextColor(on ? -14544896 : -1380102);
        tv.setBackground((Drawable)this.roundBg(on ? -1017320 : -15064784, 5, on ? -15222 : 0x26FFFFFF, 1));
        return tv;
    }

    @Override
    protected void onResume() {
        super.onResume();
        MenuMusic.ensure(this);
    }

    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Fullscreen.apply(this);
        FrameLayout root = new FrameLayout((Context)this);
        root.setBackgroundColor(-16118508);
        LinearLayout page = new LinearLayout((Context)this);
        page.setOrientation(1);
        root.addView((View)page, (ViewGroup.LayoutParams)new FrameLayout.LayoutParams(-1, -1));
        page.addView(this.buildTopBar());
        LinearLayout body = new LinearLayout((Context)this);
        body.setOrientation(0);
        body.setPadding(this.dp(10), this.dp(4), this.dp(10), this.dp(8));
        page.addView((View)body, (ViewGroup.LayoutParams)new LinearLayout.LayoutParams(-1, 0, 1.0f));
        body.addView(this.buildLeftRail());
        body.addView(this.buildCenter());
        body.addView(this.buildRight());
        this.setContentView((View)root);
        this.refreshAll();
    }

    /** 换列表内容的刷新（切 tab、换筛选、改排序）：允许回到顶部 */
    private void refreshReset() {
        resetScroll = true;
        refreshAll();
    }

    private void refreshAll() {
        for (int i = 0; i < 3; i++) {
            boolean on = i == tab;
            tabViews[i].setTextColor(on ? 0xFF241000 : C_TEXT);
            tabViews[i].setBackground(roundBg(on ? C_ORANGE : C_PANEL2, 7,
                    on ? 0xFFFFC48A : C_STROKE, 1));
        }
        if (sortHead != null) sortHead.setVisibility(View.VISIBLE);
        coinView.setText("五中币 " + Store.coins(this));

        boolean claimed = Store.dailyClaimedToday(this);
        dailyBtn.setText(claimed ? "已领取" : "每日礼包");
        dailyBtn.setEnabled(!claimed);
        dailyBtn.setTextColor(claimed ? 0xFF77808F : 0xFFBFEFD2);
        dailyBtn.setBackground(roundBg(claimed ? C_PANEL2 : 0x1A37C46B, 7,
                claimed ? C_STROKE : 0x6637C46B, 1));

        shopAll.clear();
        if (tab == 0) {
            // 实验室里自己做的牌（作者定了价才上架），排最前面
            for (CardDef d : Mods.marketCards(this)) {
                if (d != null) shopAll.add(d);
            }
            // 两批新牌按 NEW_IDS 顺序置顶（这批在前、上批在后），其余牌按牌库顺序
            for (String nid : NEW_IDS) {
                CardDef d = Store.byId(nid);
                if (d == null || d.virtual) continue;
                if (hiddenFromMarket(d)) continue;
                shopAll.add(d);
            }
            for (String nid : PREV_IDS) {
                CardDef d = Store.byId(nid);
                if (d == null || d.virtual) continue;
                if (hiddenFromMarket(d)) continue;
                shopAll.add(d);
            }
            for (CardDef d : CardLibrary.ALL) {
                if (d == null || d.virtual) continue;
                if (isNewCard(d.id)) continue;
                if (hiddenFromMarket(d)) continue;
                shopAll.add(d);
            }
            baseList.clear();
            baseList.addAll(shopAll);
        } else {
            baseList.clear();
            baseList.addAll(warehouseCards());
        }

        buildRailContent();
        applyFilters();

        if (sel != null) {
            boolean still = false;
            for (CardDef d : viewList) if (d.id.equals(sel.id)) { still = true; break; }
            if (!still) sel = null;
        }
        // 卖空的那张牌从列表里没了：接住它原来的位置，别让选中跳回第一张
        if (sel == null && pendingSelIndex >= 0 && !viewList.isEmpty()) {
            int i = Math.min(pendingSelIndex, viewList.size() - 1);
            if (i < 0) i = 0;
            sel = viewList.get(i);
        }
        pendingSelIndex = -1;
        if (sel == null && !viewList.isEmpty() && tab == 0) sel = viewList.get(0);

        bindGrid();
        buildDetail();
    }

    private void applyFilters() {
        viewList.clear();
        for (CardDef d : baseList) {
            if (!inCat(d, cat)) continue;
            if (starFilter != 0 && d.stars != starFilter) continue;
            int price = tab == 0 ? Store.marketPrice(d) : Store.sellPrice(d);
            if (band == 1 && price > 20) continue;
            if (band == 2 && (price < 21 || price > 40)) continue;
            if (band == 3 && price <= 40) continue;
            if (kw.length() > 0 && (d.name == null || !d.name.toLowerCase().contains(kw))) continue;
            viewList.add(d);
        }
        if (sortMode == 3) {
            java.util.Collections.sort(viewList, new java.util.Comparator<CardDef>() {
                public int compare(CardDef a, CardDef b) { return b.stars - a.stars; }
            });
        } else if (sortMode == 1 || sortMode == 2) {
            final int dir = sortMode == 1 ? 1 : -1;
            final boolean shop = tab == 0;
            java.util.Collections.sort(viewList, new java.util.Comparator<CardDef>() {
                public int compare(CardDef a, CardDef b) {
                    int pa = shop ? Store.marketPrice(a) : Store.sellPrice(a);
                    int pb = shop ? Store.marketPrice(b) : Store.sellPrice(b);
                    return (pa - pb) * dir;
                }
            });
        }
    }

    // ================= 网格 =================

    /** 一格网格的固定骨架：换内容只改里面的字和颜色，不重建整张列表 */
    private static class CellHolder {
        LinearLayout box;
        ImageView iv;
        TextView nm, pr, newBadge, cntBadge;
    }

    private View buildCellView() {
        CellHolder h = new CellHolder();
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(2), dp(3), dp(2), dp(3));

        FrameLayout fl = new FrameLayout(this);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(dp(2), dp(2), dp(2), dp(2));
        fl.addView(iv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView nb = new TextView(this);
        nb.setText("新");
        nb.setTextColor(0xFFFFFFFF);
        nb.setTextSize(8);
        nb.setGravity(Gravity.CENTER);
        nb.setBackgroundColor(0xFFE94560);
        nb.setPadding(dp(3), 0, dp(3), 0);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, dp(14));
        nlp.gravity = Gravity.RIGHT | Gravity.TOP;
        fl.addView(nb, nlp);

        TextView badge = new TextView(this);
        badge.setTextColor(0xFFFFFFFF);
        badge.setTextSize(8);
        badge.setGravity(Gravity.CENTER);
        badge.setBackgroundColor(0xCC000000);
        badge.setPadding(dp(3), 0, dp(3), 0);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, dp(14));
        blp.gravity = Gravity.RIGHT | Gravity.BOTTOM;
        fl.addView(badge, blp);

        box.addView(fl, new LinearLayout.LayoutParams(dp(52), dp(68)));

        TextView nm = new TextView(this);
        nm.setTextSize(9);
        nm.setTextColor(C_TEXT);
        nm.setGravity(Gravity.CENTER);
        nm.setSingleLine(true);
        nm.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(nm, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView pr = new TextView(this);
        pr.setTextSize(9);
        pr.setGravity(Gravity.CENTER);
        box.addView(pr);

        h.box = box; h.iv = iv; h.nm = nm; h.pr = pr; h.newBadge = nb; h.cntBadge = badge;
        box.setTag(h);
        return box;
    }

    private void applyCell(View cell, CardDef d) {
        if (cell == null || d == null || !(cell.getTag() instanceof CellHolder)) return;
        CellHolder h = (CellHolder) cell.getTag();
        boolean on = sel != null && sel.id.equals(d.id);
        h.box.setBackground(roundBg(on ? 0x33F07A18 : 0x14FFFFFF, 7,
                on ? 0xFFF07A18 : 0x1AFFFFFF, on ? 2 : 1));
        loadCard(h.iv, d.id);
        h.nm.setText(d.name == null ? "" : d.name);
        h.newBadge.setVisibility(tab == 0 && isNewCard(d.id) ? View.VISIBLE : View.GONE);
        Integer cnt = whCounts.get(d.id);
        boolean soldOut = tab != 0 && (cnt == null || cnt == 0);
        if (tab != 0 && cnt != null && cnt > 1) {
            h.cntBadge.setText("×" + cnt);
            h.cntBadge.setVisibility(View.VISIBLE);
        } else {
            h.cntBadge.setVisibility(View.GONE);
        }
        int need = tab == 0 ? Store.tradeInNeed(d) : 0;
        h.pr.setText(soldOut ? "已卖空"
                : need > 0 ? ("团刊×" + need)
                : (tab == 0 ? Store.marketPrice(d) : Store.sellPrice(d)) + " 币");
        h.pr.setTextColor(soldOut ? 0xFF6C7686 : (tab == 0 ? (need > 0 ? 0xFF9FD0F0 : C_GOLD) : 0xFF7BD88F));
        h.box.setAlpha(soldOut ? 0.38f : 1f);
    }

    /** 只刷某一格（可见的那一格）：不通知适配器、不请求布局，滚动位置纹丝不动 */    private void refreshCell(int pos) {
        if (pos < 0 || pos >= viewList.size()) return;
        if (pos < cellViews.size()) applyCell(cellViews.get(pos), viewList.get(pos));
    }

    /** 现在网格是自管的 ScrollView，位置天然不动，这个方法只是留个空壳兼容旧调用 */
    private void pinScroll() {
    }

    private int indexOfId(String id) {
        if (id == null) return -1;
        for (int i = 0; i < viewList.size(); i++) if (viewList.get(i).id.equals(id)) return i;
        return -1;
    }
    private void bindGrid() {
        boolean toTop = resetScroll;
        resetScroll = false;
        keepGridScroll = false;
        renderGrid(toTop);
    }

    /** 整格重画：先记下 ScrollView 滚到哪，重画完再放回去（只有切 tab / 换筛选 / 改排序才回顶） */
    private void renderGrid(boolean toTop) {
        if (gridRows == null) return;
        int keepY = (toTop || gridScroll == null) ? 0 : gridScroll.getScrollY();
        gridRows.removeAllViews();
        cellViews.clear();
        int n = viewList.size();
        for (int i = 0; i < n; i += 4) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(0, dp(2), 0, dp(2));
            for (int c = 0; c < 4; c++) {
                int pos = i + c;
                View cell;
                if (pos < n) {
                    cell = buildCellView();
                    applyCell(cell, viewList.get(pos));
                    final int p = pos;
                    cell.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            onCellTap(p);
                        }
                    });
                    cellViews.add(cell);
                } else {
                    cell = new View(this);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(104), 1f);
                lp.setMargins(dp(2), 0, dp(2), 0);
                row.addView(cell, lp);
            }
            gridRows.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        countView.setText("共 " + n + " 张 · 点牌看右侧详情");
        final int y = keepY;
        if (gridScroll != null) {
            gridScroll.post(new Runnable() {
                public void run() {
                    if (gridScroll == null || gridRows == null) return;
                    int max = Math.max(0, gridRows.getHeight() - gridScroll.getHeight());
                    gridScroll.scrollTo(0, Math.min(y, max));
                }
            });
        }
    }

    /** 点一格：只改选中框，不重建列表、不动滚动位置 */
    private void onCellTap(int pos) {
        if (pos < 0 || pos >= viewList.size()) return;
        CardDef prev = sel;
        sel = viewList.get(pos);
        qty = 1;
        if (prev != null && !prev.id.equals(sel.id)) {
            int pi = indexOfId(prev.id);
            if (pi >= 0 && pi < cellViews.size()) applyCell(cellViews.get(pi), viewList.get(pi));
        }
        if (pos < cellViews.size()) applyCell(cellViews.get(pos), viewList.get(pos));
        buildDetail();
    }

    // ================= 右详情 =================

    private void buildDetail() {
        detail.removeAllViews();
        if (sel == null) {
            TextView tip = new TextView(this);
            tip.setText(tab == 2 ? (qinWare ? "大秦仓库里还没有牌\n大秦模式胜利后带回的牌会存在这里"
                    : "普通仓库里还没有牌\n打完对局或买牌后会出现")
                    : "点中间的牌\n查看价格和效果");
            tip.setTextSize(11);
            tip.setTextColor(C_DIM);
            tip.setGravity(Gravity.CENTER);
            tip.setPadding(0, dp(60), 0, 0);
            detail.addView(tip);
            return;
        }

        final CardDef d = sel;
        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackground(roundBg(0xFF0A0E15, 8, 0x1FFFFFFF, 1));
        ImageView big = new ImageView(this);
        loadCard(big, d.id);
        big.setScaleType(ImageView.ScaleType.FIT_CENTER);
        big.setPadding(dp(6), dp(6), dp(6), dp(6));
        wrap.addView(big, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        detail.addView(wrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(150)));

        TextView nm = new TextView(this);
        nm.setText(d.name);
        nm.setTextSize(14);
        nm.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        nm.setTextColor(C_TEXT);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(8);
        detail.addView(nm, nlp);

        TextView st = new TextView(this);
        st.setText(stars(d.stars));
        st.setTextSize(10);
        st.setTextColor(C_GOLD);
        detail.addView(st);

        LinearLayout tags = new LinearLayout(this);
        tags.setOrientation(LinearLayout.HORIZONTAL);
        tags.setPadding(0, dp(5), 0, 0);
        tags.addView(tag(typeName(d), 0x33F07A18, 0xFFFFC48A, 0xFFFFD9AE));
        if (isNewCard(d.id)) tags.addView(tag("新上架", 0x33E94560, 0x99E94560, 0xFFFF9FAE));
        detail.addView(tags);

        String eff = effectText(d);
        if (eff.length() > 0) {
            TextView de = new TextView(this);
            de.setText(eff);
            de.setTextSize(10);
            de.setTextColor(0xFFAEB6C6);
            de.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = dp(8);
            detail.addView(de, dlp);
        }

        if (d.lore != null && !d.lore.trim().isEmpty()) {
            TextView loreTv = new TextView(this);
            loreTv.setText(d.lore);
            loreTv.setTextSize(10);
            loreTv.setTextColor(0xFF7E8899);
            loreTv.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams lrlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lrlp.topMargin = dp(6);
            detail.addView(loreTv, lrlp);
        }

        detail.addView(divider());

        qtyTradeIn = 0;
        if (tab == 0 && Store.tradeInNeed(d) > 0) {
            // 超级棉手套这类：五中币买不到，只能拿团刊换
            int need = Store.tradeInNeed(d);
            qtyTradeIn = need;
            int haveTk = Store.tradeInHave(this, d);
            detail.addView(kv("单价", "五中币买不到", C_DIM));
            detail.addView(kv("兑换价", need + " 张团刊", 0xFF9FD0F0));
            detail.addView(kv("已拥有", Store.countOf(this, d.id) + " 张", C_DIM));
            detail.addView(kv("仓库团刊", haveTk + " 张", haveTk >= need ? C_TEXT : 0xFFE9857A));
            final TextView sumBuy = valueText((need * qty) + " 张团刊", 0xFF9FD0F0);
            final TextView actBuy = (TextView) actionBtn(
                    haveTk >= need ? ("兑换 · " + (need * qty) + " 团刊") : "仓库里没有团刊",
                    haveTk >= need ? 0xFF2F6FA3 : C_PANEL2, 0xFFFFFFFF, new View.OnClickListener() {
                        public void onClick(View v) { doBuy(d); }
                    });
            detail.addView(qtyRow(true, need, "兑换", sumBuy, actBuy));
            detail.addView(kvRow("合计", sumBuy));
            detail.addView(actBuy);
        } else if (tab == 0) {
            detail.addView(kv("单价", Store.marketPrice(d) + " 五中币", C_GOLD));
            detail.addView(kv("在售", "充足", C_TEXT));
            detail.addView(kv("已拥有", Store.countOf(this, d.id) + " 张", C_DIM));
            final int unitBuy = Store.marketPrice(d);
            final TextView sumBuy = valueText(unitBuy * qty + " 五中币", C_GOLD);
            final TextView actBuy = (TextView) actionBtn("购买 · " + (unitBuy * qty) + " 币",
                    C_ORANGE, 0xFF221000, new View.OnClickListener() {
                        public void onClick(View v) { doBuy(d); }
                    });
            detail.addView(qtyRow(true, unitBuy, "购买", sumBuy, actBuy));
            detail.addView(kvRow("合计", sumBuy));
            detail.addView(actBuy);
        } else {
            int have = Store.countOf(this, d.id, qinWare);
            detail.addView(kv("出售单价", Store.sellPrice(d) + " 五中币", 0xFF7BD88F));
            detail.addView(kv("仓库持有", have + " 张", C_TEXT));
            if (tab == 1) {
                final int unitSell = Store.sellPrice(d);
                final TextView sumSell = valueText(unitSell * qty + " 五中币", 0xFF7BD88F);
                final TextView actSell = (TextView) actionBtn("出售 · " + (unitSell * qty) + " 币",
                        0xFF2FA35A, 0xFFFFFFFF, new View.OnClickListener() {
                            public void onClick(View v) { doSell(d); }
                        });
                detail.addView(qtyRow(false, unitSell, "出售", sumSell, actSell));
                detail.addView(kvRow("合计", sumSell));
                detail.addView(actSell);
            } else {
                detail.addView(tipLine("仓库模式仅查看，切到「卖牌」可以出手"));
            }
        }
    }

    private TextView valueText(String v, int color) {
        TextView tv = new TextView(this);
        tv.setText(v);
        tv.setTextSize(10);
        tv.setTextColor(color);
        return tv;
    }

    private View kvRow(String k, TextView value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, 0);
        TextView kt = new TextView(this);
        kt.setText(k);
        kt.setTextSize(9.5f);
        kt.setTextColor(C_DIM);
        row.addView(kt, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(value);
        return row;
    }

    /** 数量行：数字框可以直接输入，也能点 +/-；改动时同步刷新合计和按钮 */
    private View qtyRow(final boolean buy, final int unit, final String verb,
                        final TextView sumView, final TextView actView) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(8), 0, dp(2));

        TextView label = new TextView(this);
        label.setText("数量");
        label.setTextSize(9);
        label.setTextColor(C_DIM);
        row.addView(label, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView minus = stepBtn("-");
        final EditText num = new EditText(this);
        num.setText(String.valueOf(qty));
        num.setTextSize(11);
        num.setTextColor(C_TEXT);
        num.setGravity(Gravity.CENTER);
        num.setSingleLine(true);
        num.setPadding(0, 0, 0, 0);
        num.setBackground(roundBg(0xFF0A0E15, 5, C_STROKE, 1));
        num.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        num.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        TextView plus = stepBtn("+");
        final EditText box = num;

        final Runnable sync = new Runnable() {
            public void run() {
                int total = unit * qty;
                boolean tk = buy && qtyTradeIn > 0;
                if (sumView != null) sumView.setText(tk ? total + " 张团刊" : total + " 五中币");
                if (actView != null) actView.setText(tk ? verb + " · " + total + " 团刊"
                        : verb + " · " + total + " 币");
            }
        };

        minus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setQty(qty - 1, buy);
                box.setText(String.valueOf(qty));
                box.setSelection(box.getText().length());
            }
        });
        plus.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setQty(qty + 1, buy);
                box.setText(String.valueOf(qty));
                box.setSelection(box.getText().length());
            }
        });
        box.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable e) {
                if (qtySyncing) return;
                String t = e.toString().trim();
                if (t.length() == 0) return;
                int v;
                try { v = Integer.parseInt(t); } catch (Exception ex) { v = qty; }
                int max = maxQty(unit, buy);
                if (v < 1) v = 1;
                if (v > max) v = max;
                qty = v;
                sync.run();
                // 输入的数超过上限就把它夹回真值，别让框里跟实际成交数量对不上
                if (!t.equals(String.valueOf(v))) {
                    qtySyncing = true;
                    try {
                        box.setText(String.valueOf(v));
                        box.setSelection(box.getText().length());
                    } catch (Exception ignore) {
                    } finally {
                        qtySyncing = false;
                    }
                }
            }
        });
        box.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean has) {
                if (has) return;
                int max = maxQty(unit, buy);
                if (qty < 1) qty = 1;
                if (qty > max) qty = max;
                box.setText(String.valueOf(qty));
                sync.run();
            }
        });

        row.addView(minus, new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(dp(44), dp(24));
        nlp.leftMargin = dp(4);
        nlp.rightMargin = dp(4);
        row.addView(num, nlp);
        row.addView(plus, new LinearLayout.LayoutParams(dp(24), dp(24)));

        // 一键填满：卖牌=仓库持有全卖、买牌=按余额能买多少
        TextView maxBtn = new TextView(this);
        maxBtn.setText("最大");
        maxBtn.setTextSize(9.5f);
        maxBtn.setTextColor(0xFFFFD9AE);
        maxBtn.setGravity(Gravity.CENTER);
        maxBtn.setBackground(roundBg(0x33F07A18, 6, 0xFFFFC48A, 1));
        maxBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                setQty(maxQty(unit, buy), buy);
                box.setText(String.valueOf(qty));
                box.setSelection(box.getText().length());
                sync.run();
            }
        });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(dp(34), dp(24));
        mlp.leftMargin = dp(4);
        row.addView(maxBtn, mlp);
        return row;
    }

    private TextView stepBtn(String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(12);
        tv.setTextColor(C_TEXT);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(roundBg(C_PANEL2, 5, C_STROKE, 1));
        return tv;
    }

    /** 这张牌最多能买多少（按余额）/ 能卖多少（按仓库存量） */
    private int maxQty(int unit, boolean buy) {
        int max;
        if (buy && qtyTradeIn > 0) {
            max = Math.max(1, Store.tradeInHave(this, sel) / Math.max(1, qtyTradeIn));
        } else if (buy) {
            max = Math.max(1, Store.coins(this) / Math.max(1, unit));
        } else {
            max = Math.max(1, sel == null ? 1 : Store.countOf(this, sel.id, qinWare));
        }
        if (max > 999) max = 999;
        return max;
    }

    private void setQty(int q, boolean buy) {
        if (sel == null) return;
        int unit = buy ? (qtyTradeIn > 0 ? qtyTradeIn : Store.marketPrice(sel))
                : Store.sellPrice(sel);
        int max = maxQty(unit, buy);
        if (q < 1) q = 1;
        if (q > max) q = max;
        qty = q;
    }

    private View kv(String k, String v, int vColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, 0);
        TextView kt = new TextView(this);
        kt.setText(k);
        kt.setTextSize(9.5f);
        kt.setTextColor(C_DIM);
        row.addView(kt, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView vt = new TextView(this);
        vt.setText(v);
        vt.setTextSize(10);
        vt.setTextColor(vColor);
        row.addView(vt);
        return row;
    }

    private View tag(String text, int bg, int stroke, int fg) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(8.5f);
        tv.setTextColor(fg);
        tv.setPadding(dp(6), dp(2), dp(6), dp(2));
        tv.setBackground(roundBg(bg, 4, stroke, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(5);
        tv.setLayoutParams(lp);
        return tv;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0x1AFFFFFF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(2);
        v.setLayoutParams(lp);
        return v;
    }

    private View tipLine(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(9);
        tv.setTextColor(C_DIM);
        tv.setPadding(0, dp(10), 0, 0);
        return tv;
    }

    private View actionBtn(String text, int bg, int fg, View.OnClickListener click) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        tv.setTextColor(fg);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(roundBg(bg, 8, 0x66FFFFFF, 1));
        UiKit.elevation(tv, dp(3));
        tv.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        lp.topMargin = dp(9);
        tv.setLayoutParams(lp);
        return tv;
    }

    private String stars(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append("★");
        return sb.toString();
    }

    private String typeName(CardDef d) {
        boolean atk = d.hasAttack();
        boolean def = defOnly(d);
        if (atk && def) return "攻防牌";
        if (atk) return "攻击牌";
        if (def) return "防御牌";
        return "功能牌";
    }

    private String effectText(CardDef d) {
        StringBuilder sb = new StringBuilder();
        for (Skill s : d.skills) {
            if (s.text == null || s.text.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append("\n");
            sb.append("· ").append(s.text.trim());
        }
        return sb.toString();
    }

    // ================= 交易 =================

    private void doBuy(final CardDef d) {
        int need = Store.tradeInNeed(d);
        if (need > 0) {
            // 只能用团刊换：不花五中币，扣团刊
            String tkId = Store.tradeInCardId(d);
            int haveTk = Store.tradeInHave(this, d);
            int can = haveTk / need;
            if (can < 1) {
                Toast.makeText(this, "仓库里没有团刊，这牌只能用团刊换（对局赢了能带一张出来）",
                        Toast.LENGTH_LONG).show();
                return;
            }
            int n = Math.min(qty, can);
            int got = 0;
            for (int i = 0; i < n; i++) {
                if (!Store.removeOne(this, tkId)) break;
                Store.addCard(this, d);
                got++;
            }
            if (got > 0) {
                java.util.List<UiKit.RewardItem> rewards = new java.util.ArrayList<UiKit.RewardItem>();
                rewards.add(rewardCard(d, got));
                UiKit.rewardDialog(this, "获得物品", rewards, null);
            }
            qty = 1;
            keepGridScroll = true;
            pendingSelIndex = indexOfSel();
            refreshAll();
            return;
        }
        final int total = Store.marketPrice(d) * qty;
        if (Store.coins(this) < total) {
            Toast.makeText(this, "五中币不够，还差 " + (total - Store.coins(this)), Toast.LENGTH_SHORT).show();
            return;
        }
        if (!Store.spendCoins(this, total)) {
            Toast.makeText(this, "五中币不够", Toast.LENGTH_SHORT).show();
            return;
        }
        for (int i = 0; i < qty; i++) Store.addCard(this, d);
        java.util.List<UiKit.RewardItem> rewards = new java.util.ArrayList<UiKit.RewardItem>();
        rewards.add(rewardCard(d, qty));
        UiKit.rewardDialog(this, "获得物品", rewards, null);
        qty = 1;
        keepGridScroll = true;
        pendingSelIndex = indexOfSel();
        refreshAll();
    }

    private void doSell(CardDef d) {
        int have = Store.countOf(this, d.id, qinWare);
        if (have < 1) {
            Toast.makeText(this, "仓库里没有这张了", Toast.LENGTH_SHORT).show();
            keepGridScroll = true;
            pendingSelIndex = indexOfSel();
            refreshAll();
            return;
        }
        int n = Math.min(qty, have);
        int earned = 0;
        for (int i = 0; i < n; i++) {
            if (!Store.removeOne(this, d.id, qinWare)) break;
            earned += Store.sellPrice(d);
        }
        Store.addCoins(this, earned);
        java.util.List<UiKit.RewardItem> rewards = new java.util.ArrayList<UiKit.RewardItem>();
        rewards.add(new UiKit.RewardItem(R.drawable.biz_coin, "+" + earned, "五中币"));
        UiKit.rewardDialog(this, "获得物品", rewards, null);
        qty = 1;
        int left = Store.countOf(this, d.id, qinWare);
        int pos = indexOfId(d.id);
        if (left <= 0) {
            // 卖空了：这张从列表里直接消失（用户要的就是消失），只删这一格
            if (pos >= 0 && pos < viewList.size()) {
                viewList.remove(pos);
                whCounts.remove(d.id);
            }
            if (sel != null && sel.id.equals(d.id)) {
                // 选中接着选它原来那一格（末尾就退一格）
                int next = Math.min(pos, viewList.size() - 1);
                sel = next >= 0 && next < viewList.size() ? viewList.get(next) : null;
                qty = 1;
            }
            renderGrid(false);    // 重画（ScrollView 位置自己保住，不回到顶部）
        } else {
            whCounts.put(d.id, left);
            refreshCell(pos);     // 还有剩：只刷这一格的 ×N
        }
        countView.setText("共 " + viewList.size() + " 张 · 点牌看右侧详情");
        coinView.setText("五中币 " + Store.coins(this));
        buildDetail();
    }

    /** 当前选中牌在网格里的位置，找不到返回 -1 */
    private int indexOfSel() {
        if (sel == null) return -1;
        for (int i = 0; i < viewList.size(); i++) {
            if (viewList.get(i).id.equals(sel.id)) return i;
        }
        return -1;
    }

    private void claimDaily() {
        if (Store.dailyClaimedToday(this)) {
            Toast.makeText(this, "今天已经领过啦，明天再来", Toast.LENGTH_SHORT).show();
            return;
        }
        CardDef d = Store.randomDailyCard(this);
        if (d == null) {
            Toast.makeText(this, "今天的礼包暂时没有可领的牌", Toast.LENGTH_SHORT).show();
            return;
        }
        Store.addCard(this, d);
        Store.markDailyClaimed(this);
        java.util.List<UiKit.RewardItem> rewards = new java.util.ArrayList<UiKit.RewardItem>();
        rewards.add(rewardCard(d, 1));
        UiKit.rewardDialog(this, "获得物品", rewards, null);
        refreshAll();
    }

    private void trySellSelected() {
        final Map<String, Integer> wh = Store.warehouse(this, qinWare);
        if (wh.isEmpty()) {
            Toast.makeText(this, "仓库是空的，没有可卖的牌", Toast.LENGTH_SHORT).show();
            return;
        }
        final List<String> ids = new ArrayList<String>();
        final List<String> labels = new ArrayList<String>();
        for (Map.Entry<String, Integer> e : wh.entrySet()) {
            CardDef d = Store.byId(e.getKey());
            if (d == null) continue;
            int n = e.getValue() == null ? 1 : e.getValue();
            ids.add(d.id);
            labels.add(d.name + " ×" + n + "　单价 " + Store.sellPrice(d) + " 币");
        }
        if (ids.isEmpty()) {
            Toast.makeText(this, "仓库是空的，没有可卖的牌", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] items = labels.toArray(new String[0]);
        final boolean[] checked = new boolean[ids.size()];
        for (int i = 0; i < checked.length; i++) checked[i] = true;

        final Dialog[] dref = new Dialog[1];
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(UiKit.dialogHeader(this, "选择要转卖的牌", "取消勾选的留在仓库",
                new Runnable() { public void run() { if (dref[0] != null) dref[0].dismiss(); } }));
        page.addView(UiKit.divider(this));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(false);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 10), UiKit.dp(this, 16), UiKit.dp(this, 8));
        final TextView[] boxes = new TextView[items.length];
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(UiKit.dp(this, 13), UiKit.dp(this, 10), UiKit.dp(this, 13), UiKit.dp(this, 10));
            row.setBackground(UiKit.round(0x16FFFFFF, 10, 0x22A9C6E8, 1, this));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = UiKit.dp(this, 6);
            row.setLayoutParams(rlp);

            TextView label = UiKit.text(this, items[i], 11.5f, UiKit.TEXT, false);
            label.setLineSpacing(UiKit.dp(this, 2), 1f);
            row.addView(label, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            final TextView box = UiKit.text(this, "✓", 14, 0xFF101820, true);
            box.setGravity(Gravity.CENTER);
            box.setBackground(UiKit.round(UiKit.GREEN, 7, 0x66FFFFFF, 1, this));
            row.addView(box, new LinearLayout.LayoutParams(UiKit.dp(this, 26), UiKit.dp(this, 26)));
            boxes[i] = box;

            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    checked[idx] = !checked[idx];
                    paintCheck(box, checked[idx]);
                }
            });
            list.addView(row);
        }
        sv.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        page.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 8), UiKit.dp(this, 16), UiKit.dp(this, 14));
        TextView all = UiKit.button(this, "全不选");
        all.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                boolean anyOff = false;
                for (boolean b : checked) if (!b) { anyOff = true; break; }
                boolean target = anyOff;
                for (int i = 0; i < checked.length; i++) {
                    checked[i] = target;
                    paintCheck(boxes[i], target);
                }
                ((TextView) v).setText(target ? "全不选" : "全选");
            }
        });
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, UiKit.dp(this, 44), 0.9f);
        alp.rightMargin = UiKit.dp(this, 6);
        foot.addView(all, alp);
        TextView cancel = UiKit.button(this, "取消");
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (dref[0] != null) dref[0].dismiss();
        }});
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, UiKit.dp(this, 44), 0.9f);
        clp.rightMargin = UiKit.dp(this, 6);
        foot.addView(cancel, clp);
        TextView sell = UiKit.primary(this, "转卖选中");
        sell.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Map<String, Integer> remain = new LinkedHashMap<String, Integer>();
                int soldCards = 0, earned = 0;
                for (int i = 0; i < ids.size(); i++) {
                    String id = ids.get(i);
                    int n = wh.get(id) == null ? 1 : wh.get(id);
                    if (!checked[i]) { remain.put(id, n); continue; }
                    CardDef d = Store.byId(id);
                    if (d == null) continue;
                    soldCards += n;
                    earned += Store.sellPrice(d) * n;
                }
                if (soldCards == 0) {
                    Toast.makeText(MarketActivity.this, "没有选中任何牌", Toast.LENGTH_SHORT).show();
                    return;
                }
                Store.saveWarehouse(MarketActivity.this, remain, qinWare);
                Store.addCoins(MarketActivity.this, earned);
                keepGridScroll = true;   // 转卖完也停在原地，别弹回最顶
                pendingSelIndex = -1;
                sel = null;
                refreshAll();
                if (dref[0] != null) dref[0].dismiss();
                java.util.List<UiKit.RewardItem> rewards = new java.util.ArrayList<UiKit.RewardItem>();
                rewards.add(new UiKit.RewardItem(R.drawable.biz_coin, "+" + earned, "五中币"));
                UiKit.rewardDialog(MarketActivity.this, "获得物品", rewards, null);
            }
        });
        foot.addView(sell, new LinearLayout.LayoutParams(0, UiKit.dp(this, 44), 1.2f));
        page.addView(foot);

        Dialog d = UiKit.dialog(this, page, 0.84f, 0.86f);
        dref[0] = d;
    }

    // ================= 小工具 =================

    private GradientDrawable roundBg(int color, int radiusDp, int stroke, int strokeW) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (strokeW > 0) g.setStroke(dp(strokeW), stroke);
        return g;
    }

    private int drawableId(String name) {
        // 资源名不能以数字开头，502胶水的 drawable 文件加了 n 前缀
        String resName = "502jiaoshui".equals(name) ? "n502jiaoshui" : ("naichabing".equals(name) ? "mixuebingbingnaicha" : name);
        int id = getResources().getIdentifier(resName, "drawable", getPackageName());
        return id == 0 ? R.drawable.placeholder_card : id;
    }

    /** 卡面：内置牌走 drawable，实验室自定义牌走玩家从相册传的图 */
    private void loadCard(android.widget.ImageView iv, String id) {
        String resName = "502jiaoshui".equals(id) ? "n502jiaoshui" : ("naichabing".equals(id) ? "mixuebingbingnaicha" : id);
        int res = getResources().getIdentifier(resName, "drawable", getPackageName());
        if (res != 0) {
            iv.setImageResource(res);
            return;
        }
        android.graphics.Bitmap mb = Mods.bitmap(this, id);
        if (mb != null) {
            iv.setImageBitmap(mb);
            return;
        }
        iv.setImageResource(R.drawable.placeholder_card);
    }

    /** 奖励弹窗里的牌格：内置牌走 drawable，自定义牌走相册图，兜底占位牌 */
    private UiKit.RewardItem rewardCard(CardDef d, int qty) {
    String resName = "502jiaoshui".equals(d.id) ? "n502jiaoshui" : ("naichabing".equals(d.id) ? "mixuebingbingnaicha" : d.id);
    int res = getResources().getIdentifier(resName, "drawable", getPackageName());
    if (res != 0) return new UiKit.RewardItem(res, "×" + qty, d.name);
    android.graphics.Bitmap mb = Mods.bitmap(this, d.id);
    if (mb != null) return new UiKit.RewardItem(mb, "×" + qty, d.name);
    return new UiKit.RewardItem(R.drawable.placeholder_card, "×" + qty, d.name);
    }

    private void paintCheck(TextView box, boolean on) {
        if (box == null) return;
        box.setText(on ? "✓" : "");
        box.setTextColor(0xFF101820);
        box.setBackground(on
                ? UiKit.round(UiKit.GREEN, 7, 0x66FFFFFF, 1, this)
                : UiKit.round(0xFF0B1119, 7, 0x44A9C6E8, 1, this));
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
