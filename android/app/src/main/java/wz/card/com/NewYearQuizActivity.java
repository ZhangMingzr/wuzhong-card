package wz.card.com;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * 新年答题活动：2027 年起自动解锁。一轮 10 题，答对一题 +10000 五中币，
 * 答错该题不计币、其余答对照算；抽题优先抽没答过的，保证历史上不重复，池耗尽再重刷。
 */
public class NewYearQuizActivity extends Activity {

    private static final String PREFS = "wz_prefs";
    private static final String KEY_ANSWERED = "quiz_answered_ids";

    private final List<QuizBank.Item> round = new ArrayList<QuizBank.Item>();
    private final List<String> answeredThisRound = new ArrayList<String>();
    private int idx;
    private int correct;

    private LinearLayout root;
    private TextView progressView;
    private TextView stemView;
    private LinearLayout optionsBox;
    private LinearLayout footBox;
    private boolean locked;

    @Override
    protected void onResume() {
        super.onResume();
        MenuMusic.ensure(this);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout screen = (FrameLayout) UiKit.screen(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 14),
                UiKit.dp(this, 18), UiKit.dp(this, 14));
        screen.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        int year = Calendar.getInstance().get(Calendar.YEAR);
        locked = year < 2027;

        LinearLayout top = UiKit.topBar(this, "新年答题", "2027 年起开放 · 答对一题 +1 万五中币",
                new Runnable() { public void run() { finish(); } });
        root.addView(top);

        if (locked) {
            TextView msg = UiKit.text(this, "活动将在 2027 年自动解锁，现在还不能答题哦。",
                    14f, UiKit.DIM, false);
            msg.setGravity(Gravity.CENTER);
            msg.setPadding(0, UiKit.dp(this, 60), 0, 0);
            root.addView(msg, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            setContentView(screen);
            return;
        }

        progressView = UiKit.title(this, "", 13f);
        stemView = UiKit.text(this, "", 16f, UiKit.TEXT, true);
        stemView.setLineSpacing(UiKit.dp(this, 4), 1f);
        optionsBox = new LinearLayout(this);
        optionsBox.setOrientation(LinearLayout.VERTICAL);
        footBox = new LinearLayout(this);
        footBox.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout card = UiKit.panel(this, 16);
        card.setPadding(UiKit.dp(this, 18), UiKit.dp(this, 16),
                UiKit.dp(this, 18), UiKit.dp(this, 16));
        card.addView(progressView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        card.addView(stemView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        svlp.topMargin = UiKit.dp(this, 14);
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(optionsBox);
        card.addView(sv, svlp);

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.topMargin = UiKit.dp(this, 12);
        root.addView(card, clp);
        root.addView(footBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        setContentView(screen);
        startRound();
    }

    private SharedPreferences prefs() {
        return AccountManager.prefs(this, PREFS);
    }

    private Set<String> loadAnswered() {
        Set<String> s = prefs().getStringSet(KEY_ANSWERED, null);
        return s == null ? new HashSet<String>() : new HashSet<String>(s);
    }

    private void startRound() {
        List<QuizBank.Item> all = QuizBank.all();
        Set<String> answered = loadAnswered();
        List<QuizBank.Item> pool = new ArrayList<QuizBank.Item>();
        for (QuizBank.Item it : all) if (!answered.contains(it.id)) pool.add(it);
        if (pool.size() < QuizBank.QUESTIONS_PER_ROUND) {
            // 池耗尽：清空记录，允许重刷
            answered.clear();
            pool = new ArrayList<QuizBank.Item>(all);
        }
        Collections.shuffle(pool, new Random());
        round.clear();
        answeredThisRound.clear();
        int n = Math.min(QuizBank.QUESTIONS_PER_ROUND, pool.size());
        for (int i = 0; i < n; i++) round.add(pool.get(i));
        idx = 0;
        correct = 0;
        renderQuestion();
    }

    private void renderQuestion() {
        footBox.removeAllViews();
        optionsBox.removeAllViews();
        final QuizBank.Item item = round.get(idx);
        progressView.setText("第 " + (idx + 1) + " / " + round.size() + " 题 · 已答对 " + correct + " 题");
        stemView.setText(item.stem);

        for (int i = 0; i < item.options.length; i++) {
            final int opt = i;
            TextView btn = UiKit.button(this, item.options[i]);
            btn.setTextSize(14f);
            btn.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, UiKit.dp(this, 46));
            blp.topMargin = UiKit.dp(this, 10);
            btn.setLayoutParams(blp);
            btn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { onPick(item, opt, btn); }
            });
            optionsBox.addView(btn);
        }
    }

    private void onPick(final QuizBank.Item item, int opt, TextView btn) {
        // 锁定后续点击，避免连点
        for (int i = 0; i < optionsBox.getChildCount(); i++) {
            optionsBox.getChildAt(i).setClickable(false);
        }
        boolean ok = opt == item.answer;
        if (ok) {
            correct++;
            btn.setBackground(UiKit.round(0xFF278353, 10, 0x553FBF72, 1, this));
        } else {
            btn.setBackground(UiKit.round(0xFF9E3030, 10, 0x55D94A4A, 1, this));
            // 亮出正确项
            for (int i = 0; i < optionsBox.getChildCount(); i++) {
                View v = optionsBox.getChildAt(i);
                if (v instanceof TextView && i == item.answer) {
                    v.setBackground(UiKit.round(0xFF278353, 10, 0x553FBF72, 1, this));
                }
            }
        }
        answeredThisRound.add(item.id);
        root.postDelayed(new Runnable() {
            public void run() { next(); }
        }, 650);
    }

    private void next() {
        idx++;
        if (idx < round.size()) {
            renderQuestion();
        } else {
            settle();
        }
    }

    private void settle() {
        // 落库本轮答过的题
        Set<String> answered = loadAnswered();
        answered.addAll(answeredThisRound);
        prefs().edit().putStringSet(KEY_ANSWERED, answered).apply();

        int reward = correct * QuizBank.COINS_PER_CORRECT;
        Store.addCoins(this, reward);

        optionsBox.removeAllViews();
        stemView.setText("本轮结束");
        progressView.setText("答对 " + correct + " / " + round.size() + " 题");

        TextView result = UiKit.text(this, "奖励 " + reward + " 五中币", 22f, UiKit.GOLD, true);
        result.setGravity(Gravity.CENTER);
        result.setPadding(0, UiKit.dp(this, 20), 0, UiKit.dp(this, 20));
        optionsBox.addView(result);

        TextView back = UiKit.button(this, "返回");
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        TextView again = UiKit.primary(this, "再来一轮");
        again.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startRound(); }
        });
        footBox.addView(back, new LinearLayout.LayoutParams(0, UiKit.dp(this, 44), 1f));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, UiKit.dp(this, 44), 1f);
        alp.leftMargin = UiKit.dp(this, 12);
        footBox.addView(again, alp);

        Toast.makeText(this, "已到账 " + reward + " 五中币", Toast.LENGTH_SHORT).show();
    }
}
