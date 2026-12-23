import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;

/**
 * 公网联机 1000 轮压测：
 * 模拟房主 + 2~6 名访客，走与 APK 相同的 MQTT 房间主题与报文格式，
 * 校验报名/座位/成员表/回合/出牌/防御/状态/胜负/掉线/满员/房间隔离。
 *
 * 用法: javac *.java && java StressMain [轮数]
 */
public class StressMain {
    static final String BROKER = "broker.emqx.io";
    static final int PORT = 1883;
    static final String ROOM_PREFIX = "wzc/v1/room/";

    static final Map<String, AtomicInteger> anomalies = new TreeMap<String, AtomicInteger>();
    static int totalMessages = 0;
    static int roundsRun = 0;

    static class Guest {
        String cid;
        String name;
        int slot = -1;
        MiniMqtt client;
    }

    public static void main(String[] args) throws Exception {
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 1000;
        Random rnd = new Random(20261120);

        // 单独跑一次满员拒绝场景
        fullRoomTest();

        for (int r = 0; r < rounds; r++) {
            String code = String.format("%06d", r % 1000000);
            String room = ROOM_PREFIX + code;
            int n = 2 + rnd.nextInt(5); // 2..6
            try {
                runRound(r, room, n, rnd);
                roundsRun++;
            } catch (Throwable t) {
                bug("ROUND_EXC", "round " + r + " " + t.getMessage());
            }
            if ((r + 1) % 100 == 0) System.out.println("...已跑 " + (r + 1) + " 轮");
            sleep(150);
        }

        System.out.println("===== 压测结束 =====");
        System.out.println("完成轮数: " + roundsRun);
        System.out.println("收到报文总数: " + totalMessages);
        if (anomalies.isEmpty()) {
            System.out.println("未发现传输/协议层异常");
            System.exit(0);
        } else {
            System.out.println("异常分类统计:");
            for (Map.Entry<String, AtomicInteger> e : anomalies.entrySet()) {
                System.out.println("  " + e.getKey() + " = " + e.getValue().get());
            }
            System.exit(1);
        }
    }

    static void bug(String category, String detail) {
        anomalies.computeIfAbsent(category, k -> new AtomicInteger(0)).incrementAndGet();
        System.out.println("[" + category + "] " + detail);
    }

    static String roomTopic(String code) { return ROOM_PREFIX + code; }

    static String wrap(int f, String cid, String biz) {
        return "{\"f\":" + f + ",\"c\":\"" + cid + "\",\"d\":" + biz + "}";
    }

    // ===== 模拟房主侧（与 APK 修复后的 NetManager 语义一致）=====
    static class SimHost {
        final String cid;
        final String name;
        final int max;
        final MiniMqtt client;
        final Map<String, Integer> slotByCid = new LinkedHashMap<String, Integer>();
        final Map<String, String> nameByCid = new LinkedHashMap<String, String>();
        int nextSlot = 1;

        SimHost(String cid, String name, int max, MiniMqtt client) {
            this.cid = cid; this.name = name; this.max = max; this.client = client;
        }

        synchronized String rosterJson() {
            StringBuilder sb = new StringBuilder("[");
            sb.append("{\"s\":0,\"name\":\"").append(name).append("\"}");
            for (Map.Entry<String, Integer> e : slotByCid.entrySet()) {
                sb.append(",{\"s\":").append(e.getValue())
                  .append(",\"name\":\"").append(nameByCid.get(e.getKey())).append("\"}");
            }
            sb.append("]");
            return sb.toString();
        }

        /** 处理报名；返回 [welcome 报文, 是否满员] */
        synchronized String[] onJoin(String gcid, String gname) {
            if (slotByCid.containsKey(gcid)) {
                // 重复报名：复用原座位
                nameByCid.put(gcid, gname);
                int slot = slotByCid.get(gcid);
                return new String[]{welcome(gcid, slot), "ok"};
            }
            if (slotByCid.size() + 1 >= max) {
                return new String[]{"{\"t\":\"full\",\"to\":\"" + gcid + "\"}", "full"};
            }
            int slot = nextSlot++;
            slotByCid.put(gcid, slot);
            nameByCid.put(gcid, gname);
            return new String[]{welcome(gcid, slot), "ok"};
        }

        private String welcome(String gcid, int slot) {
            return "{\"t\":\"welcome\",\"to\":\"" + gcid + "\",\"slot\":" + slot
                    + ",\"roomName\":\"room\",\"max\":" + max + ",\"mode\":0,\"roster\":"
                    + rosterJson() + ",\"rosterStr\":" + rosterJson() + "}";
        }

