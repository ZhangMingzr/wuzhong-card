package wz.card.com;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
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
    private FrameLayout menuRoot;
    private RankUpOverlay rankUp;
    @Override
    protected void onResume() {
        super.onResume();
        // 主菜单是方向锚点：返回时重新按设置锁定，不被传感器带偏
        applyOrientation();
        refreshMenu();
        maybeShowRankUp();
        MenuMusic.ensure(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (rankUp != null && menuRoot != null) {
            menuRoot.removeView(rankUp);
            rankUp = null;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        MenuMusic.release();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Fullscreen.apply(this);
        Mods.appCtx = getApplicationContext();
        installCrashLog();
        applyOrientation();
        setContentView(buildMenu());
        showLastCrash();
        handleOpenSettings(getIntent());
        // 更新公告：这一版第一次打开时弹一次，关掉不再显示
        getWindow().getDecorView().postDelayed(new Runnable() {
            public void run() { UpdateNotice.showIfNeeded(MainActivity.this); }
        }, 600);
    }

    // ===== 新版横屏主菜单 =====

    private ImageView menuBg;
    private ImageView menuBg2;
    private int curBgRes = -1;
    private boolean firstMenu = true;
    private int rowH = 56;      // 左侧功能列每行高度（按屏幕自适应）
    private int rowGap = 9;     // 行间距
    private int bgToken = 0;
    private LinearLayout tabRow;
    /** 模式条容器：开关变化时要整条重建 */
    private android.widget.HorizontalScrollView tabScroll;
    /** 当前模式条对应的可见模式签名，用来判断要不要重建 */
    private String tabSig = "";
    private FrameLayout cardLayer;
    private LinearLayout playerPill;
    private android.widget.TextView coinChip;
    private FrameLayout avatarBox;
    private FrameLayout settingsAvatarImageSlot;
    private ImageView settingsAvatarImage;
    private TextView[] settingsAvatarEmojiViews;
    private String[] settingsAvatarEmojiValues;
    private android.widget.TextView rankChip;
    private android.widget.TextView nameView;
    private android.view.View activityGiftBtn;
    private android.widget.TextView activityLabel;
    private final java.util.List<android.widget.FrameLayout> tabViews = new java.util.ArrayList<android.widget.FrameLayout>();
    private final java.util.List<IconView> tabIcons = new java.util.ArrayList<IconView>();
    private final java.util.List<android.widget.TextView> tabTexts = new java.util.ArrayList<android.widget.TextView>();
    /** 每个格子的模式号（自定义模式也记 9） */
    private final java.util.List<Integer> tabModes = new java.util.ArrayList<Integer>();
    /** 自定义格子绑定的模式 id，普通格子是 null */
    private final java.util.List<String> tabCustoms = new java.util.ArrayList<String>();

    private static final String[] MODE_NAMES = {"经典", "极寒", "操场草坪", "排球场", "狂轰乱炸", "大秦（停止维护）", "河流战争", "三国", "大会议室", "自定义（实验室）"};
    private static final String[] MODE_ICONS = {"cards", "snow", "grass", "volley", "bomb", "wall", "cards", "wall", "cards", "cards"};
    private static final int[] MODE_BGS = {R.drawable.menu_bg_classic, R.drawable.menu_bg_snow,
            R.drawable.menu_bg_grass, R.drawable.menu_bg_volley, R.drawable.menu_bg_chaos, R.drawable.menu_bg_qin,
            R.drawable.river_menu, R.drawable.menu_bg_sanguo, R.drawable.menu_bg_meeting, R.drawable.menu_bg_classic};

    /** 经典模式「?」里的完整新手教程（模式列表只显示简短介绍） */
    static final String CLASSIC_GUIDE =
            "【目标】每人 10 点血，血归 0 就出局，最后活着的人赢。2~6 人都能开，没有队友，谁都能打。\n"
            + "【开局】每人 10 点血、10 张手牌；牌堆洗匀后轮流行动。\n"
            + "【轮到你】只能做一件事：出一张牌，或点右下角「不出」结束回合。\n"
            + "1. 点一张手牌选中；攻击牌再点一个对手头像当目标。攻击牌打出去后，对方还能出防御牌挡，没挡住才会掉血。\n"
            + "2. 一张牌有多个用法时会弹选项，选这次要用的那个。\n"
            + "3. 功能牌、装备牌点完直接生效；装备牌会留在战场上持续起作用。\n"
            + "4. 出完自动轮到下一位；不想出牌就点「不出」。\n"
            + "【被打时】屏幕下方会弹防御提示：能防的牌亮着，点它打出去挡；没有或不想用就点「不防」硬吃。防御不占你的回合，挡完牌进弃牌堆。\n"
            + "【手牌】开局 10 张，手牌不设上限；轮到你打出一张牌后，如果手里少于 3 张，会自动补到 10 张。平时不会每回合摸牌，所以手牌要省着用。\n"
            + "【牌面怎么看】\n"
            + "· 星级：稀有度/身价，不代表一定更强。\n"
            + "· 类型：攻击、防御、装备、功能、控制。纯防御牌轮到你时不能主动出，只能挨打时拿出来用；带攻击、功能、装备、控制用法的牌才能主动出。\n"
            + "· 伤害：牌面写「物理」或「魔法」，数字就是伤害；写「真伤」的不能防御。\n"
            + "· 控制：打中后对方跳过下一回合；被控时不能出牌，也不能防御（少数解控牌除外）。\n"
            + "【防御怎么选】写「挡 N 点物理」的只挡物理；写「免疫魔法」的只挡魔法；写「打飞/闪避/砍碎」这类万能防御，攻击和控制都能挡。防御牌一般打出去就没了。\n"
            + "【装备和持续效果】装备牌打出后留在战场，按牌面在每回合或触发时生效；能不能叠加、叠几层，看牌面说明。\n"
            + "【怎么打更容易赢】手里先留 1~2 张防御牌；攻击优先打血最少或手里牌最多的人；控制牌留给下回合要爆发的人；手牌少于 3 张会自动补满，不用怕打空。\n"
            + "【胜负】血归 0 立即出局；最后一人获胜，赢家获得五中币、手牌带回仓库；输了手牌丢失。\n【提醒】每张牌的具体效果以牌面文字为准，这里讲的是通用规则。";

    /** 每个模式的玩法说明（主菜单「?」按钮和「玩法模式」页共用） */
    static final String[] MODE_DESC = {
            "原版规则：每人 10 点血、10 张手牌，轮流出一张牌；被打时可出防御牌；血归 0 出局，活到最后的人赢。\n点主菜单的「?」看完整新手教程：怎么出牌、怎么防御、牌面怎么看、怎么打更容易赢。",
            "开局2回合后随机冻住2张手牌（不能出不能防）\n连续3回合主动出牌会被冻僵，下回合不能出牌\n任意牌可捏成雪球（雪球进手牌、不结束回合，多张可融合），砸1物理伤害，连砸3次变雪人\n雪人不能攻击防御，受物理伤害×2，3回合后融化\n钟表/钟表Pro/竹节人/发射器/木弓/广播/硬盘/U盘/农夫三拳/空水瓶被冻坏，出了没效果；两种钟表冻坏后会变成「坏了的时钟」收回手里\n百岁山冻成冰改为主动攻击2物理伤害，屎一样的铲车直接滑飞、铲车（红星）冰面打滑随机撞死一个人（自己也算）\n睡觉会着凉感染新冠，跑操/扫帚/铁锹可扫雪保暖\n10回合后每回合-1血，棉手套、校服、口罩可免疫",
            "战场是学校绿色的足球场，所有卡牌都能正常使用（没有极寒的冻手/失效规则）\n按「回合」算：所有人各行动一次算 1 回合（我出完牌 → 他出完牌 → 再轮到我，这一圈 = 1 回合）\n第 3、6、9…回合刮一阵大风：随机一个人的随机 2 张手牌被吹飞（直接进弃牌堆）\n第 5、10、15…回合一个足球从远处飞过来：随机砸一个人，-1 真伤，不可防御、不吃护盾，战场会贴出足球牌\n第 6、12、18…回合足球王冲进场：随机砸一个人，-2 真伤，同样不可防御，战场贴出足球王\n第 15 回合这类大风和足球同时来\n节奏比经典模式乱，手牌攒不住的玩家会很难受",
            "战场是室内排球场，无牌限制，所有卡牌都能正常使用\n按「回合」算：所有人各行动一次算 1 回合（我出完牌 → 他出完牌 → 再轮到我，这一圈 = 1 回合）\n第 3、6、9…回合一颗排球飞进场：随机砸中一个玩家，-1 滴血，不可防御，战场贴出排球牌\n第 6、12、18…回合随机一个玩家被指派去捡球，强制被控一回合不能出牌\n第 6 回合排球砸人和捡球会同时发生",
            "战场是学校器材仓库，本局禁用仓库，牌库只有四种：木凳子、铁架子、掉色的垫子、长在桌子上的凳子\n每人 50 血，开局 15 张木凳子 + 5 张掉色垫子 + 3 张桌上凳子 + 2 张铁架子\n手牌上限 25 张，低于 10 张补满 25 张（只补这四种牌）\n第 10 回合后彻底疯狂：所有人控制解除、不能防御也不弹防御界面，随时可以出牌、无回合制，手牌上限 100 张，低于 100 张随机补回 100 张\n长在桌子上的凳子：简单/普通难度非疯狂阶段造成 3 物理伤害，困难难度仍是控人 1 回合；彻底疯狂后桌凳、铁架子都 3 物理、掉色垫子 2 魔法，不再走原控人/消化手牌效果；木凳子仍按原规则",
            "六国争霸战场：固定六人单机对局（训练场同样是六人），不支持联机、不用选人数；本局只开大秦专属仓库：能从大秦仓库取出以前大秦胜利带回的牌，普通仓库的牌取不了；牌库只有大秦专属牌，胜利后手牌存进大秦仓库（和普通仓库分开），可以卖钱\n六单位：钢金甲、火烈鸟、秦军、玩家（玩弓）、农民军、匈奴；匈奴血上限5、无限复活\n秦军死前：钢金甲+火烈鸟一队，玩家+农民军一队；秦军死后各自成队，队友不可互攻\n匈奴出场3回合后撤退（头像变灰），再过3回合满血回归，只打秦军，不打死也能赢\n米粮无粮：除农民军外，血上限剩5点以上才能用食物补血；民以食为天：食物效果×2\n名次按剩余血量排；秦军死后无论输赢至少得30五中币，名次越高奖励越多",
            "战场中间隔着一条河：近战牌扔不过去，只有远程牌能直接打到人\n能隔河直接打人的远程牌：光盘、臭水、新冠病毒、沙包、沙包Pro\n木弓 / 发射器：点它会有两个按钮——「架在河岸边」把它架上岸（之后近战牌能顺着它过河），「造成伤害」直接打 1 物理伤害；不架也能打，而且它俩永远不会掉水\n架上之后能顺着过去的近战牌：粉笔、粉笔头、废笔管、英语老师的小棍、钛合金小手棍、小钢尺、物理老师的小棍、开刃钢尺、钉子、小软尺、圆规、鞭炮\n别的攻击牌也能出，但扔不过河，直接掉进水里（进弃牌堆，洗牌后会回来；钟表能把出过的牌拿回来，掉水的也算）\n回血牌、摸牌照常；英语小卷 / 校牌能挡任何伤害，但这一局不能转给别人，挡完进弃牌堆；墨镜戴上免疫一次魔法，跟我跑点出挡下这一下，各生效一次后被河水冲走\n控制牌只有遥控器、广播、物理老师的小棍能控，其他控制牌照旧掉水里\n复制类 U盘 / 机械硬盘 / 固态硬盘用不了\n钓竿尺系列改钓鱼摸牌：钓竿尺、塑料、开刃、病毒各摸 1 张；钓瓶尺摸 3 张但自己被控一回合；病毒钓竿尺不再传染新冠；开刃钓竿尺防御照旧，但不再攻击；塑料钓竿尺只摸牌\n鲸博鱼 / 哭泣的鲸鱼：普通技能照旧，河流战争里点这张牌会多出一个过河动作，和原本的技能列在一起任选一个\n鲸博鱼「骑着过河」：自选一个人游到他岛上，骑在鲸鱼上腾不出手、这一回合出不了牌；下回合起隔水打这个人不掉水，打其他人照样掉水\n骑在鲸鱼上时挨打：鲸博鱼翻脸把人摔下去（再控一回合、摔掉 2 点血），然后喷水呲打它的人 2 点物理伤害，日志显示「鲸博鱼喷水呲你」；被摔下来就没到他岛上——同岛关系作废，多被控一回合、再掉 2 血，控制结束算游回自己的岛\n上了岛是双方的事：他打你、你打他都不掉水；你们俩谁去打第三个岛上的人，牌照样掉水\n哭泣的鲸鱼「掉水里撞人」：自己扣 2 血、被控一回合，然后它乱撞一个人造成 2 点真伤（挡不住）；不想用这个就选它原本的技能\nAI 同样规则：先出不会掉水的牌，手里有弓 / 发射器先架上，实在没得出了才扔会掉水的攻击牌",
            "三国：固定六人单机对局（训练场同样六人），不支持联机、不用选人数、本局不进仓库\n"
            + "开局先选阵营（蜀军 / 魏军 / 吴军），你占自己阵营一个位，另一个是你的队友；三方各两人\n"
            + "  蜀军：你 + 关兴（张飞顶位）、魏军：曹操 + 夏侯惇、吴军：孙权 + 周瑜\n"
            + "  选魏：你 15 血满血，队友曹操，蜀吴各两人；选蜀/吴：你 10 血（上限 15）\n"
            + "体力：魏 15 血满血，蜀/吴 10 血，上限都是 15；血归 0 阵亡，一方两人全灭，剩下一方统一天下\n"
            + "牌库＝大秦那套专属牌去掉「大秦律法」，每种 8 张；再加 8 种三国锦囊（兵粮寸断 6、过河拆桥 6、控制牌 4、借刀杀人 4、挟天子以令诸侯 3、火烧连营 2、三顾茅庐 2、桃园结义 1），一共 116 张\n"
            + "  兵粮寸断：点名的人下个自己回合不补牌、摸不了牌\n"
            + "  借刀杀人：点名的人立刻去砍另一个人 2 点真伤（前 5 回合不能逼蜀吴互砍）\n"
            + "  挟天子以令诸侯：点名的人弃 1 张手牌；前 5 回合魏军不能主动打出\n"
            + "  控制牌：点名的人这回合出不了牌（免控的牌能挡）\n"
            + "  火烧连营：除吴军外全体真伤，1~5 回合 1 点、6~10 回合 2 点、11 回合起 3 点\n"
            + "  三顾茅庐：抽 2 张留 1 张、另 1 张放回牌堆；前 5 回合蜀吴打出盟友多拿 1 张\n"
            + "  桃园结义：复活阵亡蜀将回满血；蜀军齐了就自己回满、上限 +2；前 5 回合打出吴军摸 1 张\n"
            + "没有常规摸牌，手牌少于 3 张时补到 10 张\n"
            + "回合按「六个人各走一次」算 1 回合：\n"
            + "1~5 回合：三营伤害全部×2；魏、吴每回合各回 1 血；蜀吴同盟，双方不能互相指定（攻击/武器/功能/控制都点不到）\n"
            + "第 6 回合：宣告同盟解除，蜀吴伤害仍×2、最后一次回血，之后吴不再回血\n"
            + "7~10 回合：只有蜀军伤害×2；魏继续每回合回 1 血\n"
            + "11 回合起：没有伤害加成，只剩魏军每回合回 1 血\n"
            + "同一个来源只乘一次，不叠乘；满血不回血\n"
            + "八王之乱：一方统一后不立即结束——统一方转「晋」（血上限+8、每回合回 1 血、伤害常驻×2），被灭方存活者以「诸侯」身份复活（血上限+5），诸侯前 3 回合不能互相攻击、只打晋；晋灭光诸侯算晋胜，诸侯打死晋算诸侯共同获胜",
            "四楼大会议室：牌库只有清洁用品那十一种——抹布、屎一样的抹布、鞋刷子、水盆、马桶、椅子、小苏打、桌子、拖布、粉笔、粉笔头\n"
            + "人数和血量按经典来（每人 10 血），正常开仓库，赢了的牌也能带回仓库\n"
            + "抹布多一个「擦桌子」：一张抹布能擦 3 次，牌面右上角标「剩N」，一回合只能擦一次，擦满三次这块抹布变成屎一样的抹布（擦桌子不结束回合）\n"
            + "每 4 回合老师会来查岗（第 4、8、12…回合结算时）：刚过去的那个回合没擦桌子的人，扣 2 血并控一回合；擦满三次没得擦的人照样查、照样扣\n"
            + "老师还会不定时进门：攻击别人有 25% 概率被当场发现，这次攻击直接作废，自己还控一回合\n"
            + "第 10 回合起会议室闷热，所有人攻击力 -1\n"
            + "抹布和拖布都是小苏打专属防御牌：身上有小苏打时，手里有抹布或拖布就能挡一次，拖布丢掉、抹布挡完脏成屎一样的抹布留在手里",
            "实验室自制玩法：人数（2-6）、所有人血量、手牌上限、开局发牌、牌库来源（全部普通牌 / 只用某个整合包）、能不能开仓库、每几回合全场掉几血，全在实验室里自己填\n"
            + "主菜单选「自定义」进对局，用的就是实验室里「设为当前」的那套模式；实验室里还没建模式时会提示先建一个\n"
            + "自制模式里的牌可以是自己画的牌（整合包），规则和牌都跟着整合包走；联机不认自定义模式",
    };

    public static String modeDesc(int m) {
        if (m < 0 || m >= MODE_DESC.length) return "";
        return MODE_DESC[m];
    }

    private int bgRes(int mode) {
        return MODE_BGS[Math.max(0, Math.min(MODE_BGS.length - 1, mode))];
    }

    private View buildMenu() {
        FrameLayout root = new FrameLayout(this);
        menuRoot = root;

        menuBg = new ImageView(this);
        menuBg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        menuBg.setBackgroundColor(0xFF0B0D12);
        root.addView(menuBg, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 第二层底图：切模式时新图在这里淡入，再换到底层，避免背景“啪”一下跳
        menuBg2 = new ImageView(this);
        menuBg2.setScaleType(ImageView.ScaleType.CENTER_CROP);
        menuBg2.setAlpha(0f);
        root.addView(menuBg2, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 上/下压暗，保证文字看得清
        View topScrim = new View(this);
        android.graphics.drawable.GradientDrawable tg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xB305070B, 0x0005070B});
        topScrim.setBackground(tg);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(150));
        tp.gravity = Gravity.TOP;
        root.addView(topScrim, tp);

        View botScrim = new View(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xCC05070B, 0x0005070B});
        botScrim.setBackground(bg);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(170));
        bp.gravity = Gravity.BOTTOM;
        root.addView(botScrim, bp);

        // 中间手绘牌
        cardLayer = new FrameLayout(this);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        // 牌层避开左侧功能列，横向居中在右侧空白区
        clp.leftMargin = dp(212);
        clp.rightMargin = dp(6);
        root.addView(cardLayer, clp);

        // 标题
        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        titleRow.addView(logo, new LinearLayout.LayoutParams(dp(28), dp(28)));
        android.widget.TextView title = new android.widget.TextView(this);
        title.setText("五中装备牌");
        title.setTextColor(0xFFF3F6FB);
        title.setTextSize(21);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setShadowLayer(6f, 0f, 2f, 0xCC000000);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(9);
        titleRow.addView(title, tlp);

        // 左上角「活动」入口：迷你世界旧版风礼盒图标 + 活动文字，点击领取新号注册福利
        LinearLayout activityBtn = new LinearLayout(this);
        activityBtn.setOrientation(LinearLayout.HORIZONTAL);
        activityBtn.setGravity(Gravity.CENTER_VERTICAL);
        activityBtn.setPadding(dp(9), dp(4), dp(11), dp(4));
        android.graphics.drawable.GradientDrawable actBg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFF9A3E, 0xFFE94560});
        actBg.setCornerRadius(dp(16));
        actBg.setStroke(dp(1), 0xCCFFFFFF);
        activityBtn.setBackground(actBg);
        activityBtn.setClickable(true);
        GiftIconView giftIcon = new GiftIconView(this);
        activityBtn.addView(giftIcon, new LinearLayout.LayoutParams(dp(19), dp(19)));
        android.widget.TextView activityText = new android.widget.TextView(this);
        activityText.setText("活动");
        activityText.setTextColor(0xFFFFFFFF);
        activityText.setTextSize(12);
        activityText.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        activityText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams atlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        atlp.leftMargin = dp(3);
        activityBtn.addView(activityText, atlp);
        activityLabel = activityText;
        UiKit.pressable(activityBtn, new View.OnClickListener() {
            public void onClick(View v) { openActivityGift(); }
        });
        LinearLayout.LayoutParams ablp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(28));
        ablp.leftMargin = dp(12);
        titleRow.addView(activityBtn, ablp);
        activityGiftBtn = activityBtn;

        // 活动右边：实验室（自定义模组：自己画牌、做整合包）
        LinearLayout labBtn = new LinearLayout(this);
        labBtn.setOrientation(LinearLayout.HORIZONTAL);
        labBtn.setGravity(Gravity.CENTER_VERTICAL);
        labBtn.setPadding(dp(10), dp(4), dp(12), dp(4));
        android.graphics.drawable.GradientDrawable labBg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF9B6BFF, 0xFF5B2EA8});
        labBg.setCornerRadius(dp(16));
        labBg.setStroke(dp(1), 0xCCFFFFFF);
        labBtn.setBackground(labBg);
        labBtn.setClickable(true);
        android.widget.TextView labIcon = new android.widget.TextView(this);
        labIcon.setText("⚗");
        labIcon.setTextColor(0xFFFFFFFF);
        labIcon.setTextSize(13);
        labIcon.setGravity(Gravity.CENTER);
        labBtn.addView(labIcon, new LinearLayout.LayoutParams(dp(16), dp(19)));
        android.widget.TextView labText = new android.widget.TextView(this);
        labText.setText("实验室");
        labText.setTextColor(0xFFFFFFFF);
        labText.setTextSize(12);
        labText.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        labText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ltlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ltlp.leftMargin = dp(4);
        labBtn.addView(labText, ltlp);
        UiKit.pressable(labBtn, new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new android.content.Intent(MainActivity.this, LabActivity.class));
                } catch (Throwable t) {
                    android.widget.Toast.makeText(MainActivity.this, "实验室打不开：" + t,
                            android.widget.Toast.LENGTH_SHORT).show();
                }
            }
        });
        LinearLayout.LayoutParams lablp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(28));
        lablp.leftMargin = dp(6);
        titleRow.addView(labBtn, lablp);

        FrameLayout.LayoutParams trp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        trp.gravity = Gravity.TOP | Gravity.LEFT;
        trp.leftMargin = dp(22);
        trp.topMargin = dp(14);
        root.addView(titleRow, trp);

        // 右上玩家条
        playerPill = new LinearLayout(this);
        playerPill.setOrientation(LinearLayout.HORIZONTAL);
        playerPill.setGravity(Gravity.CENTER_VERTICAL);
        playerPill.setPadding(dp(7), dp(5), dp(14), dp(5));
        playerPill.setBackground(roundBg(0x8C0A0C12, 22, 0, 0));
        UiKit.pressable(playerPill, new View.OnClickListener() {
            public void onClick(View v) { openProfile(); }
        });

        avatarBox = new FrameLayout(this);
        avatarBox.setBackground(roundBg(0xFF3C4456, 16, 0x50FFFFFF, 1));
        UiKit.pressable(avatarBox, new View.OnClickListener() {
            public void onClick(View v) { openProfile(); }
        });
        playerPill.addView(avatarBox, new LinearLayout.LayoutParams(dp(30), dp(30)));
        fillAvatar();

        rankChip = new android.widget.TextView(this);
        rankChip.setTextSize(10);
        rankChip.setGravity(Gravity.CENTER);
        rankChip.setPadding(dp(7), dp(2), dp(7), dp(2));
        LinearLayout.LayoutParams rclp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rclp.leftMargin = dp(7);
        playerPill.addView(rankChip, rclp);
        paintRankChip();

        android.widget.TextView pname = new android.widget.TextView(this);
        pname.setText(playerName());
        pname.setTextColor(0xFFF3F6FB);
        pname.setTextSize(13);
        LinearLayout.LayoutParams pnp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pnp.leftMargin = dp(8);
        playerPill.addView(pname, pnp);
        pname.setClickable(true);
        UiKit.pressable(pname, new View.OnClickListener() {
            public void onClick(View v) { openProfile(); }
        });
        nameView = pname;

        ImageView pillCoin = new ImageView(this);
        pillCoin.setImageResource(R.drawable.biz_coin);
        LinearLayout.LayoutParams pcp = new LinearLayout.LayoutParams(dp(30), dp(15));
        pcp.leftMargin = dp(12);
        playerPill.addView(pillCoin, pcp);

        coinChip = new android.widget.TextView(this);
        coinChip.setTextColor(0xFFFFCE6C);
        coinChip.setTextSize(13);
        coinChip.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams ccp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ccp.leftMargin = dp(4);
        playerPill.addView(coinChip, ccp);

        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        pp.gravity = Gravity.TOP | Gravity.RIGHT;
        pp.rightMargin = dp(20);
        pp.topMargin = dp(12);
        root.addView(playerPill, pp);

        // 左侧功能列（训练场 / 联机对战 / 市场 / 图鉴 / 设置）：五行，放不下就在这一列里上下滑
        int screenDp = (int) (getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density);
        int avail = Math.max(110, screenDp - 84 - 78);   // 扣掉顶部留白和底部模式条（模式条已上移）
        rowGap = 6;
        // 五行整体必须塞进可用高度里，否则「设置」会被底边切一半
        rowH = (avail - rowGap * 5) / 5;
        rowH = Math.max(40, Math.min(52, rowH));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        final List<View> rows = new ArrayList<>();
        rows.add(menuRow("target", "训练场", null, false, new View.OnClickListener() {
            public void onClick(View v) { openTrainMode = true; showNumPick(); }
        }));
        rows.add(menuRow("people", "联机对战", null, false, new View.OnClickListener() {
            public void onClick(View v) {
                // 当前模式不支持联机也照样能点进来：不支持的项在房间地图选择里灰掉，不在这里拦
                startActivity(new Intent(MainActivity.this, LobbyActivity.class));
            }
        }));
        rows.add(menuRow("crate", "市场", "交易行 · 挂单", true, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, MarketActivity.class));
            }
        }));
        rows.add(menuRow("cards", "图鉴", "全部牌 · 技能说明", false, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, CodexActivity.class));
            }
        }));
        rows.add(menuRow("gear", "设置", null, false, new View.OnClickListener() {
            public void onClick(View v) { showSettings(); }
        }));
        for (View r : rows) col.addView(r);
        // 主菜单各行错峰入场：淡入 + 上移归位，与按压缩放互不干扰
        for (int i = 0; i < rows.size(); i++) {
            final View r = rows.get(i);
            final int delay = 60 + i * 40;
            r.setAlpha(0f);
            r.setTranslationY(dp(12));
            r.postDelayed(new Runnable() { public void run() {
                r.animate().alpha(1f).translationY(0f).setDuration(220).start();
            } }, delay);
        }

        col.setPadding(0, 0, 0, dp(6));
        android.widget.ScrollView colScroll = new android.widget.ScrollView(this);
        colScroll.setVerticalScrollBarEnabled(false);
        colScroll.setFillViewport(false);
        colScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        colScroll.setClipToPadding(false);
        colScroll.addView(col, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams colp = new FrameLayout.LayoutParams(dp(206), dp(avail));
        colp.gravity = Gravity.TOP | Gravity.LEFT;
        colp.leftMargin = dp(22);
        colp.topMargin = dp(84);
        root.addView(colScroll, colp);

        buildTabRow(root);

        // 右下开始对战
        LinearLayout start = new LinearLayout(this);
        start.setOrientation(LinearLayout.VERTICAL);
        start.setGravity(Gravity.CENTER);
        start.setPadding(dp(18), dp(4), dp(18), dp(4));
        android.graphics.drawable.GradientDrawable sg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{UiKit.mix(0xFFE95808, 0xFFFFFFFF, 0.22f), 0xFFE95808});
        sg.setCornerRadius(dp(10));
        sg.setStroke(dp(1), 0xCCFFCD96);
        start.setBackground(sg);
        start.setElevation(dp(6));

        LinearLayout srow = new LinearLayout(this);
        srow.setOrientation(LinearLayout.HORIZONTAL);
        srow.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.TextView chev = new android.widget.TextView(this);
        chev.setText("›");
        chev.setTextSize(20);
        chev.setTextColor(0xFF3A1A00);
        srow.addView(chev);
        android.widget.TextView st = new android.widget.TextView(this);
        st.setText("开始对战");
        st.setTextSize(18);
        st.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        st.setTextColor(0xFF221000);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stp.leftMargin = dp(6);
        srow.addView(st, stp);
        start.addView(srow);
        android.widget.TextView sub = new android.widget.TextView(this);
        sub.setText("START");
        sub.setTextSize(8);
        sub.setTextColor(0xDD5C2C00);
        start.addView(sub);
        UiKit.pressable(start, new View.OnClickListener() {
            public void onClick(View v) { UiSound.keyClick(MainActivity.this); openTrainMode = false; startBattle(); }
        }, true);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(
                dp(158), dp(56));
        sp.gravity = Gravity.BOTTOM | Gravity.RIGHT;
        sp.rightMargin = dp(22);
        sp.bottomMargin = dp(28);
        root.addView(start, sp);

        // 右下「?」：查看当前模式的玩法说明
        android.widget.TextView help = new android.widget.TextView(this);
        help.setText("?");
        help.setTextSize(18);
        help.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        help.setTextColor(0xFFEAF2FF);
        help.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable hg = new android.graphics.drawable.GradientDrawable();
        hg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        hg.setColor(0xB00A0E17);
        hg.setStroke(dp(2), 0x88A9C6E8);
        help.setBackground(hg);
        help.setElevation(dp(4));
        UiKit.pressable(help, new View.OnClickListener() {
            public void onClick(View v) { showModeHelp(); }
        });
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(dp(44), dp(44));
        hp.gravity = Gravity.BOTTOM | Gravity.RIGHT;
        hp.rightMargin = dp(64);
        hp.bottomMargin = dp(92);
        root.addView(help, hp);

        // 版本号
        android.widget.TextView ver = new android.widget.TextView(this);
        String vn = "1.8.10";
        try { vn = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception ignore) {}
        ver.setText("v" + vn);
        ver.setTextColor(0xB0E0E4EE);
        ver.setTextSize(9);
        FrameLayout.LayoutParams vp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        vp.gravity = Gravity.BOTTOM | Gravity.LEFT;
        vp.leftMargin = dp(24);
        vp.bottomMargin = dp(-2);
        root.addView(ver, vp);
        versionView = ver;

        return root;
    }

    private android.widget.TextView versionView;

    /** 说明弹窗开着时，返回键先关弹窗 */
    @Override
    public void onBackPressed() {
        if (helpOverlay != null) { dismissModeHelp(); return; }
        super.onBackPressed();
    }

    private View helpOverlay;
    private View helpPanel;

    /** 当前模式的玩法说明：自绘卡片 + 淡入弹出动画（不用系统弹窗） */
    private void showModeHelp() {
        if (helpOverlay != null || menuRoot == null) return;
        final int m = Math.max(0, Math.min(MODE_NAMES.length - 1, modeOf(this)));
        String title = (m == 5) ? "大秦（停止维护）" : MODE_NAMES[m];

        final FrameLayout overlay = new FrameLayout(this);
        overlay.setClickable(true);

        // 背景遮罩：点一下关掉
        View scrim = new View(this);
        scrim.setBackgroundColor(0xB0000000);
        scrim.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismissModeHelp(); }
        });
        overlay.addView(scrim, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 说明卡片
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable pg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xF2181F2E, 0xF20A0E16});
        pg.setCornerRadius(dp(18));
        pg.setStroke(dp(1), 0x55A9C6E8);
        panel.setBackground(pg);
        panel.setElevation(dp(16));
        panel.setPadding(dp(22), dp(16), dp(22), dp(14));

        // 标题行：橙色小竖条 + 模式名 + 副标 + 关闭
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(this);
        bar.setBackground(roundBg(0xFFFF8A2B, 2, 0, 0));
        head.addView(bar, new LinearLayout.LayoutParams(dp(4), dp(18)));
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tbp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tbp.leftMargin = dp(10);
        android.widget.TextView t1 = new android.widget.TextView(this);
        t1.setText(title);
        t1.setTextColor(0xFFF3F7FF);
        t1.setTextSize(17);
        t1.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        titleBox.addView(t1);
        android.widget.TextView t2 = new android.widget.TextView(this);
        t2.setText(m == 0 ? "新手教程 · 基础规则" : "玩法说明");
        t2.setTextColor(0xFF8FA6C4);
        t2.setTextSize(10);
        titleBox.addView(t2);
        head.addView(titleBox, tbp);
        View spacer = new View(this);
        head.addView(spacer, new LinearLayout.LayoutParams(0, dp(1), 1f));
        android.widget.TextView close = new android.widget.TextView(this);
        close.setText("×");
        close.setTextSize(17);
        close.setTextColor(0xFFCBD8EC);
        close.setGravity(Gravity.CENTER);
        close.setBackground(roundBg(0x33FFFFFF, 15, 0, 0));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismissModeHelp(); }
        });
        head.addView(close, new LinearLayout.LayoutParams(dp(30), dp(30)));
        panel.addView(head);

        View line = new View(this);
        line.setBackgroundColor(0x33A9C6E8);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        llp.topMargin = dp(12);
        panel.addView(line, llp);

        // 正文
        android.widget.TextView body = new android.widget.TextView(this);
        body.setText(m == 0 ? CLASSIC_GUIDE : modeDesc(m));
        body.setTextSize(13);
        body.setTextColor(0xFFDCE6F5);
        body.setLineSpacing(dp(4), 1f);
        body.setPadding(0, dp(12), dp(2), dp(10));
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        sv.addView(body, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        panel.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 知道了
        android.widget.TextView ok = new android.widget.TextView(this);
        ok.setText("知道了");
        ok.setTextSize(14);
        ok.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        ok.setTextColor(0xFF2A1400);
        ok.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable og = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFFFF9C3E, 0xFFE95808});
        og.setCornerRadius(dp(11));
        og.setStroke(dp(1), 0xCCFFCD96);
        ok.setBackground(og);
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dismissModeHelp(); }
        });
        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.RIGHT);
        LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(dp(104), dp(38));
        okp.topMargin = dp(6);
        foot.addView(ok, okp);
        panel.addView(foot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        int panelW = Math.min((int) (screenW * 0.58f), dp(620));
        panelW = Math.max(panelW, dp(300));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                panelW, FrameLayout.LayoutParams.WRAP_CONTENT);
        plp.gravity = Gravity.CENTER;
        overlay.addView(panel, plp);

        menuRoot.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        helpOverlay = overlay;
        helpPanel = panel;

        // 太长就限制高度，正文里滚动
        panel.post(new Runnable() {
            public void run() {
                int cap = (int) (getResources().getDisplayMetrics().heightPixels * 0.66f);
                int ph = panel.getHeight();
                if (ph > cap) {
                    int rest = ph - sv.getHeight();
                    android.view.ViewGroup.LayoutParams lp2 = sv.getLayoutParams();
                    lp2.height = Math.max(dp(120), cap - rest);
                    sv.setLayoutParams(lp2);
                }
            }
        });

        // 弹出动画：遮罩淡入，卡片从问号按钮方向放大弹起
        scrim.setAlpha(0f);
        scrim.animate().alpha(1f).setDuration(200).start();
        panel.setAlpha(0f);
        panel.setScaleX(0.9f);
        panel.setScaleY(0.9f);
        panel.setTranslationY(dp(22));
        panel.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(240)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
                .start();
    }

    private void dismissModeHelp() {
        final View ov = helpOverlay;
        if (ov == null) return;
        helpOverlay = null;
        View panel = helpPanel;
        helpPanel = null;
        if (panel != null) {
            panel.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).translationY(dp(12))
                    .setDuration(150).start();
        }
        ov.animate().alpha(0f).setDuration(170).withEndAction(new Runnable() {
            public void run() {
                try { ((android.view.ViewGroup) ov.getParent()).removeView(ov); } catch (Throwable ignored) { }
            }
        }).start();
    }

    /** 切模式：新底图淡入盖在旧图上，结束后落到最底层，全程不闪 */
    private void switchBg(final int res) {
        if (menuBg == null || menuBg2 == null) return;
        if (curBgRes == res && !firstMenu) return;
        boolean instant = firstMenu || curBgRes == -1;
        firstMenu = false;
        curBgRes = res;
        if (instant) {
            menuBg.setImageResource(res);
            menuBg2.setAlpha(0f);
            return;
        }
        menuBg2.animate().cancel();
        menuBg2.setImageResource(res);
        menuBg2.setAlpha(0f);
        menuBg2.animate().alpha(1f).setDuration(300)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        final int token = ++bgToken;
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
            public void run() {
                if (token != bgToken) return;   // 期间又切了模式，交给新的一次收尾
                menuBg.setImageResource(res);
                menuBg2.setAlpha(0f);
            }
        }, 320);
    }

    private String playerName() {
        String n = AccountManager.prefs(MainActivity.this, PREFS).getString(KEY_NAME, "");
        return (n == null || n.trim().isEmpty()) ? "玩家01" : n;
    }

    /** 头像：只有在设置里明确选了“相册头像”时才用照片，否则用选中的表情 */
    private void fillAvatar() {
        if (avatarBox == null) return;
        avatarBox.removeAllViews();
        Bitmap bmp = null;
        try {
            boolean useImg = AccountManager.prefs(this, PREFS).getBoolean("wz_avatar_img", false);
            java.io.File f = AccountManager.avatarFile(this);
            if (useImg && f.exists()) bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Throwable ignored) { }
        if (bmp != null) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            try { iv.setImageBitmap(circleBitmap(bmp)); }
            catch (Throwable t) { iv.setImageBitmap(bmp); }
            avatarBox.addView(iv, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        } else {
            android.widget.TextView tv = new android.widget.TextView(this);
            tv.setText(avatarText());
            tv.setTextSize(14);
            tv.setGravity(Gravity.CENTER);
            avatarBox.addView(tv, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        }
    }

    /** 设置页头像选中态：有相册图并选中时，图片高亮、表情全部取消；选表情时反之 */
    private void refreshSettingsAvatarSelection() {
        if (settingsAvatarImageSlot == null) return;
        java.io.File f = AccountManager.avatarFile(this);
        boolean hasFile = f.exists();
        boolean useImg = hasFile && AccountManager.prefs(this, PREFS)
                .getBoolean("wz_avatar_img", false);
        settingsAvatarImageSlot.setVisibility(hasFile ? View.VISIBLE : View.GONE);
        settingsAvatarImageSlot.setBackground(roundBg(useImg ? 0xFFE94560 : 0xFF222233, 8, 0, 0));
        if (settingsAvatarImage != null && hasFile) {
            try {
                Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bmp != null) settingsAvatarImage.setImageBitmap(circleBitmap(bmp));
            } catch (Throwable ignored) { }
        }
        String cur = avatarText();
        if (settingsAvatarEmojiViews != null && settingsAvatarEmojiValues != null) {
            for (int i = 0; i < settingsAvatarEmojiViews.length; i++) {
                boolean on = !useImg && settingsAvatarEmojiValues[i].equals(cur);
                settingsAvatarEmojiViews[i].setBackgroundColor(on ? 0xFFE94560 : 0xFF222233);
            }
        }
    }

    /** 方形照片裁成圆形头像 */
    private Bitmap circleBitmap(Bitmap src) {
        int size = Math.min(src.getWidth(), src.getHeight());
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(out);
        android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        android.graphics.BitmapShader sh = new android.graphics.BitmapShader(
                src, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(size / (float) src.getWidth(), size / (float) src.getHeight());
        sh.setLocalMatrix(m);
        pt.setShader(sh);
        cv.drawCircle(size / 2f, size / 2f, size / 2f, pt);
        return out;
    }

    private String avatarText() {
        return AccountManager.prefs(MainActivity.this, PREFS).getString("wz_avatar", "😀");
    }

    private android.graphics.drawable.GradientDrawable roundBg(int color, int radiusDp, int stroke, int strokeW) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(strokeW), stroke);
        return g;
    }

    /** 左侧功能行：图标底座 + 标题（+ 小字/金币） + 箭头 */
    private View menuRow(String icon, String title, String sub, boolean withCoin, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        boolean tight = true;
        boolean big = rowH >= 50;
        row.setPadding(dp(8), big ? dp(3) : dp(2), dp(12), big ? dp(3) : dp(2));
        // 拟物凸起：上亮下暗渐变 + 顶部高光描边；按压凹陷反转
        android.graphics.drawable.StateListDrawable rowBg = new android.graphics.drawable.StateListDrawable();
        rowBg.addState(new int[]{android.R.attr.state_pressed},
                UiKit.grad(0xFF1A2130, 0xFF0B0E14, 10, 0x66000000, 1, this));
        rowBg.addState(new int[]{android.R.attr.state_enabled},
                UiKit.grad(0xFF394256, 0xFF12151D, 10, 0x4DFFFFFF, 1, this));
        rowBg.addState(new int[]{},
                UiKit.grad(0xFF2E3546, 0xFF0D0F15, 10, 0x3DFFFFFF, 1, this));
        row.setBackground(rowBg);
        row.setElevation(dp(3));
        final View.OnClickListener rowClick = click;
        UiKit.pressable(row, new View.OnClickListener() {
            public void onClick(View v) {
                UiSound.keyClick(MainActivity.this);
                if (rowClick != null) rowClick.onClick(v);
            }
        });

        FrameLayout plate = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable pg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{UiKit.mix(0xFFD64A08, 0xFFFFFFFF, 0.18f), 0xFFD64A08});
        pg.setCornerRadius(dp(8));
        pg.setStroke(dp(1), 0x55FFCD96);
        plate.setBackground(pg);
        IconView ic = new IconView(this).icon(icon);
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dp(19), dp(19));
        ip.gravity = Gravity.CENTER;
        int plateSize = big ? 34 : 30;
        int iconSize = big ? 18 : 16;
        ip.width = dp(iconSize); ip.height = dp(iconSize);
        plate.addView(ic, ip);
        row.addView(plate, new LinearLayout.LayoutParams(dp(plateSize), dp(plateSize)));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        android.widget.TextView t = new android.widget.TextView(this);
        t.setText(title);
        t.setTextColor(0xFFF3F6FB);
        t.setTextSize(big ? (sub == null ? 15.5f : 14.5f) : (sub == null ? 14.5f : 13.5f));
        txt.addView(t);
        if (sub != null) {
            android.widget.TextView s = new android.widget.TextView(this);
            s.setText(sub);
            s.setTextColor(0xFF8A92A4);
            s.setTextSize(big ? 9 : 8.5f);
            txt.addView(s);
        }
        LinearLayout.LayoutParams tp2 = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tp2.leftMargin = dp(11);
        row.addView(txt, tp2);

        if (withCoin) {
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setPadding(dp(5), dp(3), dp(7), dp(3));
            android.graphics.drawable.GradientDrawable cg = new android.graphics.drawable.GradientDrawable();
            cg.setColor(0x1CFFBA3C);
            cg.setCornerRadius(dp(6));
            cg.setStroke(dp(1), 0x96FFBE5A);
            chip.setBackground(cg);

            ImageView ci = new ImageView(this);
            ci.setImageResource(R.drawable.biz_coin);
            chip.addView(ci, new LinearLayout.LayoutParams(dp(22), dp(11)));

            android.widget.TextView coin = new android.widget.TextView(this);
            coin.setText(String.valueOf(Store.coins(this)));
            coin.setTextColor(0xFFFFCE6C);
            coin.setTextSize(10);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = dp(4);
            chip.addView(coin, clp);
            row.addView(chip);
            marketCoin = coin;
        } else {
            android.widget.TextView chev = new android.widget.TextView(this);
            chev.setText("›");
            chev.setTextSize(16);
            chev.setTextColor(0x99FFFFFF);
            row.addView(chev);
        }

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(rowH));
        lp.bottomMargin = dp(rowGap);
        row.setLayoutParams(lp);
        return row;
    }

    private android.widget.TextView marketCoin;

    /** 换模式后：换底图、刷新按钮态、重抽五张牌、刷新余额 */
    /** 打完一把升了段：回主菜单时播一次升段动画 */
    private void maybeShowRankUp() {
        if (menuRoot == null || rankUp != null) return;
        int to = Rank.pendingTier(this);
        if (to < 0 || to >= Rank.TIERS.length) return;
        int from = Math.max(0, Rank.pendingFrom(this));
        Rank.clearPending(this);
        rankUp = RankUpOverlay.play(this, menuRoot, from, to, new RankUpOverlay.OnDone() {
            @Override public void onDone() {
                rankUp = null;
                refreshMenu();
            }
        });
    }

    private void paintRankChip() {
        if (rankChip == null) return;
        rankChip.setText(Rank.shortName(MainActivity.this));
        boolean claim = Rank.claimable(MainActivity.this);
        rankChip.setTextColor(claim ? 0xFF2A1A00 : 0xFFFFE6B8);
        rankChip.setBackground(roundBg(claim ? 0xFFFFCE6C : 0x33FFCE6C, 9,
                claim ? 0x00000000 : 0x55FFCE6C, 1));
    }

    /** 底部模式条：固定 9 个模式 + 每个开着开关的自定义模式各一格；开关变了就整条重建 */
    private void buildTabRow(final FrameLayout root) {
        if (tabScroll != null && tabScroll.getParent() != null) {
            ((android.view.ViewGroup) tabScroll.getParent()).removeView(tabScroll);
        }
        tabViews.clear();
        tabIcons.clear();
        tabTexts.clear();
        tabModes.clear();
        tabCustoms.clear();
        tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        java.util.List<Integer> entries = new java.util.ArrayList<Integer>();
        java.util.List<String> entryCustom = new java.util.ArrayList<String>();
        entries.add(0); entryCustom.add(null);   // 经典放第一格
        for (int i = 1; i < 9; i++) { entries.add(i); entryCustom.add(null); }
        // 每个在实验室里打开开关的自定义模式，都在主菜单单独占一格
        java.util.List<Mods.Mode> visModes = Mods.visibleModes(this);
        for (Mods.Mode vm : visModes) { entries.add(9); entryCustom.add(vm.id); }

        for (int idx = 0; idx < entries.size(); idx++) {
            final int i = entries.get(idx);
            final String customId = entryCustom.get(idx);
            final int mode = i;
            FrameLayout tab = new FrameLayout(this);
            IconView ic = new IconView(this).icon(customId != null ? "cards" : MODE_ICONS[i]);
            FrameLayout.LayoutParams icp = new FrameLayout.LayoutParams(dp(15), dp(15));
            icp.gravity = Gravity.LEFT | Gravity.CENTER_VERTICAL;
            icp.leftMargin = dp(8);
            tab.addView(ic, icp);

            android.widget.TextView tv = new android.widget.TextView(this);
            if (customId != null) {
                Mods.Mode vmNow = Mods.modeById(this, customId);
                tv.setText(vmNow == null ? "自定义" : vmNow.name);
            } else {
                tv.setText(i == 5 ? "大秦" : i == 7 ? "三国" : MODE_NAMES[i]);
            }
            tv.setTextSize(10.5f);
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            FrameLayout.LayoutParams tvp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
            tvp.gravity = Gravity.LEFT | Gravity.CENTER_VERTICAL;
            tvp.leftMargin = dp(29);
            tab.addView(tv, tvp);
            tab.setPadding(0, 0, dp(11), 0);
            tab.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (isCurrentTab(customId, mode)) return;   // 已是当前模式：点了不再切换/刷新
                    v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(90).start();
                    final View tabView = v;
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                            new Runnable() {
                                public void run() {
                                    tabView.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
                                }
                            }, 95);
                    if (customId != null) {
                        Mods.Mode vmClick = Mods.modeById(MainActivity.this, customId);
                        if (vmClick != null) Mods.setCurrentMode(MainActivity.this, vmClick);
                    }
                    AccountManager.prefs(MainActivity.this, PREFS).edit().putInt(KEY_MODE, mode).apply();
                    refreshMenu();
                }
            });
            LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
            tlp2.rightMargin = dp(7);
            tabRow.addView(tab, tlp2);
            tabViews.add(tab);
            tabIcons.add(ic);
            tabTexts.add(tv);
            tabModes.add(mode);
            tabCustoms.add(customId);
        }
        tabScroll = new android.widget.HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabScroll.addView(tabRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams trp2 = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        trp2.gravity = Gravity.BOTTOM | Gravity.LEFT;
        trp2.leftMargin = dp(20);
        trp2.rightMargin = dp(190);
        trp2.bottomMargin = dp(30);
        root.addView(tabScroll, trp2);
        tabSig = tabSignature();
    }

    /** 模式条签名：可见的自定义模式 id 串起来，用于检测开关变化 */
    private String tabSignature() {
        StringBuilder sb = new StringBuilder("base9");
        for (Mods.Mode m : Mods.visibleModes(this)) sb.append('|').append(m.id);
        return sb.toString();
    }

    private void refreshMenu() {
        // 实验室把某个自定义模式的开关一关，回到主菜单就要立刻少一格
        if (menuRoot != null && !tabSignature().equals(tabSig)) buildTabRow(menuRoot);
        paintRankChip();
        int m = modeOf(this);
        switchBg(bgRes(m));
        Mods.Mode curCustom = Mods.currentMode(this);
        for (int i = 0; i < tabViews.size(); i++) {
            int tm = i < tabModes.size() ? tabModes.get(i) : -1;
            String tc = i < tabCustoms.size() ? tabCustoms.get(i) : null;
            boolean sel = tc != null
                    ? (m == 9 && curCustom != null && tc.equals(curCustom.id))
                    : (tm == m && !(m == 9 && curCustom != null));
            android.graphics.drawable.GradientDrawable g;
            if (sel) {
                g = new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0xFFFF9C3E, 0xFFE95808});
                g.setStroke(dp(1), 0xCCFFCD96);
            } else {
                g = new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0xFF1E232E, 0xFF0A0C12});
                g.setStroke(dp(1), 0x26FFFFFF);
            }
            g.setCornerRadius(dp(8));
            tabViews.get(i).setBackground(g);
            tabIcons.get(i).tint(sel ? 0xFF26120A : (tm == 5 ? 0xFFA8B0C0 : 0xFFF3F6FB));
            tabTexts.get(i).setTextColor(sel ? 0xFF26120A : (i == 5 ? 0xFFA8B0C0 : 0xFFF3F6FB));
        }
        if (coinChip != null) coinChip.setText(String.valueOf(Store.coins(this)));
        if (marketCoin != null) marketCoin.setText(String.valueOf(Store.coins(this)));
        if (nameView != null) nameView.setText(playerName());
        fillAvatar();
        fillCards(m);
    }

    /** 专属牌只在自家模式的主菜单露脸：大秦只放大秦牌，三国只放三国锦囊，其他模式一张专属牌都不放 */
    static boolean showInMenuPool(CardDef c, int mode) {
        if (c == null || c.virtual) return false;
        if ("tuankan".equals(c.id)) return false;
        if (mode == 5) return c.qinOnly;
        if (mode == 7) return c.sgOnly;
        return !c.qinOnly && !c.sgOnly;
    }

    private void fillCards(int mode) {
        if (cardLayer == null) return;
        cardLayer.removeAllViews();
        java.util.List<String> pool = new java.util.ArrayList<String>();
        for (CardDef c : CardLibrary.ALL) {
            if (!showInMenuPool(c, mode)) continue;
            pool.add(c.id);
        }
        if (pool.isEmpty()) {
            for (CardDef c : CardLibrary.ALL) {
                if (c.virtual || c.qinOnly || c.sgOnly) continue;
                if ("tuankan".equals(c.id)) continue;
                pool.add(c.id);
            }
        }
        long seed = System.currentTimeMillis();
        java.util.Random r = new java.util.Random(seed);
        int n = 5;
        for (int i = 0; i < n; i++) {
            String id = pool.get(r.nextInt(pool.size()));
            int res = getResources().getIdentifier(id, "drawable", getPackageName());
            if (res == 0) { i--; continue; }
            ImageView iv = new ImageView(this);
            iv.setImageResource(res);
            iv.setScaleType(ImageView.ScaleType.FIT_XY);
            iv.setBackground(roundBg(0xFFFAF8F2, 4, 0, 0));
            iv.setPadding(dp(2), dp(2), dp(2), dp(2));
            iv.setElevation(dp(8));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(86), dp(130));
            lp.gravity = Gravity.CENTER;
            cardLayer.addView(iv, lp);
            float mid = (n - 1) / 2f;
            iv.setRotation((i - mid) * 7f);
            iv.setTranslationX((i - mid) * dp(64));
            final float restY = Math.abs(i - mid) * dp(9);
            iv.setTranslationY(restY + dp(26));
            iv.setAlpha(0f);
            iv.animate().alpha(1f).translationY(restY)
                    .setStartDelay(40 + i * 55L).setDuration(300).start();
            iv.setElevation(dp(4 + i));
        }
    }

    private static final String CRASH_PREFS = "wz_crash";
    private static boolean crashHookInstalled = false;

    /** 兜住未捕获异常：把堆栈存起来，下次打开 APP 直接弹出来，方便定位闪退 */
    private void installCrashLog() {
        if (crashHookInstalled) return;
        crashHookInstalled = true;
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    java.io.StringWriter sw = new java.io.StringWriter();
                    java.io.PrintWriter pw = new java.io.PrintWriter(sw);
                    e.printStackTrace(pw);
                    pw.flush();
                    getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).edit()
                            .putString("last", sw.toString()).commit();
                } catch (Throwable ignored) {}
                if (def != null) def.uncaughtException(t, e);
            }
        });
    }

    /** 左上角「活动」：新号注册福利，每个账号只能领一次 */
    private void openActivityGift() {
        final SharedPreferences sp = AccountManager.prefs(this, PREFS);
        final boolean claimed = sp.getBoolean("wz_gift_claimed", false);
        final Dialog[] dref = new Dialog[1];

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);

        // 标题条：与主菜单弹窗同款深色风格
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(20), dp(15), dp(16), dp(12));
        View hbar = new View(this);
        hbar.setBackground(roundBg(UiKit.ORANGE, 2, 0, 0));
        head.addView(hbar, new LinearLayout.LayoutParams(dp(4), dp(30)));
        LinearLayout headCol = new LinearLayout(this);
        headCol.setOrientation(LinearLayout.VERTICAL);
        headCol.setPadding(dp(10), 0, 0, 0);
        android.widget.TextView headTitle = new android.widget.TextView(this);
        headTitle.setText("活动中心");
        headTitle.setTextColor(UiKit.TEXT);
        headTitle.setTextSize(17);
        headTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        headCol.addView(headTitle);
        android.widget.TextView headSub = new android.widget.TextView(this);
        headSub.setText("每个账号仅限领取一次");
        headSub.setTextColor(UiKit.DIM);
        headSub.setTextSize(10);
        headSub.setPadding(0, dp(2), 0, 0);
        headCol.addView(headSub);
        head.addView(headCol, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.TextView close = new android.widget.TextView(this);
        close.setText("×");
        close.setTextColor(UiKit.TEXT);
        close.setTextSize(18);
        close.setGravity(Gravity.CENTER);
        close.setBackground(roundBg(0x331A2636, 16, 0x33FFFFFF, 1));
        close.setClickable(true);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (dref[0] != null) dref[0].dismiss(); }
        });
        head.addView(close, new LinearLayout.LayoutParams(dp(32), dp(32)));
        page.addView(head);
        page.addView(UiKit.divider(this));

        // 主体：左分类栏 + 右内容区
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setPadding(dp(14), dp(14), dp(14), dp(14));

        final LinearLayout cats = new LinearLayout(this);
        cats.setOrientation(LinearLayout.VERTICAL);
        cats.setPadding(dp(6), dp(6), dp(6), dp(6));
        cats.setBackground(roundBg(0xFF16212E, 12, 0x22A9C6E8, 1));

        final LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        // ===== Pane 1：新号福利 =====
        final LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER);
        right.setPadding(dp(18), dp(4), dp(6), dp(6));

        GiftIconView gift = new GiftIconView(this);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(dp(66), dp(66));
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        right.addView(gift, glp);

        android.widget.TextView info = new android.widget.TextView(this);
        info.setText("新号注册送");
        info.setTextColor(UiKit.TEXT);
        info.setTextSize(14);
        info.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        info.setGravity(Gravity.CENTER);
        info.setPadding(dp(10), dp(10), dp(10), dp(2));
        right.addView(info);

        LinearLayout coinRow = new LinearLayout(this);
        coinRow.setOrientation(LinearLayout.HORIZONTAL);
        coinRow.setGravity(Gravity.CENTER);
        CoinIconView coin = new CoinIconView(this);
        coinRow.addView(coin, new LinearLayout.LayoutParams(dp(24), dp(24)));
        android.widget.TextView amount = new android.widget.TextView(this);
        amount.setText("1000 五中币");
        amount.setTextColor(UiKit.GOLD);
        amount.setTextSize(22);
        amount.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = dp(8);
        coinRow.addView(amount, alp);
        right.addView(coinRow);

        final android.widget.TextView note = new android.widget.TextView(this);
        note.setText(claimed ? "你已经领过啦，这个号只能领一次。" : "奖励直接到账，一个号只发一次。");
        note.setTextColor(UiKit.DIM);
        note.setTextSize(11);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(10), dp(8), dp(10), dp(12));
        right.addView(note);

        final LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        if (claimed) {
            android.widget.TextView done = UiKit.button(this, "已领取");
            done.setAlpha(0.6f);
            done.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { Toast.makeText(MainActivity.this, "这个号已经领过啦", Toast.LENGTH_SHORT).show(); }
            });
            foot.addView(done, new LinearLayout.LayoutParams(0, dp(46), 1f));
        } else {
            android.widget.TextView claim = UiKit.primary(this, "立即领取 1000 五中币");
            claim.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    sp.edit().putBoolean("wz_gift_claimed", true).apply();
                    Store.addCoins(MainActivity.this, 1000);
                    refreshCoin();
                    Toast.makeText(MainActivity.this, "已到账 1000 五中币！", Toast.LENGTH_SHORT).show();
                    // 领完不关窗：按钮变「已领取」，文案同步更新
                    note.setText("你已经领过啦，这个号只能领一次。");
                    foot.removeAllViews();
                    android.widget.TextView done = UiKit.button(MainActivity.this, "已领取");
                    done.setAlpha(0.6f);
                    done.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) { Toast.makeText(MainActivity.this, "这个号已经领过啦", Toast.LENGTH_SHORT).show(); }
                    });
                    foot.addView(done, new LinearLayout.LayoutParams(0, dp(46), 1f));
                }
            });
            foot.addView(claim, new LinearLayout.LayoutParams(0, dp(46), 1f));
        }
        right.addView(foot);

        // ===== Pane 2：对局奖励（打完一局攒一次抽卡，输赢都算，次数可叠加） =====
        final LinearLayout soonPane = new LinearLayout(this);
        soonPane.setOrientation(LinearLayout.VERTICAL);
        soonPane.setGravity(Gravity.CENTER_HORIZONTAL);
        soonPane.setPadding(dp(10), dp(12), dp(10), dp(8));

        android.widget.TextView dTitle = new android.widget.TextView(this);
        dTitle.setText("对局奖励");
        dTitle.setTextColor(UiKit.TEXT);
        dTitle.setTextSize(15);
        dTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        dTitle.setGravity(Gravity.CENTER);
        soonPane.addView(dTitle);

        android.widget.TextView dDesc = new android.widget.TextView(this);
        dDesc.setText("不管输赢，每打完一局（训练场不算）就攒 1 次抽卡；次数可以叠加，攒几次抽几次，抽到的牌直接进仓库。");
        dDesc.setTextColor(UiKit.DIM);
        dDesc.setTextSize(11);
        dDesc.setGravity(Gravity.CENTER);
        dDesc.setPadding(dp(6), dp(8), dp(6), dp(12));
        soonPane.addView(dDesc);

        final android.widget.TextView dCount = new android.widget.TextView(this);
        dCount.setText("当前可抽 " + Store.drawChances(this) + " 次");
        dCount.setTextColor(UiKit.GOLD);
        dCount.setTextSize(22);
        dCount.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        dCount.setGravity(Gravity.CENTER);
        soonPane.addView(dCount);

        final android.widget.TextView dResult = new android.widget.TextView(this);
        dResult.setText("");
        dResult.setTextColor(UiKit.TEXT);
        dResult.setTextSize(13);
        dResult.setGravity(Gravity.CENTER);
        dResult.setPadding(dp(6), dp(10), dp(6), dp(10));
        soonPane.addView(dResult);

        android.widget.TextView drawBtn = UiKit.primary(this, "抽一张牌");
        drawBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (Store.drawChances(MainActivity.this) <= 0) {
                    dResult.setTextColor(UiKit.DIM);
                    dResult.setText("还没有抽卡次数，先去打一局（训练场不算）");
                    dCount.setText("当前可抽 " + Store.drawChances(MainActivity.this) + " 次");
                    return;
                }
                openDrawFx(dCount, dResult);
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46));
        dlp.topMargin = dp(4);
        soonPane.addView(drawBtn, dlp);

        // ===== Pane 3：激活码礼包 =====
        final LinearLayout redeemPane = new LinearLayout(this);
        redeemPane.setOrientation(LinearLayout.VERTICAL);
        redeemPane.setPadding(dp(8), dp(10), dp(8), dp(6));

        android.widget.TextView rTitle = new android.widget.TextView(this);
        rTitle.setText("激活码礼包");
        rTitle.setTextColor(UiKit.TEXT);
        rTitle.setTextSize(15);
        rTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        rTitle.setGravity(Gravity.CENTER);
        redeemPane.addView(rTitle);

        android.widget.TextView rDesc = new android.widget.TextView(this);
        rDesc.setText("输入官方发放的激活码，兑换五中币和稀有牌；每个号每种码只能领一次。");
        rDesc.setTextColor(UiKit.DIM);
        rDesc.setTextSize(11);
        rDesc.setGravity(Gravity.CENTER);
        rDesc.setPadding(dp(6), dp(8), dp(6), dp(12));
        redeemPane.addView(rDesc);

        final EditText codeInput = UiKit.edit(this, "", 220);
        codeInput.setHint("输入激活码");
        codeInput.setHintTextColor(UiKit.FAINT);
        codeInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        redeemPane.addView(codeInput, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38)));

        final android.widget.TextView rNote = new android.widget.TextView(this);
        rNote.setText("");
        rNote.setTextColor(UiKit.DIM);
        rNote.setTextSize(11);
        rNote.setGravity(Gravity.CENTER);
        rNote.setPadding(dp(6), dp(10), dp(6), dp(10));
        redeemPane.addView(rNote);

        android.widget.TextView redeemBtn = UiKit.primary(this, "立即兑换");
        redeemBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                RedemptionCodes.Result res = RedemptionCodes.redeem(MainActivity.this,
                        codeInput.getText().toString());
                refreshCoin();
                rNote.setText(res.message);
                rNote.setTextColor(res.ok ? UiKit.GREEN : UiKit.RED);
                if (res.ok) codeInput.setText("");
            }
        });
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46));
        redeemPane.addView(redeemBtn, btnLp);

        // ===== Pane 4：新年答题（2027 年自动解锁） =====
        final LinearLayout quizPane = new LinearLayout(this);
        quizPane.setOrientation(LinearLayout.VERTICAL);
        quizPane.setPadding(dp(8), dp(10), dp(8), dp(6));

        android.widget.TextView qTitle = new android.widget.TextView(this);
        qTitle.setText("新年答题");
        qTitle.setTextColor(UiKit.TEXT);
        qTitle.setTextSize(15);
        qTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        qTitle.setGravity(Gravity.CENTER);
        quizPane.addView(qTitle);

        android.widget.TextView qDesc = new android.widget.TextView(this);
        qDesc.setText("一轮 10 道题，答对一题 +1 万五中币；全对 10 万，错一道那道不计、其余照算。题库每次抽没答过的。");
        qDesc.setTextColor(UiKit.DIM);
        qDesc.setTextSize(11);
        qDesc.setGravity(Gravity.CENTER);
        qDesc.setPadding(dp(6), dp(8), dp(6), dp(12));
        quizPane.addView(qDesc);

        final boolean quizUnlocked = Calendar.getInstance().get(Calendar.YEAR) >= 2027;
        final android.widget.TextView qBtn = UiKit.primary(this, quizUnlocked ? "开始答题" : "2027 解锁");
        if (!quizUnlocked) qBtn.setAlpha(0.55f);
        qBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (!quizUnlocked) {
                    Toast.makeText(MainActivity.this, "活动 2027 年自动解锁", Toast.LENGTH_SHORT).show();
                    return;
                }
                startActivity(new Intent(MainActivity.this, NewYearQuizActivity.class));
            }
        });
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(46));
        quizPane.addView(qBtn, qlp);

        content.addView(right);
        content.addView(soonPane);
        content.addView(redeemPane);
        content.addView(quizPane);

        // 初始只显示新号福利，其余面板隐藏，点左侧分类再切换
        soonPane.setVisibility(View.GONE);
        redeemPane.setVisibility(View.GONE);
        quizPane.setVisibility(View.GONE);

        final View[] panes = {right, soonPane, redeemPane, quizPane};
        final String[] catTitles = {"新号福利", "对局奖励", "激活码礼包", "新年答题"};
        final String[] catSubs = {null, "打完一局 +1 次", null, "2027 开放"};
        final int[] cur = {0};

        final Runnable[] refreshCats = new Runnable[1];
        refreshCats[0] = new Runnable() {
            public void run() {
                cats.removeAllViews();
                for (int i = 0; i < panes.length; i++) {
                    final int idx = i;
                    cats.addView(catItem(catTitles[i], catSubs[i], idx == cur[0],
                            new View.OnClickListener() {
                                public void onClick(View v) {
                                    cur[0] = idx;
                                    for (int k = 0; k < panes.length; k++) {
                                        panes[k].setVisibility(k == idx ? View.VISIBLE : View.GONE);
                                    }
                                    refreshCats[0].run();
                                }
                            }));
                }
            }
        };
        refreshCats[0].run();

        android.widget.ScrollView contentScroll = new android.widget.ScrollView(this);
        contentScroll.setVerticalScrollBarEnabled(false);
        contentScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        contentScroll.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        android.widget.ScrollView catsScroll = new android.widget.ScrollView(this);
        catsScroll.setVerticalScrollBarEnabled(false);
        catsScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        catsScroll.addView(cats, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        body.addView(catsScroll, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 0.32f));
        body.addView(contentScroll, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 0.68f));
        page.addView(body);

        Dialog d = UiKit.dialog(this, page, 0.88f, 0.74f);
        dref[0] = d;
    }

    private TextView drawResultText;
    private TextView drawRecentText;

    /** 抽卡结果文案（单抽 / 十连） */
    private void showDrawResult(List<CardDef> got) {
        if (got.isEmpty()) return;
        boolean gold = false;
        for (CardDef d : got) if (d.stars >= 4) gold = true;
        StringBuilder sb = new StringBuilder();
        if (got.size() == 1) {
            CardDef d = got.get(0);
            sb.append("抽到【").append(d.name).append("】").append(d.stars).append("★，已进仓库");
        } else {
            sb.append("十连：");
            for (int i = 0; i < got.size(); i++) {
                if (i > 0) sb.append("、");
                sb.append(got.get(i).name).append(got.get(i).stars).append("★");
            }
            sb.append("，全部进仓库");
        }
        if (drawResultText != null) {
            drawResultText.setTextColor(gold ? UiKit.GOLD : UiKit.TEXT);
            drawResultText.setText(sb.toString());
        }
        if (drawRecentText != null) drawRecentText.setText(recentText());
    }

    /** 抽到好东西震一下：4★ 一下，5★ 两下 */
    private void buzz(int stars) {
        try {
            android.os.Vibrator vb = (android.os.Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (vb == null || !vb.hasVibrator()) return;
            if (stars >= 5) vb.vibrate(new long[]{0, 28, 45, 38}, -1);
            else if (stars >= 4) vb.vibrate(40);
            else vb.vibrate(18);
        } catch (Throwable ignored) {
        }
    }

    /** 抽卡特效弹窗：牌从左边飘过，停在中间那张就是抽到的牌 */
    private void openDrawFx(final android.widget.TextView paneCount, final android.widget.TextView paneResult) {
        final Dialog[] dref = new Dialog[1];
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.addView(UiKit.dialogHeader(this, "抽卡", "停在中间那张就是你的 · 点牌面直接停", new Runnable() {
            public void run() { if (dref[0] != null) dref[0].dismiss(); }
        }));

        final DrawFxView fx = new DrawFxView(this);
        fx.setCards(buildReel());
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        flp.topMargin = dp(8);
        page.addView(fx, flp);
        fx.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { fx.finishNow(); }
        });

        LinearLayout optRow = new LinearLayout(this);
        optRow.setOrientation(LinearLayout.HORIZONTAL);
        optRow.setGravity(Gravity.CENTER_VERTICAL);
        optRow.setPadding(dp(18), dp(6), dp(18), 0);

        final android.widget.CheckBox skip = new android.widget.CheckBox(this);
        skip.setText("跳过动画");
        skip.setTextSize(12);
        skip.setTextColor(UiKit.DIM);
        skip.setChecked(false);
        optRow.addView(skip, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView left = new TextView(this);
        left.setText("可抽 " + Store.drawChances(this) + " 次");
        left.setTextColor(UiKit.GOLD);
        left.setTextSize(12);
        left.setGravity(Gravity.END);
        optRow.addView(left, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        page.addView(optRow);

        final TextView res = new TextView(this);
        res.setText("牌从左边飘过，停在中间的就是你的");
        res.setTextColor(UiKit.DIM);
        res.setTextSize(12);
        res.setGravity(Gravity.CENTER);
        res.setPadding(dp(14), dp(8), dp(14), dp(2));
        page.addView(res);
        drawResultText = res;

        final TextView recent = new TextView(this);
        recent.setTextColor(UiKit.FAINT);
        recent.setTextSize(10);
        recent.setGravity(Gravity.CENTER);
        recent.setPadding(dp(14), 0, dp(14), dp(6));
        recent.setText(recentText());
        page.addView(recent);
        drawRecentText = recent;

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setPadding(dp(16), 0, dp(16), dp(12));

        final TextView go = UiKit.primary(this, "抽一张");
        final TextView ten = UiKit.button(this, "十连抽");
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        lp1.rightMargin = dp(8);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(46), 1f);
        btnRow.addView(go, lp1);
        btnRow.addView(ten, lp2);
        page.addView(btnRow);

        final boolean[] busy = new boolean[1];

        final Runnable refreshBtns = new Runnable() {
            public void run() {
                int n = Store.drawChances(MainActivity.this);
                left.setText("可抽 " + n + " 次");
                go.setEnabled(!busy[0] && n > 0);
                ten.setEnabled(!busy[0] && n >= 10);
                recent.setText(recentText());
            }
        };
        refreshBtns.run();

        // 单抽
        go.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (busy[0]) return;
                if (Store.drawChances(MainActivity.this) <= 0) {
                    res.setTextColor(UiKit.DIM);
                    res.setText("没有抽卡次数了，去打一局（训练场不算）");
                    return;
                }
                final CardDef target = Store.randomDrawCard();
                if (target == null) return;
                busy[0] = true;
                refreshBtns.run();
                if (skip.isChecked()) {
                    commitDraw(target, 1, fx);
                    busy[0] = false;
                    refreshBtns.run();
                    return;
                }
                res.setTextColor(UiKit.DIM);
                res.setText("牌在飞…（点一下牌面直接停）");
                fx.resume();
                fx.clearChosen();
                fx.spin(target, new DrawFxView.Listener() {
                    public void onResult(CardDef card) {
                        commitDraw(card, 1, fx);
                        busy[0] = false;
                        refreshBtns.run();
                    }
                });
            }
        });

        // 十连抽
        ten.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (busy[0]) return;
                int n = Store.drawChances(MainActivity.this);
                if (n < 10) {
                    res.setTextColor(UiKit.DIM);
                    res.setText("十连抽要 10 次，现在只有 " + n + " 次（每打一局攒 1 次）");
                    return;
                }
                final List<CardDef> many = new ArrayList<CardDef>();
                for (int i = 0; i < 10; i++) {
                    CardDef d = Store.randomDrawCard();
                    if (d != null) many.add(d);
                }
                if (many.isEmpty()) return;
                busy[0] = true;
                refreshBtns.run();
                if (skip.isChecked()) {
                    commitDraw(many.get(0), 10, fx, many);
                    busy[0] = false;
                    refreshBtns.run();
                    return;
                }
                res.setTextColor(UiKit.DIM);
                res.setText("十连…（点一下牌面直接停）");
                fx.resume();
                fx.clearChosen();
                fx.spin(many.get(0), new DrawFxView.Listener() {
                    public void onResult(CardDef card) {
                        commitDraw(card, 10, fx, many);
                        busy[0] = false;
                        refreshBtns.run();
                    }
                });
            }
        });

        Dialog d = UiKit.dialog(this, page, 0.92f, 0.84f);
        dref[0] = d;
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface x) {
                paneCount.setText("当前可抽 " + Store.drawChances(MainActivity.this) + " 次");
                paneResult.setText("");
            }
        });
    }

    /** 轨道上要飘的牌：每次开窗随机挑 22 张不同的 */
    private List<CardDef> buildReel() {
        List<CardDef> reel = new ArrayList<CardDef>();
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int guard = 0;
        while (reel.size() < 22 && guard++ < 600) {
            CardDef d = Store.randomDrawCard();
            if (d == null) break;
            if (seen.add(d.id)) reel.add(d);
        }
        return reel;
    }

    /** 最近抽到的牌，一行字 */
    private String recentText() {
        List<CardDef> rec = Store.recentDraws(this);
        if (rec.isEmpty()) return "还没有抽卡记录";
        StringBuilder sb = new StringBuilder("最近：");
        for (int i = 0; i < rec.size() && i < 8; i++) {
            if (i > 0) sb.append(" · ");
            sb.append(rec.get(i).name).append(rec.get(i).stars).append("★");
        }
        return sb.toString();
    }

    /** 结算一次抽卡：扣次数、进仓库、写记录、震动反馈 */
    private void commitDraw(CardDef first, int count, DrawFxView fx) {
        commitDraw(first, count, fx, null);
    }

    private void commitDraw(CardDef first, int count, DrawFxView fx, List<CardDef> many) {
        Store.addDrawChance(this, -count);
        List<CardDef> got = new ArrayList<CardDef>();
        if (many != null && !many.isEmpty()) {
            got.addAll(many);
        } else if (first != null) {
            got.add(first);
        }
        int bestStars = 0;
        for (CardDef d : got) {
            Store.addCard(this, d);
            Store.logDraw(this, d);
            if (d.stars > bestStars) bestStars = d.stars;
        }
        // 注意：抽中的牌不要在转盘里替换掉——一转就被换成别的牌，画面和结果对不上
        buzz(bestStars);
        showDrawResult(got);
    }
    /** 活动中心左侧分类条目（深色风格） */
    private LinearLayout catItem(String title, String sub, boolean selected,
                                View.OnClickListener onClick) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(12), dp(12), dp(10), dp(12));
        View bar = new View(this);
        bar.setBackground(roundBg(selected ? UiKit.ORANGE : 0x00000000, 2, 0, 0));
        item.addView(bar, new LinearLayout.LayoutParams(dp(4), dp(26)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(10), 0, 0, 0);
        android.widget.TextView t = new android.widget.TextView(this);
        t.setText(title);
        t.setTextColor(selected ? UiKit.TEXT : UiKit.DIM);
        t.setTextSize(13);
        if (selected) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        col.addView(t);
        if (sub != null && !sub.isEmpty()) {
            android.widget.TextView st = new android.widget.TextView(this);
            st.setText(sub);
            st.setTextColor(UiKit.FAINT);
            st.setTextSize(9);
            st.setPadding(0, dp(2), 0, 0);
            col.addView(st);
        }
        item.addView(col, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (selected) item.setBackground(roundBg(0x22F07A18, 12, 0, 0));
        if (onClick != null) item.setOnClickListener(onClick);
        return item;
    }

    private void refreshCoin() {
        if (coinChip != null) coinChip.setText(String.valueOf(Store.coins(this)));
        if (marketCoin != null) marketCoin.setText(String.valueOf(Store.coins(this)));
        // 活动按钮角标：攒着的抽卡次数，一眼看到还没抽
        if (activityLabel != null) {
            int n = Store.drawChances(this);
            activityLabel.setText(n > 0 ? "活动 " + n : "活动");
        }
    }

    /** 头像/昵称 → 个人中心 */
    private void openProfile() {
        try {
            startActivity(new Intent(this, ProfileActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, "个人中心打不开", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOpenSettings(intent);
    }

    /** 个人中心里点「设置」会带这个 flag 回到主菜单 */
    private void handleOpenSettings(Intent intent) {
        if (intent == null) return;
        if (intent.getBooleanExtra("open_settings", false)) {
            intent.removeExtra("open_settings");
            new android.os.Handler().postDelayed(new Runnable() {
                public void run() { showSettings(); }
            }, 180);
        }
    }

    /** 启动时如果上次崩溃了，把堆栈弹出来 */
    private void showLastCrash() {
        final String crash = getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).getString("last", "");
        if (crash == null || crash.trim().isEmpty()) return;
        getSharedPreferences(CRASH_PREFS, MODE_PRIVATE).edit().remove("last").commit();
        String shortText = crash.length() > 1500 ? crash.substring(0, 1500) + "\n..." : crash;
        UiKit.message(this, "上次闪退了", "把这框截图发给开发者\n\n" + shortText,
                "知道了", null, null, null, false);
    }

    private boolean openTrainMode = false;

    private Button modeBtn;

    /** 玩法模式：0=经典，1=极寒，2=操场草坪，3=排球场，4=狂轰乱炸 */
    /** 当前账号昵称（好友系统上报用），空则给个默认名 */
    static String nameOf(android.content.Context c) {
        try {
            AccountManager.Account a = AccountManager.current(c);
            if (a != null && a.name != null && a.name.trim().length() > 0) return a.name.trim();
        } catch (Throwable ignored) { }
        return "玩家";
    }

    /** 该格是否就是当前已选中的模式（和 refreshMenu 的高亮判断一致） */
    private boolean isCurrentTab(String customId, int mode) {
        int m = modeOf(this);
        Mods.Mode curCustom = Mods.currentMode(this);
        if (customId != null) return m == 9 && curCustom != null && customId.equals(curCustom.id);
        return mode == m && !(m == 9 && curCustom != null);
    }

    static int modeOf(android.content.Context c) {
        int v = AccountManager.prefs(c, PREFS).getInt(KEY_MODE, 0);
        return v < 0 ? 0 : v;
    }

    private String modeName() {
        int m = modeOf(this);
        if (m == 9) {
            Mods.Mode cm = Mods.currentMode(this);
            return cm == null ? "自定义" : cm.name;
        }
        return m == 1 ? "极寒" : m == 2 ? "操场草坪" : m == 3 ? "排球场" : m == 4 ? "狂轰乱炸" : m == 5 ? "大秦（停止维护）" : m == 7 ? "三国" : m == 8 ? "大会议室" : m == 6 ? "河流战争" : "经典";
    }

    private void showModePick() {
        final String[] items = { "经典模式（原版规则）", "极寒模式（冻手/雪球/雪人）", "操场草坪（大风/足球）", "排球场（排球砸人/捡球被控）", "狂轰乱炸（四种牌/50血/疯狂混战）" };
        UiKit.choice(this, "玩法模式", "选择本局规则", items,
                new UiKit.OnChoice() {
                    public void onChoice(int which) {
                        AccountManager.prefs(MainActivity.this, PREFS).edit().putInt(KEY_MODE, which).apply();
                        if (modeBtn != null) modeBtn.setText("玩法模式：" + modeName());
                        Toast.makeText(MainActivity.this, "已切换" + modeName(), Toast.LENGTH_SHORT).show();
                    }
                }, null);
    }

    /** 三国模式开局前选阵营：蜀军 / 魏军 / 吴军 */
    private void showSanguoTeamPick(final boolean train) {
        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(16), dp(20), dp(16));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xF21A1A22);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0x66FFFFFF);
        box.setBackgroundDrawable(bg);

        TextView title = new TextView(this);
        title.setText("三国 · 选择你的阵营");
        title.setTextColor(0xFFF5E6C8);
        title.setTextSize(17);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        TextView tip = new TextView(this);
        tip.setText("六人三方，每方两人；魏 15 血满血，蜀/吴 10 血（上限 15）");
        tip.setTextColor(0xFFAAAAB4);
        tip.setTextSize(11);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(0, dp(6), 0, dp(10));
        box.addView(tip);

        String[][] teams = {{"shu", "蜀军", "你 + 关兴 · 前 5 回合与吴军同盟", "#FF27AE60"},
                {"wei", "魏军", "你 + 曹操 · 15 血满血，每回合回 1 血", "#FF2D7BB6"},
                {"wu", "吴军", "你 + 孙权 · 前 5 回合与蜀军同盟", "#FFC0392B"}};
        for (final String[] t : teams) {
            TextView btn = new TextView(this);
            btn.setText(t[1] + "　" + t[2]);
            btn.setTextColor(0xFFFFFFFF);
            btn.setTextSize(13);
            btn.setGravity(Gravity.CENTER);
            btn.setPadding(dp(12), dp(11), dp(12), dp(11));
            android.graphics.drawable.GradientDrawable b = new android.graphics.drawable.GradientDrawable();
            b.setColor(android.graphics.Color.parseColor(t[3]));
            b.setCornerRadius(dp(12));
            btn.setBackgroundDrawable(b);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8);
            box.addView(btn, lp);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dlg.dismiss();
                    startSanguoGame(t[0], train);
                }
            });
        }
        dlg.setContentView(box);
        Fullscreen.applyDialog(this, dlg);
        dlg.show();
    }

    private void startSanguoGame(String team, boolean train) {
        AccountManager.prefs(MainActivity.this, PREFS).edit().putInt(KEY_NUM, 6).apply();
        if (!train) ResumeStore.clear(MainActivity.this, 7);
        String label = team.equals("wei") ? "魏军" : team.equals("wu") ? "吴军" : "蜀军";
        Toast.makeText(MainActivity.this, "三国模式 · " + label + " · 固定六人", Toast.LENGTH_SHORT).show();
        Intent it = new Intent(MainActivity.this, GameActivity.class);
        it.putExtra("num", 6);
        it.putExtra("sg_team", team);
        it.putExtra("open_train", train);
        it.putExtra("fresh", true);
        launchGame(it, 6);
    }

    private void showNumPick() {
        final int curMode = modeOf(this);
        // 三国模式：阵营自选（蜀/魏/吴），人数固定六人
        if (curMode == 7) {
            showSanguoTeamPick(openTrainMode);
            return;
        }
        // 自定义模式：人数在实验室里定过了，直接开，不再问
        if (curMode == 9) {
            Mods.Mode cm = Mods.currentMode(this);
            if (cm == null) {
                UiKit.message(this, "还没有自定义模式",
                        "主菜单的「自定义」要用实验室里建好的模式。先去实验室建一个：人数、血量、用哪套牌都能自己填。",
                        "去实验室", new Runnable() { public void run() {
                            startActivity(new Intent(MainActivity.this, LabActivity.class));
                        }}, null, null, false);
                return;
            }
            AccountManager.prefs(MainActivity.this, PREFS).edit().putInt(KEY_NUM, cm.players).apply();
            if (!openTrainMode) ResumeStore.clear(MainActivity.this, curMode);
            Intent it = new Intent(MainActivity.this, GameActivity.class);
            it.putExtra("num", cm.players);
            it.putExtra("open_train", openTrainMode);
            it.putExtra("fresh", true);
            launchGame(it, cm.players);
            return;
        }
        // 大秦模式固定六单位对局：不给选人数，训练场同样直接开六人
        if (curMode == 5) {
            AccountManager.prefs(MainActivity.this, PREFS).edit().putInt(KEY_NUM, 6).apply();
            if (!openTrainMode) ResumeStore.clear(MainActivity.this, curMode);
            Toast.makeText(MainActivity.this,
                    curMode == 7 ? (openTrainMode ? "三国模式训练场固定六人对局" : "三国模式固定六人对局")
                    : (openTrainMode ? "大秦模式训练场固定六人对局" : "大秦模式固定六人对局"),
                    Toast.LENGTH_SHORT).show();
            Intent it = new Intent(MainActivity.this, GameActivity.class);
            it.putExtra("num", 6);
            it.putExtra("open_train", openTrainMode);
            it.putExtra("fresh", true);
            launchGame(it, 6);
            return;
        }
        final int[] nums = {2, 3, 4, 5, 6};
        final SharedPreferences sp = AccountManager.prefs(MainActivity.this, PREFS);

        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);

        // 整块可滑：横屏手机高度有限，内容再高也不会被裁掉
        android.widget.ScrollView shell = new android.widget.ScrollView(this);
        shell.setFillViewport(true);
        shell.setPadding(dp(18), dp(12), dp(18), dp(12));

        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER);
        shell.addView(inner, new android.widget.ScrollView.LayoutParams(
                android.widget.ScrollView.LayoutParams.MATCH_PARENT,
                android.widget.ScrollView.LayoutParams.WRAP_CONTENT));

        final LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(10));
        card.setBackground(roundBg(0xFF14171D, 18, 0x33FFFFFF, 1));
        inner.addView(card, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView kicker = new TextView(this);
        kicker.setText("单机对战 · " + modeName());
        kicker.setTextSize(11);
        kicker.setTextColor(0xFF7F8B9E);
        card.addView(kicker);

        TextView title = new TextView(this);
        title.setText("选择对战人数");
        title.setTextSize(19);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFFF2F5FA);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(3);
        card.addView(title, tlp);

        // —— AI 难度 ——
        final TextView aiLab = new TextView(this);
        aiLab.setTextSize(11);
        aiLab.setTextColor(0xFF7F8B9E);
        aiLab.setText("AI 难度");
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(14);
        card.addView(aiLab, alp);

        LinearLayout aiRow = new LinearLayout(this);
        aiRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams arlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(36));
        arlp.topMargin = dp(6);
        card.addView(aiRow, arlp);

        final TextView[] pills = new TextView[3];
        final String[] aiNames = {"简单", "普通", "困难"};
        final int rawLv = sp.getInt("wz_ai_level", 1);
        final int curLv = rawLv <= 0 ? 0 : (rawLv >= 2 ? 2 : 1);
        for (int i = 0; i < 3; i++) {
            final int lv = i;
            TextView pill = new TextView(this);
            pill.setText(aiNames[i]);
            pill.setTextSize(13);
            pill.setGravity(Gravity.CENTER);
            pill.setClickable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            pill.setLayoutParams(lp);
            pill.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    sp.edit().putInt("wz_ai_level", lv).apply();
                    paintPills(aiRow, lv);
                }
            });
            pills[i] = pill;
            aiRow.addView(pill);
        }
        paintPills(aiRow, curLv);

        // —— 人数 ——
        TextView numLab = new TextView(this);
        numLab.setTextSize(11);
        numLab.setTextColor(0xFF7F8B9E);
        numLab.setText("对战人数");
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(14);
        card.addView(numLab, nlp);

        LinearLayout numBox = new LinearLayout(this);
        numBox.setOrientation(LinearLayout.VERTICAL);
        // 两列网格：横屏也能一屏看完 2~6 人，屏幕再矮仍可滑动
        for (int r = 0; r < 3; r++) {
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(42));
            if (r > 0) llp.topMargin = dp(6);
            line.setLayoutParams(llp);
            for (int c = 0; c < 2; c++) {
                int idx = r * 2 + c;
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                cellLp.setMargins(c == 0 ? 0 : dp(3), 0, c == 0 ? dp(3) : 0, 0);
                if (idx >= nums.length) {
                    View hole = new View(this);
                    line.addView(hole, cellLp);
                    continue;
                }
                final int n = nums[idx];
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.HORIZONTAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(12), 0, dp(12), 0);
                cell.setClickable(true);
                cell.setBackground(roundBg(0xFF1E232B, 12, 0x1AFFFFFF, 1));
                cell.setLayoutParams(cellLp);

                TextView nv = new TextView(this);
                nv.setText(n + " 人");
                nv.setTextSize(15);
                nv.setTextColor(0xFFF2F5FA);
                nv.setGravity(Gravity.CENTER);
                cell.addView(nv, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));

                cell.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        sp.edit().putInt(KEY_NUM, n).apply();
                        if (!openTrainMode) ResumeStore.clear(MainActivity.this, curMode);
                        dlg.dismiss();
                        Intent it = new Intent(MainActivity.this, GameActivity.class);
                        it.putExtra("num", n);
                        it.putExtra("open_train", openTrainMode);
                        it.putExtra("fresh", true);
                        launchGame(it, n);
                    }
                });
                line.addView(cell);
            }
            numBox.addView(line);
        }

        android.widget.ScrollView numScroll = new android.widget.ScrollView(this);
        int maxH = Math.min(dp(160), (int) (getResources().getDisplayMetrics().heightPixels * 0.34f));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, maxH);
        scrollLp.topMargin = dp(6);
        numScroll.setLayoutParams(scrollLp);
        numScroll.setVerticalScrollBarEnabled(true);
        numScroll.addView(numBox);
        card.addView(numScroll);

        TextView cancel = new TextView(this);
        cancel.setText("取消");
        cancel.setTextSize(13);
        cancel.setTextColor(0xFF7F8B9E);
        cancel.setGravity(Gravity.CENTER);
        cancel.setClickable(true);
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        cancelLp.topMargin = dp(6);
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        card.addView(cancel, cancelLp);

        dlg.setContentView(shell);
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xB3000000));
            w.setLayout(android.view.WindowManager.LayoutParams.MATCH_PARENT,
                    android.view.WindowManager.LayoutParams.MATCH_PARENT);
        }
        Fullscreen.applyDialog(MainActivity.this, dlg);
        dlg.show();
        card.startAnimation(android.view.animation.AnimationUtils.loadAnimation(
                MainActivity.this, R.anim.dlg_in));
    }

    private boolean launching = false;

    /** 开局过场：先铺一层暗幕 + 「准备开战」+ 进度条，再淡入对局，别一按就硬切 */
    private void launchGame(final Intent it, int players) {
        if (launching) return;
        launching = true;
        final android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();

        final FrameLayout veil = new FrameLayout(this);
        veil.setBackgroundColor(0xFF05070A);
        veil.setAlpha(0f);
        decor.addView(veil, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView t1 = new TextView(this);
        t1.setText("准备开战");
        t1.setTextSize(23);
        t1.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t1.setTextColor(0xFFF2F5FA);
        t1.setLetterSpacing(0.12f);
        box.addView(t1);

        int rawLv2 = AccountManager.prefs(MainActivity.this, PREFS).getInt("wz_ai_level", 1);
        String diff = rawLv2 >= 2 ? "困难" : (rawLv2 >= 1 ? "普通" : "简单");
        TextView t2 = new TextView(this);
        t2.setText(modeName() + (players > 0 ? " · " + players + " 人" : "") + " · AI " + diff);
        t2.setTextSize(12);
        t2.setTextColor(0xFF8B95A8);
        LinearLayout.LayoutParams t2lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        t2lp.topMargin = dp(8);
        box.addView(t2, t2lp);

        final View bar = new View(this);
        bar.setBackground(roundBg(0xFF5DADE2, 2, 0, 0));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(150), dp(3));
        blp.topMargin = dp(22);
        box.addView(bar, blp);
        bar.setPivotX(0f);
        bar.setScaleX(0f);
        bar.animate().scaleX(1f).setDuration(600).setInterpolator(
                new android.view.animation.DecelerateInterpolator()).start();

        FrameLayout.LayoutParams boxLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        boxLp.gravity = Gravity.CENTER;
        veil.addView(box, boxLp);

        veil.animate().alpha(1f).setDuration(190).start();
        veil.postDelayed(new Runnable() {
            public void run() {
                MenuMusic.enterGame();
                startActivity(it);
                overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                veil.postDelayed(new Runnable() {
                    public void run() {
                        try { decor.removeView(veil); } catch (Throwable ignored) {}
                        launching = false;
                    }
                }, 700);
            }
        }, 640);
    }

    /** 难度：选中蓝底白字，未选深底灰白字 */
    private void paintPills(LinearLayout row, int lv) {
        for (int k = 0; k < row.getChildCount(); k++) {
            View c = row.getChildAt(k);
            if (!(c instanceof TextView)) continue;
            TextView tv = (TextView) c;
            boolean on = k == lv;
            tv.setTextColor(on ? 0xFFFFFFFF : 0xFF8B95A8);
            tv.setBackground(roundBg(on ? 0xFF2E7BC4 : 0xFF1E232B, 10,
                    on ? 0x00000000 : 0x1AFFFFFF, 1));
        }
    }

    /** 开始对战：当前所选模式若有未打完的单机残局，先让玩家选「打残局 / 新游戏」 */
    private void startBattle() {
        final int m = modeOf(this);
        if (!ResumeStore.hasResume(this, m)) { showNumPick(); return; }
        UiKit.choice(this, "发现上局没打完的" + modeName() + "残局", "选择继续方式",
                new String[]{"打残局（接着上局继续）", "新游戏（开一把新对局）"},
                new UiKit.OnChoice() {
                    public void onChoice(int which) {
                        if (which == 0) {
                            Intent it = new Intent(MainActivity.this, GameActivity.class);
                            it.putExtra("resume", true);
                            it.putExtra("mode", m);
                            launchGame(it, 0);
                        } else {
                            ResumeStore.clear(MainActivity.this, m);
                            showNumPick();
                        }
                    }
                }, null);
    }

    private void showSettings() {
        final SharedPreferences sp = AccountManager.prefs(MainActivity.this, PREFS);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(16));

        // 开关区放最上面，第一屏就能看全六个开关
        final LinearLayout switchBox = new LinearLayout(this);
        switchBox.setOrientation(LinearLayout.VERTICAL);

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

        // 相册头像单独占第一个位置：选过图就显示图片，不再用笑脸代替
        final FrameLayout imgSlot = new FrameLayout(this);
        imgSlot.setPadding(dp(3), dp(3), dp(3), dp(3));
        imgSlot.setVisibility(View.GONE);
        final ImageView imgView = new ImageView(this);
        imgView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        imgSlot.addView(imgView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        imgSlot.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sp.edit().putBoolean("wz_avatar_img", true).apply();
                AccountSync.touchProfile(MainActivity.this);
                refreshSettingsAvatarSelection();
                fillAvatar();
            }
        });
        settingsAvatarImageSlot = imgSlot;
        settingsAvatarImage = imgView;
        avRow.addView(imgSlot, new LinearLayout.LayoutParams(dp(42), dp(42)));

        final TextView[] avViews = new TextView[emojis.length];
        settingsAvatarEmojiViews = avViews;
        settingsAvatarEmojiValues = emojis;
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
                    sp.edit().putString("wz_avatar", emojis[fi])
                            .putBoolean("wz_avatar_img", false).apply();
                    AccountSync.touchProfile(MainActivity.this);
                    refreshSettingsAvatarSelection();
                    fillAvatar();
                }
            });
            avViews[i] = tv;
            avRow.addView(tv);
        }
        root.addView(avRow);
        refreshSettingsAvatarSelection();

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
        final boolean menuMusicOn = !"off".equals(sp.getString("wz_menu_music", "on"));
        final boolean sfxOn = !"off".equals(sp.getString("wz_sound", "on"));
        switchBox.addView(UiKit.switchRow(this, "背景音乐", "对局内的背景音乐", musicOn, new UiKit.OnToggle() {
            public void onChanged(boolean now) { sp.edit().putString("wz_music", now ? "on" : "off").apply(); }
        }));
        switchBox.addView(UiKit.switchRow(this, "主菜单音乐", "主菜单循环播放的曲子", menuMusicOn, new UiKit.OnToggle() {
            public void onChanged(boolean now) {
                sp.edit().putString("wz_menu_music", now ? "on" : "off").apply();
                if (now) MenuMusic.ensure(MainActivity.this); else MenuMusic.pause();
            }
        }));
        switchBox.addView(UiKit.switchRow(this, "音效", null, sfxOn, new UiKit.OnToggle() {
            public void onChanged(boolean now) { sp.edit().putString("wz_sound", now ? "on" : "off").apply(); }
        }));

        // 新版音效：关掉退回老版本那几声响（命中 hit1/hit2、防御 defend_sfx），专属音不出声
        final boolean sfxNewNow = sp.getBoolean("wz_sfx_new", true);
        switchBox.addView(UiKit.switchRow(this, "新版音效", "开着是这版新做的打击/防御音和牌专属音；关掉退回老版本的命中、防御两声，牌专属音不出声", sfxNewNow, new UiKit.OnToggle() {
            public void onChanged(boolean now) { sp.edit().putBoolean("wz_sfx_new", now).apply(); }
        }));

        // 按键音效：主菜单/按钮点按音，独立开关，默认开，不随对局音效
        final boolean keyOn = !"off".equals(sp.getString("wz_key_sound", "on"));
        switchBox.addView(UiKit.switchRow(this, "按键音效", "主菜单和按钮的点按音，独立于对局音效", keyOn, new UiKit.OnToggle() {
            public void onChanged(boolean now) { sp.edit().putString("wz_key_sound", now ? "on" : "off").apply(); }
        }));

        // 临时诊断：查看主菜单 BGM 起播/暂停/释放记录，反馈问题时截图这一屏
        View diagBtn = UiKit.button(this, "查看音乐诊断日志");
        UiKit.pressable(diagBtn, new View.OnClickListener() {
            public void onClick(View v) {
                String log = getSharedPreferences("wz_diag", MODE_PRIVATE).getString("wz_menu_log", "");
                UiKit.message(MainActivity.this, "音乐诊断",
                        log.isEmpty() ? "暂无日志" : log, "知道了", null, null, null, false);
            }
        });
        switchBox.addView(diagBtn);

        // 战斗特效：一个总开关，默认打开（出牌飞行 + 命中冲击 + 伤害/回血飘字 + 防御护罩）
        final boolean fxOnNow = sp.getBoolean("wz_fx", true);
        switchBox.addView(UiKit.switchRow(this, "战斗特效", "一个开关管所有战斗表现：出牌从手里飞到战场、命中冲击圈与红闪、伤害和回血飘字、防御护罩。默认打开，觉得卡就关掉", fxOnNow, new UiKit.OnToggle() {
            public void onChanged(boolean now) { sp.edit().putBoolean("wz_fx", now).apply(); }
        }));

        final boolean curPortrait = "portrait".equals(sp.getString("wz_orientation", "landscape"));
        switchBox.addView(UiKit.switchRow(this, "竖屏模式", null, curPortrait, new UiKit.OnToggle() {
            public void onChanged(boolean now) {
                sp.edit().putString("wz_orientation", now ? "portrait" : "landscape").apply();
                applyOrientation();
                Toast.makeText(MainActivity.this, "已切换，重新进入对局生效", Toast.LENGTH_SHORT).show();
            }
        }));

        // 外接键盘模式开关
        final boolean kbOn = sp.getBoolean("wz_keyboard", false);
        switchBox.addView(UiKit.switchRow(this, "外接键盘模式", "W/S、↑/↓ 上下选手牌；A/D、←/→ 左右选手牌\n按键说明（开启键盘模式后）：\n数字键 1~9  选对应位置手牌\n空格/Enter  确认出牌 / 出选中防御牌\nESC         取消 / 不防 / 不出\nR           重新开始\nT           训练场\nQ           仓库取牌\nP           暂停", kbOn, new UiKit.OnToggle() {
            public void onChanged(boolean now) { sp.edit().putBoolean("wz_keyboard", now).apply(); }
        }));


        // 硬盘/U盘复制次数修复开关：开=取消退回后保留剩余次数；关=旧 bug（取消后重置回满，可无限复制）
        final boolean copyFixOn = sp.getBoolean("wz_copy_fix", true);
        switchBox.addView(UiKit.switchRow(this, "硬盘无限复制修复", "bug 修了是 bug，不修是特性", copyFixOn, new UiKit.OnToggle() {
            public void onChanged(boolean now) { sp.edit().putBoolean("wz_copy_fix", now).apply(); }
        }));

        // 局内牌大小调节（70% ~ 130%），带实时预览
        final int curScale = sp.getInt("wz_card_scale", 100);
        android.widget.LinearLayout sizeRow = new android.widget.LinearLayout(this);
        sizeRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        TextView sizeLab = new TextView(this);
        sizeLab.setText("牌大小：" + curScale + "%");
        sizeLab.setTextColor(0xFFCCCCDD);
        sizeLab.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button resetBtn = new Button(this);
        resetBtn.setText("还原");
        sizeRow.addView(sizeLab);
        sizeRow.addView(resetBtn);
        root.addView(sizeRow);

        final android.widget.SeekBar sizeBar = new android.widget.SeekBar(this);
        sizeBar.setMax(60);
        sizeBar.setProgress(curScale - 70);
        root.addView(sizeBar);

        final android.widget.ImageView sizePreview = new android.widget.ImageView(this);
        int prevId = getResources().getIdentifier("mudengzi", "drawable", getPackageName());
        if (prevId == 0) prevId = getResources().getIdentifier("placeholder_card", "drawable", getPackageName());
        sizePreview.setImageResource(prevId == 0 ? android.R.drawable.ic_menu_gallery : prevId);
        sizePreview.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        final LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(
                dp((int) (120f * curScale / 100f * 100f / 146f)), dp((int) (120f * curScale / 100f)));
        sizePreview.setLayoutParams(prevLp);
        android.widget.LinearLayout prevWrap = new android.widget.LinearLayout(this);
        prevWrap.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        prevWrap.setGravity(Gravity.CENTER);
        prevWrap.addView(sizePreview);
        root.addView(prevWrap);

        sizeBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                int scale = 70 + progress;
                sizeLab.setText("牌大小：" + scale + "%");
                int ph = dp((int) (120f * scale / 100f));
                int pw = (int) (ph * 100f / 146f);
                sizePreview.setLayoutParams(new LinearLayout.LayoutParams(pw, ph));
                sp.edit().putInt("wz_card_scale", scale).apply();
            }
            public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            public void onStopTrackingTouch(android.widget.SeekBar bar) {}
        });

        // 还原默认大小（100%）
        resetBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                sizeBar.setProgress(30); // 70 + 30 = 100，触发滑块回调同步标签/预览/存档
            }
        });

        // ===== 战场牌大小独立调节（70% ~ 130%），不跟手牌联动 =====
        final int curBattleScale = sp.getInt("wz_battle_scale", 100);
        android.widget.LinearLayout battleSizeRow = new android.widget.LinearLayout(this);
        battleSizeRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        final TextView battleSizeLab = new TextView(this);
        battleSizeLab.setText("战场牌大小：" + curBattleScale + "%");
        battleSizeLab.setTextColor(0xFFCCCCDD);
        battleSizeLab.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Button battleResetBtn = new Button(this);
        battleResetBtn.setText("还原");
        battleSizeRow.addView(battleSizeLab);
        battleSizeRow.addView(battleResetBtn);
        root.addView(battleSizeRow);

        final android.widget.SeekBar battleSizeBar = new android.widget.SeekBar(this);
        battleSizeBar.setMax(60);
        battleSizeBar.setProgress(curBattleScale - 70);
        root.addView(battleSizeBar);

        final android.widget.ImageView battlePreview = new android.widget.ImageView(this);
        battlePreview.setImageResource(prevId == 0 ? android.R.drawable.ic_menu_gallery : prevId);
        battlePreview.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        battlePreview.setAdjustViewBounds(true);
        final int bph0 = dp((int) (120f * curBattleScale / 100f));
        battlePreview.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, bph0));
        android.widget.LinearLayout battlePrevWrap = new android.widget.LinearLayout(this);
        battlePrevWrap.setGravity(Gravity.CENTER);
        battlePrevWrap.addView(battlePreview);
        root.addView(battlePrevWrap);

        battleSizeBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar bar, int progress, boolean fromUser) {
                int bscale = 70 + progress;
                battleSizeLab.setText("战场牌大小：" + bscale + "%");
                battlePreview.setLayoutParams(new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, dp((int) (120f * bscale / 100f))));
                sp.edit().putInt("wz_battle_scale", bscale).apply();
            }
            public void onStartTrackingTouch(android.widget.SeekBar bar) {}
            public void onStopTrackingTouch(android.widget.SeekBar bar) {}
        });
        battleResetBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                battleSizeBar.setProgress(30);
            }
        });

        // 开关区置顶：先看开关，再往下是名字/头像/牌大小
        root.addView(switchBox, 0);

        // 旧的系统按钮/输入框统一刷成深色皮肤，再装进自定义弹窗
        UiKit.styleTree(root);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(false);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(root);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] dref = new Dialog[1];
        page.addView(UiKit.dialogHeader(this, "设置", "个人资料 · 画面 · 声音 · 操作", new Runnable() {
            public void run() { if (dref[0] != null) dref[0].dismiss(); }
        }));
        page.addView(UiKit.divider(this));
        page.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setPadding(dp(20), dp(10), dp(20), dp(16));
        TextView cancel = UiKit.button(this, "取消");
        cancel.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            if (dref[0] != null) dref[0].dismiss();
        }});
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        clp.rightMargin = dp(8);
        foot.addView(cancel, clp);
        TextView save = UiKit.primary(this, "保存");
        save.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            String n = input.getText().toString().trim();
            sp.edit().putString(KEY_NAME, n).apply();
            AccountManager.rename(MainActivity.this, AccountManager.currentId(MainActivity.this), n);
            AccountSync.touchProfile(MainActivity.this);
            if (dref[0] != null) dref[0].dismiss();
        }});
        foot.addView(save, new LinearLayout.LayoutParams(0, dp(46), 1f));
        page.addView(foot);

        Dialog d = UiKit.dialog(this, page, 0.86f, 0.92f);
        dref[0] = d;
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
                FileOutputStream fos = new FileOutputStream(AccountManager.avatarFile(this));
                bmp.compress(Bitmap.CompressFormat.PNG, 90, fos);
                fos.flush(); fos.close();
                AccountManager.prefs(MainActivity.this, PREFS).edit().putBoolean("wz_avatar_img", true).apply();
                refreshSettingsAvatarSelection();
                fillAvatar();
                AccountSync.touchProfile(MainActivity.this);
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
        SharedPreferences sp = AccountManager.prefs(act, PREFS);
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


    /** 圆角按钮底色：比整块方块更简洁 */
    private void paint(Button b, int color) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(14));
        b.setBackground(g);
    }


    /** 一行两个按钮；第二个为 null 时只放一个、居中占半宽 */
    private LinearLayout twoCellRow(final Button a, final Button b) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        rp.bottomMargin = dp(12);
        row.setLayoutParams(rp);
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cellW = (screenW - dp(48) - dp(12)) / 2;

        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(cellW, dp(56));
        row.addView(a, cell);
        if (b != null) {
            View gap = new View(this);
            row.addView(gap, new LinearLayout.LayoutParams(dp(12), dp(1)));
            row.addView(b, new LinearLayout.LayoutParams(cellW, dp(56)));
        } else {
            row.setGravity(Gravity.CENTER_HORIZONTAL);
        }
        return row;
    }

    private LinearLayout.LayoutParams btnParams() {
        // 不再整行拉满：固定宽度居中，横屏看起来紧凑，窄屏也不会顶出屏外
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int w = Math.min(dp(400), screenW - dp(96));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, dp(56));
        lp.bottomMargin = dp(12);
        return lp;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** 仿旧版迷你世界的卡通礼盒图标：红盒 + 金丝带 + 蝴蝶结 */
    static class GiftIconView extends android.view.View {
        public GiftIconView(Context c) { super(c); }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            super.onDraw(cv);
            float w = getWidth(), h = getHeight();
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            float cx = w / 2f;
            float boxW = w * 0.60f, boxH = h * 0.46f;
            float left = cx - boxW / 2f, top = h * 0.42f, right = cx + boxW / 2f, bottom = top + boxH;
            // 盒身红渐变
            p.setShader(new android.graphics.LinearGradient(0, top, 0, bottom,
                    0xFFE63C58, 0xFFB31736, android.graphics.Shader.TileMode.CLAMP));
            cv.drawRoundRect(left, top, right, bottom, w * 0.06f, w * 0.06f, p);
            p.setShader(null);
            // 盒盖
            p.setColor(0xFFCE2445);
            float lidH = h * 0.13f;
            cv.drawRoundRect(left - w * 0.035f, top - lidH, right + w * 0.035f, top + lidH * 0.35f,
                    w * 0.05f, w * 0.05f, p);
            // 金色竖丝带
            p.setColor(0xFFFFCF4B);
            cv.drawRect(cx - w * 0.055f, top - lidH, cx + w * 0.055f, bottom, p);
            // 蝴蝶结（左右环 + 中心结）
            p.setColor(0xFFFFC42E);
            cv.drawOval(new android.graphics.RectF(cx - w * 0.20f, top - lidH - h * 0.16f,
                    cx - w * 0.01f, top - lidH + h * 0.04f), p);
            cv.drawOval(new android.graphics.RectF(cx + w * 0.01f, top - lidH - h * 0.16f,
                    cx + w * 0.20f, top - lidH + h * 0.04f), p);
            p.setColor(0xFFE79C12);
            cv.drawCircle(cx, top - lidH + h * 0.005f, w * 0.065f, p);
            // 高光
            p.setColor(0x55FFFFFF);
            cv.drawRoundRect(left + w * 0.07f, top + h * 0.05f, right - w * 0.07f,
                    top + h * 0.14f, w * 0.03f, w * 0.03f, p);
        }
    }

    /** 仿旧版迷你世界的金币图标：金色圆币 + 方孔 */
    static class CoinIconView extends android.view.View {
        public CoinIconView(Context c) { super(c); }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            super.onDraw(cv);
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f, r = Math.min(w, h) * 0.42f;
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            p.setShader(new android.graphics.RadialGradient(cx, cy - r * 0.3f, r * 1.3f,
                    0xFFFFE9A8, 0xFFF0A91C, android.graphics.Shader.TileMode.CLAMP));
            cv.drawCircle(cx, cy, r, p);
            p.setShader(null);
            p.setColor(0xFFB9790C);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(w * 0.035f);
            cv.drawCircle(cx, cy, r - w * 0.03f, p);
            p.setStyle(android.graphics.Paint.Style.FILL);
            cv.drawRect(cx - w * 0.14f, cy - w * 0.07f, cx + w * 0.14f, cy + w * 0.07f, p);
            p.setColor(0x66FFFFFF);
            cv.drawCircle(cx - r * 0.35f, cy - r * 0.42f, r * 0.24f, p);
        }
    }
}
