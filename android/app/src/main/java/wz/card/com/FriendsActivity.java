package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** 好友页（手机版）：我的 ID / 加好友 / 申请 / 好友列表（在线-在房间）/ 最近一起玩 */
public class FriendsActivity extends Activity implements PeerBus.Listener {

    private LinearLayout content;
    private TextView tipView;
    private PeerBus bus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Fullscreen.apply(this);
        MainActivity.applyOrientation(this);

        if (NetManager.appCtx == null) NetManager.appCtx = getApplicationContext();
        String id = AccountManager.currentId(this);
        String nm = MainActivity.nameOf(this);
        bus = PeerBus.get();
        bus.addListener(this);
        bus.start(this, id, nm);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.BG);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(10), dp(10), dp(14), dp(6));
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(24);
        back.setTextColor(UiKit.TEXT);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back, new LinearLayout.LayoutParams(dp(30), dp(34)));

        LinearLayout tcol = new LinearLayout(this);
        tcol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("好友");
        title.setTextColor(UiKit.TEXT);
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        tcol.addView(title);
        tipView = new TextView(this);
        tipView.setText("好友服务连接中…");
        tipView.setTextColor(UiKit.DIM);
        tipView.setTextSize(9);
        tcol.addView(tipView);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(6);
        top.addView(tcol, tlp);
        root.addView(top);

        ScrollView sv = new ScrollView(this);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(4), dp(14), dp(24));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        MenuMusic.ensure(this);
        bus.addListener(this);
        tipView.setText(bus.isConnected() ? "好友服务已连接" : "好友服务连接中…");
        rebuild();
    }

    @Override
    protected void onDestroy() {
        bus.removeListener(this);
        super.onDestroy();
    }

    // ===== 界面 =====
    private void rebuild() {
        if (content == null) return;
        content.removeAllViews();
        String meId = bus.accId().length() > 0 ? bus.accId() : AccountManager.currentId(this);
        tipView.setText(bus.isConnected() ? "好友服务已连接" : "好友服务连接中…");
        tipView.setTextColor(bus.isConnected() ? UiKit.GREEN : UiKit.DIM);

        // 我的 ID
        LinearLayout mine = card();
        TextView l1 = label("我的好友 ID", UiKit.DIM, 11);
        mine.addView(l1);
        LinearLayout idRow = new LinearLayout(this);
        idRow.setOrientation(LinearLayout.HORIZONTAL);
        idRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView idv = new TextView(this);
        idv.setText(meId);
        idv.setTextColor(UiKit.GOLD);
        idv.setTextSize(17);
        idv.setTypeface(Typeface.MONOSPACE);
        idRow.addView(idv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView copy = chip("复制", 0x22FFFFFF, UiKit.TEXT);
        copy.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { copyId(); }
        });
        idRow.addView(copy);
        LinearLayout.LayoutParams irp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        irp.topMargin = dp(6);
        mine.addView(idRow, irp);
        mine.addView(label("把这个 ID 发给同学，他就能加你好友", UiKit.FAINT, 10));
        content.addView(mine);

        // 加好友
        LinearLayout add = card();
        add.addView(label("加好友：输入对方的 ID", UiKit.DIM, 11));
        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        final EditText input = new EditText(this);
        input.setHint("例如 PC-1A262533991");
        input.setHintTextColor(UiKit.FAINT);
        input.setTextColor(UiKit.TEXT);
        input.setTextSize(13);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setBackground(UiKit.round(0x1AFFFFFF, 10, 0x22A9C6E8, 1, this));
        input.setPadding(dp(10), dp(7), dp(10), dp(7));
        addRow.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView go = chip("发申请", 0xFF2D7DF6, 0xFFFFFFFF);
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String to = input.getText().toString().trim();
                if (to.length() < 3) {
                    Toast.makeText(FriendsActivity.this, "ID 不对", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (to.equalsIgnoreCase(bus.accId())) {
                    Toast.makeText(FriendsActivity.this, "不能加自己", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (!bus.isConnected()) {
                    Toast.makeText(FriendsActivity.this, "好友服务还没连上，等两秒再试", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (Friends.isFriend(FriendsActivity.this, to)) {
                    Toast.makeText(FriendsActivity.this, "你们已经是好友了", Toast.LENGTH_SHORT).show();
                    return;
                }
                bus.sendRequest(to);
                input.setText("");
                Toast.makeText(FriendsActivity.this, "申请已发出，等对方同意", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.leftMargin = dp(8);
        addRow.addView(go, glp);
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        arp.topMargin = dp(6);
        add.addView(addRow, arp);
        content.addView(add);

        // 申请
        List<Friends.F> reqs = Friends.reqs(this);
        if (!reqs.isEmpty()) {
            content.addView(section("好友申请 " + reqs.size()));
            for (final Friends.F f : reqs) {
                LinearLayout c = card();
                c.addView(label(f.name + "（" + f.id + "）想加你为好友", UiKit.TEXT, 13));
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.END);
                TextView ignore = chip("忽略", 0x22FFFFFF, UiKit.DIM);
                ignore.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        Friends.removeReq(FriendsActivity.this, f.id);
                        rebuild();
                    }
                });
                row.addView(ignore);
                final TextView ok = chip("同意", 0xFF27AE60, 0xFFFFFFFF);
                ok.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        Friends.add(FriendsActivity.this, f.id, f.name);
                        bus.sendAccept(f.id);
                        bus.watch(f.id);
                        Toast.makeText(FriendsActivity.this, "已同意，现在可以拉他进房", Toast.LENGTH_SHORT).show();
                        rebuild();
                    }
                });
                LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                okp.leftMargin = dp(8);
                row.addView(ok, okp);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.topMargin = dp(8);
                c.addView(row, rp);
                content.addView(c);
            }
        }

        // 好友列表
        List<Friends.F> friends = Friends.list(this);
        content.addView(section("我的好友 " + friends.size()));
        if (friends.isEmpty()) {
            content.addView(label("还没有好友。把上面的 ID 发给同学，或去「最近一起玩」加刚才的队友。", UiKit.FAINT, 12));
        }
        for (final Friends.F f : friends) {
            bus.watch(f.id);
            PeerBus.Pres p = bus.presOf(f.id);
            LinearLayout c = card();

            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView dot = new TextView(this);
            dot.setText("●");
            dot.setTextSize(12);
            dot.setTextColor(p.state == 0 ? 0xFF5C6B80 : (p.state == 2 ? 0xFF4A9EFF : 0xFF3FBF72));
            head.addView(dot);
            TextView name = new TextView(this);
            name.setText(f.name + (f.note != null && f.note.length() > 0 ? "（" + f.note + "）" : ""));
            name.setTextColor(UiKit.TEXT);
            name.setTextSize(15);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            nlp.leftMargin = dp(6);
            head.addView(name, nlp);
            head.addView(label(stateText(p), UiKit.DIM, 11));
            c.addView(head);
            c.addView(label(f.id, UiKit.FAINT, 10));

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView join = chip("加入房间", 0x334A9EFF, 0xFF9FCBFF);
            join.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    PeerBus.Pres pp = bus.presOf(f.id);
                    if (pp.state != 2 || pp.room.length() == 0) {
                        Toast.makeText(FriendsActivity.this, "他不在房间里", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    joinRoom(pp.room);
                }
            });
            row.addView(join);
            TextView inv = chip("拉进房间", 0x33F07A18, 0xFFFFC08A);
            inv.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    PeerBus.Pres pp = bus.presOf(f.id);
                    if (pp.state == 2) {
                        Toast.makeText(FriendsActivity.this, "他已经在房间里了", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (bus.myState() != 2 || bus.myRoom().length() == 0) {
                        Toast.makeText(FriendsActivity.this, "你还没开房，先建房再拉人", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!bus.isConnected()) {
                        Toast.makeText(FriendsActivity.this, "好友服务还没连上", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    bus.sendInvite(f.id, bus.myRoom(), bus.myMode());
                    Toast.makeText(FriendsActivity.this, "已喊 " + f.name + " 进房", Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ilp.leftMargin = dp(8);
            row.addView(inv, ilp);
            TextView note = chip("备注", 0x22FFFFFF, UiKit.DIM);
            note.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { editNote(f); }
            });
            LinearLayout.LayoutParams nlp2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp2.leftMargin = dp(8);
            row.addView(note, nlp2);
            TextView del = chip("删除", 0x33D94A4A, 0xFFFFB0B0);
            del.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Friends.remove(FriendsActivity.this, f.id);
                    Toast.makeText(FriendsActivity.this, "已删除", Toast.LENGTH_SHORT).show();
                    rebuild();
                }
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = dp(8);
            row.addView(del, dlp);

            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.topMargin = dp(9);
            c.addView(row, rp);
            content.addView(c);
        }

        // 最近一起玩
        List<Friends.F> recent = Friends.recent(this);
        content.addView(section("最近一起玩"));
        if (recent.isEmpty()) {
            content.addView(label("打过一局之后，队友会出现在这里，随手就能加好友。", UiKit.FAINT, 12));
        }
        for (final Friends.F f : recent) {
            LinearLayout c = card();
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new TextView(this);
            name.setText(f.name);
            name.setTextColor(UiKit.TEXT);
            name.setTextSize(14);
            head.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView add2 = chip("加好友", 0xFF2D7DF6, 0xFFFFFFFF);
            add2.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (!bus.isConnected()) {
                        Toast.makeText(FriendsActivity.this, "好友服务还没连上", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    bus.sendRequest(f.id);
                    Toast.makeText(FriendsActivity.this, "申请已发出", Toast.LENGTH_SHORT).show();
                }
            });
            head.addView(add2);
            c.addView(head);
            c.addView(label(f.id, UiKit.FAINT, 10));
            content.addView(c);
        }
    }

    private String stateText(PeerBus.Pres p) {
        if (p.state == 2) return "在 " + (p.room.length() > 0 ? p.room + " 号房" : "房间") + " · " + InviteDialog.modeLabel(p.mode);
        if (p.state == 1) return "在线 · 大厅";
        return "离线";
    }

    private void joinRoom(String code) {
        Intent it = new Intent(this, LobbyActivity.class);
        it.putExtra(LobbyActivity.EXTRA_JOIN_CODE, code);
        it.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(it);
        finish();
    }

    private void editNote(final Friends.F f) {
        final EditText et = new EditText(this);
        et.setText(f.note == null ? "" : f.note);
        et.setSingleLine(true);
        et.setTextColor(UiKit.TEXT);
        et.setHint("例如：同桌、三班老王");
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("给 " + f.name + " 改备注")
                .setView(et)
                .setPositiveButton("保存", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) {
                        Friends.setNote(FriendsActivity.this, f.id, et.getText().toString().trim());
                        rebuild();
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        Fullscreen.applyDialog(this, d);
        d.show();
    }

    private void copyId() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("好友ID", bus.accId()));
            Toast.makeText(this, "已复制 " + bus.accId(), Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "复制失败", Toast.LENGTH_SHORT).show();
        }
    }

    // ===== 小部件 =====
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

    private TextView section(String s) {
        TextView v = label(s, UiKit.DIM, 11);
        v.setPadding(dp(2), dp(8), 0, dp(6));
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

    private TextView chip(String s, int bg, int fg) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextColor(fg);
        v.setTextSize(12);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(11), dp(6), dp(11), dp(6));
        v.setBackground(UiKit.round(bg, 9, 0x00000000, 0, this));
        return v;
    }

    private int dp(float v) { return UiKit.dp(this, v); }

    // ===== PeerBus.Listener =====
    public void onPresence(String id, String name, int state, String room, int mode) {
        rebuild();
    }

    public void onRequest(String id, String name) {
        rebuild();
    }

    public void onAccepted(String id, String name) {
        Toast.makeText(this, name + " 同意了你的好友申请", Toast.LENGTH_SHORT).show();
        rebuild();
    }

    public void onInvite(String id, String name, String code, int mode) {
        InviteDialog.show(this, name, code, mode, new Runnable() {
            public void run() { joinRoom(code); }
        });
    }

    public void onConn(boolean ok) {
        tipView.setText(ok ? "好友服务已连接" : "好友服务连接中…");
        tipView.setTextColor(ok ? UiKit.GREEN : UiKit.DIM);
        if (ok) rebuild();
    }
}