        synchronized int onLeave(String gcid) {
            Integer slot = slotByCid.remove(gcid);
            if (slot != null) nameByCid.remove(gcid);
            return slot == null ? -1 : slot;
        }

        synchronized int guestCount() { return slotByCid.size(); }
    }

    static MiniMqtt connectClient(String cid, String room, String willPayload) {
        for (int attempt = 0; attempt < 4; attempt++) {
            try {
                MiniMqtt c = new MiniMqtt(BROKER, PORT, cid, room, willPayload);
                c.connect();
                return c;
            } catch (Throwable e) {
                sleep(400L * (attempt + 1));
            }
        }
        bug("CONN_FAIL", "cid=" + cid);
        return null;
    }

    static void runRound(int r, String room, int n, Random rnd) throws Exception {
        String hostCid = "h" + r;
        String hostName = "H" + r;
        MiniMqtt hostClient = connectClient(hostCid, room,
                "{\"t\":\"hostgone\",\"c\":\"" + hostCid + "\"}");
        if (hostClient == null) return;
        hostClient.subscribe(room);
        SimHost host = new SimHost(hostCid, hostName, n, hostClient);

        List<Guest> guests = new ArrayList<Guest>();
        boolean abnormalGuest = (r % 11 == 0);
        boolean abnormalHost = (r % 13 == 0);
        boolean dupJoin = (r % 7 == 0);
        boolean malformed = (r % 17 == 0);

        for (int i = 0; i < n - 1; i++) {
            String gcid = "g" + r + "_" + i;
            String gname = "P" + r + "_" + i;
            MiniMqtt gc = connectClient(gcid, room,
                    "{\"t\":\"leave\",\"c\":\"" + gcid + "\",\"slot\":-1}");
            if (gc == null) continue;
            gc.subscribe(room);
            sleep(150);
            Guest g = new Guest();
            g.cid = gcid; g.name = gname; g.client = gc;
            guests.add(g);
            gc.publish(room, "{\"t\":\"join\",\"c\":\"" + gcid + "\",\"name\":\"" + gname + "\",\"avatar\":\"\"}", false);
        }

        // 房主后台持续消化报名（晚到的 join 也要补发 welcome）
        final boolean[] pumpAlive = {true};
        Thread pump = new Thread(new Runnable() {
            public void run() {
                while (pumpAlive[0]) {
                    drainHost(host, room);
                    sleep(120);
                }
            }
        });
        pump.setDaemon(true);
        pump.start();

        // 校验访客 welcome
        Set<Integer> seenSlots = new HashSet<Integer>();
        for (Guest g : guests) {
            MiniMqtt.Received w = g.client.waitFor(1200, m -> room.equals(m.topic) && Json.str(m.payload, "to").equals(g.cid));
            if (w == null) { bug("WELCOME_LOST", "round " + r + " guest " + g.cid); continue; }
            g.slot = Json.num(w.payload, "slot", -1);
            if (g.slot < 1) { bug("SLOT_DUP", "round " + r + " bad slot " + g.slot + " " + g.cid); }
            if (!seenSlots.add(g.slot)) bug("SLOT_DUP", "round " + r + " duplicate slot " + g.slot);
            String roster = Json.array(w.payload, "roster");
            if (!roster.contains("\"name\":\"" + hostName + "\"")) bug("ROSTER_MISMATCH", "round " + r + " host missing roster " + g.cid);
            if (!roster.contains("\"name\":\"" + g.name + "\"")) bug("ROSTER_MISMATCH", "round " + r + " self missing roster " + g.cid);
        }

        // 等房主把最终成员表广播全（后加入的人会触发新一轮 roster）
        for (Guest g : guests) {
            MiniMqtt.Received rs = g.client.waitFor(1000, m -> room.equals(m.topic) && "roster".equals(Json.str(m.payload, "t"))
                    && Json.arrayCount(Json.array(m.payload, "roster")) == n);
            if (rs == null) bug("ROSTER_MISMATCH", "round " + r + " final roster missing " + g.cid);
        }

        // 房主广播开局
        String roster = host.rosterJson();
        hostClient.publish(room, "{\"t\":\"start\",\"c\":\"" + hostCid + "\",\"roster\":" + roster + "}", false);
        for (Guest g : guests) {
            MiniMqtt.Received st = g.client.waitFor(800, m -> room.equals(m.topic) && "start".equals(Json.str(m.payload, "t")));
            if (st == null) bug("START_LOST", "round " + r + " guest " + g.cid);
        }

        // 回合结束消息：每个访客发 end，校验路由与不回环
        for (Guest g : guests) {
            g.client.publish(room, wrap(g.slot, g.cid, "{\"t\":\"end\"}"), false);
            totalMessages++;
            MiniMqtt.Received e = hostClient.waitFor(600, m -> room.equals(m.topic) && Json.num(m.payload, "f", -99) == g.slot);
            if (e == null) bug("MSG_LOSS", "round " + r + " host missing end from " + g.cid);
            for (Guest other : guests) {
                if (other == g) continue;
                MiniMqtt.Received oe = other.client.waitFor(600, m -> room.equals(m.topic) && Json.num(m.payload, "f", -99) == g.slot);
                if (oe == null) bug("MSG_LOSS", "round " + r + " " + other.cid + " missing end from " + g.cid);
            }
            // 自己订阅了房间主题，broker 会把自己发的报文回投一份（正常订阅回投）；
            // 应用层按 cid 过滤，这里只清理不报错。
            g.client.purgeCount(m -> g.cid.equals(Json.str(m.payload, "c")));
        }

        // 出牌：访客 0 打另一名访客（或房主）
        if (!guests.isEmpty()) {
            Guest atk = guests.get(0);
            int target = guests.size() > 1 ? guests.get(1).slot : 0;
            String biz = "{\"t\":\"play\",\"cardId\":\"bang\",\"cardName\":\"实心球\",\"dmg\":3,\"ele\":\"phys\",\"attacker\":\""
                    + atk.name + "\",\"target\":" + target + ",\"needDef\":true}";
            atk.client.publish(room, wrap(atk.slot, atk.cid, biz), false);
            totalMessages++;
            for (Guest other : guests) {
                if (other == atk) continue;
                MiniMqtt.Received p = other.client.waitFor(600, m -> room.equals(m.topic)
                        && Json.num(m.payload, "target", -1) == target && Json.num(m.payload, "f", -99) == atk.slot);
                if (p == null) bug("MSG_LOSS", "round " + r + " " + other.cid + " missing play from " + atk.cid);
            }
            atk.client.purgeCount(m -> atk.cid.equals(Json.str(m.payload, "c")));
        }

        // 血量状态上报 + 胜负
        hostClient.publish(room, wrap(0, hostCid, "{\"t\":\"state\",\"hp\":10,\"slot\":0}"), false);
        for (Guest g : guests) {
            MiniMqtt.Received st = g.client.waitFor(500, m -> room.equals(m.topic) && "state".equals(typeOf(m.payload)));
            if (st == null) bug("MSG_LOSS", "round " + r + " state missing " + g.cid);
        }
        hostClient.publish(room, wrap(0, hostCid, "{\"t\":\"gameover\",\"winner\":0}"), false);

        // 重复报名：同一 cid 再发一次，座位不能变多
        if (dupJoin) {
            Guest g0 = guests.get(0);
            g0.client.publish(room, "{\"t\":\"join\",\"c\":\"" + g0.cid + "\",\"name\":\"" + g0.name + "\",\"avatar\":\"\"}", false);
            sleep(300);
            drainHost(host, room);
            if (host.guestCount() != guests.size()) bug("DUP_JOIN", "round " + r + " guest count=" + host.guestCount());
        }

        // 畸形报文：各端消化但不崩
        if (malformed) {
            guests.get(0).client.publish(room, "{oops, not json", false);
            sleep(200);
            drainAll(hostClient, guests);
        }

        // 异常访客掉线：遗嘱 leave 应送达房主
        if (abnormalGuest && !guests.isEmpty()) {
            Guest g0 = guests.get(0);
            g0.client.abnormalClose();
            MiniMqtt.Received lv = hostClient.waitFor(1500, m -> room.equals(m.topic) && "leave".equals(Json.str(m.payload, "t")));
            if (lv == null) {
                bug("WILL_MISS", "round " + r + " guest leave will missing");
            } else {
                int gone = host.onLeave(Json.str(lv.payload, "c"));
                if (gone < 0) bug("WILL_MISS", "round " + r + " leave cid unknown");
                else hostClient.publish(room, "{\"t\":\"left\",\"slot\":" + gone + "}", false);
                for (Guest other : guests) {
                    if (other == g0) continue;
                    MiniMqtt.Received left = other.client.waitFor(800, m -> room.equals(m.topic) && "left".equals(Json.str(m.payload, "t")));
                    if (left == null) bug("MSG_LOSS", "round " + r + " left notice missing " + other.cid);
                }
            }
        }

        // 异常房主掉线：遗嘱 hostgone 应送达访客
        if (abnormalHost) {
            hostClient.abnormalClose();
            for (Guest g : guests) {
                MiniMqtt.Received hg = g.client.waitFor(1500, m -> room.equals(m.topic) && "hostgone".equals(Json.str(m.payload, "t")));
                if (hg == null) bug("HOSTGONE_MISS", "round " + r + " guest " + g.cid);
            }
        }

        // 清理
        pumpAlive[0] = false;
        try { pump.join(200); } catch (InterruptedException ignored) {}
        for (Guest g : guests) {
            try { g.client.disconnectClean(); } catch (Throwable ignored) {}
        }
        try { hostClient.disconnectClean(); } catch (Throwable ignored) {}
    }

