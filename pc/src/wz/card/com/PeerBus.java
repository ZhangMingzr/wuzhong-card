package wz.card.com;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 好友在线状态与消息通道（公网 MQTT，和联机共用 broker）。
 *
 * 协议（wzc/v1）：
 *   pres/&lt;账号ID&gt;   retained    {"n":昵称,"s":0离线/1在线/2在房间,"r":房号,"m":模式,"t":毫秒}
 *   box/&lt;账号ID&gt;    不保留      {"t":"req"/"acc"/"inv","from":账号ID,"n":昵称,"code":房号,"m":模式}
 *
 * 在线判断靠心跳（40 秒一次，超过 100 秒没刷新算离线），这样进程被直接杀掉也不会一直显示在线。
 */
public class PeerBus {

    public interface Listener {
        void onPresence(String id, String name, int state, String room, int mode);

        void onRequest(String id, String name);

        void onAccepted(String id, String name);

        void onInvite(String id, String name, String code, int mode);

        void onConn(boolean ok);
    }

    public static class Pres {
        public String name = "";
        public int state = 0;
        public String room = "";
        public int mode = 0;
        public long ts = 0;
    }

    private static PeerBus inst;

    private MqttClient mq;
    private String accId = "";
    private String nick = "";
    private int state = 1;
    private String room = "";
    private int mode = 0;
    private boolean connected = false;

    private final Map<String, Pres> pres = Collections.synchronizedMap(new LinkedHashMap<String, Pres>());
    private final List<String> subscribed = Collections.synchronizedList(new ArrayList<String>());
    private Listener listener;
    private Listener panel;
    private java.util.Timer ticker;

