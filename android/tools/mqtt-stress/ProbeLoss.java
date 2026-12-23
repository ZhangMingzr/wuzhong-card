import java.util.*;

/** 稳定长连接下的投递丢包探针：两台保持连接，连发 60 条 start，统计访客实收。 */
public class ProbeLoss {
    public static void main(String[] args) throws Exception {
        MiniMqtt host = new MiniMqtt("broker.emqx.io", 1883, "probe_h", null, null);
        host.connect();
        host.subscribe("probe/room/1");
        MiniMqtt g = new MiniMqtt("broker.emqx.io", 1883, "probe_g", null, null);
        g.connect();
        g.subscribe("probe/room/1");
        Thread.sleep(400);

        int N = 60;
        for (int i = 0; i < N; i++) {
            host.publish("probe/room/1", "{\"t\":\"start\",\"i\":" + i + "}", false);
            Thread.sleep(250);
        }
        Thread.sleep(1200);

        Set<Integer> got = new HashSet<Integer>();
        for (MiniMqtt.Received r : g.inbox()) {
            String p = r.payload;
            int k = p.indexOf("\"i\":");
            if (k >= 0) {
                try { got.add(Integer.parseInt(p.substring(k + 4).replaceAll("[^0-9].*", ""))); } catch (Exception ignored) {}
            }
        }
        System.out.println("sent=" + N + " received=" + got.size() + " lost=" + (N - got.size()));
        host.disconnectClean(); g.disconnectClean();
        System.exit(got.size() == N ? 0 : 2);
    }
}
