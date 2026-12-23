package wz.card.com;

import android.os.Handler;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 局域网联机网络层（多人星型）：
 *
 *   房主 = 中转站。房主接住所有访客的连接，每条消息都转发给其他人；
 *   访客之间不直连，只跟房主保持一条 TCP。
 *
 *   发现房间：UDP 广播 8889（房主每秒主动播 + 访客探测），秒级；
 *   兜底：TCP 8888 并行扫描；再兜不住可手动填房主 IP。
 *
 *   对局连接：TCP 8888。握手 → 分配座位 → 广播成员表 → 开局。
 *   消息为逐行 JSON：{"f":发送者座位,"d":{业务消息}}，每行结尾 '\n'。
 */
public class NetManager {

    public static final int PORT = 8888;        // 对局 TCP
    public static final int UDP_PORT = 8889;    // 房间发现 UDP
    private static final String DISCOVER = "WZ_DISCOVER_V1";

    public interface Listener {
        void onStatus(String msg);
        /** 搜到房间：count=已加入人数 */
        void onHostFound(String name, String avatar, String roomName, int max, int mode, int count, String ip);
        /** 连上了：mySlot 是我的座位，rosterJson=[{"s":座位,"name":名字,"avatar":头像}] */
        void onConnected(boolean isHost, int mySlot, String roomName, int max, int mode, String rosterJson);
        /** 成员表变更（有人进/有人退） */
        void onRoster(String rosterJson);
        /** 房主宣布开局 */
        void onStartGame();
        /** 对局消息：fromSlot 是发送者座位，json 是业务消息 */
        void onMsg(int fromSlot, String json);
        /** 房主侧：某座位掉线；访客侧：与房主断开 */
        void onMemberLeft(int slot);
        void onDisconnected();
    }

    private Handler ui;
    private Listener listener;
    private String myInfo = "{}";
    private String myName = "玩家";
    private String myAvatar = "";
    private int myMax = 2;
    private int myMode = 0;
    private boolean myNoWare = false;
    private String myAvatarImg = "";
    private final java.util.Map<Integer, String> avatarImgMap = new java.util.HashMap<Integer, String>();
    private String myRoom = "";

    private static volatile NetManager instance;

    public static NetManager get(Handler ui, Listener listener) {
        if (instance == null) {
            synchronized (NetManager.class) {
                if (instance == null) instance = new NetManager(ui, listener);
            }
        }
        instance.ui = ui;
        instance.listener = listener;
        return instance;
    }

    public void setListener(Listener listener) { this.listener = listener; }

    private NetManager(Handler ui, Listener listener) {
        this.ui = ui;
        this.listener = listener;
    }

    /** 一个已连上的成员（房主侧维护） */
    private static class Client {
        int slot;
        String acc = "";
        Socket socket;
        OutputStream out;
        String name;
        String avatar;
        volatile boolean alive = true;
    }

    private ServerSocket serverSocket;
    private Socket socket;              // 访客侧：连房主的唯一连接
    private OutputStream out;           // 访客侧：发给房主
    private volatile boolean running = false;
    private DatagramSocket udpHost;
    private DatagramSocket udpScan;

    // 房主侧
    private final List<Client> clients = new ArrayList<Client>();
    private int nextSlot = 1;
    private String rosterJson = "[]";
    private int mySlot = 0;
    private boolean isHost = false;
    /** 房主是否已宣布开局：访客补索成员表时，房主据此补发开局包，兜住开局包丢包 */
    private volatile boolean gameStarted = false;
    /** 最近一次网络层错误，供大厅直接显示，避免静默失败 */
    public String lastError = "";
    /** 最近一次收到的公网报文类型与时间，供大厅诊断行定位卡在哪一跳 */
    public String lastCloudEvent = "无";
    public long lastCloudEventAt = 0;

    // ===== 公网（免费公共 MQTT 中转，不买服务器）=====
    public static final String MQTT_HOST = "broker.emqx.io";
    public static final int MQTT_PORT = 1883;
    private boolean cloud = false;
    private String roomCode = "";
    private String cid = "";
    private MqttClient mqtt;
    private final List<Guest> guests = new ArrayList<Guest>();
    private int cloudNextSlot = 1;
    private Runnable joinRetry;
    private int joinRetries = 0;
    private Runnable startResend;
    private Runnable rosterResync;

    private static class Guest {
        String cid;
        int slot;
        String acc = "";
        String name;
        String avatar;
    }

    public boolean isCloud() { return cloud; }
    public String getRoomCode() { return roomCode; }
    public boolean isRunning() { return running; }
    public int getMemberCount() {
        try { return new JSONArray(rosterJson).length(); } catch (Throwable e) { return 0; }
    }

    public void setMyInfo(String name, String avatar, String roomName, int max, int mode, boolean noWare) {
        this.myName = name == null ? "" : name;
        this.myAvatar = avatar == null ? "" : avatar;
        this.myRoom = roomName == null ? "" : roomName;
        this.myMax = max;
        this.myMode = mode;
        this.myNoWare = noWare;
        try {
            JSONObject jo = new JSONObject();
            jo.put("name", myName);
            jo.put("avatar", myAvatar);
            jo.put("roomName", myRoom);
            jo.put("max", max);
            jo.put("mode", mode);
            jo.put("noWare", noWare);
            jo.put("count", 1);
            myInfo = jo.toString();
        } catch (Throwable e) {
            myInfo = "{}";
        }
    }

    public boolean getNoWare() { return myNoWare; }

    /** 本机相册头像压缩图（base64），开局报名/欢迎时带给别人 */
    public void setMyAvatarImg(String b64) { this.myAvatarImg = b64 == null ? "" : b64; }
    /** 按座位取别人的相册头像压缩图（base64），没有返回 null */
    public String getAvatarImg(int slot) { return avatarImgMap.get(slot); }

