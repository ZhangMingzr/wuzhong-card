package wz.card.com;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

/**
 * 极简 MQTT 3.1.1 客户端（明文 TCP，QoS0），仅满足本游戏公网房间中转需要。
 * 不引入任何第三方依赖；支持遗嘱消息(LWT)、订阅、发布、心跳保活。
 */
class MqttClient {

    interface Callback {
        void onConnected();
        void onMessage(String topic, String payload);
        void onDisconnected();
    }

    private final String host;
    private final int port;
    private final String clientId;
    private final String willTopic;
    private final String willPayload;
    private final Callback cb;

    private Socket socket;
    private OutputStream out;
    private volatile boolean running = false;
    private Thread reader;
    private Thread pinger;
    /** 最近一次连接/断线原因，供上层显示，避免静默失败 */
    public String lastError = "";

    MqttClient(String host, int port, String clientId, String willTopic, String willPayload, Callback cb) {
        this.host = host;
        this.port = port;
        this.clientId = clientId;
        this.willTopic = willTopic;
        this.willPayload = willPayload;
        this.cb = cb;
    }

    void connect() {
        new Thread(new Runnable() {
            public void run() {
                try {
                    socket = new Socket();
                    socket.connect(new InetSocketAddress(host, port), 5000);
                    socket.setSoTimeout(0);
                    out = socket.getOutputStream();

                    byte[] id = mqttStr(clientId);
                    byte[] wt = willTopic == null ? null : mqttStr(willTopic);
                    byte[] wp = willPayload == null ? null : mqttStr(willPayload);

                    int flags = 0x02; // clean session
                    if (wt != null) flags |= 0x04; // will flag

                    ByteArray var = new ByteArray();
                    var.write(mqttStr("MQTT"));
                    var.write(4); // protocol level 4
                    var.write(flags);
                    var.write(20); // keepalive high
                    var.write(0);  // keepalive low
                    var.write(id);
                    if (wt != null) { var.write(wt); var.write(wp); }

                    writePacket(0x10, var.toBytes());

                    // CONNACK
                    InputStream in = socket.getInputStream();
                    int b1 = readByte(in);
                    if (b1 < 0) throw new Exception("连接被关闭");
                    int b2 = remainingLength(in);
                    byte[] ack = readFully(in, b2);
                    if (ack.length < 2 || ack[1] != 0) throw new Exception("服务器拒绝连接");

                    running = true;
                    startReader(in);
                    startPinger();
                    lastError = "";
                    cb.onConnected();
                } catch (Throwable e) {
                    lastError = e == null || e.getMessage() == null ? "连接失败" : e.getMessage();
                    closeQuietly();
                    cb.onDisconnected();
                }
            }
        }).start();
    }

    void subscribe(String topic) {
        try {
            ByteArray p = new ByteArray();
            p.write(1); p.write(0); // packet id
            p.write(mqttStr(topic));
            p.write(0); // QoS0
            writePacket(0x82, p.toBytes());
        } catch (Throwable ignored) {}
    }

    void publish(String topic, String payload, boolean retain) {
        try {
            ByteArray p = new ByteArray();
            p.write(mqttStr(topic));
            p.write(raw(payload == null ? "" : payload));
            int flags = retain ? 0x31 : 0x30; // PUBLISH QoS0 retain
            writePacket(flags, p.toBytes());
        } catch (Throwable ignored) {}
    }

    void close() {
        running = false;
        closeQuietly();
    }

    private void closeQuietly() {
        running = false;
        try { if (socket != null) socket.close(); } catch (Throwable e) {}
        socket = null;
        out = null;
    }

    private void startReader(final InputStream in) {
        reader = new Thread(new Runnable() {
            public void run() {
                try {
                    while (running) {
                        int b1 = readByte(in);
                        if (b1 < 0) break;
                        int rem = remainingLength(in);
                        byte[] body = readFully(in, rem);
                        int type = b1 >> 4;
                        if (type == 3) { // PUBLISH
                            parsePublish(body);
                        }
                        // CONNACK / PINGRESP 等忽略
                    }
                } catch (Throwable e) {
                    lastError = e == null || e.getMessage() == null ? "连接已断开" : e.getMessage();
                }
                if (running) {
                    running = false;
                    cb.onDisconnected();
                }
            }
        });
        reader.start();
    }

    private void parsePublish(byte[] body) throws Exception {
        int pos = 0;
        int tlen = ((body[pos] & 0xFF) << 8) | (body[pos + 1] & 0xFF);
        pos += 2;
        String topic = new String(body, pos, tlen, "UTF-8");
        pos += tlen;
        String payload = new String(body, pos, body.length - pos, "UTF-8");
        cb.onMessage(topic, payload);
    }

    private void startPinger() {
        pinger = new Thread(new Runnable() {
            public void run() {
                try {
                    while (running) {
                        Thread.sleep(15000);
                        writePacket(0xC0, new byte[0]); // PINGREQ
                    }
                } catch (Throwable ignored) {}
            }
        });
        pinger.start();
    }

    private void writePacket(int typeFlags, byte[] payload) throws Exception {
        synchronized (this) {
            ByteArray head = new ByteArray();
            head.write(typeFlags);
            writeRemainingLength(head, payload.length);
            out.write(head.toBytes());
            out.write(payload);
            out.flush();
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
        int multiplier = 1;
        int value = 0;
        int digit;
        do {
            digit = readByte(in);
            if (digit < 0) throw new Exception("EOF");
            value += (digit & 127) * multiplier;
            multiplier *= 128;
        } while ((digit & 128) != 0);
        return value;
    }

    private static int readByte(InputStream in) throws Exception {
        return in.read();
    }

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

    private static byte[] utf8(String s) {
        try { return s.getBytes("UTF-8"); } catch (Throwable e) { return new byte[0]; }
    }

    /** MQTT 字符串：2 字节长度前缀 + UTF-8 内容 */
    private static byte[] mqttStr(String s) {
        byte[] b = utf8(s);
        ByteArray o = new ByteArray();
        o.write((b.length >> 8) & 0xFF);
        o.write(b.length & 0xFF);
        o.write(b);
        return o.toBytes();
    }

    private static byte[] raw(String s) { return utf8(s); }

    /** 可变字节缓冲 */
    private static class ByteArray {
        private final java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        void write(int v) { b.write(v); }
        void write(byte[] v) { try { b.write(v); } catch (Throwable ignored) {} }
        byte[] toBytes() { return b.toByteArray(); }
    }
}
