package wz.card.com;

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
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONObject;

/**
 * 电脑版联机：和安卓版走**完全相同的一套局域网协议**，所以电脑能和手机同房对打。
 *
 *   发现：UDP 8889，房主每秒广播自己的房间信息，也回应访客的 DISCOVER 探测；
 *   对局：TCP 8888，房主中转所有人的消息（星型），访客之间不直连。
 *   消息：逐行 JSON。业务消息带包装 {"f":座位,"d":{...}}；
 *         握手/名单/开局用 {"t":"welcome"/"roster"/"start"}（名单用 rosterStr 文本）。
 */
public class Net implements GameEngine.NetSender {

    public static final int PORT = 8888;
    public static final int UDP_PORT = 8889;
    private static final String DISCOVER = "WZ_DISCOVER_V1";
    private static final int MAX_PLAYERS = 6;

    public interface Listener {
        /** 公网房间就绪（房主 / 访客都会回调）：code 是 6 位房间号 */
        void onCloudReady(String code, boolean host, int mySlot, int mode, String rosterStr);
        /** 成员变化（座位→名字），座位按升序；房主和访客都会收到 */
        void onPeers(Map<Integer, String> peers);
        /** 开局：我的座位、名单文本（JSON 数组文本）、模式 */
        void onStart(int mySlot, String rosterStr, int mode);
        /** 收到别人发来的一手 */
        void onMsg(int fromSlot, JSONObject d);
        /** 断开 */
        void onClosed(String reason);
    }

    private final boolean host;
    private final String myName;
    private final String myAvatar;
    private int mySlot = 0;
    private int mode = 0;
    private volatile boolean closed = false;
    private Listener listener;

    private ServerSocket server;
    private Socket sock;
    private OutputStream out;
    private BufferedReader in;
    private DatagramSocket udpHost;
    private DatagramSocket udpAdvertise;

    // ===== 公网房间（MQTT 中转：和手机同一套 broker / topic / 报文） =====
    public static final String MQTT_HOST = "broker.emqx.io";
    public static final int MQTT_PORT = 1883;
    private boolean cloud = false;
    private String roomCode = "";
    private String cid = "";
    private MqttClient mq;
    private int cloudNextSlot = 1;
    private boolean gameStarted = false;
    private final Map<Integer, String> cidOfSlot = Collections.synchronizedMap(new LinkedHashMap<Integer, String>());
    private final Map<Integer, String> avatarImgs = Collections.synchronizedMap(new LinkedHashMap<Integer, String>());

    private final Map<Integer, Peer> peers = Collections.synchronizedMap(new LinkedHashMap<Integer, Peer>());

    private static class Peer {
        int slot;
        String accId = "";
        String name;
        String avatar = "";
        Socket s;
        OutputStream o;
    }

    private Net(boolean host, String myName, String myAvatar, Listener l) {
        this.host = host;
        this.myName = myName == null || myName.trim().isEmpty() ? "玩家" : myName.trim();
        this.myAvatar = myAvatar == null ? "" : myAvatar;
        this.listener = l;
    }

    // ===================== 建房 / 加入 =====================
    public static Net startHost(String myName, String myAvatar, Listener l) throws Exception {
        final Net n = new Net(true, myName, myAvatar, l);
        n.server = new ServerSocket();
        n.server.setReuseAddress(true);
        n.server.bind(new InetSocketAddress(PORT));
        new Thread(new Runnable() { public void run() { n.acceptLoop(); } }, "wz-accept").start();
        n.startUdpResponder();
        n.startAdvertise();
        return n;
    }