    public int getMySlot() { return mySlot; }
    public boolean isHost() { return isHost; }
    public String getRoster() { return rosterJson; }

    /** 我的好友 ID（账号 ID），roster 里带出去，局后能一键加「最近一起玩」 */
    /** 由 LobbyActivity 之类在启动时塞进来，好友系统要用它读账号 */
    static android.content.Context appCtx;

    static String myAccId() {
        try {
            if (appCtx == null) return "";
            String id = AccountManager.currentId(appCtx);
            return id == null ? "" : id;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 从报文里稳妥读取成员表：优先数组，取不到再退到字符串字段 */
    private static String readRoster(JSONObject jo) {
        if (jo == null) return "[]";
        JSONArray a = jo.optJSONArray("roster");
        if (a != null) return a.toString();
        String s = jo.optString("rosterStr", "");
        if (s == null || s.trim().isEmpty()) return "[]";
        try { return new JSONArray(s).toString(); } catch (Throwable e) { return "[]"; }
    }

    /** 本机局域网 IP（房主显示给访客，方便手动输入）。注意：会遍历网卡，别在主线程调用 */
    public String getLocalIp() { return computeLocalIp(); }

    public static String computeLocalIp() {
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            while (ifs.hasMoreElements()) {
                NetworkInterface nif = ifs.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                String nn = nif.getName() == null ? "" : nif.getName().toLowerCase();
                if (nn.startsWith("docker") || nn.startsWith("veth") || nn.startsWith("br-")
                        || nn.startsWith("vmnet") || nn.startsWith("tun") || nn.startsWith("rmnet")) continue;
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    String ip = addrs.nextElement().getHostAddress();
                    if (isPrivateV4(ip)) return ip;
                }
            }
        } catch (Throwable e) {}
        return "";
    }

    // ===== 房主：开房 =====
    public void startHost() {
        stop();
        running = true;
        isHost = true;
        mySlot = 0;
        nextSlot = 1;
        lastError = "";
        synchronized (clients) { clients.clear(); }
        rebuildRoster();
        // 兜底：开房这一刻成员表里必须至少有房主自己，否则后面所有人数都算成 0
        if (rosterJson == null || "[]".equals(rosterJson.trim()) || rosterJson.trim().isEmpty()) {
            rosterJson = "[{\"s\":0,\"name\":\"" + escJson(myName) + "\",\"avatar\":\"\"}]";
        }

        startUdpHost();
        startAdvertise();

        new Thread(new Runnable() {
            public void run() {
                try {
                    serverSocket = new ServerSocket();
                    serverSocket.setReuseAddress(true);
                    serverSocket.bind(new InetSocketAddress(PORT));
                    postStatus("已开房！等待玩家连接...");
                    while (running) {
                        final Socket s = serverSocket.accept();
                        new Thread(new Runnable() {
                            public void run() { handleIncoming(s); }
                        }).start();
                    }
                } catch (Throwable e) {
                    if (running) postStatus("开房失败：" + e.getMessage());
                }
            }
        }).start();
    }

