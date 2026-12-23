package wz.card.com;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;
import javax.sound.sampled.Mixer;

/**
 * 音效与背景音乐。
 * 第一选择 Java Sound（Clip）；如果这台机器的 Java 拿不到音频设备
 * （Linux 上很常见：没有 ALSA 设备、只有 PulseAudio、或者运行在没有声卡的环境里），
 * 自动退到系统播放器 paplay / pw-play / aplay / ffplay / mpv / play / afplay 出声。
 */
public class Sfx {
    private Clip bgmClip;
    private Process bgmProc;
    private String bgmName = "bgm";
    private volatile boolean bgmWanted;
    private volatile boolean bgmPaused;
    /** 外部播放器的 BGM 线程是否已经在跑（暂停时线程还在，只是不出声） */
    private volatile boolean bgmThreadAlive;

    private final Map<String, byte[]> cache = new HashMap<String, byte[]>();
    private final Map<String, File> tmpFiles = new HashMap<String, File>();

    public boolean soundOn = true;
    public boolean musicOn = true;

    /** Java Sound 已确认打不开音频设备，之后全部走外部播放器 */
    private boolean javaSoundBroken;
    /** 外部播放器可执行文件（null＝没找到） */
    private String player;
    /** 给玩家看的当前出声方式 */
    private volatile String status = "正在检测音频设备";

    public Sfx() { detect(); }

    // ===== 设备检测 =====
    private void detect() {
        try {
            Clip c = AudioSystem.getClip();
            if (c != null) { c.close(); javaSoundBroken = false; status = "系统音频输出"; return; }
        } catch (Throwable ignored) { }
        javaSoundBroken = true;
        player = findPlayer();
        if (player != null) status = "外部播放器 " + new File(player).getName();
        else status = "没有检测到可用的音频输出";
    }

    public String status() { return status; }

    /** 是不是因为 Java 拿不到声卡，改走了系统播放器 */
    public boolean usingFallback() { return javaSoundBroken; }

    /** 这台机器有没有办法出声 */
    public boolean available() { return !javaSoundBroken || player != null; }

