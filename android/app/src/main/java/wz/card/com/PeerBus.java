package wz.card.com;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;

/**
 * 好友在线状态与消息通道（手机版），协议和电脑版完全一致：
 *   pres/&lt;账号ID&gt;  retained  {"n":昵称,"s":0离线/1在线/2在房间,"r":房号,"m":模式,"t":毫秒}
 *   box/&lt;账号ID&gt;   不保留    {"t":"req"/"acc"/"inv","from":账号ID,"n":昵称,"code":房号,"m":模式}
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

    public static synchronized PeerBus get() {
        if (inst == null) inst = new PeerBus();
        return inst;
    }

    private MqttClient mq;
    private String accId = "";
    private String nick = "";
    private int state = 1;
    private String room = "";
    private int mode = 0;
    private boolean connected = false;
    private Context ctx;

    private final Map<String, Pres> pres = new LinkedHashMap<String, Pres>();
    private final List<String> subscribed = new ArrayList<String>();
    private final List<Listener> listeners = new ArrayList<Listener>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Timer ticker;

    public void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    public boolean isConnected() {
        return connected;
    }

    public String accId() {
        return accId;
    }

    public int myState() { return state; }

    public String myRoom() { return room; }

    public int myMode() { return mode; }

    public synchronized void start(Context c, String id, String name) {
        if (c == null || id == null || id.trim().length() == 0) return;
        ctx = c.getApplicationContext();
        id = id.trim();
        nick = name == null ? "" : name;
        if (id.equalsIgnoreCase(accId) && mq != null) {
            publishPresence();
            return;
        }
        stop();
        accId = id;
        synchronized (pres) { pres.clear(); subscribed.clear(); }
        mq = new MqttClient(NetManager.MQTT_HOST, NetManager.MQTT_PORT, clientId(),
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

    public void setState(int s, String roomCode, int modeIn) {
        state = s;
        room = roomCode == null ? "" : roomCode;
        mode = modeIn;
        publishPresence();
    }

    public Pres presOf(String id) {
        Pres p;
        synchronized (pres) { p = pres.get(id); }
        if (p == null) {
            p = new Pres();
            p.state = 0;
        } else if (System.currentTimeMillis() - p.ts > 100000L) {
            p.state = 0;
        }
        return p;
    }

    private static String presTopic(String id) { return "wzc/v1/pres/" + id; }

    private static String boxTopic(String id) { return "wzc/v1/box/" + id; }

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
        } catch (Throwable ignored) {
        }
    }

    public void watch(String id) {
        if (id == null || id.trim().length() == 0 || mq == null) return;
        if (id.equalsIgnoreCase(accId)) return;
        synchronized (subscribed) {
            if (subscribed.contains(id)) return;
            subscribed.add(id);
        }
        mq.subscribe(presTopic(id));
    }

    public void watchAll(List<Friends.F> friends) {
        for (Friends.F f : friends) watch(f.id);
    }

    private void send(String to, JSONObject o) {
        if (mq == null || to == null || to.trim().length() == 0) return;
        try {
            o.put("from", accId);
            o.put("n", nick);
            mq.publish(boxTopic(to.trim()), o.toString(), false);
        } catch (Throwable ignored) {
        }
    }

    public void sendRequest(String toId) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "req");
            send(toId, o);
        } catch (Throwable ignored) {
        }
    }

    public void sendAccept(String toId) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "acc");
            send(toId, o);
        } catch (Throwable ignored) {
        }
    }

    public void sendInvite(String toId, String code, int modeIn) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", "inv");
            o.put("code", code);
            o.put("m", modeIn);
            send(toId, o);
        } catch (Throwable ignored) {
        }
    }

    private void fire(Runnable r) {
        ui.post(r);
    }

    private final MqttClient.Callback cb = new MqttClient.Callback() {
        public void onConnected() {
            connected = true;
            if (mq != null) mq.subscribe(boxTopic(accId));
            publishPresence();
            synchronized (subscribed) { subscribed.clear(); }
            if (ctx != null) watchAll(Friends.list(ctx));
            fire(new Runnable() {
                public void run() {
                    for (Listener l : new ArrayList<Listener>(listeners)) l.onConn(true);
                }
            });
        }

        public void onDisconnected() {
            connected = false;
            fire(new Runnable() {
                public void run() {
                    for (Listener l : new ArrayList<Listener>(listeners)) l.onConn(false);
                }
            });
        }

        public void onMessage(String topic, String payload) {
            if (payload == null || payload.length() == 0) {
                String id = tail(topic);
                Pres p;
                synchronized (pres) { p = pres.get(id); }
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
                p.ts = o.optLong("t", 0L);
                if (p.ts <= 0) p.ts = System.currentTimeMillis();
                synchronized (pres) { pres.put(id, p); }
                if (ctx != null) Friends.bumpName(ctx, id, p.name);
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
                    if (ctx != null) Friends.addReq(ctx, from, name);
                    fire(new Runnable() {
                        public void run() {
                            for (Listener l : new ArrayList<Listener>(listeners)) l.onRequest(from, name);
                        }
                    });
                } else if ("acc".equals(type)) {
                    if (ctx != null) Friends.add(ctx, from, name);
                    watch(from);
                    fire(new Runnable() {
                        public void run() {
                            for (Listener l : new ArrayList<Listener>(listeners)) l.onAccepted(from, name);
                        }
                    });
                } else if ("inv".equals(type)) {
                    fire(new Runnable() {
                        public void run() {
                            for (Listener l : new ArrayList<Listener>(listeners)) l.onInvite(from, name, code, mm);
                        }
                    });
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
                for (Listener l : new ArrayList<Listener>(listeners)) l.onPresence(id, p.name, p.state, p.room, p.mode);
            }
        });
    }

    private void startTicker() {
        if (ticker != null) return;
        ticker = new Timer(true);
        ticker.schedule(new TimerTask() {
            public void run() {
                if (mq == null) return;
                publishPresence();
                List<String> ids;
                synchronized (pres) { ids = new ArrayList<String>(pres.keySet()); }
                for (String id : ids) {
                    Pres p;
                    synchronized (pres) { p = pres.get(id); }
                    if (p != null && p.state != 0 && System.currentTimeMillis() - p.ts > 100000L) {
                        p.state = 0;
                        firePres(id);
                    }
                }
            }
        }, 40000L, 40000L);
    }
}