    private void startUdpHost() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    udpHost = new DatagramSocket(null);
                    udpHost.setReuseAddress(true);
                    udpHost.bind(new InetSocketAddress(UDP_PORT));
                    byte[] buf = new byte[256];
                    while (running) {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        udpHost.receive(p);
                        String req = new String(p.getData(), 0, p.getLength(), "UTF-8").trim();
                        if (!DISCOVER.equals(req)) continue;
                        byte[] resp = (myInfo + "\n").getBytes("UTF-8");
                        DatagramPacket rp = new DatagramPacket(resp, resp.length, p.getAddress(), p.getPort());
                        udpHost.send(rp);
                    }
                } catch (Throwable e) {
                    if (running) postStatus("UDP 发现启动失败：" + e.getMessage());
                }
            }
        }).start();
    }

    // 房主持续广播，部分路由器会丢探测包
    private void startAdvertise() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    DatagramSocket s = new DatagramSocket();
                    s.setBroadcast(true);
                    while (running) {
                        byte[] b = (myInfo + "\n").getBytes("UTF-8");
                        for (InetAddress a : broadcastTargets()) {
                            try { s.send(new DatagramPacket(b, b.length, a, UDP_PORT)); } catch (Throwable ignored) {}
                        }
                        Thread.sleep(1000);
                    }
                    s.close();
                } catch (Throwable ignored) {}
            }
        }).start();
    }

    private void handleIncoming(Socket s) {
        try {
            s.setSoTimeout(5000);
            BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            String first = br.readLine();
            if (first == null) { s.close(); return; }
            first = first.trim();
            if (DISCOVER.equals(first) || "PING".equals(first)) {
                OutputStream po = s.getOutputStream();
                po.write((myInfo + "\n").getBytes("UTF-8"));
                po.flush();
                try { s.close(); } catch (Throwable e) {}
                return;
            }
            JSONObject jo = new JSONObject(first);
            if (!"join".equals(jo.optString("t", ""))) { s.close(); return; }
            int joined;
            synchronized (clients) { joined = clients.size(); }
            if (!running || joined + 1 >= myMax) {
                OutputStream po = s.getOutputStream();
                po.write("{\"t\":\"full\"}\n".getBytes("UTF-8"));
                po.flush();
                try { s.close(); } catch (Throwable e) {}
                return;
            }

            final Client c = new Client();
            c.slot = nextSlot++;
            c.socket = s;
            c.out = s.getOutputStream();
            c.name = jo.optString("name", "玩家");
            c.acc = jo.optString("acc", "");
            c.avatar = jo.optString("avatar", "");
            synchronized (clients) { clients.add(c); }
            rebuildRoster();

            // 回 welcome：座位 + 房间信息 + 成员表
            JSONObject w = new JSONObject();
            w.put("t", "welcome");
            w.put("slot", c.slot);
            w.put("roomName", myRoom);
            w.put("max", myMax);
            w.put("mode", myMode);
            w.put("noWare", myNoWare);
            w.put("roster", new JSONArray(rosterJson));
            w.put("rosterStr", rosterJson);
            writeRaw(c, w.toString());

            // 通知所有已连上的人：成员表变了（大厅里能实时看到谁进来了）
            try {
                JSONObject rs = new JSONObject();
                rs.put("t", "roster");
                rs.put("roster", new JSONArray(rosterJson));
                rs.put("rosterStr", rosterJson);
                forward(-1, mySlot, rs.toString());
            } catch (Throwable ignored) {}

            post(new Runnable() { public void run() {
                listener.onConnected(true, mySlot, myRoom, myMax, myMode, rosterJson);
                listener.onRoster(rosterJson);
            }});

            s.setSoTimeout(0);
            readLoop(c, br, c.slot);
        } catch (Throwable e) {
            try { s.close(); } catch (Throwable x) {}
        }
    }

    // 房主侧读某个成员的消息，转发给其他人
    private void readLoop(final Client c, BufferedReader br, final int slot) {
        try {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.length() == 0) continue;
                final int from;
                final String payload;
                try {
                    JSONObject wrap = new JSONObject(line);
                    from = wrap.optInt("f", slot);
                    Object dObj = wrap.opt("d");
                    payload = dObj instanceof JSONObject ? dObj.toString() : wrap.optString("d", "{}");
                } catch (Throwable e) {
                    continue;
                }
                forward(-1, from, payload);
                final int ff = from;
                final String pp = payload;
                post(new Runnable() { public void run() { listener.onMsg(ff, pp); }});
            }
        } catch (Throwable e) {
        }
        // 掉线
        c.alive = false;
        synchronized (clients) { clients.remove(c); }
        rebuildRoster();
        forward(-1, c.slot, "{\"t\":\"left\",\"slot\":" + c.slot + "}");
        final int gone = c.slot;
        post(new Runnable() { public void run() {
            listener.onMemberLeft(gone);
            listener.onRoster(rosterJson);
        }});
    }

    /** 房主：把消息发给其他成员（exceptSlot 排除发送者；-1 表示全员） */
    private void forward(int exceptSlot, int fromSlot, String payload) {
        synchronized (clients) {
            for (Client c : clients) {
                if (!c.alive || c.slot == exceptSlot) continue;
                try {
                    writeRaw(c, "{\"f\":" + fromSlot + ",\"d\":" + payload + "}");
                } catch (Throwable e) {}
            }
        }
    }

    private void writeRaw(Client c, String json) throws Exception {
        synchronized (c) {
            c.out.write((json + "\n").getBytes("UTF-8"));
            c.out.flush();
        }
    }

    private void rebuildRoster() {
        try {
            JSONArray arr = new JSONArray();
            JSONObject me = new JSONObject();
            me.put("s", mySlot);
            me.put("name", myName);
            me.put("avatar", myAvatar);
            me.put("id", myAccId());
            arr.put(me);
            synchronized (clients) {
                for (Client c : clients) {
                    JSONObject o = new JSONObject();
                    o.put("s", c.slot);
                    o.put("name", c.name);
                    o.put("avatar", c.avatar);
                    o.put("id", c.acc);
                    arr.put(o);
                }
            }
            rosterJson = arr.toString();
            int n;
            synchronized (clients) { n = clients.size(); }
            JSONObject info = new JSONObject();
            info.put("name", myName);
            info.put("avatar", myAvatar);
            info.put("roomName", myRoom);
            info.put("max", myMax);
            info.put("mode", myMode);
            info.put("noWare", myNoWare);
            info.put("count", n + 1);
            myInfo = info.toString();
        } catch (Throwable e) {
            // 不再静默：把原因留着，大厅会直接显示出来
            lastError = "成员表生成失败：" + e;
        }
    }

    /** JSON 字符串转义（手工拼兜底报文用） */
    private static String escJson(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c == '\n') sb.append("\\n");
            else if (c < 0x20) sb.append(' ');
            else sb.append(c);
        }
        return sb.toString();
    }

    /** 房主：宣布开局（同时把成员表带过去） */
    /** 公网广播开局包（访客端 enteredGame 幂等，可安全重复补发） */
    private void cloudPublishStart() {
        if (mqtt == null) return;
        try {
            JSONObject st = new JSONObject();
            st.put("t", "start");
            st.put("c", cid);
            st.put("noWare", myNoWare);
            st.put("roster", new JSONArray(rosterJson));
            st.put("rosterStr", rosterJson);
            mqtt.publish(roomTopic(), st.toString(), false);
        } catch (Throwable ignored) {}
    }

    public void startGameAll() {
        if (!running || !isHost) return;
        if (cloud) {
            gameStarted = true;
            cloudPublishStart();
            // 公网 broker 是 QoS0 单投，开局报文偶发丢包会导致访客进不来：
            // 0.5s/1.5s/2.5s 各补发一次（访客端 enteredGame 幂等，重复开局包不会重复进局）
            if (ui != null) {
                cancelStartResend();
                final int[] rounds = {0};
                startResend = new Runnable() {
                    public void run() {
                        if (!running || !isHost || mqtt == null) return;
                        cloudPublishStart();
                        rounds[0]++;
                        if (rounds[0] < 3) ui.postDelayed(this, 1000);
                    }
                };
                ui.postDelayed(startResend, 500);
            }
            post(new Runnable() { public void run() { listener.onStartGame(); }});
            return;
        }
        try {
            JSONObject st = new JSONObject();
            st.put("t", "start");
            st.put("noWare", myNoWare);
            st.put("roster", new JSONArray(rosterJson));
            st.put("rosterStr", rosterJson);
            forward(-1, mySlot, st.toString());
        } catch (Throwable e) {}
        post(new Runnable() { public void run() { listener.onStartGame(); }});
    }

    public void broadcastRoster() {
        if (!running || !isHost) return;
        if (cloud) {
            cloudBroadcastRoster();
            post(new Runnable() { public void run() { listener.onRoster(rosterJson); }});
            return;
        }
        try {
            JSONObject st = new JSONObject();
            st.put("t", "roster");
            st.put("roster", new JSONArray(rosterJson));
            st.put("rosterStr", rosterJson);
            forward(-1, mySlot, st.toString());
        } catch (Throwable e) {}
        post(new Runnable() { public void run() { listener.onRoster(rosterJson); }});
    }

    // ===== 公网建房 =====
    public void startCloudHost() {
        stop();
        cloud = true;
        running = true;
        isHost = true;
        mySlot = 0;
        cloudNextSlot = 1;
        lastError = "";
        lastCloudEvent = "无";
        lastCloudEventAt = 0;
        cid = randomId();
        roomCode = randomCode();
        joinRetries = 0;
        gameStarted = false;
        synchronized (guests) { guests.clear(); }
        cloudRebuildRoster();

        String will = "{\"t\":\"hostgone\",\"c\":\"" + escJson(cid) + "\"}";
        mqtt = new MqttClient(MQTT_HOST, MQTT_PORT, cid, roomTopic(), will, cloudCb);
        mqtt.connect();
        postStatus("正在连接公网房间 " + roomCode + " ...");
    }

    // ===== 公网加入房间 =====
    public void connectCloud(String code) {
        stop();
        cloud = true;
        running = true;
        isHost = false;
        mySlot = -1;
        lastError = "";
        lastCloudEvent = "无";
        lastCloudEventAt = 0;
        cid = randomId();
        roomCode = code == null ? "" : code.trim();
        joinRetries = 0;
        gameStarted = false;
        synchronized (guests) { guests.clear(); }
        rosterJson = "[]";

        mqtt = new MqttClient(MQTT_HOST, MQTT_PORT, cid, roomTopic(),
                "{\"t\":\"leave\",\"c\":\"" + escJson(cid) + "\",\"slot\":-1}", cloudCb);
        mqtt.connect();
        postStatus("正在加入公网房间 " + roomCode + " ...");
    }

    private String roomTopic() { return "wzc/v1/room/" + roomCode; }
    private String lobbyTopic() { return "wzc/v1/lobby"; }

    private final MqttClient.Callback cloudCb = new MqttClient.Callback() {
        public void onConnected() {
            mqtt.subscribe(roomTopic());
            if (isHost) {
                // 公告到大厅主题（保留消息，供房间列表扩展用）
                try {
                    JSONObject a = new JSONObject();
                    a.put("t", "announce");
                    a.put("code", roomCode);
                    a.put("name", myName);
                    a.put("avatar", myAvatar);
                    a.put("roomName", myRoom);
                    a.put("max", myMax);
                    a.put("mode", myMode);
                    a.put("noWare", myNoWare);
                    a.put("count", 1);
                    mqtt.publish(lobbyTopic(), a.toString(), true);
                } catch (Throwable ignored) {}
                post(new Runnable() { public void run() {
                    listener.onConnected(true, mySlot, myRoom, myMax, myMode, rosterJson);
                    listener.onRoster(rosterJson);
                }});
            } else {
                // 访客：订阅成功后向房间报名；welcome 可能丢包，定时重发几次
                sendJoin();
                scheduleJoinRetry();
                postStatus("已连上公网，等待房主回应...");
            }
        }

        /** 访客报名消息 */
        private void sendJoin() {
            cloudSendJoin();
        }

        /** welcome 丢包兜底：3 秒后重发报名，最多 3 次 */
        private void scheduleJoinRetry() {
            if (ui == null) return;
            cancelJoinRetry();
            joinRetry = new Runnable() {
                public void run() {
                    if (!running || isHost || mySlot >= 0) return;
                    if (joinRetries >= 8) {
                        postStatus("没等到房主回应：房间号不对，或房主已经退出");
                        return;
                    }
                    joinRetries++;
                    sendJoin();
                    scheduleJoinRetry();
                }
            };
            ui.postDelayed(joinRetry, 3000);
        }

        public void onMessage(String topic, final String payload) {
            try {
                JSONObject o = new JSONObject(payload);
                String selfC = o.optString("c", "");
                if (cid.equals(selfC)) return; // 自己发的不回环

                // 对局消息包装：{"f":座位,"d":{业务}}
                if (o.has("d")) {
                    final int from = o.optInt("f", 0);
                    Object dObj = o.opt("d");
                    final String p = dObj instanceof JSONObject ? dObj.toString() : o.optString("d", "{}");
                    post(new Runnable() { public void run() { listener.onMsg(from, p); }});
                    return;
                }

                String t = o.optString("t", "");
                noteCloud(t.isEmpty() ? "msg" : t);
                if (isHost) {
                    cloudHostOnMessage(o, t);
                } else {
                    cloudGuestOnMessage(o, t);
                }
            } catch (Throwable e) {
                lastError = "报文解析失败：" + (e.getMessage() == null ? e : e.getMessage());
            }
        }

        public void onDisconnected() {
            if (!running) return;
            if (mqtt != null && mqtt.lastError != null && !mqtt.lastError.isEmpty()) {
                lastError = mqtt.lastError;
                postStatus("连接中断：" + mqtt.lastError);
            }
            post(new Runnable() { public void run() { listener.onDisconnected(); }});
        }
    };

    private void cloudHostOnMessage(JSONObject o, String t) {
        try {
            if ("join".equals(t)) {
                String gcid = o.optString("c", randomId());
                synchronized (guests) {
                    // 同一客户端重复报名（断线重连 / 报文重发）：复用原座位，不重复加人
                    Guest exist = null;
                    for (Guest g : guests) {
                        if (g.cid.equals(gcid)) { exist = g; break; }
                    }
                    if (exist != null) {
                        exist.name = o.optString("name", exist.name);
                        exist.acc = o.optString("acc", exist.acc);
                        exist.avatar = o.optString("avatar", exist.avatar);
                        String existImg = o.optString("avatarImg", "");
                        if (!existImg.isEmpty()) avatarImgMap.put(exist.slot, existImg);
                        cloudRebuildRoster();
                        JSONObject w = new JSONObject();
                        w.put("t", "welcome");
                        w.put("to", exist.cid);
                        w.put("slot", exist.slot);
                        w.put("roomName", myRoom);
                        w.put("max", myMax);
                        w.put("mode", myMode);
                        w.put("noWare", myNoWare);
                        w.put("avatarImg", myAvatarImg);
                        w.put("roster", new JSONArray(rosterJson));
                        w.put("rosterStr", rosterJson);
                        mqtt.publish(roomTopic(), w.toString(), false);
                        cloudBroadcastRoster();
                        if (gameStarted) cloudPublishStart();
                        return;
                    }
                    if (guests.size() + 1 >= myMax) {
                        JSONObject full = new JSONObject();
                        full.put("t", "full");
                        full.put("to", gcid);
                        mqtt.publish(roomTopic(), full.toString(), false);
                        return;
                    }
                    Guest g = new Guest();
                    g.cid = gcid;
                    g.slot = cloudNextSlot++;
                    g.name = o.optString("name", "玩家");
                    g.acc = o.optString("acc", "");
                    g.avatar = o.optString("avatar", "");
                    String gImg = o.optString("avatarImg", "");
                    if (!gImg.isEmpty()) avatarImgMap.put(g.slot, gImg);
                    guests.add(g);
                    cloudRebuildRoster();
                    broadcastAvatarImg(g.slot, gImg);
                    // 把已在房间里其他人的头像补发给新进来的人
                    for (java.util.Map.Entry<Integer, String> e : avatarImgMap.entrySet()) {
                        if (e.getKey() != g.slot) broadcastAvatarImg(e.getKey(), e.getValue());
                    }

                    JSONObject w = new JSONObject();
                    w.put("t", "welcome");
                    w.put("to", g.cid);
                    w.put("slot", g.slot);
                    w.put("roomName", myRoom);
                    w.put("max", myMax);
                    w.put("mode", myMode);
                    w.put("noWare", myNoWare);
                    w.put("avatarImg", myAvatarImg);
                    w.put("roster", new JSONArray(rosterJson));
                    w.put("rosterStr", rosterJson);
                    mqtt.publish(roomTopic(), w.toString(), false);
                    cloudBroadcastRoster();
                    if (gameStarted) cloudPublishStart();

                    final String fros = rosterJson;
                    post(new Runnable() { public void run() {
                        listener.onConnected(true, mySlot, myRoom, myMax, myMode, fros);
                        listener.onRoster(fros);
                    }});
                }
            } else if ("leave".equals(t)) {
                String gc = o.optString("c", "");
                int gone = -1;
                synchronized (guests) {
                    for (int i = guests.size() - 1; i >= 0; i--) {
                        Guest g = guests.get(i);
                        if (g.cid.equals(gc)) { gone = g.slot; guests.remove(i); break; }
                    }
                    cloudRebuildRoster();
                }
                if (gone >= 0) {
                    JSONObject left = new JSONObject();
                    left.put("t", "left");
                    left.put("slot", gone);
                    mqtt.publish(roomTopic(), left.toString(), false);
                    cloudBroadcastRoster();
                    final int fgone = gone;
                    final String fros = rosterJson;
                    post(new Runnable() { public void run() {
                        listener.onMemberLeft(fgone);
                        listener.onRoster(fros);
                    }});
                }
            }
        } catch (Throwable e) {
            lastError = "房主报文处理失败：" + (e.getMessage() == null ? e : e.getMessage());
        }
    }

    private void cancelJoinRetry() {
        if (ui != null && joinRetry != null) ui.removeCallbacks(joinRetry);
        joinRetry = null;
        joinRetries = 0;
    }

    private void cancelStartResend() {
        if (ui != null && startResend != null) ui.removeCallbacks(startResend);
        startResend = null;
    }

    /** 访客报名（outer，供重连/成员表兜底复用）；房主收到后按去重逻辑补发 welcome 与成员表 */
    private void cloudSendJoin() {
        if (mqtt == null) return;
        try {
            JSONObject j = new JSONObject();
            j.put("t", "join");
            j.put("c", cid);
            j.put("name", myName);
            j.put("acc", myAccId());
            j.put("avatar", myAvatar);
            j.put("avatarImg", myAvatarImg);
            mqtt.publish(roomTopic(), j.toString(), false);
        } catch (Throwable ignored) {}
    }

    /** 访客主动向房主索取最新成员表/欢迎信息（welcome 或 roster 丢包兜底） */
    public void requestResync() {
        if (!running || !cloud || isHost || mqtt == null) return;
        cloudSendJoin();
    }

    /** 访客在大厅期间定时重索成员表；runnable 由大厅持有并在离开大厅时取消 */
    public void startGuestResync(final int minMembers) {
        if (ui == null || isHost) return;
        cancelGuestResync();
        rosterResync = new Runnable() {
            public void run() {
                if (!running || isHost || mqtt == null) return;
                if (getMemberCount() < minMembers) cloudSendJoin();
                if (rosterResync != null) ui.postDelayed(this, 2500);
            }
        };
        ui.postDelayed(rosterResync, 2500);
    }

    public void cancelGuestResync() {
        if (ui != null && rosterResync != null) ui.removeCallbacks(rosterResync);
        rosterResync = null;
    }

    private void cloudGuestOnMessage(JSONObject o, String t) {
        try {
            if ("welcome".equals(t)) {
                if (!cid.equals(o.optString("to", ""))) return;
                cancelJoinRetry();
                mySlot = o.optInt("slot", -1);
                final String room = o.optString("roomName", "");
                final int max = o.optInt("max", 2), mode = o.optInt("mode", 0);
                myNoWare = o.optBoolean("noWare", false);
                String ros = readRoster(o);
                rosterJson = ros;
                String hostImg = o.optString("avatarImg", "");
                if (!hostImg.isEmpty()) avatarImgMap.put(0, hostImg);
                final int slot = mySlot;
                final String fros = ros;
                post(new Runnable() { public void run() {
                    listener.onConnected(false, slot, room, max, mode, fros);
                }});
            } else if ("roster".equals(t)) {
                String ros = readRoster(o);
                if (!"[]".equals(ros)) rosterJson = ros;
                final String fros = rosterJson;
                post(new Runnable() { public void run() { listener.onRoster(fros); }});
            } else if ("avimg".equals(t)) {
                int slot = o.optInt("slot", -1);
                String img = o.optString("img", "");
                if (slot >= 0 && !img.isEmpty()) avatarImgMap.put(slot, img);
            } else if ("start".equals(t)) {
                String ros = readRoster(o);
                if (!"[]".equals(ros)) rosterJson = ros;
                myNoWare = o.optBoolean("noWare", myNoWare);
                postStatus("已收到开局，正在进入对局…");
                final String fros = rosterJson;
                post(new Runnable() { public void run() {
                    listener.onRoster(fros);
                    listener.onStartGame();
                }});
            } else if ("left".equals(t)) {
                final int gone = o.optInt("slot", -1);
                post(new Runnable() { public void run() { listener.onMemberLeft(gone); }});
            } else if ("full".equals(t)) {
                // 满员通告是定向发给报名者的，别人房间的满员消息不能弹到我这
                String to = o.optString("to", "");
                if (!to.isEmpty() && !cid.equals(to)) return;
                postStatus("这个房间满了");
                post(new Runnable() { public void run() {
                    stop();
                    listener.onDisconnected();
                }});
            } else if ("hostgone".equals(t)) {
                post(new Runnable() { public void run() { listener.onDisconnected(); }});
            }
        } catch (Throwable e) {
            lastError = "访客报文处理失败：" + (e.getMessage() == null ? e : e.getMessage());
        }
    }

    private void cloudRebuildRoster() {
        try {
            JSONArray arr = new JSONArray();
            JSONObject me = new JSONObject();
            me.put("s", mySlot);
            me.put("name", myName);
            me.put("avatar", myAvatar);
            me.put("id", myAccId());
            arr.put(me);
            synchronized (guests) {
                for (Guest g : guests) {
                    JSONObject o = new JSONObject();
                    o.put("s", g.slot);
                    o.put("name", g.name);
                    o.put("avatar", g.avatar);
                    o.put("id", g.acc);
                    arr.put(o);
                }
            }
            rosterJson = arr.toString();
        } catch (Throwable e) {
            lastError = "成员表生成失败：" + e;
        }
    }

    /** 把某座位的相册头像压缩图广播给房间里其他人 */
    private void broadcastAvatarImg(int slot, String img) {
        if (img == null || img.isEmpty()) return;
        try {
            JSONObject m = new JSONObject();
            m.put("t", "avimg");
            m.put("slot", slot);
            m.put("img", img);
            mqtt.publish(roomTopic(), m.toString(), false);
        } catch (Throwable ignored) {}
    }

    private void cloudBroadcastRoster() {
        try {
            JSONObject rs = new JSONObject();
            rs.put("t", "roster");
            rs.put("roster", new JSONArray(rosterJson));
            rs.put("rosterStr", rosterJson);
            mqtt.publish(roomTopic(), rs.toString(), false);
        } catch (Throwable ignored) {}
    }

    private void cloudSend(String json) {
        if (mqtt == null) return;
        try {
            JSONObject wrap = new JSONObject();
            wrap.put("f", mySlot);
            wrap.put("c", cid);
            wrap.put("d", new JSONObject(json));
            mqtt.publish(roomTopic(), wrap.toString(), false);
        } catch (Throwable e) {
            try {
                String wrap = "{\"f\":" + mySlot + ",\"c\":\"" + escJson(cid) + "\",\"d\":" + json + "}";
                mqtt.publish(roomTopic(), wrap, false);
            } catch (Throwable ignored) {}
        }
    }

    private static String randomId() {
        return Long.toHexString(System.currentTimeMillis()) + Long.toHexString(java.util.UUID.randomUUID().getLeastSignificantBits());
    }

    private static String randomCode() {
        return String.format("%06d", new java.util.Random().nextInt(1000000));
    }

    // ===== 访客：发现房间 =====
    public void searchLobby() {
        running = true;
        isHost = false;
        mySlot = -1;
        postStatus("正在搜索附近房间...");

        new Thread(new Runnable() {
            public void run() {
                try {
                    udpScan = new DatagramSocket(null);
                    udpScan.setReuseAddress(true);
                    udpScan.setBroadcast(true);
                    udpScan.bind(new InetSocketAddress(0));
                    udpScan.setSoTimeout(700);
                    byte[] req = DISCOVER.getBytes("UTF-8");
                    List<InetAddress> targets = broadcastTargets();
                    for (int round = 0; round < 3; round++) {
                        for (InetAddress a : targets) {
                            try {
                                udpScan.send(new DatagramPacket(req, req.length, a, UDP_PORT));
                            } catch (Throwable ignored) {}
                        }
                        if (round < 2) Thread.sleep(250);
                    }
                    byte[] buf = new byte[1024];
                    long end = System.currentTimeMillis() + 2500;
                    while (System.currentTimeMillis() < end && running) {
                        try {
                            DatagramPacket p = new DatagramPacket(buf, buf.length);
                            udpScan.receive(p);
                            String info = new String(p.getData(), 0, p.getLength(), "UTF-8").trim();
                            if (info.length() == 0 || !info.startsWith("{")) continue;
                            reportFound(info, p.getAddress().getHostAddress());
                        } catch (Throwable e) {}
                    }
                } catch (Throwable ignored) {
                } finally {
                    try { if (udpScan != null) udpScan.close(); } catch (Throwable e) {}
                }
            }
        }).start();

        new Thread(new Runnable() {
            public void run() {
                final List<String> prefixes = candidatePrefixes();
                final ExecutorService pool = Executors.newFixedThreadPool(24);
                final AtomicInteger done = new AtomicInteger(0);
                final int total = prefixes.size() * 254;
                for (final String pre : prefixes) {
                    for (int i = 1; i < 255; i++) {
                        final int last = i;
                        pool.execute(new Runnable() {
                            public void run() {
                                if (running) probeTcp(pre + "." + last);
                                if (done.incrementAndGet() >= total) {
                                    postStatus("搜索完毕，没找到就刷新或手动输入房主 IP");
                                }
                            }
                        });
                    }
                }
                pool.shutdown();
                try { pool.awaitTermination(12, java.util.concurrent.TimeUnit.SECONDS); } catch (Throwable ignored) {}
            }
        }).start();
    }

    private void probeTcp(String ip) {
        Socket s = null;
        try {
            s = new Socket();
            s.connect(new InetSocketAddress(ip, PORT), 220);
            s.setSoTimeout(600);
            OutputStream o = s.getOutputStream();
            o.write((DISCOVER + "\n").getBytes("UTF-8"));
            o.flush();
            BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
            String info = br.readLine();
            if (info != null && info.trim().length() > 0) reportFound(info.trim(), ip);
        } catch (Throwable ignored) {
        } finally {
            try { if (s != null) s.close(); } catch (Throwable e) {}
        }
    }

    private void reportFound(String info, final String ip) {
        String name = "玩家", av = "", room = "";
        int max = 2, mode = 0, count = 1;
        try {
            JSONObject jo = new JSONObject(info);
            name = jo.optString("name", "玩家");
            av = jo.optString("avatar", "");
            room = jo.optString("roomName", "");
            max = jo.optInt("max", 2);
            mode = jo.optInt("mode", 0);
            count = jo.optInt("count", 1);
        } catch (Throwable e) {
            name = info.trim();
        }
        final String fn = name, fa = av, fr = room;
        final int fmax = max, fmode = mode, fcount = count;
        post(new Runnable() { public void run() {
            listener.onHostFound(fn, fa, fr, fmax, fmode, fcount, ip);
        }});
    }

    // ===== 访客：加入房间 =====
    public void connectTo(final String ip, final int port) {
        running = true;
        isHost = false;
        postStatus("正在连接 " + ip + " ...");
        new Thread(new Runnable() {
            public void run() {
                try {
                    Socket s = new Socket();
                    s.connect(new InetSocketAddress(ip, port), 4000);
                    s.setSoTimeout(5000);
                    socket = s;
                    out = s.getOutputStream();
                    JSONObject j = new JSONObject();
                    j.put("t", "join");
                    j.put("name", myName);
                    j.put("acc", myAccId());
                    j.put("avatar", myAvatar);
                    out.write((j.toString() + "\n").getBytes("UTF-8"));
                    out.flush();

                    BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
                    String line = br.readLine();
                    if (line == null) throw new Exception("房间没回应");
                    JSONObject w = new JSONObject(line.trim());
                    if ("full".equals(w.optString("t", ""))) {
                        postStatus("这个房间满了，让房主把人数调大");
                        try { s.close(); } catch (Throwable e) {}
                        return;
                    }
                    mySlot = w.optInt("slot", -1);
                    final int slot = mySlot;
                    final String room = w.optString("roomName", "");
                    final int max = w.optInt("max", 2), mode = w.optInt("mode", 0);
                    myNoWare = w.optBoolean("noWare", false);
                    String ros = readRoster(w);
                    rosterJson = ros;
                    final String fros = ros;
                    post(new Runnable() { public void run() {
                        listener.onConnected(false, slot, room, max, mode, fros);
                    }});
                    s.setSoTimeout(0);
                    guestReadLoop(br);
                } catch (Throwable e) {
                    postStatus("连接失败：" + e.getMessage() + "（检查两台是否同一 WiFi，IP 填房主手机上显示的地址）");
                    post(new Runnable() { public void run() { listener.onDisconnected(); }});
                }
            }
        }).start();
    }

    // 访客侧读房主转来的消息
    private void guestReadLoop(BufferedReader br) {
        try {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.length() == 0) continue;
                JSONObject wrap;
                try { wrap = new JSONObject(line); } catch (Throwable e) { continue; }
                // 房主发出的控制类消息（不带 d 包装）
                if (!wrap.has("d")) {
                    String t = wrap.optString("t", "");
                    if ("full".equals(t)) { postStatus("房间满了"); continue; }
                    if ("start".equals(t) || "roster".equals(t)) {
                        String ros = readRoster(wrap);
                        if ("[]".equals(ros)) ros = rosterJson;
                        rosterJson = ros;
                        final String fros = ros;
                        final boolean st = "start".equals(t);
                        post(new Runnable() { public void run() {
                            listener.onRoster(fros);
                            if (st) listener.onStartGame();
                        }});
                        continue;
                    }
                    continue;
                }
                int from = wrap.optInt("f", 0);
                Object dObj = wrap.opt("d");
                String payload = dObj instanceof JSONObject ? dObj.toString() : wrap.optString("d", "");
                if (payload.length() == 0) continue;
                // 房主转发的控制类消息（开局 / 成员表 / 有人退出）
                try {
                    JSONObject biz = new JSONObject(payload);
                    String bt = biz.optString("t", "");
                    if ("left".equals(bt)) {
                        final int gone = biz.optInt("slot", -1);
                        post(new Runnable() { public void run() { listener.onMemberLeft(gone); }});
                        continue;
                    }
                    if ("start".equals(bt) || "roster".equals(bt)) {
                        String ros = readRoster(biz);
                        if ("[]".equals(ros)) ros = rosterJson;
                        rosterJson = ros;
                        final String fros = ros;
                        final boolean st = "start".equals(bt);
                        post(new Runnable() { public void run() {
                            listener.onRoster(fros);
                            if (st) listener.onStartGame();
                        }});
                        continue;
                    }
                } catch (Throwable ignored) {}
                final int ff = from;
                final String pp = payload;
                post(new Runnable() { public void run() { listener.onMsg(ff, pp); }});
            }
        } catch (Throwable e) {}
        post(new Runnable() { public void run() { listener.onDisconnected(); }});
    }

    /** 发送一条业务消息：房主广播给所有人；访客交给房主转发 */
    public void send(String json) {
        try {
            if (cloud) { cloudSend(json); return; }
            if (isHost) {
                forward(-1, mySlot, json);
            } else if (out != null) {
                out.write(("{\"f\":" + mySlot + ",\"d\":" + json + "}\n").getBytes("UTF-8"));
                out.flush();
            }
        } catch (Throwable e) {}
    }

    public void stop() {
        cancelJoinRetry();
        cancelStartResend();
        cancelGuestResync();
        boolean wasHost = isHost;
        running = false;
        isHost = false;
        if (mqtt != null) {
            try {
                if (cloud) {
                    if (wasHost) {
                        // 清掉大厅保留公告
                        mqtt.publish(lobbyTopic(), "", true);
                    } else {
                        JSONObject lv = new JSONObject();
                        lv.put("t", "leave");
                        lv.put("c", cid);
                        lv.put("slot", mySlot);
                        mqtt.publish(roomTopic(), lv.toString(), false);
                    }
                }
            } catch (Throwable ignored) {}
            mqtt.close();
            mqtt = null;
        }
        cloud = false;
        synchronized (guests) { guests.clear(); }
        avatarImgMap.clear();
        myAvatarImg = "";
        try { if (serverSocket != null) serverSocket.close(); } catch (Throwable e) {}
        try { if (udpHost != null) udpHost.close(); } catch (Throwable e) {}
        try { if (udpScan != null) udpScan.close(); } catch (Throwable e) {}
        synchronized (clients) {
            for (Client c : clients) { try { c.socket.close(); } catch (Throwable e) {} }
            clients.clear();
        }
        try { if (socket != null) socket.close(); } catch (Throwable e) {}
        serverSocket = null;
        udpHost = null;
        udpScan = null;
        socket = null;
        out = null;
        nextSlot = 1;
    }

    private List<String> candidatePrefixes() {
        List<String> out = new ArrayList<String>();
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            while (ifs.hasMoreElements()) {
                NetworkInterface nif = ifs.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                String nn = nif.getName() == null ? "" : nif.getName().toLowerCase();
                if (nn.startsWith("docker") || nn.startsWith("veth") || nn.startsWith("br-")
                        || nn.startsWith("vmnet") || nn.startsWith("tun") || nn.startsWith("rmnet")) continue;
                Enumeration<InetAddress> addrs = nif.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    String ip = addrs.nextElement().getHostAddress();
                    if (!isPrivateV4(ip)) continue;
                    int idx = ip.lastIndexOf('.');
                    String pre = ip.substring(0, idx);
                    if (!out.contains(pre)) out.add(pre);
                }
            }
        } catch (Throwable e) {}
        if (out.isEmpty()) out.add("192.168.1");
        return out;
    }

    private static boolean isPrivateV4(String ip) {
        if (ip == null) return false;
        if (ip.startsWith("192.168.")) return true;
        if (ip.startsWith("10.")) return true;
        if (ip.startsWith("172.")) {
            try {
                int second = Integer.parseInt(ip.split("\\.")[1]);
                return second >= 16 && second <= 31;
            } catch (Throwable e) { return false; }
        }
        return false;
    }

    private List<InetAddress> broadcastTargets() {
        List<InetAddress> out = new ArrayList<InetAddress>();
        try { out.add(InetAddress.getByName("255.255.255.255")); } catch (Throwable ignored) {}
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            while (ifs.hasMoreElements()) {
                NetworkInterface nif = ifs.nextElement();
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress b = ia.getBroadcast();
                    if (b != null && !out.contains(b)) out.add(b);
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private void post(Runnable r) { if (ui != null) ui.post(r); else r.run(); }
    private void postStatus(final String t) {
        post(new Runnable() { public void run() { listener.onStatus(t); }});
    }

    private void noteCloud(String t) {
        lastCloudEvent = t;
        lastCloudEventAt = System.currentTimeMillis();
    }
}
