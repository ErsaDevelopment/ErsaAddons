package dev.ersa.redis;

import com.google.gson.Gson;

public final class AlertPayload {
    private static final Gson GSON = new Gson();

    public String server;
    public String player;
    public String uuid;
    public String check;
    public double vl;
    public String verbose;
    public String brand;
    public String version;
    public int sensX;
    public int sensY;
    public int ping;
    public long timestamp;

    public AlertPayload() {
    }

    public AlertPayload(String server, String player, String uuid, String check, double vl,
                        String verbose, String brand, String version, int sensX, int sensY,
                        int ping, long timestamp) {
        this.server = server;
        this.player = player;
        this.uuid = uuid;
        this.check = check;
        this.vl = vl;
        this.verbose = verbose;
        this.brand = brand;
        this.version = version;
        this.sensX = sensX;
        this.sensY = sensY;
        this.ping = ping;
        this.timestamp = timestamp;
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public static AlertPayload fromJson(String json) {
        if (json == null || json.isEmpty()) return null;
        try {
            AlertPayload payload = GSON.fromJson(json, AlertPayload.class);
            if (payload == null || payload.server == null || payload.check == null) return null;
            return payload;
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
