package com.bdstudios.joglo;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Store {
    public static class Account {
        public long id;
        public String name = "";
        public String type = "muse";      // muse | manus
        public String url = "https://muse.ai";
        public long vpnId = 0;          // 0 = mengikuti pilihan VPN global
        public boolean loggedIn = false;
        public long proxyId = 0;          // 0 = tanpa proxy
    }

    public static class Proxy {
        public long id;
        public String type = "http";      // http | socks5
        public String host = "";
        public int port = 8080;
        public String user = "";
        public String pass = "";
        public String label() { return host + ":" + port; }
        public String origin() { return type + "://" + host + ":" + port; }
    }

    public static class Vpn {
        public long id;
        public String name = "VPN";
        public String conf = "";
    }

    private final SharedPreferences sp;
    public Store(Context c) { sp = c.getSharedPreferences("joglo", Context.MODE_PRIVATE); }

    public List<Account> accounts() { return read("accounts", true); }
    public List<Proxy> proxies() { return read("proxies", false); }

    @SuppressWarnings("unchecked")
    private <T> List<T> read(String key, boolean acc) {
        List<Object> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString(key, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (acc) {
                    Account x = new Account();
                    x.id = o.optLong("id"); x.name = o.optString("name"); x.type = o.optString("type", "muse");
                    x.url = o.optString("url", "https://muse.ai");
                    if (x.url.contains("meta.ai")) x.url = "https://muse.ai";
                    x.proxyId = o.optLong("proxyId");
                    x.vpnId = o.optLong("vpnId");
                    x.loggedIn = o.optBoolean("loggedIn", false);
                    out.add(x);
                } else {
                    Proxy x = new Proxy();
                    x.id = o.optLong("id"); x.type = o.optString("type", "http"); x.host = o.optString("host");
                    x.port = o.optInt("port"); x.user = o.optString("user"); x.pass = o.optString("pass");
                    out.add(x);
                }
            }
        } catch (Exception ignored) { }
        return (List<T>) out;
    }

    public List<Vpn> vpns() {
        List<Vpn> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(sp.getString("vpns", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Vpn x = new Vpn();
                x.id = o.optLong("id"); x.name = o.optString("name"); x.conf = o.optString("conf");
                out.add(x);
            }
        } catch (Exception ignored) { }
        return out;
    }

    public void saveVpns(List<Vpn> list) {
        try {
            JSONArray a = new JSONArray();
            for (Vpn x : list) {
                JSONObject o = new JSONObject();
                o.put("id", x.id); o.put("name", x.name); o.put("conf", x.conf);
                a.put(o);
            }
            sp.edit().putString("vpns", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    public long getLong(String k) { return sp.getLong(k, 0); }
    public void putLong(String k, long v) { sp.edit().putLong(k, v).apply(); }

    public void saveAccounts(List<Account> list) {
        try {
            JSONArray a = new JSONArray();
            for (Account x : list) {
                JSONObject o = new JSONObject();
                o.put("id", x.id); o.put("name", x.name); o.put("type", x.type); o.put("url", x.url); o.put("proxyId", x.proxyId); o.put("vpnId", x.vpnId); o.put("loggedIn", x.loggedIn);
                a.put(o);
            }
            sp.edit().putString("accounts", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    public void saveProxies(List<Proxy> list) {
        try {
            JSONArray a = new JSONArray();
            for (Proxy x : list) {
                JSONObject o = new JSONObject();
                o.put("id", x.id); o.put("type", x.type); o.put("host", x.host); o.put("port", x.port); o.put("user", x.user); o.put("pass", x.pass);
                a.put(o);
            }
            sp.edit().putString("proxies", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    public long nextId(List<?> list) {
        long m = 0;
        for (Object o : list) {
            long id = (o instanceof Account) ? ((Account) o).id : (o instanceof Proxy) ? ((Proxy) o).id : ((Vpn) o).id;
            if (id > m) m = id;
        }
        return m + 1;
    }

    public Proxy findProxy(List<Proxy> list, long id) {
        for (Proxy p : list) if (p.id == id) return p;
        return null;
    }
}
