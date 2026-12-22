package dev.ersa.redis;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

final class TcpProxy implements AutoCloseable {
    private final String targetHost;
    private final int targetPort;
    private final int localPort;
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private volatile ServerSocket server;
    private volatile boolean running;

    TcpProxy(String targetHost, int targetPort, int localPort) {
        this.targetHost = targetHost;
        this.targetPort = targetPort;
        this.localPort = localPort;
    }

    int port() {
        return localPort;
    }

    synchronized void start() throws IOException {
        if (running) return;
        ServerSocket socket = new ServerSocket();
        socket.setReuseAddress(true);
        socket.bind(new InetSocketAddress("127.0.0.1", localPort));
        this.server = socket;
        this.running = true;
        Thread thread = new Thread(() -> acceptLoop(socket), "TcpProxy-Accept");
        thread.setDaemon(true);
        thread.start();
    }

    private void acceptLoop(ServerSocket serverSocket) {
        while (running && !serverSocket.isClosed()) {
            Socket client = null;
            Socket target = null;
            try {
                client = serverSocket.accept();
                sockets.add(client);
                target = new Socket();
                sockets.add(target);
                target.connect(new InetSocketAddress(targetHost, targetPort), 2000);
                pump(client, target);
                pump(target, client);
            } catch (IOException exception) {
                closeQuietly(client);
                closeQuietly(target);
            }
        }
    }

    private void pump(Socket source, Socket destination) {
        Thread thread = new Thread(() -> {
            byte[] buffer = new byte[8192];
            try {
                InputStream input = source.getInputStream();
                OutputStream output = destination.getOutputStream();
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    output.flush();
                }
            } catch (IOException ignored) {
            } finally {
                closeQuietly(source);
                closeQuietly(destination);
            }
        }, "TcpProxy-Pump");
        thread.setDaemon(true);
        thread.start();
    }

    synchronized void stop() {
        running = false;
        ServerSocket currentServer = this.server;
        this.server = null;
        closeQuietly(currentServer);
        for (Socket socket : sockets) {
            closeQuietly(socket);
        }
        sockets.clear();
    }

    @Override
    public void close() {
        stop();
    }

    private static void closeQuietly(AutoCloseable closeable) {
        if (closeable == null) return;
        try {
            closeable.close();
        } catch (Exception ignored) {
        }
    }
}
