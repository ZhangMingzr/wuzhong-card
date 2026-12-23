import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

/**
 * 压测用极简 MQTT 3.1.1 客户端（QoS0，明文 TCP），与 APK 内 MqttClient 同协议。
 * 仅用于公网联机 1000 轮场景压测，不引入第三方依赖。
 */
public class MiniMqtt {
    public static class Received {
        public final String topic;
        public final String payload;
        public Received(String topic, String payload) {
            this.topic = topic;
            this.payload = payload;
        }
    }

    private final String host;
    private final int port;
    private final String clientId;
    private final String willTopic;
    private final String willPayload;
    private Socket socket;
    private OutputStream out;
    private volatile boolean running = false;
    private final ConcurrentLinkedQueue<Received> inbox = new ConcurrentLinkedQueue<Received>();
    private Thread reader;

    public MiniMqtt(String host, int port, String clientId, String willTopic, String willPayload) {
        this.host = host;
        this.port = port;
        this.clientId = clientId;
        this.willTopic = willTopic;
        this.willPayload = willPayload;
    }

    public void connect() throws Exception {
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        out = socket.getOutputStream();

        byte[] id = str(clientId);
        byte[] wt = willTopic == null ? null : str(willTopic);
        byte[] wp = willPayload == null ? null : str(willPayload);

        int flags = 0x02;
        if (wt != null) flags |= 0x04;

        ByteArray var = new ByteArray();
        var.write(str("MQTT"));
        var.write(4);
        var.write(flags);
        var.write(20);
        var.write(0);
        var.write(id);
        if (wt != null) { var.write(wt); var.write(wp); }
        writePacket(0x10, var.toBytes());

        InputStream in = socket.getInputStream();
        int b1 = readByte(in);
        if (b1 < 0) throw new Exception("连接被关闭");
        int rem = remainingLength(in);
        byte[] ack = readFully(in, rem);
        if (ack.length < 2 || ack[1] != 0) throw new Exception("服务器拒绝连接 rc=" + (ack.length < 2 ? -1 : ack[1]));

        running = true;
        startReader(in);
    }

    public void subscribe(String topic) {
        ByteArray p = new ByteArray();
        p.write(1); p.write(0);
        p.write(str(topic));
        p.write(0);
        writePacket(0x82, p.toBytes());
    }

    public void publish(String topic, String payload, boolean retain) {
        ByteArray p = new ByteArray();
        p.write(str(topic));
        p.write(raw(payload == null ? "" : payload));
        int flags = retain ? 0x31 : 0x30;
        writePacket(flags, p.toBytes());
    }

    public ConcurrentLinkedQueue<Received> inbox() { return inbox; }

    /** 阻塞等待一条满足断言的消息，超时返回 null；不匹配的消息保留在队列里 */
    public Received waitFor(long timeoutMs, java.util.function.Predicate<Received> pred) {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            Iterator<Received> it = inbox.iterator();
            while (it.hasNext()) {
                Received r = it.next();
                if (pred.test(r)) { it.remove(); return r; }
            }
            try { TimeUnit.MILLISECONDS.sleep(20); } catch (InterruptedException ignored) {}
        }
        return null;
    }

    /** 清掉满足条件的消息，返回清掉的条数（如回环自检） */
    public int purgeCount(java.util.function.Predicate<Received> pred) {
        int n = 0;
        Iterator<Received> it = inbox.iterator();
        while (it.hasNext()) {
            if (pred.test(it.next())) { it.remove(); n++; }
        }
        return n;
    }

    public void disconnectClean() {
        running = false;
        try {
            if (socket != null) {
                try { writePacket(0xE0, new byte[0]); } catch (Throwable ignored) {}
                socket.close();
            }
        } catch (Throwable ignored) {}
        socket = null; out = null;
    }

    /** 异常断开：不发 DISCONNECT，触发 broker 投递遗嘱 */
    public void abnormalClose() {
        running = false;
        try { if (socket != null) socket.close(); } catch (Throwable ignored) {}
        socket = null; out = null;
    }

    private void startReader(final InputStream in) {
        reader = new Thread(new Runnable() {
            public void run() {                try {
                    while (running) {
                        int b1 = readByte(in);
                        if (b1 < 0) break;
                        int rem = remainingLength(in);
                        byte[] body = readFully(in, rem);
                        int type = b1 >> 4;
                        if (type == 3) parsePublish(body);
                    }
                } catch (Throwable ignored) {}
                if (running) { running = false; }
            }
        });
        reader.setDaemon(true);
        reader.start();
    }

    private void parsePublish(byte[] body) throws Exception {
        int pos = 0;
        int tlen = ((body[pos] & 0xFF) << 8) | (body[pos + 1] & 0xFF);
        pos += 2;
        String topic = new String(body, pos, tlen, StandardCharsets.UTF_8);
        pos += tlen;
        String payload = new String(body, pos, body.length - pos, StandardCharsets.UTF_8);
        inbox.add(new Received(topic, payload));
    }

    private void writePacket(int typeFlags, byte[] payload) {
        synchronized (this) {
            try {
                ByteArray head = new ByteArray();
                head.write(typeFlags);
                writeRemainingLength(head, payload.length);
                out.write(head.toBytes());
                out.write(payload);
                out.flush();
            } catch (Throwable ignored) {}
        }
    }

    private static void writeRemainingLength(ByteArray out, int len) {
        do {
            int d = len % 128;
            len /= 128;
            if (len > 0) d |= 128;
            out.write(d);
        } while (len > 0);
    }

    private static int remainingLength(InputStream in) throws Exception {
        int multiplier = 1, value = 0, digit;
        do {
            digit = readByte(in);
            if (digit < 0) throw new Exception("EOF");
            value += (digit & 127) * multiplier;
            multiplier *= 128;
        } while ((digit & 128) != 0);
        return value;
    }

    private static int readByte(InputStream in) throws Exception { return in.read(); }

    private static byte[] readFully(InputStream in, int n) throws Exception {
        byte[] buf = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(buf, off, n - off);
            if (r < 0) throw new Exception("EOF");
            off += r;
        }
        return buf;
    }

    private static byte[] str(String s) {
        byte[] b = raw(s);
        ByteArray o = new ByteArray();
        o.write((b.length >> 8) & 0xFF);
        o.write(b.length & 0xFF);
        o.write(b);
        return o.toBytes();
    }

    private static byte[] raw(String s) { return s.getBytes(StandardCharsets.UTF_8); }

    private static class ByteArray {
        private final java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        void write(int v) { b.write(v); }
        void write(byte[] v) { try { b.write(v); } catch (Throwable ignored) {} }
        byte[] toBytes() { return b.toByteArray(); }
    }
}
