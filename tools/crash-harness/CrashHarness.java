import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Crash harness (SPEC 8): starts a testmod dedicated server (1.19.2, 1.20.1, 1.21.1 or 26.x), fills a field of leaving blocks, starts
 * {@code /movingday pack loaded}, hard-kills the whole server process tree at a random moment, restarts and checks
 * that the item totals (crates, parcels resolved, block contents, item entities) never changed. Repeats, then lets
 * the last job finish and checks that every leaving block was packed.
 *
 * <pre>
 *   java tools/crash-harness/CrashHarness.java [--mc 1.21.1|1.19.2|1.20.1|26.1.2|26.3|26.4] [--loader neoforge|forge|fabric|both]
 *                                              [--kills N] [--blocks N] [--seed S]
 * </pre>
 *
 * "both" means the two loaders of that version (1.21.1 and 26.x: NeoForge + Fabric; 1.20.1: Forge + Fabric; 1.19.2: Forge only).
 * Run from the repository root with JDK 17+. Uses {@code mc/<mc>/gradlew :<loader>:runCrashServer --no-daemon}
 * so the server JVM is a descendant of the harness and can be killed (TerminateProcess / SIGKILL), not stopped.
 * The game directory is {@code mc/<mc>/<loader>/build/crash-harness}; it is wiped at the start. By running this
 * you accept the Minecraft EULA for that dev server (eula.txt is written with eula=true).
 * Exit code 0 = all checks passed.
 */
public final class CrashHarness {
    private static final Pattern COUNT = Pattern.compile(
            "total=(\\d+) kinds=(\\d+) leaving=(\\d+) crates=(\\d+) unreadable=(\\d+) unloaded=(\\d+) hash=([0-9a-f]+)");

    record Count(long total, int kinds, int leaving, int crates, int unreadable, int unloaded, String hash) {
        boolean sameItems(Count o) {
            return total == o.total && hash.equals(o.hash);
        }

        @Override
        public String toString() {
            return "total=" + total + " kinds=" + kinds + " leaving=" + leaving + " crates=" + crates
                    + " unreadable=" + unreadable + " unloaded=" + unloaded + " hash=" + hash;
        }
    }

    private final Path repo;
    private final String loader;
    private final Path gameDir;
    private final Path mcDir;
    private final Random random;
    private final int kills;
    private final int blocks;
    private final PrintWriter report;
    private final List<String> failures = new ArrayList<>();
    private int rconPort;
    private String rconPassword;
    private Process server;
    private int launch;

    CrashHarness(Path repo, String mc, String loader, int kills, int blocks, long seed) throws IOException {
        this.repo = repo;
        this.loader = loader;
        this.mcDir = repo.resolve("mc").resolve(mc);
        this.gameDir = mcDir.resolve(loader).resolve("build/crash-harness");
        this.random = new Random(seed);
        this.kills = kills;
        this.blocks = blocks;
        Files.createDirectories(gameDir.getParent());
        this.report = new PrintWriter(Files.newBufferedWriter(gameDir.getParent().resolve("crash-harness-report.txt")), true);
        log("crash harness: mc=" + mc + " loader=" + loader + " kills=" + kills + " blocks=" + blocks + " seed=" + seed);
    }

