package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.text.Editable;
import android.text.TextWatcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 市场：买牌进仓库、卖仓库牌换五中币。
 * 市场价 = 星数 × 10，出售价 = 市场价 - 5。
 */
public class MarketActivity extends Activity {
    private TextView coinView;
    private GridView grid;
    private Button shopBtn, whBtn;
    private boolean shopTab = true;
    private TextView tipView;
    private EditText searchBox;

    /** 市场不可购买（雪球会化） */
    private static final String[] MARKET_HIDDEN = { "xueqiu" };

    private final List<CardDef> shopList = new ArrayList<CardDef>();
    private final List<CardDef> whList = new ArrayList<CardDef>();
    private final Map<String, Integer> whCounts = new LinkedHashMap<String, Integer>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MainActivity.applyOrientation(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF0F0F1A);

        // 顶部：返回 + 标题 + 余额
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(8), dp(8), dp(8), dp(8));

        Button back = btn("< 返回");
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back);

        TextView title = new TextView(this);
        title.setText("五中币市场");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(16);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        title.setGravity(Gravity.CENTER);
        title.setLayoutParams(tlp);
        top.addView(title);

        ImageView coinIcon = new ImageView(this);
        coinIcon.setImageResource(R.drawable.biz_coin);
        LinearLayout.LayoutParams cip = new LinearLayout.LayoutParams(dp(46), dp(23));
        cip.rightMargin = dp(4);
        top.addView(coinIcon, cip);

        coinView = new TextView(this);
        coinView.setTextColor(0xFFFFD60A);
        coinView.setTextSize(15);
        top.addView(coinView);
        root.addView(top);

        // Tab
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(8), 0, dp(8), dp(6));
        shopBtn = btn("市场");
        shopBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { shopTab = true; refreshTabs(); }
        });
        whBtn = btn("仓库");
        whBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { shopTab = false; refreshTabs(); }
        });
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        shopBtn.setLayoutParams(hp);
        LinearLayout.LayoutParams hp2 = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        whBtn.setLayoutParams(hp2);
        tabs.addView(shopBtn);
        tabs.addView(whBtn);
        root.addView(tabs);

        // 搜索框
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setPadding(dp(8), 0, dp(8), dp(6));
        searchBox = new EditText(this);
        searchBox.setHint("搜索牌名…");
        searchBox.setTextColor(0xFFFFFFFF);
        searchBox.setHintTextColor(0xFF888899);
        searchBox.setTextSize(13);
        searchBox.setBackgroundColor(0xFF1E1E38);
        searchBox.setSingleLine(true);
        searchRow.addView(searchBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(searchRow);

        grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(dp(6));
        grid.setVerticalSpacing(dp(6));
        grid.setPadding(dp(6), dp(6), dp(6), dp(6));
        grid.setBackgroundColor(0xFF15152A);
        root.addView(grid, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView tip = new TextView(this);
        tipView = tip;
        tip.setTextColor(0xFF888899);
        tip.setTextSize(12);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(4), 0, dp(8));
        root.addView(tip);

        grid.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            public void onItemClick(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (shopTab) tryBuy(shopList.get(pos));
                else trySell(whList.get(pos));
            }
        });

        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { refreshTabs(); }
        });

        setContentView(root);
        refreshTabs();
    }

    private boolean hiddenFromMarket(String id) {
        for (String h : MARKET_HIDDEN) if (h.equals(id)) return true;
        return false;
    }

    private void refreshTabs() {
        shopBtn.setBackgroundColor(shopTab ? 0xFFE94560 : 0xFF33334D);
        whBtn.setBackgroundColor(shopTab ? 0xFF33334D : 0xFFE94560);
        coinView.setText("五中币 " + Store.coins(this));
        if (tipView != null) {
            tipView.setText("余额 " + Store.coins(this) + " 五中币　|　市场价=星数×10，出售价=市场价-5"
                + (shopTab ? "　|　点牌购买" : "　|　点牌出售"));
        }
        shopList.clear();
        whList.clear();
        whCounts.clear();
        final String kw = searchBox.getText().toString().trim().toLowerCase();
        if (shopTab) {
            for (CardDef d : CardLibrary.ALL) {
                if (d == null || d.virtual) continue;
                if (hiddenFromMarket(d.id)) continue;
                if (kw.length() > 0 && !d.name.toLowerCase().contains(kw)) continue;
                shopList.add(d);
            }
        } else {
            for (Map.Entry<String, Integer> e : Store.warehouse(this).entrySet()) {
                CardDef d = Store.byId(e.getKey());
                if (d == null) continue;
                if (kw.length() > 0 && !d.name.toLowerCase().contains(kw)) continue;
                whList.add(d);
                whCounts.put(d.id, e.getValue());
            }
        }
        grid.setAdapter(new android.widget.BaseAdapter() {
            public int getCount() { return shopTab ? shopList.size() : whList.size(); }
            public Object getItem(int pos) { return shopTab ? shopList.get(pos) : whList.get(pos); }
            public long getItemId(int pos) { return pos; }
            public View getView(int pos, View convertView, android.view.ViewGroup parent) {
                CardDef d = shopTab ? shopList.get(pos) : whList.get(pos);
                LinearLayout box = new LinearLayout(MarketActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER_HORIZONTAL);
                box.setPadding(dp(2), dp(2), dp(2), dp(4));
                box.setBackgroundColor(0xFF25254A);

                FrameLayout fl = new FrameLayout(MarketActivity.this);
                ImageView iv = new ImageView(MarketActivity.this);
                iv.setImageResource(drawableId(d.id));
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                fl.addView(iv, new FrameLayout.LayoutParams(dp(64), dp(90)));
                // 仓库页：右上角堆叠数量
                if (!shopTab) {
                    Integer cnt = whCounts.get(d.id);
                    if (cnt != null && cnt > 1) {
                        TextView badge = new TextView(MarketActivity.this);
                        badge.setText("×" + cnt);
                        badge.setTextColor(0xFFFFFFFF);
                        badge.setTextSize(11);
                        badge.setGravity(Gravity.CENTER);
                        badge.setBackgroundColor(0xCC000000);
                        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.WRAP_CONTENT, dp(16));
                        blp.gravity = Gravity.RIGHT | Gravity.TOP;
                        fl.addView(badge, blp);
                    }
                }
                box.addView(fl, new LinearLayout.LayoutParams(dp(64), dp(90)));

                TextView nm = new TextView(MarketActivity.this);
                nm.setText(d.name);
                nm.setTextColor(0xFFFFFFFF);
                nm.setTextSize(10);
                nm.setSingleLine(true);
                box.addView(nm);

                TextView pr = new TextView(MarketActivity.this);
                if (shopTab) {
                    pr.setText(Store.marketPrice(d) + " 币");
                    pr.setTextColor(0xFFFFD60A);
                } else {
                    Integer cnt = whCounts.get(d.id);
                    pr.setText("卖 " + Store.sellPrice(d) + "  共" + (cnt == null ? 1 : cnt));
                    pr.setTextColor(0xFF7BD88F);
                }
                pr.setTextSize(10);
                box.addView(pr);

                TextView act = new TextView(MarketActivity.this);
                act.setText(shopTab ? "购买" : "出售");
                act.setTextSize(10);
                act.setTextColor(0xFFFFFFFF);
                act.setGravity(Gravity.CENTER);
                act.setPadding(0, dp(2), 0, dp(2));
                act.setBackgroundColor(shopTab ? 0xFFE94560 : 0xFF16A085);
                box.addView(act, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                return box;
            }
        });
    }

    private void tryBuy(final CardDef d) {
        final int price = Store.marketPrice(d);
        new AlertDialog.Builder(this)
            .setTitle("购买 " + d.name)
            .setMessage(d.stars + "星  价格 " + price + " 五中币\n当前余额 " + Store.coins(this))
            .setPositiveButton("买下", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dia, int w) {
                    if (!Store.spendCoins(MarketActivity.this, price)) {
                        Toast.makeText(MarketActivity.this, "五中币不够", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Store.addCard(MarketActivity.this, d);
                    Toast.makeText(MarketActivity.this, d.name + " 已放入仓库", Toast.LENGTH_SHORT).show();
                    refreshTabs();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void trySell(final CardDef d) {
        final int price = Store.sellPrice(d);
        final int have = Store.countOf(this, d.id);
        new AlertDialog.Builder(this)
            .setTitle("出售 " + d.name)
            .setMessage(d.stars + "星  " + "仓库有 " + have + " 张\n每张可得 " + price + " 五中币")
            .setPositiveButton("卖 1 张", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface dia, int w) {
                    if (!Store.removeOne(MarketActivity.this, d.id)) {
                        Toast.makeText(MarketActivity.this, "仓库里没有这张了", Toast.LENGTH_SHORT).show();
                        refreshTabs();
                        return;
                    }
                    Store.addCoins(MarketActivity.this, price);
                    Toast.makeText(MarketActivity.this, "卖掉 1 张 " + d.name + "，+" + price + " 五中币", Toast.LENGTH_SHORT).show();
                    refreshTabs();
                }
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private Button btn(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(13);
        b.setBackgroundColor(0xFF33334D);
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        return b;
    }

    private int drawableId(String name) {
        int id = getResources().getIdentifier(name, "drawable", getPackageName());
        return id == 0 ? R.mipmap.ic_launcher : id;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