    public static Net join(String ip, String myName, String myAvatar, Listener l) throws Exception {
        final Net n = new Net(false, myName, myAvatar, l);
        Socket s = new Socket();
        s.connect(new InetSocketAddress(ip.trim(), PORT), 4000);
        s.setSoTimeout(6000);
        n.sock = s;
        n.out = s.getOutputStream();
        JSONObject j = new JSONObject();
        j.put("t", "join");
        j.put("name", n.myName);
        j.put("avatar", n.myAvatar);
        j.put("avatarImg", n.myAvatarImg());
        j.put("acc", myAccId());
        n.writeRaw(j.toString());
        n.in = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
        String line = n.in.readLine();
        if (line == null) throw new Exception("房间没回应");
        JSONObject w = new JSONObject(line.trim());
        String t = w.optString("t", "");
        if ("full".equals(t)) throw new Exception("这个房间满了");
        if (!"welcome".equals(t)) throw new Exception("对面不是房间：" + line.trim());
        n.mySlot = w.optInt("slot", 1);
        n.mode = w.optInt("mode", 0);
        String hostImg = w.optString("avatarImg", "");
        if (hostImg.length() > 0) n.avatarImgs.put(Integer.valueOf(0), hostImg);
        String ros = readRoster(w);
        if (ros.length() == 0) ros = "[]";
        s.setSoTimeout(0);
        final String roster0 = ros;
        final Listener fl = l;
        if (fl != null) {
            javax.swing.SwingUtilities.invokeLater(new Runnable() {
                public void run() { fl.onPeers(parseRosterMap(roster0)); }
            });
        }
        new Thread(new Runnable() { public void run() { n.readLoop(); } }, "wz-read").start();
        return n;
    }

    // ===================== 房主：接连接 =====================
    private void acceptLoop() {
        int nextSlot = 1;
        while (!closed) {
            try {
                final Socket s = server.accept();
                s.setSoTimeout(6000);
                final BufferedReader br = new BufferedReader(new InputStreamReader(s.getInputStream(), "UTF-8"));
                String first = br.readLine();
                if (first == null) { s.close(); continue; }
                first = first.trim();
                if (DISCOVER.equals(first) || "PING".equals(first)) {
                    // 手机/电脑扫描房间：回一行房间信息就关
                    OutputStream po = s.getOutputStream();
                    po.write((myInfo().toString() + "\n").getBytes("UTF-8"));
                    po.flush();
                    s.close();
                    continue;
                }
                JSONObject jo = new JSONObject(first);
                if (!"join".equals(jo.optString("t", ""))) { s.close(); continue; }
                if (nextSlot > MAX_PLAYERS - 1) {
                    OutputStream po = s.getOutputStream();
                    po.write("{\"t\":\"full\"}\n".getBytes("UTF-8"));
                    po.flush();
                    s.close();
                    continue;
                }
                Peer p = new Peer();
                p.slot = nextSlot++;
                p.s = s;
                p.o = s.getOutputStream();
                p.name = jo.optString("name", "玩家" + p.slot);
                p.accId = jo.optString("acc", "");
                p.avatar = jo.optString("avatar", "");
                peers.put(p.slot, p);
                String gimg0 = jo.optString("avatarImg", "");
                if (gimg0.length() > 0) avatarImgs.put(Integer.valueOf(p.slot), gimg0);
                s.setSoTimeout(0);

                // 回 welcome（不带 d 包装，和手机一样）
                JSONObject w = new JSONObject();
                w.put("t", "welcome");
                w.put("slot", p.slot);
                w.put("roomName", "");
                w.put("max", MAX_PLAYERS);
                w.put("mode", modeOfRoom());
                w.put("noWare", false);
                w.put("avatarImg", myAvatarImg());
                w.put("rosterStr", rosterStr());
                writePeer(p, w.toString());

                broadcastRoster();
                notifyPeers();
                readPeer(p, br);
            } catch (Exception e) {
                if (!closed) close("房间关闭");
                return;
            }
        }
    }

    private int modeOfRoom() {
        try { return Integer.parseInt(Store.pref("wz_mode", "0")); } catch (Exception e) { return 0; }
    }