    private static String findPlayer() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.startsWith("win")) {
            // Windows 一般走 Java Sound；万一没声，用系统自带的 PowerShell 播
            String root = System.getenv("SystemRoot");
            if (root == null) root = "C:\\Windows";
            File ps = new File(root, "System32\\WindowsPowerShell\\v1.0\\powershell.exe");
            if (ps.isFile()) return ps.getAbsolutePath();
        }
        String[][] cands = {
                {"paplay"}, {"pw-play"}, {"aplay"}, {"ffplay"}, {"mpv"}, {"play"}, {"afplay"}
        };
        String path = System.getenv("PATH");
        if (path == null) path = "/usr/bin:/bin:/usr/local/bin";
        String[] dirs = path.split(File.pathSeparator);
        for (String[] names : cands) {
            for (String n : names) {
                for (String d : dirs) {
                    if (d.isEmpty()) continue;
                    File f = new File(d, n);
                    if (f.isFile() && f.canExecute()) return f.getAbsolutePath();
                }
            }
        }
        return null;
    }

    // ===== 资源 =====
    private byte[] load(String path) {
        if (cache.containsKey(path)) return cache.get(path);
        try {
            InputStream is = getClass().getResourceAsStream(path);
            if (is == null) { cache.put(path, null); return null; }
            BufferedInputStream bis = new BufferedInputStream(is);
            byte[] b = readAll(bis);
            bis.close();
            cache.put(path, b);
            return b;
        } catch (Exception e) { cache.put(path, null); return null; }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    /** 外部播放器要一个真实文件：第一次用时写到临时目录 */
    private File file(String name) {
        File f = tmpFiles.get(name);
        if (f != null && f.isFile()) return f;
        byte[] data = load("/assets/sfx/" + name + ".wav");
        if (data == null) return null;
        try {
            File dir = new File(System.getProperty("java.io.tmpdir", "."), "wuzhong-card-sfx");
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            File out = new File(dir, name + ".wav");
            FileOutputStream fo = new FileOutputStream(out);
            fo.write(data);
            fo.close();
            tmpFiles.put(name, out);
            return out;
        } catch (Exception e) { return null; }
    }

    // ===== 播放 =====
    public void play(final String name, final float vol) {
        if (!soundOn) return;
        final byte[] data = load("/assets/sfx/" + name + ".wav");
        if (data == null) return;
        if (!javaSoundBroken) {
            try {
                final Clip clip = openClip(data, vol);
                clip.addLineListener(new javax.sound.sampled.LineListener() {
                    public void update(LineEvent ev) {
                        if (ev.getType() == LineEvent.Type.STOP) clip.close();
                    }
                });
                clip.start();
                return;
            } catch (Throwable t) {
                javaSoundBroken = true;              // 这台机器 Java 出不了声，以后别再试
                player = findPlayer();
                status = player != null ? "外部播放器 " + new File(player).getName() : "没有检测到可用的音频输出";
            }
        }
        playExternal(name, vol);
    }

    private void playExternal(String name, float vol) {
        if (player == null) return;
        File f = file(name);
        if (f == null) return;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd(f, vol, false));
            pb.redirectErrorStream(true);
            drain(pb.start());
        } catch (Exception ignored) { }
    }

    private Clip openClip(byte[] data, float vol) throws Exception {
        AudioInputStream ais = AudioSystem.getAudioInputStream(new ByteArrayInputStream(data));
        Clip clip = AudioSystem.getClip();
        clip.open(ais);
        setVol(clip, vol);
        return clip;
    }

    public void startBgm() { startBgm("bgm"); }

    /** 按模式换 BGM（河流战争用 river_bgm） */
    public void startBgm(final String name) {
        bgmName = name;
        if (!musicOn) { stopBgm(); return; }
        stopBgm();
        bgmWanted = true;
        bgmPaused = false;
        if (!javaSoundBroken) {
            final byte[] data = load("/assets/sfx/" + name + ".wav");
            if (data != null) {
                try {
                    bgmClip = openClip(data, 0.7f);
                    bgmClip.loop(Clip.LOOP_CONTINUOUSLY);
                    return;
                } catch (Throwable t) {
                    javaSoundBroken = true;
                    player = findPlayer();
                    status = player != null ? "外部播放器 " + new File(player).getName() : "没有检测到可用的音频输出";
                }
            }
        }
        startExternalBgm();
    }

    private void startExternalBgm() {
        if (player == null) return;
        final File f = file(bgmName);
        if (f == null) return;
        if (bgmThreadAlive) return;
        bgmThreadAlive = true;
        Thread th = new Thread(new Runnable() {
            public void run() {
                int fastFail = 0;
                while (bgmWanted) {
                    if (bgmPaused) {
                        try { Thread.sleep(180); } catch (InterruptedException e) { return; }
                        continue;
                    }
                    long t0 = System.currentTimeMillis();
                    try {
                        ProcessBuilder pb = new ProcessBuilder(cmd(f, 0.7f, true));
                        pb.redirectErrorStream(true);
                        Process p = pb.start();
                        bgmProc = p;
                        drain(p);
                        p.waitFor();
                    } catch (Exception e) {
                        return;     // 播放器本身起不来，别再死循环
                    }
                    if (!bgmWanted) break;
                    // 播放器一起来就死（这台机器根本没声卡）：试 3 次就放弃，别空转
                    if (System.currentTimeMillis() - t0 < 800) {
                        if (++fastFail >= 3) {
                            status = "播放器起不来（这台机器没有可用的声音设备）";
                            break;
                        }
                    } else {
                        fastFail = 0;
                    }
                    try { Thread.sleep(220); } catch (InterruptedException e) { return; }
                }
                bgmThreadAlive = false;
            }
        }, "wz-bgm");
        th.setDaemon(true);
        th.start();
    }

    /** 把播放器的输出读掉，避免管道写满把进程卡住 */
    private static void drain(final Process p) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    InputStream in = p.getInputStream();
                    byte[] buf = new byte[4096];
                    while (in.read(buf) > 0) { }
                } catch (Exception ignored) { }
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private List<String> cmd(File f, float vol, boolean bgm) {
        List<String> c = new ArrayList<String>();
        String n = new File(player).getName();
        int pct = Math.max(1, Math.min(100, Math.round(vol * 100)));
        c.add(player);
        if ("powershell.exe".equalsIgnoreCase(n)) {
            c.add("-NoProfile");
            c.add("-WindowStyle"); c.add("Hidden");
            c.add("-Command");
            c.add("(New-Object Media.SoundPlayer '" + f.getAbsolutePath().replace("'", "''") + "').PlaySync()");
        } else if ("paplay".equals(n)) {
            c.add("--volume=" + Math.max(1, Math.min(65536, Math.round(vol * 65536))));
            c.add(f.getAbsolutePath());
        } else if ("pw-play".equals(n)) {
            c.add("--volume=" + String.format(java.util.Locale.US, "%.2f", vol));
            c.add(f.getAbsolutePath());
        } else if ("aplay".equals(n)) {
            c.add("-q");
            c.add(f.getAbsolutePath());
        } else if ("ffplay".equals(n)) {
            c.add("-nodisp");
            c.add("-autoexit");
            c.add("-loglevel"); c.add("quiet");
            c.add("-volume"); c.add(String.valueOf(pct));
            if (bgm) { c.add("-loop"); c.add("0"); }
            c.add(f.getAbsolutePath());
        } else if ("mpv".equals(n)) {
            c.add("--no-video");
            c.add("--really-quiet");
            c.add("--volume=" + pct);
            if (bgm) c.add("--loop=inf");
            c.add(f.getAbsolutePath());
        } else if ("play".equals(n)) {
            c.add("-q");
            c.add("-v"); c.add(String.format(java.util.Locale.US, "%.2f", vol));
            c.add(f.getAbsolutePath());
        } else if ("afplay".equals(n)) {
            c.add("-v"); c.add(String.format(java.util.Locale.US, "%.2f", vol));
            c.add(f.getAbsolutePath());
        } else {
            c.add(f.getAbsolutePath());
        }
        return c;
    }

    public void pauseBgm() {
        bgmPaused = true;
        if (bgmClip != null && bgmClip.isRunning()) bgmClip.stop();
        killBgmProc();
    }

    public void resumeBgm() {
        if (!musicOn) return;
        bgmPaused = false;
        if (bgmClip != null && !bgmClip.isRunning()) {
            try { bgmClip.start(); return; } catch (Exception ignored) { }
        }
        if (bgmWanted && bgmProc == null && bgmClip == null && !bgmThreadAlive) startExternalBgm();
    }

    public void stopBgm() {
        bgmWanted = false;
        bgmPaused = false;
        if (bgmClip != null) {
            try { bgmClip.stop(); bgmClip.close(); } catch (Exception ignored) { }
            bgmClip = null;
        }
        killBgmProc();
    }

    private void killBgmProc() {
        Process p = bgmProc;
        bgmProc = null;
        if (p != null) {
            try { p.destroy(); } catch (Exception ignored) { }
        }
    }

    /** 设置页试听：确认这台机器到底出不出声 */
    public void test() {
        boolean s = soundOn;
        soundOn = true;
        play("hit1", 1f);
        soundOn = s;
    }

    /** 外部文件播放用的探测实例（整合包出手音效走这里） */
    private static Sfx fileProbe;

    /**
     * 播一个磁盘上的音频文件（整合包配的出手音效）：先试 Java Sound（wav 稳），
     * 拿不到声卡或用外部播放器时直接交给系统播放器（mp3 也能放）。
     * 不跟随对局音效开关——玩家自己配的音，出牌就该响。
     */
    public static void playFileOnce(final File f, final float vol) {
        if (f == null || !f.isFile()) return;
        Thread th = new Thread(new Runnable() {
            public void run() {
                try {
                    AudioInputStream ais = AudioSystem.getAudioInputStream(f);
                    final Clip clip = AudioSystem.getClip();
                    clip.open(ais);
                    setVol(clip, vol);
                    clip.addLineListener(new javax.sound.sampled.LineListener() {
                        public void update(LineEvent ev) {
                            if (ev.getType() == LineEvent.Type.STOP) clip.close();
                        }
                    });
                    clip.start();
                    return;
                } catch (Throwable ignored) { }
                // 退回系统播放器（mp3 / ogg 只有它能放）
                try {
                    if (fileProbe == null) fileProbe = new Sfx();
                    if (fileProbe.player == null) return;
                    ProcessBuilder pb = new ProcessBuilder(fileProbe.cmd(f, vol, false));
                    pb.redirectErrorStream(true);
                    drain(pb.start());
                } catch (Throwable ignored) { }
            }
        }, "wz-mod-sfx");
        th.setDaemon(true);
        th.start();
    }

    private static void setVol(Clip clip, float v) {
        try {
            FloatControl c = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
            float db = (float) (Math.log10(Math.max(0.0001, v)) * 20.0);
            c.setValue(Math.max(c.getMinimum(), Math.min(c.getMaximum(), db)));
        } catch (Exception ignored) { }
    }
}