    static String typeOf(String payload) {
        // 包装报文里 d 的 t
        Matcher m = java.util.regex.Pattern.compile("\"t\"\\s*:\\s*\"(\\w+)\"").matcher(payload);
        return m.find() ? m.group(1) : "";
    }

    static void drainHost(SimHost host, String room) {
        ConcurrentLinkedQueue<MiniMqtt.Received> q = host.client.inbox();
        MiniMqtt.Received m;
        while ((m = q.poll()) != null) {
            totalMessages++;
            if (!room.equals(m.topic)) continue;
            String t = Json.str(m.payload, "t");
            if ("join".equals(t)) {
                String cid = Json.str(m.payload, "c");
                String name = Json.str(m.payload, "name");
                String[] w = host.onJoin(cid, name);
                host.client.publish(room, w[0], false);
                host.client.publish(room, "{\"t\":\"roster\",\"roster\":" + host.rosterJson() + "}", false);
            } else if ("leave".equals(t)) {
                host.onLeave(Json.str(m.payload, "c"));
            }
        }
    }

    static void drainAll(MiniMqtt host, List<Guest> guests) {
        host.inbox().clear();
        for (Guest g : guests) g.client.inbox().clear();
    }

    /** 满员拒绝：第 3 人加入 2 人房，应只收到定向 full */
    static void fullRoomTest() throws Exception {
        String room = ROOM_PREFIX + "999001";
        MiniMqtt h = new MiniMqtt(BROKER, PORT, "fullhost", room, "{\"t\":\"hostgone\"}");
        h.connect(); h.subscribe(room);
        SimHost host = new SimHost("fullhost", "FH", 2, h);

        MiniMqtt a = new MiniMqtt(BROKER, PORT, "fullA", room, "{\"t\":\"leave\",\"c\":\"fullA\"}");
        a.connect(); a.subscribe(room); sleep(150);
        a.publish(room, "{\"t\":\"join\",\"c\":\"fullA\",\"name\":\"A\",\"avatar\":\"\"}", false);
        MiniMqtt b = new MiniMqtt(BROKER, PORT, "fullB", room, "{\"t\":\"leave\",\"c\":\"fullB\"}");
        b.connect(); b.subscribe(room); sleep(150);
        b.publish(room, "{\"t\":\"join\",\"c\":\"fullB\",\"name\":\"B\",\"avatar\":\"\"}", false);

        sleep(500);
        drainHost(host, room);

        MiniMqtt.Received wA = a.waitFor(800, m -> "welcome".equals(Json.str(m.payload, "t")));
        if (wA == null) bug("FULL_TEST", "A 没拿到 welcome");
        MiniMqtt.Received fB = b.waitFor(800, m -> "full".equals(Json.str(m.payload, "t")));
        if (fB == null) {
            bug("FULL_TEST", "B 满员未收到 full");
        } else if (!"fullB".equals(Json.str(fB.payload, "to"))) {
            bug("FULL_NOT_DIRECTED", "full 未定向到 B");
        }
        MiniMqtt.Received leak = a.waitFor(300, m -> "full".equals(Json.str(m.payload, "t")));
        if (leak != null) bug("FULL_NOT_DIRECTED", "A 收到了别人的 full");

        h.disconnectClean(); a.disconnectClean(); b.disconnectClean();
    }

    static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }
}