    public static void main(String[] args) throws Exception {
        String mc = "1.21.1";
        String loader = "both";
        int kills = 4;
        int blocks = 240;
        long seed = System.nanoTime();
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--mc" -> mc = args[++i];
                case "--loader" -> loader = args[++i];
                case "--kills" -> kills = Integer.parseInt(args[++i]);
                case "--blocks" -> blocks = Integer.parseInt(args[++i]);
                case "--seed" -> seed = Long.parseLong(args[++i]);
                default -> {
                    System.err.println("unknown argument " + args[i]);
                    System.exit(64);
                }
            }
        }
        Path repo = Path.of("").toAbsolutePath();
        if (!Files.exists(repo.resolve("mc").resolve(mc).resolve("settings.gradle"))) {
            System.err.println("run from the repository root (and give an existing --mc version)");
            System.exit(64);
        }
        List<String> loaders = !loader.equals("both") ? List.of(loader)
                : mc.equals("1.19.2") ? List.of("forge")
                : mc.equals("1.20.1") ? List.of("forge", "fabric") : List.of("neoforge", "fabric");
        boolean ok = true;
        for (String l : loaders) {
            CrashHarness h = new CrashHarness(repo, mc, l, kills, blocks, seed);
            ok &= h.run();
        }
        System.exit(ok ? 0 : 1);
    }

    boolean run() throws Exception {
        try {
            prepare();
            start();
            log(rcon("mdtest populate " + blocks));
            rcon("save-all flush");
            Count baseline = count();
            log("baseline: " + baseline);
            if (baseline.leaving() != blocks || baseline.unreadable() != 0 || baseline.unloaded() != 0) {
                fail("bad baseline " + baseline);
                return finish();
            }
            Count last = baseline;
            for (int k = 1; k <= kills && last.leaving() > 0; k++) {
                startPack();
                long delay = 300 + random.nextInt(20_000); // the job saves every 256 blocks (~13 s here): kills land before and after
                Thread.sleep(delay);
                log("kill #" + k + " after " + delay + " ms");
                kill();
                start();
                Count c = count();
                log("after kill #" + k + ": " + c);
                check(baseline, c, "after kill #" + k);
                log("reconcile: " + rcon("movingday reconcile").replace('\n', ' '));
                last = c;
            }
            if (last.leaving() > 0) {
                startPack();
                waitForJobs();
            }
            stopServer();
            start();
            Count end = count();
            log("final: " + end);
            check(baseline, end, "final");
            if (end.leaving() != 0) {
                fail("leaving blocks left after the final job: " + end.leaving());
            }
            stopServer();
        } catch (Exception e) {
            fail("harness error: " + e);
            e.printStackTrace();
            if (server != null) {
                kill();
            }
        }
        return finish();
    }

    private boolean finish() {
        if (server != null && server.isAlive()) {
            kill();
        }
        log(failures.isEmpty() ? "RESULT " + loader + ": PASS" : "RESULT " + loader + ": FAIL " + failures);
        report.close();
        return failures.isEmpty();
    }

    private void check(Count baseline, Count now, String when) {
        if (!now.sameItems(baseline)) {
            fail(when + ": item totals changed: " + baseline + " -> " + now);
        }
        if (now.unreadable() != 0) {
            fail(when + ": unreadable parcels " + now.unreadable());
        }
        if (now.unloaded() != 0) {
            fail(when + ": forced chunks not loaded " + now.unloaded());
        }
    }

    private void fail(String message) {
        failures.add(message);
        log("FAIL " + message);
    }

    private void log(String line) {
        String l = "[" + loader + "] " + line;
        System.out.println(l);
        if (report != null) {
            report.println(l);
        }
    }

    // --- server ------------------------------------------------------------------------------------------------

    private void prepare() throws IOException {
        if (Files.exists(gameDir)) {
            try (Stream<Path> walk = Files.walk(gameDir)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
        Files.createDirectories(gameDir.resolve("config/movingday"));
        rconPort = freePort();
        byte[] pw = new byte[12];
        new SecureRandom().nextBytes(pw);
        rconPassword = HexFormat.of().formatHex(pw);
        Files.writeString(gameDir.resolve("eula.txt"), "eula=true\n");
        Files.writeString(gameDir.resolve("server.properties"), String.join("\n",
                "enable-rcon=true",
                "rcon.port=" + rconPort,
                "rcon.password=" + rconPassword,
                "server-port=" + freePort(),
                "server-ip=127.0.0.1",
                "online-mode=false",
                "level-type=minecraft\\:flat",
                "generate-structures=false",
                "spawn-protection=0",
                "max-tick-time=-1",
                // 1.21.2+: an empty server stops ticking after 60 s, which would freeze the job (older versions ignore it)
                "pause-when-empty-seconds=0",
                "view-distance=4",
                "simulation-distance=4",
                "sync-chunk-writes=true",
                "") );
        Files.writeString(gameDir.resolve("config/movingday/plan.json"), """
                {
                  "leaving": [
                    {"match": "mod:movingday_testmod", "removedIn": "2.0.0", "blocks": "pack", "items": "parcel"}
                  ]
                }
                """);
        // slow the job down so kills land in the middle of it
        Files.writeString(gameDir.resolve("config/movingday/settings.json"), """
                {
                  "tickBudgetMs": 1,
                  "maxBlocksPerTick": 1,
                  "minTps": 1.0,
                  "requireBackupConfirm": true
                }
                """);
    }

    private void start() throws Exception {
        launch++;
        boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
        List<String> cmd = new ArrayList<>();
        if (windows) {
            cmd.addAll(List.of("cmd.exe", "/c", mcDir.resolve("gradlew.bat").toString()));
        } else {
            cmd.add(mcDir.resolve("gradlew").toString());
        }
        cmd.addAll(List.of(":" + loader + ":runCrashServer", "--no-daemon", "--console=plain", "-q"));
        File out = gameDir.getParent().resolve("crash-harness-server-" + launch + ".log").toFile();
        server = new ProcessBuilder(cmd).directory(mcDir.toFile()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.to(out)).start();
        long deadline = System.currentTimeMillis() + 600_000;
        while (true) {
            if (!server.isAlive()) {
                throw new IOException("server exited during start (see " + out + ")");
            }
            try {
                rcon("list");
                break;
            } catch (IOException e) {
                if (System.currentTimeMillis() > deadline) {
                    throw new IOException("server did not open RCON in time (see " + out + ")");
                }
                Thread.sleep(2000);
            }
        }
        log("server up (launch " + launch + ")");
    }

    /** Graceful stop (the final flushing save runs). */
    private void stopServer() throws InterruptedException {
        try {
            rcon("stop");
        } catch (IOException e) {
            // the connection may close before the reply
        }
        if (!server.waitFor(180, TimeUnit.SECONDS)) {
            fail("server did not stop");
            kill();
        }
    }

    /** Hard kill: every process in the tree at once (the game JVM never gets to save). */
    private void kill() {
        List<ProcessHandle> tree = new ArrayList<>(server.toHandle().descendants().toList());
        tree.add(server.toHandle());
        for (ProcessHandle p : tree) {
            p.destroyForcibly();
        }
        for (ProcessHandle p : tree) {
            try {
                p.onExit().get(60, TimeUnit.SECONDS);
            } catch (Exception e) {
                log("process " + p.pid() + " did not exit: " + e);
            }
        }
    }

    private void startPack() throws Exception {
        rcon("movingday pack loaded");
        long deadline = System.currentTimeMillis() + 300_000;
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(1000);
            String r = rcon("movingday pack loaded confirm i-have-a-backup");
            if (r.contains("Packing started")) {
                log(r.trim());
                return;
            }
        }
        throw new IOException("pack loaded was never confirmed");
    }

    private void waitForJobs() throws Exception {
        long deadline = System.currentTimeMillis() + 1_800_000;
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(3000);
            if (rcon("movingday jobs").contains("No jobs are running")) {
                return;
            }
        }
        fail("final job did not finish in time");
    }

    /** Counts once every force-loaded chunk is there; right after a start some may still be loading. */
    private Count count() throws Exception {
        long deadline = System.currentTimeMillis() + 120_000;
        Count c = countNow();
        while (c.unloaded() > 0 && System.currentTimeMillis() < deadline) {
            log("waiting for " + c.unloaded() + " chunks to load before counting");
            Thread.sleep(1000);
            c = countNow();
        }
        return c;
    }

    private Count countNow() throws Exception {
        String r = rcon("mdtest count");
        Matcher m = COUNT.matcher(r);
        if (!m.find()) {
            throw new IOException("unexpected count output: " + r);
        }
        return new Count(Long.parseLong(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
                Integer.parseInt(m.group(4)), Integer.parseInt(m.group(5)), Integer.parseInt(m.group(6)), m.group(7));
    }

    private static int freePort() throws IOException {
        try (ServerSocket s = new ServerSocket(0)) {
            return s.getLocalPort();
        }
    }

    // --- RCON (same protocol as tools/rcon/Rcon.java) -----------------------------------------------------------

    private String rcon(String command) throws IOException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", rconPort), 3000);
            s.setSoTimeout(120_000);
            OutputStream out = s.getOutputStream();
            DataInputStream in = new DataInputStream(s.getInputStream());
            send(out, 1, 3, rconPassword);
            if (read(in)[0].equals("-1")) {
                throw new IOException("rcon authentication failed");
            }
            send(out, 2, 2, command);
            return read(in)[1];
        }
    }

    private static void send(OutputStream out, int id, int type, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(14 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(10 + payload.length).putInt(id).putInt(type).put(payload).put((byte) 0).put((byte) 0);
        out.write(buf.array());
        out.flush();
    }

    private static String[] read(DataInputStream in) throws IOException {
        int length = Integer.reverseBytes(in.readInt());
        byte[] data = new byte[length];
        in.readFully(data);
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int id = buf.getInt();
        buf.getInt();
        return new String[] {String.valueOf(id), new String(data, 8, Math.max(0, length - 10), StandardCharsets.UTF_8)};
    }
}
