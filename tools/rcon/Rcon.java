import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Minimal RCON client for dev servers and the crash harness. Single-file program, no dependencies:
 *
 *   java tools/rcon/Rcon.java <host> <port> <password> <command> [<command> ...]
 *
 * Prints each command's response. Exit code 0 on success, 1 on auth failure, 2 on connection error.
 * Optional system property -Drcon.waitSeconds=N retries the connection for up to N seconds (server starting).
 */
public final class Rcon {
    private static final int TYPE_AUTH = 3;
    private static final int TYPE_COMMAND = 2;

    public static void main(String[] args) throws Exception {
        if (args.length < 4) {
            System.err.println("usage: java Rcon.java <host> <port> <password> <command> [<command> ...]");
            System.exit(64);
        }
        String host = args[0];
        int port = Integer.parseInt(args[1]);
        long deadline = System.currentTimeMillis() + Long.getLong("rcon.waitSeconds", 0L) * 1000L;
        Socket socket = null;
        while (socket == null) {
            try {
                Socket s = new Socket();
                s.connect(new InetSocketAddress(host, port), 3000);
                socket = s;
            } catch (IOException e) {
                if (System.currentTimeMillis() > deadline) {
                    System.err.println("rcon: cannot connect to " + host + ":" + port + ": " + e.getMessage());
                    System.exit(2);
                }
                Thread.sleep(1000);
            }
        }
        try (Socket s = socket) {
            s.setSoTimeout(30_000);
            OutputStream out = s.getOutputStream();
            DataInputStream in = new DataInputStream(s.getInputStream());
            send(out, 1, TYPE_AUTH, args[2]);
            Packet auth = read(in);
            if (auth.id == -1) {
                System.err.println("rcon: authentication failed");
                System.exit(1);
            }
            for (int i = 3; i < args.length; i++) {
                send(out, 100 + i, TYPE_COMMAND, args[i]);
                Packet response = read(in);
                System.out.println(response.body);
            }
        }
    }

    private record Packet(int id, int type, String body) {
    }

    private static void send(OutputStream out, int id, int type, String body) throws IOException {
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocate(4 + 4 + 4 + payload.length + 2).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(4 + 4 + payload.length + 2).putInt(id).putInt(type).put(payload).put((byte) 0).put((byte) 0);
        out.write(buf.array());
        out.flush();
    }

    private static Packet read(DataInputStream in) throws IOException {
        int length = Integer.reverseBytes(in.readInt());
        byte[] data = new byte[length];
        in.readFully(data);
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int id = buf.getInt();
        int type = buf.getInt();
        String body = new String(data, 8, Math.max(0, length - 10), StandardCharsets.UTF_8);
        return new Packet(id, type, body);
    }
}
