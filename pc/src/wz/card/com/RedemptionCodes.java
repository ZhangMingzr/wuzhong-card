package wz.card.com;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 本地兑换码（激活码礼包）PC 版。
 * 码表写死在本机：每个码可领五中币 + 指定稀有牌；按账号隔离，一个码在一个号上只能兑一次。
 * 后续要加新码，直接在 CODES 里加一行即可。和安卓用的是同一份码表。
 */
public class RedemptionCodes {

    /** 一条兑换奖励：五中币数额 + 牌 id 列表 */
    public static class Reward {
        public final int coins;
        public final List<String> cardIds;

        public Reward(int coins, String... cardIds) {
            this.coins = coins;
            this.cardIds = Arrays.asList(cardIds);
        }
    }

    /** 本地写死的码表（码统一大写、去空格后匹配） */
    private static final Map<String, Reward> CODES = new HashMap<String, Reward>();
    static {
        CODES.put("WZ2026", new Reward(500));
        CODES.put("WZ5STAR", new Reward(300, "zhongbiao", "quanti"));
        CODES.put("WZVIP888", new Reward(1000, "football", "jixieyingpan"));
        CODES.put("WZ110K", new Reward(110000));
    }

    /** 兑换结果 */
    public static class Result {
        public boolean ok;
        public String message;
        public int coins;
        public List<String> cardNames = new ArrayList<String>();
    }

    private static String normalize(String code) {
        if (code == null) return "";
        return code.trim().toUpperCase().replaceAll("\\s+", "");
    }

    public static Reward find(String code) { return CODES.get(normalize(code)); }

    /** 执行兑换：校验码 → 防重 → 发币发牌 → 标记已领 */
    public static Result redeem(String code) {
        Result r = new Result();
        String key = normalize(code);
        if (key.length() == 0) { r.message = "请先输入激活码"; return r; }
        Reward reward = CODES.get(key);
        if (reward == null) { r.message = "激活码不对，再核对一下"; return r; }
        if (Store.redeemed(key)) { r.message = "这个码你已经领过啦"; return r; }

        if (reward.coins > 0) {
            Store.addCoins(reward.coins);
            r.coins = reward.coins;
        }
        for (String id : reward.cardIds) {
            CardDef card = Store.byId(id);
            if (card != null && !card.virtual) {
                Store.addCard(card);
                r.cardNames.add(card.name);
            }
        }
        Store.markRedeemed(key);

        r.ok = true;
        StringBuilder sb = new StringBuilder("兑换成功！");
        if (r.coins > 0) sb.append(" 五中币 +").append(r.coins);
        if (!r.cardNames.isEmpty()) sb.append(" 稀有牌：").append(join(r.cardNames));
        r.message = sb.toString();
        return r;
    }

    private static String join(List<String> list) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append("、");
            sb.append(list.get(i));
        }
        return sb.toString();
    }
}