    private void readPeer(final Peer p, final BufferedReader br) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String line;
                    while ((line = br.readLine()) != null) {
                        if (closed) return;
                        line = line.trim();
                        if (line.length() == 0) continue;
                        if (line.indexOf("\"d\"") < 0) continue;   // 只转发业务消息
                        JSONObject wrap = new JSONObject(line);
                        int f = wrap.optInt("f", p.slot);
                        relay(f, line);       // 转发给其他所有人
                        JSONObject d = wrap.optJSONObject("d");
                        if (d == null) {
                            String raw = wrap.optString("d", "");
                            if (raw.startsWith("{")) d = new JSONObject(raw);
                        }
                        final int ff = f;
                        final JSONObject dd = d;
                        if (dd != null && listener != null) {
                            javax.swing.SwingUtilities.invokeLater(new Runnable() {
                                public void run() { listener.onMsg(ff, dd); }
                            });
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    peers.remove(p.slot);
                    broadcastRoster();
                    notifyPeers();
                }
            }
        }, "wz-peer-" + p.slot).start();
    }

    // ===================== 名单 =====================
    /** 名单文本（和安卓 rosterStr 同格式） */
    /** 我的账号 ID（好友系统用，roster 里带出去，局后能一键加最近一起玩的人） */
    public static String myAccId() {
        try {
            String id = Accounts.currentId();
            return id == null ? "" : id;
        } catch (Throwable t) {
            return "";
        }
    }

    public String rosterStr() {
        StringBuilder sb = new StringBuilder("[");
        sb.append("{\"s\":0,\"name\":\"").append(esc(myName)).append("\",\"avatar\":\"").append(esc(myAvatar))
                .append("\",\"id\":\"").append(esc(myAccId())).append("\"}");
        synchronized (peers) {
            for (Peer p : peers.values()) {
                sb.append(",{\"s\":").append(p.slot).append(",\"name\":\"").append(esc(p.name))
                        .append("\",\"avatar\":\"").append(esc(p.avatar))
                        .append("\",\"id\":\"").append(esc(p.accId)).append("\"}");
            }
        }
        sb.append("]");
        return sb.toString();
    }

    private void broadcastRoster() {
        if (!host) return;
        JSONObject d = new JSONObject();
        try { d.put("t", "roster"); d.put("rosterStr", rosterStr()); } catch (Exception ignored) { }
        JSONObject wrap = new JSONObject();
        try { wrap.put("f", 0); wrap.put("d", d); } catch (Exception ignored) { }
        relay(-1, wrap.toString());
    }

    private void notifyPeers() {
        final Map<Integer, String> m = parseRosterMap(rosterStr());
        if (listener != null) {
            javax.swing.SwingUtilities.invokeLater(new Runnable() {
                public void run() { listener.onPeers(m); }
            });
        }
    }

    private JSONObject myInfo() {
        JSONObject info = new JSONObject();
        try {
            info.put("name", myName);
            info.put("avatar", myAvatar);
            info.put("roomName", "");
            info.put("max", MAX_PLAYERS);
            info.put("mode", modeOfRoom());
            info.put("noWare", false);
            info.put("count", peers.size() + 1);
        } catch (Exception ignored) { }
        return info;
    }

    // ===================== UDP 发现 =====================
    private void startUdpResponder() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    udpHost = new DatagramSocket(null);
                    udpHost.setReuseAddress(true);
                    udpHost.bind(new InetSocketAddress(UDP_PORT));
                    byte[] buf = new byte[512];
                    while (!closed) {
                        DatagramPacket p = new DatagramPacket(buf, buf.length);
                        udpHost.receive(p);
                        String req = new String(p.getData(), 0, p.getLength(), "UTF-8").trim();
                        if (!DISCOVER.equals(req)) continue;
                        byte[] resp = (myInfo().toString() + "\n").getBytes("UTF-8");
                        udpHost.send(new DatagramPacket(resp, resp.length, p.getAddress(), p.getPort()));
                    }
                } catch (Exception ignored) { }
            }
        }, "wz-udp-host").start();
    }

    private void startAdvertise() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    udpAdvertise = new DatagramSocket();
                    udpAdvertise.setBroadcast(true);
                    while (!closed) {
                        byte[] b = (myInfo().toString() + "\n").getBytes("UTF-8");
                        for (InetAddress a : broadcastTargets()) {
                            try { udpAdvertise.send(new DatagramPacket(b, b.length, a, UDP_PORT)); } catch (Exception ignored) { }
                        }
                        Thread.sleep(1000);
                    }
                } catch (Exception ignored) { }
            }
        }, "wz-udp-adv").start();
    }

    static List<InetAddress> broadcastTargets() {
        List<InetAddress> list = new ArrayList<InetAddress>();
        try {
            java.util.Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    if (ia.getBroadcast() != null) list.add(ia.getBroadcast());
                }
            }
        } catch (Exception ignored) { }
        if (list.isEmpty()) {
            try { list.add(InetAddress.getByName("255.255.255.255")); } catch (Exception ignored) { }
        }
        return list;
    }

    /** 找房间：广播探测 + 听房主每秒的广告；返回 "ip|房主名|人数|模式" */
    public static List<String> discover(int waitMs) {
        final List<String> found = new ArrayList<String>();
        DatagramSocket ds = null;
        try {
            ds = new DatagramSocket(null);
            ds.setReuseAddress(true);
            ds.bind(new InetSocketAddress(UDP_PORT));
            ds.setBroadcast(true);
            ds.setSoTimeout(300);
            byte[] req = DISCOVER.getBytes("UTF-8");
            for (InetAddress a : broadcastTargets()) {
                try { ds.send(new DatagramPacket(req, req.length, a, UDP_PORT)); } catch (Exception ignored) { }
            }
            long end = System.currentTimeMillis() + waitMs;
            byte[] buf = new byte[512];
            while (System.currentTimeMillis() < end) {
                try {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    ds.receive(p);
                    String txt = new String(p.getData(), 0, p.getLength(), "UTF-8").trim();
                    JSONObject o = new JSONObject(txt);
                    String line = p.getAddress().getHostAddress() + "|" + o.optString("name", "玩家")
                            + "|" + o.optInt("count", 1) + "|" + o.optInt("mode", 0);
                    if (!found.contains(line)) found.add(line);
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) {
        } finally {
            try { if (ds != null) ds.close(); } catch (Exception ignored) { }
        }
        return found;
    }

    // ===================== 公网建房 / 加入 =====================
    public static Net startCloudHost(String myName, String myAvatar, Listener l) {
        final Net n = new Net(true, myName, myAvatar, l);
        n.cloud = true;
        n.roomCode = randomCode();
        n.cid = randomId();
        n.mySlot = 0;
        n.mq = new MqttClient(MQTT_HOST, MQTT_PORT, n.cid, n.roomTopic(),
                "{\"t\":\"hostgone\",\"c\":\"" + n.cid + "\"}", n.cloudCallback());
        n.mq.connect();
        return n;
    }

    public static Net connectCloud(String code, String myName, String myAvatar, Listener l) {
        final Net n = new Net(false, myName, myAvatar, l);
        n.cloud = true;
        n.roomCode = code == null ? "" : code.trim();
        n.cid = randomId();
        n.mySlot = -1;
        n.mq = new MqttClient(MQTT_HOST, MQTT_PORT, n.cid, n.roomTopic(),
                "{\"t\":\"leave\",\"c\":\"" + n.cid + "\",\"slot\":-1}", n.cloudCallback());
        n.mq.connect();
        return n;
    }

    /** 6 位房间号：去掉了容易看错的 0/O、1/I */
    private static String randomCode() {
        String abc = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
        java.util.Random r = new java.util.Random();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 6; i++) sb.append(abc.charAt(r.nextInt(abc.length())));
        return sb.toString();
    }

    private static String randomId() {
        java.util.Random r = new java.util.Random();
        StringBuilder sb = new StringBuilder("pc");
        for (int i = 0; i < 10; i++) sb.append((char) ('a' + r.nextInt(26)));
        return sb.toString();
    }

    private String roomTopic() { return "wzc/v1/room/" + roomCode; }

    public boolean isCloud() { return cloud; }
    public String roomCode() { return roomCode; }
    public String myCid() { return cid; }

    /** 本机相册头像缩成 64×64 PNG base64（和手机 avimg 同一格式） */
    public String myAvatarImg() {
        try {
            java.awt.image.BufferedImage img = Store.avatarImage();
            if (img == null) return "";
            int side = Math.min(img.getWidth(), img.getHeight());
            java.awt.image.BufferedImage cut = img.getSubimage((img.getWidth() - side) / 2,
                    (img.getHeight() - side) / 2, side, side);
            java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(64, 64,
                    java.awt.image.BufferedImage.TYPE_INT_RGB);
            java.awt.Graphics2D g = out.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(cut, 0, 0, 64, 64, null);
            g.dispose();
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(out, "png", bos);
            return java.util.Base64.getEncoder().encodeToString(bos.toByteArray());
        } catch (Throwable e) {
            return "";
        }
    }

    public String avatarImgOf(int slot) {
        String v = avatarImgs.get(Integer.valueOf(slot));
        return v == null ? "" : v;
    }

    private void publishCloud(JSONObject o) {
        if (mq == null || o == null) return;
        try { mq.publish(roomTopic(), o.toString(), false); } catch (Throwable ignored) { }
    }

    private String lobbyTopic() { return "wzc/v1/lobby"; }

    /** 房主把房间公告到大厅主题（保留消息），手机端「附近房间」列表就靠它 */
    private void announceLobby() {
        try {
            JSONObject a = new JSONObject();
            a.put("t", "announce");
            a.put("code", roomCode);
            a.put("name", myName);
            a.put("avatar", myAvatar);
            a.put("roomName", myName + "的房间");
            a.put("max", MAX_PLAYERS);
            a.put("mode", mode);
            a.put("noWare", false);
            a.put("count", peers.size() + 1);
            mq.publish(lobbyTopic(), a.toString(), true);
        } catch (Throwable ignored) { }
    }

    /** 关房时清掉大厅公告，不然手机上会一直看到这个房 */
    private void clearLobby() {
        try { if (mq != null) mq.publish(lobbyTopic(), "", true); } catch (Throwable ignored) { }
    }

    private void cloudBroadcastRoster() {
        if (!host) return;
        JSONObject d = new JSONObject();
        try { d.put("t", "roster"); d.put("rosterStr", rosterStr()); } catch (Exception ignored) { }
        JSONObject wrap = new JSONObject();
        try { wrap.put("f", 0); wrap.put("d", d); } catch (Exception ignored) { }
        publishCloud(wrap);
        notifyPeers();
    }

    private void cloudPublishStart() {
        if (mq == null) return;
        JSONObject st = new JSONObject();
        try {
            st.put("t", "start");
            st.put("c", cid);
            st.put("noWare", false);
            st.put("rosterStr", rosterStr());
            st.put("mode", mode);
        } catch (Exception ignored) { }
        publishCloud(st);
    }

    /** 公网侧所有消息（MQTT 回调线程） */
    private MqttClient.Callback cloudCallback() {
        return new MqttClient.Callback() {
            public void onConnected() {
                mq.subscribe(roomTopic());
                if (host) {
                    announceLobby();
                    notifyPeers();
                    if (listener != null) {
                        final int m = mySlot; final int md = mode;
                        final String ros = rosterStr(); final String code = roomCode;
                        javax.swing.SwingUtilities.invokeLater(new Runnable() {
                            public void run() { listener.onCloudReady(code, true, m, md, ros); }
                        });
                    }
                } else {
                    cloudSendJoin();
                    startJoinRetry();
                }
            }

            public void onMessage(String topic, String payload) {
                try {
                    JSONObject o = new JSONObject(payload);
                    String selfC = o.optString("c", "");
                    if (cid.length() > 0 && cid.equals(selfC)) return;   // 自己发的不回环
                    if (o.optJSONObject("d") != null || o.optString("d", "").startsWith("{")) {
                        final int from = o.optInt("f", -1);
                        JSONObject d = o.optJSONObject("d");
                        if (d == null) d = new JSONObject(o.optString("d", "{}"));
                        final JSONObject dd = d;
                        if (handleControl(dd)) return;
                        if (listener != null && from >= 0) {
                            javax.swing.SwingUtilities.invokeLater(new Runnable() {
                                public void run() { listener.onMsg(from, dd); }
                            });
                        }
                        return;
                    }
                    String t = o.optString("t", "");
                    if (host) cloudHostOn(o, t); else cloudGuestOn(o, t);
                } catch (Throwable ignored) { }
            }

            public void onDisconnected() {
                if (closed) return;
                String err = mq == null ? "" : mq.lastError;
                close(err == null || err.length() == 0 ? "公网连接断了" : "公网连接断了：" + err);
            }
        };
    }

    private void startJoinRetry() {
        new Thread(new Runnable() {
            public void run() {
                int tries = 0;
                while (!closed && !host && mySlot < 0 && tries < 8) {
                    try { Thread.sleep(3000); } catch (Exception ignored) { }
                    if (closed || mySlot >= 0) return;
                    tries++;
                    cloudSendJoin();
                }
                if (!closed && !host && mySlot < 0 && listener != null) {
                    javax.swing.SwingUtilities.invokeLater(new Runnable() {
                        public void run() { listener.onClosed("没等到房主回应：房间号不对，或房主已经退出"); }
                    });
                }
            }
        }, "wz-cloud-join").start();
    }

    private void cloudSendJoin() {
        JSONObject j = new JSONObject();
        try {
            j.put("t", "join");
            j.put("c", cid);
            j.put("name", myName);
            j.put("avatar", myAvatar);
            j.put("avatarImg", myAvatarImg());
        } catch (Exception ignored) { }
        publishCloud(j);
    }

    private void cloudHostOn(JSONObject o, String t) {
        try {
            if ("join".equals(t)) {
                String gcid = o.optString("c", "");
                String gname = o.optString("name", "玩家");
                String gavatar = o.optString("avatar", "");
                String gimg = o.optString("avatarImg", "");
                int slot = -1;
                synchronized (peers) {
                    for (Peer p : peers.values()) {
                        if (gcid.equals(cidOfSlot.get(Integer.valueOf(p.slot)))) { slot = p.slot; p.name = gname; break; }
                    }
                    if (slot < 0) {
                        if (peers.size() + 1 >= MAX_PLAYERS) {
                            JSONObject full = new JSONObject();
                            full.put("t", "full"); full.put("to", gcid);
                            publishCloud(full);
                            return;
                        }
                        Peer p = new Peer();
                        p.slot = cloudNextSlot++;
                        p.name = gname;
                        p.avatar = gavatar;
                        peers.put(Integer.valueOf(p.slot), p);
                        cidOfSlot.put(Integer.valueOf(p.slot), gcid);
                        slot = p.slot;
                    }
                    if (gimg != null && gimg.length() > 0) avatarImgs.put(Integer.valueOf(slot), gimg);
                }
                JSONObject w = new JSONObject();
                w.put("t", "welcome");
                w.put("to", gcid);
                w.put("slot", slot);
                w.put("roomName", myName + "的房间");
                w.put("max", MAX_PLAYERS);
                w.put("mode", mode);
                w.put("noWare", false);
                w.put("avatarImg", myAvatarImg());
                w.put("rosterStr", rosterStr());
                publishCloud(w);
                broadcastAvImg(slot, avatarImgs.get(Integer.valueOf(slot)));
                cloudBroadcastRoster();
                if (gameStarted) cloudPublishStart();
            } else if ("leave".equals(t)) {
                String gcid = o.optString("c", "");
                int gone = -1;
                synchronized (peers) {
                    for (java.util.Iterator<Peer> it = peers.values().iterator(); it.hasNext(); ) {
                        Peer p = it.next();
                        if (gcid.equals(cidOfSlot.get(Integer.valueOf(p.slot)))) { gone = p.slot; it.remove(); break; }
                    }
                }
                if (gone >= 0) {
                    cidOfSlot.remove(Integer.valueOf(gone));
                    avatarImgs.remove(Integer.valueOf(gone));
                    JSONObject left = new JSONObject();
                    left.put("t", "left"); left.put("slot", gone);
                    publishCloud(left);
                    cloudBroadcastRoster();
                }
            } else if ("avimg".equals(t)) {
                int slot = o.optInt("slot", -1);
                String img = o.optString("img", "");
                if (slot >= 0 && img.length() > 0) avatarImgs.put(Integer.valueOf(slot), img);
            }
        } catch (Throwable ignored) { }
    }

    private void broadcastAvImg(int slot, String img) {
        if (!host || img == null || img.length() == 0) return;
        JSONObject a = new JSONObject();
        try { a.put("t", "avimg"); a.put("slot", slot); a.put("img", img); } catch (Exception ignored) { }
        publishCloud(a);
    }

    private void cloudGuestOn(JSONObject o, String t) {
        try {
            if ("welcome".equals(t)) {
                if (!cid.equals(o.optString("to", ""))) return;
                mySlot = o.optInt("slot", -1);
                mode = o.optInt("mode", 0);
                String hostImg = o.optString("avatarImg", "");
                if (hostImg.length() > 0) avatarImgs.put(Integer.valueOf(0), hostImg);
                final String ros = readRoster(o);
                if (listener != null) {
                    final int ms = mySlot; final int md = mode; final String code = roomCode;
                    javax.swing.SwingUtilities.invokeLater(new Runnable() {
                        public void run() { listener.onCloudReady(code, false, ms, md, ros); }
                    });
                    javax.swing.SwingUtilities.invokeLater(new Runnable() {
                        public void run() { listener.onPeers(parseRosterMap(ros)); }
                    });
                }
            } else if ("roster".equals(t)) {
                final String ros = readRoster(o);
                if (listener != null) {
                    javax.swing.SwingUtilities.invokeLater(new Runnable() {
                        public void run() { listener.onPeers(parseRosterMap(ros)); }
                    });
                }
            } else if ("avimg".equals(t)) {
                int slot = o.optInt("slot", -1);
                String img = o.optString("img", "");
                if (slot >= 0 && img.length() > 0) avatarImgs.put(Integer.valueOf(slot), img);
            } else if ("left".equals(t)) {
                int gone = o.optInt("slot", -1);
                if (gone >= 0) {
                    cidOfSlot.remove(Integer.valueOf(gone));
                    avatarImgs.remove(Integer.valueOf(gone));
                }
            } else if ("start".equals(t)) {
                final String ros = readRoster(o);
                mode = o.optInt("mode", mode);
                if (listener != null) {
                    final int md = mode;
                    javax.swing.SwingUtilities.invokeLater(new Runnable() {
                        public void run() {
                            listener.onPeers(parseRosterMap(ros));
                            listener.onStart(mySlot, ros, md);
                        }
                    });
                }
            } else if ("full".equals(t)) {
                String to = o.optString("to", "");
                if (to.length() > 0 && !to.equals(cid)) return;
                close("这个房间满了");
            } else if ("hostgone".equals(t)) {
                close("房主关掉了房间");
            }
        } catch (Throwable ignored) { }
    }

    // ===================== 收发 =====================
    /** 引擎发一手：包上我的座位号；房主自己广播，访客交给房主转发 */
    public void send(String innerJson) {
        if (closed || innerJson == null) return;
        try {
            JSONObject wrap = new JSONObject();
            wrap.put("f", mySlot);
            wrap.put("d", new JSONObject(innerJson));
            if (cloud) { wrap.put("c", cid); publishCloud(wrap); return; }
            String line = wrap.toString();
            if (host) relay(-1, line);
            else writeRaw(line);
        } catch (Exception ignored) { }
    }

    private synchronized void writeRaw(String line) {
        try {
            if (out == null) return;
            out.write((line + "\n").getBytes("UTF-8"));
            out.flush();
        } catch (Exception e) {
            close("网络断了");
        }
    }

    private void writePeer(Peer p, String line) {
        try {
            synchronized (p) {
                p.o.write((line + "\n").getBytes("UTF-8"));
                p.o.flush();
            }
        } catch (Exception ignored) { }
    }

    /** 房主把一行发给除 skipSlot 以外的所有人（skipSlot=-1 全发） */
    private void relay(int skipSlot, String line) {
        if (!host) return;
        if (System.getenv("WZ_NET_DEBUG") != null) System.out.println("[relay skip=" + skipSlot + "] " + line);
        List<Peer> list;
        synchronized (peers) { list = new ArrayList<Peer>(peers.values()); }
        for (Peer p : list) {
            if (p.slot == skipSlot) continue;
            writePeer(p, line);
        }
    }

    private void readLoop() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                if (closed) return;
                line = line.trim();
                if (line.length() == 0) continue;
                JSONObject wrap = new JSONObject(line);
                if (System.getenv("WZ_NET_DEBUG") != null) System.out.println("[cli recv] " + line);
                if (line.indexOf("\"d\"") < 0) { handleControl(wrap); continue; }
                int f = wrap.optInt("f", -1);
                JSONObject d = wrap.optJSONObject("d");
                if (d == null) {
                    String raw = wrap.optString("d", "");
                    if (raw.startsWith("{")) d = new JSONObject(raw);   // 兼容把 d 当字符串发的实现
                }
                if (d == null) continue;
                if (handleControl(d)) continue;
                final int ff = f;
                final JSONObject dd = d;
                if (listener != null) {
                    javax.swing.SwingUtilities.invokeLater(new Runnable() {
                        public void run() { listener.onMsg(ff, dd); }
                    });
                }
            }
        } catch (Exception ignored) {
        } finally {
            close("房主关掉了房间");
        }
    }

    /** 处理 start / roster；返回 true 表示这条已经吃掉 */
    private boolean handleControl(JSONObject o) {
        String t = o.optString("t", "");
        if ("roster".equals(t)) {
            final String ros = readRoster(o);
            if (ros.length() > 0 && listener != null && !"[]".equals(ros)) {
                javax.swing.SwingUtilities.invokeLater(new Runnable() {
                    public void run() { listener.onPeers(parseRosterMap(ros)); }
                });
            }
            return true;
        }
        if ("start".equals(t)) {
            final String ros = readRoster(o);
            final int modeIn = o.optInt("mode", mode);
            if (listener != null) {
                javax.swing.SwingUtilities.invokeLater(new Runnable() {
                    public void run() { listener.onStart(mySlot, ros, modeIn); }
                });
            }
            return true;
        }
        if ("left".equals(t)) {
            final String ros = readRoster(o);
            if (ros.length() > 0 && listener != null && !"[]".equals(ros)) {
                javax.swing.SwingUtilities.invokeLater(new Runnable() {
                    public void run() { listener.onPeers(parseRosterMap(ros)); }
                });
            }
            return true;
        }
        return false;
    }

    /** 房主宣布开局（按手机同款包装发出去） */
    public void startGame(int modeIn) {
        if (!host) return;
        mode = modeIn;
        if (cloud) {
            gameStarted = true;
            cloudPublishStart();
            for (int i = 1; i <= 2; i++) {
                final int delay = 1000 * i;
                new Thread(new Runnable() {
                    public void run() {
                        try { Thread.sleep(delay); } catch (Exception ignored) { }
                        if (!closed) cloudPublishStart();
                    }
                }, "wz-start-resend").start();
            }
            return;
        }
        JSONObject d = new JSONObject();
        try {
            d.put("t", "start");
            d.put("noWare", false);
            d.put("rosterStr", rosterStr());
            d.put("mode", modeIn);
        } catch (Exception ignored) { }
        JSONObject wrap = new JSONObject();
        try { wrap.put("f", 0); wrap.put("d", d); } catch (Exception ignored) { }
        relay(-1, wrap.toString());
    }

    public int mySlot() { return mySlot; }
    public int mode() { return mode; }
    public boolean isHost() { return host; }
    public boolean isClosed() { return closed; }

    public void stop() { close(""); }

    private void close(String reason) {
        if (closed) return;
        closed = true;
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        try { if (udpHost != null) udpHost.close(); } catch (Exception ignored) { }
        try { if (udpAdvertise != null) udpAdvertise.close(); } catch (Exception ignored) { }
        synchronized (peers) {
            for (Peer p : peers.values()) { try { p.s.close(); } catch (Exception ignored) { } }
            peers.clear();
        }
        try { if (sock != null) sock.close(); } catch (Exception ignored) { }
        if (cloud && host) clearLobby();
        try { if (mq != null) mq.close(); } catch (Exception ignored) { }
        if (listener != null && reason != null && reason.length() > 0) {
            final String r = reason;
            javax.swing.SwingUtilities.invokeLater(new Runnable() {
                public void run() { listener.onClosed(r); }
            });
        }
    }

    // ===================== 名单解析 =====================
    private static final Pattern ROSTER_ITEM = Pattern.compile(
            "\\{\\s*\"s\"\\s*:\\s*(\\d+)\\s*,\\s*\"name\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    /** 名单文本 → 座位:名字 */
    public static Map<Integer, String> parseRosterMap(String rosterStr) {
        Map<Integer, String> m = new LinkedHashMap<Integer, String>();
        if (rosterStr == null) return m;
        Matcher mt = ROSTER_ITEM.matcher(rosterStr);
        while (mt.find()) {
            try { m.put(Integer.parseInt(mt.group(1)), unesc(mt.group(2))); } catch (Exception ignored) { }
        }
        return m;
    }

    /** 房主/手机都可能把名单放在 rosterStr 或 roster 数组里，两个都认 */
    static String readRoster(JSONObject o) {
        String s = o.optString("rosterStr", "");
        if (s == null) s = "";
        s = s.trim();
        if (s.startsWith("[")) return s;
        Object arr = o.get("roster");
        if (arr != null) {
            String t = String.valueOf(arr).trim();
            if (t.startsWith("[")) return t;
        }
        return "[]";
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String unesc(String s) {
        return s == null ? "" : s.replace("\\\"", "\"").replace("\\\\", "\\");
    }

    /** 本机局域网 IP（大厅里显示给手机/电脑输） */
    public static String localIp() {
        try {
            java.util.Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                java.util.Enumeration<InetAddress> as = ni.getInetAddresses();
                while (as.hasMoreElements()) {
                    InetAddress a = as.nextElement();
                    if (a.isLoopbackAddress() || a.getHostAddress().indexOf(':') >= 0) continue;
                    return a.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return "127.0.0.1";
    }
}
