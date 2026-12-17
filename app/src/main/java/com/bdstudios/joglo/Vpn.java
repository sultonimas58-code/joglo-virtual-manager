package com.bdstudios.joglo;

import android.content.Context;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;

import java.io.ByteArrayInputStream;

/** VPN bawaan aplikasi: WireGuard (impor file .conf dari WireGuard/provider). */
public class Vpn {
    private static GoBackend backend;
    private static Tunnel tunnel;
    public static String currentName = "";

    private static Tunnel make(final String name) {
        return new Tunnel() {
            @Override public String getName() { return name; }
            @Override public void onStateChange(State newState) { }
        };
    }

    public static boolean up(Context c, String name, String conf) throws Exception {
        if (backend == null) {
            GoBackend.setAlwaysOnCallback(() -> { });
            backend = new GoBackend(c.getApplicationContext());
        }
        Config cfg = Config.parse(new ByteArrayInputStream(conf.getBytes("UTF-8")));
        if (tunnel != null) {
            try { backend.setState(tunnel, Tunnel.State.DOWN, null); } catch (Exception ignored) { }
        }
        tunnel = make(name);
        backend.setState(tunnel, Tunnel.State.UP, cfg);
        currentName = name;
        return backend.getState(tunnel) == Tunnel.State.UP;
    }

    public static void down() {
        try {
            if (tunnel != null && backend != null) backend.setState(tunnel, Tunnel.State.DOWN, null);
        } catch (Exception ignored) { }
        currentName = "";
    }

    public static boolean isUp() {
        try { return tunnel != null && backend != null && backend.getState(tunnel) == Tunnel.State.UP; }
        catch (Exception e) { return false; }
    }

    public static String stats() {
        try {
            com.wireguard.android.backend.Statistics st = backend.getStatistics(tunnel);
            if (st == null) return "";
            long rx = st.totalRx(), tx = st.totalTx();
            return fmt(rx) + " ↓  " + fmt(tx) + " ↑";
        } catch (Exception e) { return ""; }
    }

    private static String fmt(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        if (b < 1024L * 1024 * 1024) return (b / 1024 / 1024) + " MB";
        return String.format("%.1f GB", b / 1024.0 / 1024 / 1024);
    }
}