    public static synchronized PeerBus get() {
        if (inst == null) inst = new PeerBus();
        return inst;
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    /** 好友页注册的回调（和全局监听并存，互不覆盖） */
    public void setPanel(Listener l) {
        this.panel = l;
    }

    private Listener[] targets() {
        Listener a = listener, b = panel;
        if (a == null) return b == null ? new Listener[0] : new Listener[]{b};
        if (b == null || b == a) return new Listener[]{a};
        return new Listener[]{a, b};
    }

    public boolean isConnected() {
        return connected;
    }

    public String accId() {
        return accId;
    }

    /** 登录账号后调用；切账号会重连 */
    public synchronized void start(String id, String name) {
        if (id == null || id.trim().length() == 0) return;
        id = id.trim();
        boolean same = id.equalsIgnoreCase(accId);
        nick = name == null ? "" : name;
        if (same && mq != null) {
            publishPresence();
            return;
        }
        stop();
        accId = id;
        pres.clear();
        subscribed.clear();
        mq = new MqttClient(Net.MQTT_HOST, Net.MQTT_PORT, clientId(),
                presTopic(accId), "", cb);
        mq.connect();
        startTicker();
    }

    private static String clientId() {
        StringBuilder sb = new StringBuilder("wzpb");
        java.util.Random r = new java.util.Random();
        for (int i = 0; i < 9; i++) sb.append((char) ('a' + r.nextInt(26)));
        return sb.toString();
    }

    public synchronized void stop() {
        connected = false;
        try { if (mq != null) mq.close(); } catch (Throwable ignored) { }
        mq = null;
        if (ticker != null) { ticker.cancel(); ticker = null; }
    }

    /** 自己要显示的状态：0 离线 1 在线 2 在房间 */
    public void setState(int s, String roomCode, int modeIn) {
        state = s;
        room = roomCode == null ? "" : roomCode;
        mode = modeIn;
        publishPresence();
    }

    public Pres presOf(String id) {
        Pres p = pres.get(id);
        if (p == null) {
            p = new Pres();
            p.state = 0;
        } else if (System.currentTimeMillis() - p.ts > 100000L) {
            p.state = 0;
        }
        return p;
    }

    private static String presTopic(String id) {
        return "wzc/v1/pres/" + id;
    }

    private static String boxTopic(String id) {
        return "wzc/v1/box/" + id;
    }

    private void publishPresence() {
        if (mq == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("n", nick);
            o.put("s", state);
            o.put("r", room);
            o.put("m", mode);
            o.put("t", System.currentTimeMillis());
            mq.publish(presTopic(accId), o.toString(), true);
        } catch (Throwable ignored) { }
    }

    /** 订阅某个好友的在线状态（重复调用无害） */
    public void watch(String id) {
        if (id == null || id.trim().length() == 0 || mq == null) return;
        if (id.equalsIgnoreCase(accId)) return;
        if (subscribed.contains(id)) return;
        subscribed.add(id);
        mq.subscribe(presTopic(id));
    }

    public void watchAll(List<Friends.F> friends) {
        for (Friends.F f : friends) watch(f.id);
    }

    // ===== 发消息 =====
    private void send(String to, JSONObject o) {
        if (mq == null || to == null || to.trim().length() == 0) return;
        try {
            o.put("from", accId);
            o.put("n", nick);
            mq.publish(boxTopic(to.trim()), o.toString(), false);
        } catch (Throwable ignored) { }
    }

    /** 加好友申请 */
    public void sendRequest(String toId) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "req");
            send(toId, o);
        } catch (Throwable ignored) { }
    }

    /** 同意对方的申请（顺带回一个通知，让对方直接进你的好友列表） */
    public void sendAccept(String toId) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "acc");
            send(toId, o);
        } catch (Throwable ignored) { }
    }

    /** 邀请好友进房 */
    public void sendInvite(String toId, String code, int modeIn) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "inv");
            o.put("code", code);
            o.put("m", modeIn);
            send(toId, o);
        } catch (Throwable ignored) { }
    }

    // ===== 收消息 =====
    private final MqttClient.Callback cb = new MqttClient.Callback() {
        public void onConnected() {
            connected = true;
            if (mq != null) mq.subscribe(boxTopic(accId));
            publishPresence();
            subscribed.clear();
            watchAll(Friends.list());
            fire(new Runnable() { public void run() { for (Listener l : targets()) l.onConn(true); } });
        }

        public void onDisconnected() {
            connected = false;
            fire(new Runnable() { public void run() { for (Listener l : targets()) l.onConn(false); } });
        }

        public void onMessage(String topic, String payload) {
            if (payload == null || payload.length() == 0) {
                // retained 被清空 = 对方下线
                String id = tail(topic);
                Pres p = pres.get(id);
                if (p != null) p.state = 0;
                firePres(id);
                return;
            }
            JSONObject o;
            try { o = new JSONObject(payload); } catch (Throwable t) { return; }
            if (topic != null && topic.startsWith("wzc/v1/pres/")) {
                final String id = tail(topic);
                final Pres p = new Pres();
                p.name = o.optString("n", "");
                p.state = o.optInt("s", 0);
                p.room = o.optString("r", "");
                p.mode = o.optInt("m", 0);
                try { p.ts = (long) Double.parseDouble(o.optString("t", "0")); }
                catch (Throwable tse) { p.ts = 0; }
                if (p.ts <= 0) p.ts = System.currentTimeMillis();
                pres.put(id, p);
                Friends.bumpName(id, p.name);
                firePres(id);
                return;
            }
            if (topic != null && topic.startsWith("wzc/v1/box/")) {
                final String type = o.optString("t", "");
                final String from = o.optString("from", "");
                final String name = o.optString("n", from);
                final String code = o.optString("code", "");
                final int mm = o.optInt("m", 0);
                if (from.length() == 0) return;
                if ("req".equals(type)) {
                    Friends.addReq(from, name);
                    fire(new Runnable() { public void run() { for (Listener l : targets()) l.onRequest(from, name); } });
                } else if ("acc".equals(type)) {
                    Friends.add(from, name);
                    watch(from);
                    fire(new Runnable() { public void run() { for (Listener l : targets()) l.onAccepted(from, name); } });
                } else if ("inv".equals(type)) {
                    fire(new Runnable() { public void run() { for (Listener l : targets()) l.onInvite(from, name, code, mm); } });
                }
            }
        }
    };

    private static String tail(String topic) {
        if (topic == null) return "";
        int i = topic.lastIndexOf('/');
        return i < 0 ? topic : topic.substring(i + 1);
    }

    private void firePres(final String id) {
        fire(new Runnable() {
            public void run() {
                Pres p = presOf(id);
                for (Listener l : targets()) l.onPresence(id, p.name, p.state, p.room, p.mode);
            }
        });
    }

    private static void fire(Runnable r) {
        try { javax.swing.SwingUtilities.invokeLater(r); } catch (Throwable ignored) { r.run(); }
    }

    private void startTicker() {
        if (ticker != null) return;
        ticker = new java.util.Timer(true);
        ticker.schedule(new java.util.TimerTask() {
            public void run() {
                if (mq == null) return;
                publishPresence();
                // 超时没刷新的一律按离线处理
                List<String> ids;
                synchronized (pres) { ids = new ArrayList<String>(pres.keySet()); }
                for (String id : ids) {
                    Pres p = pres.get(id);
                    if (p != null && p.state != 0 && System.currentTimeMillis() - p.ts > 100000L) {
                        p.state = 0;
                        firePres(id);
                    }
                }
            }
        }, 40000L, 40000L);
    }
}
