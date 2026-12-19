package com.bdstudios.joglo;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.webkit.ProfileStore;
import androidx.webkit.ProxyConfig;
import androidx.webkit.ProxyController;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

public class MainActivity extends AppCompatActivity {
    private Store store;
    private List<Store.Account> accounts;
    private List<Store.Proxy> proxies;
    private final Map<Long, WebView> webViews = new HashMap<>();
    private final Map<Long, Net.LocalProxy> locals = new HashMap<>();
    private boolean multiProfile;
    private long currentAccount = -1;

    private FrameLayout root;
    private LinearLayout listArea;
    private LinearLayout webArea;
    private LinearLayout webHost;
    private LinearLayout headerRow;
    private TextView title, subtitle;
    private TextView statusBar;
    private LinearLayout accountBox, proxyBox;
    private TextView tabAccounts, tabProxies;
    private boolean showProxies;
    private List<Store.Vpn> vpns;
    private TextView vpnStatus;
    private android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());

    private final Executor main = this::runOnUiThread;

    private int dp(float v) { return (int) (getResources().getDisplayMetrics().density * v); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        accounts = store.accounts();
        proxies = store.proxies();
        vpns = store.vpns();
        multiProfile = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);
        buildUi();
    }

    /* ------------------------------------------------------------ UI */
    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(getColor(R.color.bg));
        root.setFitsSystemWindows(true);
        setContentView(root);

        listArea = new LinearLayout(this);
        listArea.setOrientation(LinearLayout.VERTICAL);
        root.addView(listArea, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundResource(R.drawable.header_grad);
        header.setPadding(dp(18), dp(14), dp(12), dp(12));
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        title = new TextView(this);
        title.setText("BD Studios Virtual");
        title.setTextColor(getColor(R.color.text));
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        subtitle = new TextView(this);
        subtitle.setText("Muse.ai & Manus · multi akun · VPN per akun");
        subtitle.setTextColor(getColor(R.color.muted));
        subtitle.setTextSize(12);
        titleBox.addView(title);
        titleBox.addView(subtitle);
        header.addView(titleBox, new LinearLayout.LayoutParams(0, -2, 1));
        TextView more = pill("⋮");
        more.setOnClickListener(v -> popupMenu(more));
        header.addView(more);
        listArea.addView(header);

        if (!multiProfile) {
            TextView warn = new TextView(this);
            warn.setText("⚠ HP ini tidak mendukung sesi WebView terpisah. Sesi akan dibersihkan tiap ganti akun. Update \"Android System WebView\" di Play Store.");
            warn.setTextColor(Color.BLACK);
            warn.setBackgroundColor(getColor(R.color.warn));
            warn.setTextSize(12);
            warn.setPadding(dp(14), dp(8), dp(14), dp(8));
            listArea.addView(warn);
        }

        LinearLayout tabs = new LinearLayout(this);
        tabs.setPadding(dp(14), dp(10), dp(14), dp(4));
        tabAccounts = tab("Akun");
        tabProxies = tab("Proxy");
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, dp(40), 1);
        tp.setMargins(dp(4), 0, dp(4), 0);
        tabs.addView(tabAccounts, tp);
        tabs.addView(tabProxies, tp);
        tabAccounts.setOnClickListener(v -> setTab(false));
        tabProxies.setOnClickListener(v -> setTab(true));
        listArea.addView(tabs);
        listArea.addView(vpnCard());

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(6), dp(14), dp(90));
        accountBox = new LinearLayout(this);
        accountBox.setOrientation(LinearLayout.VERTICAL);
        proxyBox = new LinearLayout(this);
        proxyBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(accountBox);
        box.addView(proxyBox);
        scroll.addView(box);
        listArea.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        Button add = new Button(this);
        add.setText("+  Tambah");
        add.setAllCaps(false);
        add.setTextColor(Color.BLACK);
        add.setBackgroundResource(R.drawable.pill_accent);
        add.setTextSize(15);
        add.setOnClickListener(v -> { if (showProxies) editProxy(null); else editAccount(null); });
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(-2, dp(52), Gravity.BOTTOM | Gravity.END);
        ap.setMargins(0, 0, dp(18), dp(18));
        listArea.addView(add, ap);

        // Area WebView per akun
        webArea = new LinearLayout(this);
        webArea.setOrientation(LinearLayout.VERTICAL);
        webArea.setVisibility(View.GONE);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(getColor(R.color.bg2));
        bar.setPadding(dp(6), dp(4), dp(6), dp(4));
        TextView back = pill("‹");
        back.setTextSize(24);
        back.setOnClickListener(v -> closeWeb());
        bar.addView(back);
        LinearLayout tbox = new LinearLayout(this);
        tbox.setOrientation(LinearLayout.VERTICAL);
        tbox.setPadding(dp(10), dp(4), dp(4), dp(4));
        TextView wt = new TextView(this);
        wt.setId(View.generateViewId());
        webTitle = wt;
        wt.setTextColor(getColor(R.color.text));
        wt.setTextSize(15);
        wt.setTypeface(Typeface.DEFAULT_BOLD);
        wt.setSingleLine(true);
        statusBar = new TextView(this);
        statusBar.setTextColor(getColor(R.color.muted));
        statusBar.setTextSize(11);
        statusBar.setText("Mengecek IP…");
        tbox.addView(wt);
        tbox.addView(statusBar);
        bar.addView(tbox, new LinearLayout.LayoutParams(0, -2, 1));
        TextView wmore = pill("⋮");
        wmore.setOnClickListener(v -> webMenu(wmore));
        bar.addView(wmore);
        webArea.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        webHost = new LinearLayout(this);
        webHost.setOrientation(LinearLayout.VERTICAL);
        webArea.addView(webHost, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(webArea, new FrameLayout.LayoutParams(-1, -1));
        setTab(false);
    }

    private TextView webTitle;

    private TextView pill(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(getColor(R.color.text));
        v.setTextSize(18);
        v.setGravity(Gravity.CENTER);
        v.setBackgroundResource(R.drawable.pill);
        v.setPadding(dp(12), dp(2), dp(12), dp(4));
        return v;
    }

    private TextView tab(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setGravity(Gravity.CENTER);
        v.setTextSize(14);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private void setTab(boolean proxiesTab) {
        showProxies = proxiesTab;
        tabAccounts.setBackgroundResource(proxiesTab ? R.drawable.pill : R.drawable.pill_accent);
        tabAccounts.setTextColor(proxiesTab ? getColor(R.color.text) : Color.BLACK);
        tabProxies.setBackgroundResource(proxiesTab ? R.drawable.pill_accent : R.drawable.pill);
        tabProxies.setTextColor(proxiesTab ? Color.BLACK : getColor(R.color.text));
        accountBox.setVisibility(proxiesTab ? View.GONE : View.VISIBLE);
        proxyBox.setVisibility(proxiesTab ? View.VISIBLE : View.GONE);
        render();
    }

    private void render() {
        accountBox.removeAllViews();
        proxyBox.removeAllViews();
        if (accounts.isEmpty()) accountBox.addView(hint("Belum ada akun. Tekan \"+ Tambah\" untuk membuat akun Muse/Manus pertama."));
        for (Store.Account a : accounts) accountBox.addView(accountCard(a));
        if (proxies.isEmpty()) proxyBox.addView(hint("Katalog proxy masih kosong. Tambah manual, atau menu ⋮ → \"Impor proxy (TXT)\"."));
        for (Store.Proxy p : proxies) proxyBox.addView(proxyCard(p));
        refreshVpn();
        subtitle.setText(accounts.size() + " akun · " + proxies.size() + " proxy" + (multiProfile ? "" : " · sesi tidak terpisah"));
    }

    private TextView hint(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(getColor(R.color.muted));
        v.setTextSize(13);
        v.setPadding(dp(8), dp(16), dp(8), dp(16));
        return v;
    }

    private View accountCard(Store.Account a) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(6));
        c.setLayoutParams(lp);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView av = new TextView(this);
        String ini = a.name.isEmpty() ? "?" : a.name.substring(0, 1).toUpperCase();
        av.setText(ini);
        av.setTextColor(Color.BLACK);
        av.setTypeface(Typeface.DEFAULT_BOLD);
        av.setGravity(Gravity.CENTER);
        av.setBackgroundResource(R.drawable.pill_accent);
        row.addView(av, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout tb = new LinearLayout(this);
        tb.setOrientation(LinearLayout.VERTICAL);
        tb.setPadding(dp(12), 0, 0, 0);
        TextView n = new TextView(this);
        n.setText(a.name);
        n.setTextColor(getColor(R.color.text));
        n.setTextSize(16);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        TextView s = new TextView(this);
        Store.Proxy p = store.findProxy(proxies, a.proxyId);
        String vpnName = "Tanpa VPN";
        for (Store.Vpn v : vpns) if (v.id == a.vpnId) vpnName = v.name;
        s.setText((a.type.equals("muse") ? "Muse.ai" : "Manus") + " · " + vpnName + (a.loggedIn ? " · Masuk berhasil" : " · Belum masuk"));
        s.setTextColor(a.loggedIn ? getColor(R.color.accent) : getColor(R.color.muted));
        s.setTextSize(12);
        tb.addView(n);
        tb.addView(s);
        row.addView(tb, new LinearLayout.LayoutParams(0, -2, 1));
        c.addView(row);

        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.END);
        TextView open = pill("Buka");
        open.setBackgroundResource(R.drawable.pill_accent);
        open.setTextColor(Color.BLACK);
        open.setTextSize(14);
        open.setPadding(dp(18), dp(6), dp(18), dp(8));
        open.setOnClickListener(v -> openAccount(a));
        TextView edit = pill("Edit");
        edit.setTextSize(14);
        edit.setPadding(dp(14), dp(6), dp(14), dp(8));
        edit.setOnClickListener(v -> editAccount(a));
        btns.addView(edit);
        LinearLayout.LayoutParams g = new LinearLayout.LayoutParams(-2, -2);
        g.setMargins(dp(8), dp(10), 0, 0);
        btns.addView(open, g);
        c.addView(btns);
        return c;
    }

    private View proxyCard(Store.Proxy p) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(dp(16), dp(12), dp(16), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(6));
        c.setLayoutParams(lp);
        TextView n = new TextView(this);
        n.setText(p.type.toUpperCase() + "  " + p.label());
        n.setTextColor(getColor(R.color.text));
        n.setTextSize(15);
        n.setTypeface(Typeface.DEFAULT_BOLD);
        TextView s = new TextView(this);
        String usedBy = "";
        for (Store.Account a : accounts) if (a.proxyId == p.id) usedBy += (usedBy.isEmpty() ? "" : ", ") + a.name;
        s.setText((p.user.isEmpty() ? "tanpa auth" : "user: " + p.user) + (usedBy.isEmpty() ? " · belum dipakai" : " · dipakai: " + usedBy));
        s.setTextColor(getColor(R.color.muted));
        s.setTextSize(12);
        c.addView(n);
        c.addView(s);
        c.setOnClickListener(v -> editProxy(p));
        return c;
    }

    /* ------------------------------------------------------------ dialog akun/proxy */
    private EditText field(String hint, String val, int type, boolean secret) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(val);
        e.setInputType(type | InputType.TYPE_CLASS_TEXT);
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setHintTextColor(getColor(R.color.muted));
        e.setTextColor(getColor(R.color.text));
        return e;
    }

    private void editAccount(final Store.Account a) {
        boolean isNew = a == null;
        final Store.Account acc = isNew ? new Store.Account() : a;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        EditText name = field("Nama akun (mis. Muse 1)", acc.name, InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, false);
        box.addView(name);
        final String[] type = {acc.type};
        TextView typeBtn = pill("Jenis: " + (acc.type.equals("muse") ? "Muse.ai" : "Manus (manus.im)"));
        typeBtn.setTextSize(13);
        typeBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        typeBtn.setOnClickListener(v -> {
            type[0] = type[0].equals("muse") ? "manus" : "muse";
            typeBtn.setText("Jenis: " + (type[0].equals("muse") ? "Muse.ai" : "Manus (manus.im)"));
        });
        box.addView(typeBtn);
        EditText url = field("Alamat yang dibuka (https://…)", acc.url, InputType.TYPE_TEXT_VARIATION_URI, false);
        box.addView(url);

        final List<Store.Vpn> choices = new ArrayList<>();
        final Store.Vpn none = new Store.Vpn();
        none.id = 0; none.name = "Tanpa VPN (koneksi perangkat)";
        choices.add(none);
        choices.addAll(vpns);
        int sel = 0;
        for (int i = 0; i < choices.size(); i++) if (choices.get(i).id == acc.vpnId) sel = i;
        TextView vpnBtn = pill("");
        final int[] selIdx = {sel};
        Runnable upd = () -> vpnBtn.setText("VPN: " + choices.get(selIdx[0]).name);
        upd.run();
        vpnBtn.setTextSize(13);
        vpnBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        vpnBtn.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Pilih VPN untuk akun ini")
                .setItems(choices.stream().map(x -> x.name).toArray(String[]::new), (d, w) -> { selIdx[0] = w; upd.run(); })
                .show());
        box.addView(vpnBtn);

        AlertDialog.Builder db = new AlertDialog.Builder(this).setTitle(isNew ? "Akun baru" : "Edit akun").setView(box)
                .setPositiveButton("Simpan", (d, w) -> {
                    String nm = name.getText().toString().trim();
                    if (nm.isEmpty()) { toast("Nama akun wajib"); return; }
                    acc.name = nm;
                    acc.type = type[0];
                    String u = url.getText().toString().trim();
                    acc.url = u.startsWith("http") ? u : (type[0].equals("muse") ? "https://muse.ai" : "https://manus.im");
                    acc.vpnId = choices.get(selIdx[0]).id;
                    if (isNew) { acc.id = store.nextId(accounts); accounts.add(acc); }
                    store.saveAccounts(accounts);
                    render();
                })
                .setNegativeButton("Batal", null);
        if (!isNew) db.setNeutralButton("Hapus", (d, w) -> new AlertDialog.Builder(this).setTitle("Hapus akun?").setMessage("Sesi dan data akun ini akan dibersihkan.").setPositiveButton("Hapus", (d2, w2) -> { deleteAccount(acc); }).setNegativeButton("Batal", null).show());
        db.show();
    }

    private void deleteAccount(Store.Account a) {
        closeWebIf(a.id);
        WebView wv = webViews.remove(a.id);
        if (wv != null) { wv.destroy(); }
        Net.LocalProxy lp = locals.remove(a.id);
        if (lp != null) lp.stop();
        clearProfile(a);
        accounts.remove(a);
        store.saveAccounts(accounts);
        render();
    }

    private void clearProfile(Store.Account a) {
        try {
            if (multiProfile) {
                ProfileStore ps = ProfileStore.getInstance();
                ps.deleteProfile(profileName(a));
            } else {
                CookieManager.getInstance().removeAllCookies(null);
                android.webkit.WebStorage.getInstance().deleteAllData();
            }
        } catch (Exception ignored) { }
    }

    private String profileName(Store.Account a) { return "acc" + a.id; }

    private void editProxy(final Store.Proxy p) {
        boolean isNew = p == null;
        final Store.Proxy pr = isNew ? new Store.Proxy() : p;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));
        final String[] type = {pr.type};
        TextView typeBtn = pill("Tipe: " + pr.type.toUpperCase());
        typeBtn.setTextSize(13);
        typeBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        typeBtn.setOnClickListener(v -> { type[0] = type[0].equals("http") ? "socks5" : "http"; typeBtn.setText("Tipe: " + type[0].toUpperCase()); });
        box.addView(typeBtn);
        EditText host = field("Host proxy (mis. 1.2.3.4 atau proxy.com)", pr.host, 0, false);
        EditText port = field("Port (mis. 8000)", pr.port == 0 ? "" : String.valueOf(pr.port), InputType.TYPE_CLASS_NUMBER, false);
        EditText user = field("Username proxy (boleh kosong)", pr.user, 0, false);
        EditText pass = field("Password proxy (boleh kosong)", pr.pass, 0, true);
        box.addView(host); box.addView(port); box.addView(user); box.addView(pass);
        AlertDialog.Builder db = new AlertDialog.Builder(this).setTitle(isNew ? "Proxy baru" : "Edit proxy").setView(box)
                .setPositiveButton("Simpan", (d, w) -> {
                    String h = host.getText().toString().trim();
                    int pt;
                    try { pt = Integer.parseInt(port.getText().toString().trim()); } catch (Exception e) { toast("Port tidak valid"); return; }
                    if (h.isEmpty() || pt <= 0 || pt > 65535) { toast("Host/port tidak valid"); return; }
                    pr.type = type[0]; pr.host = h; pr.port = pt;
                    pr.user = user.getText().toString().trim(); pr.pass = pass.getText().toString();
                    if (isNew) { pr.id = store.nextId(proxies); proxies.add(pr); }
                    store.saveProxies(proxies);
                    render();
                })
                .setNegativeButton("Batal", null);
        if (!isNew) db.setNeutralButton("Hapus", (d, w) -> {
            for (Store.Account a : accounts) if (a.proxyId == pr.id) a.proxyId = 0;
            store.saveAccounts(accounts);
            proxies.remove(pr);
            store.saveProxies(proxies);
            render();
        });
        db.show();
    }

    private void importTxt() {
        EditText et = new EditText(this);
        et.setHint("Satu proxy per baris:\nhost:port\nhost:port:user:pass\nuser:pass@host:port\nsocks5://user:pass@host:port");
        et.setMinLines(8);
        et.setGravity(Gravity.TOP);
        et.setTextColor(getColor(R.color.text));
        et.setHintTextColor(getColor(R.color.muted));
        new AlertDialog.Builder(this).setTitle("Impor proxy (TXT)").setView(et)
                .setPositiveButton("Tambah ke katalog", (d, w) -> {
                    List<Store.Proxy> list = Net.parse(et.getText().toString());
                    if (list.isEmpty()) { toast("Tidak ada proxy yang bisa dibaca"); return; }
                    for (Store.Proxy p : list) { p.id = store.nextId(proxies); proxies.add(p); }
                    store.saveProxies(proxies);
                    setTab(true);
                    toast(list.size() + " proxy ditambahkan ke katalog");
                })
                .setNegativeButton("Batal", null).show();
    }

    /* ------------------------------------------------------------ WebView per akun */
    private void applyProxy(Store.Account a) {
        Store.Proxy p = store.findProxy(proxies, a.proxyId);
        if (p == null) {
            ProxyController.getInstance().clearProxyOverride(main, () -> { });
            return;
        }
        try {
            Net.LocalProxy lp = new Net.LocalProxy(p);
            Net.LocalProxy old = locals.put(a.id, lp);
            if (old != null) old.stop();
            ProxyConfig cfg = new ProxyConfig.Builder().addProxyRule("http://127.0.0.1:" + lp.port).build();
            ProxyController.getInstance().setProxyOverride(cfg, main, () -> { });
        } catch (Exception e) {
            toast("Proxy tidak bisa dijalankan: " + e.getMessage());
            ProxyController.getInstance().clearProxyOverride(main, () -> { });
        }
    }

    private WebView webFor(final Store.Account a) {
        WebView w = webViews.get(a.id);
        if (w != null) return w;
        if (!multiProfile && currentAccount != -1 && currentAccount != a.id) {
            // HP tanpa profil terpisah: satu WebView, bersihkan sesi
            CookieManager.getInstance().removeAllCookies(null);
            android.webkit.WebStorage.getInstance().deleteAllData();
        }
        w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setUserAgentString(s.getUserAgentString() + " BDStudiosVirtual/1.2");
        if (multiProfile) {
            try { WebViewCompat.setProfile(w, profileName(a)); } catch (Exception ignored) { }
        }
        w.setWebChromeClient(new WebChromeClient());
        w.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                detectLogin(a, view, url);
            }
        });
        w.setDownloadListener((url, ua, cd, mt, cl) -> download(url, ua, cd, mt));
        webViews.put(a.id, w);
        w.loadUrl(a.url);
        return w;
    }

    private void detectLogin(final Store.Account a, WebView view, String url) {
        String u = url == null ? "" : url.toLowerCase();
        boolean loginPage = u.contains("/login") || u.contains("/signin") || u.contains("/sign-in") || u.contains("/auth");
        if (loginPage) {
            if (a.loggedIn) { a.loggedIn = false; store.saveAccounts(accounts); render(); }
            if (currentAccount == a.id) statusBar.setText("Silakan login ke " + (a.type.equals("muse") ? "Muse.ai" : "Manus"));
            return;
        }
        if (!u.contains("muse.ai") && !u.contains("manus.im")) return;
        view.evaluateJavascript("(document.body && document.body.innerText || '').toLowerCase()", value -> {
            boolean hasLoginPrompt = value != null && (value.contains("log in") || value.contains("sign in") || value.contains("masuk"));
            if (!hasLoginPrompt && !a.loggedIn) {
                a.loggedIn = true;
                store.saveAccounts(accounts);
                render();
                if (currentAccount == a.id) {
                    statusBar.setText("Masuk berhasil · sesi tersimpan di perangkat");
                    statusBar.setTextColor(getColor(R.color.accent));
                }
            }
        });
    }

    private void startVpnAndOpen(Store.Vpn vpn, Store.Account account) {
        pending = vpn;
        pendingOpenAccount = account;
        Intent prep = android.net.VpnService.prepare(this);
        if (prep != null) { try { startActivityForResult(prep, REQ_VPN); } catch (Exception e) { toast("VPN tidak didukung"); } return; }
        launchVpn(vpn);
    }

    private void openAccount(Store.Account a) {
        currentAccount = a.id;
        Store.Vpn selected = null;
        for (Store.Vpn v : vpns) if (v.id == a.vpnId) selected = v;
        if (selected != null && (!Vpn.isUp() || !selected.name.equals(Vpn.currentName))) {
            startVpnAndOpen(selected, a);
            return;
        }
        applyProxy(a);
        WebView w = webFor(a);
        webTitle.setText(a.name);
        if (w.getParent() instanceof ViewGroup) ((ViewGroup) w.getParent()).removeView(w);
        webHost.removeAllViews();
        webHost.addView(w, new LinearLayout.LayoutParams(-1, -1));
        webArea.setVisibility(View.VISIBLE);
        statusBar.setText("Mengecek IP…");
        statusBar.setTextColor(getColor(R.color.muted));
        final Net.LocalProxy lp = locals.get(a.id);
        new Thread(() -> {
            Net.IpResult r = Net.checkIp(lp);
            runOnUiThread(() -> {
                Store.Proxy p = store.findProxy(proxies, a.proxyId);
                String via = p == null ? "IP asli" : p.type.toUpperCase() + " proxy";
                if (r.ok) { statusBar.setText("● " + via + " · IP keluar " + r.ip); statusBar.setTextColor(getColor(R.color.accent)); }
                else { statusBar.setText("● " + via + " · " + r.error); statusBar.setTextColor(getColor(R.color.bad)); }
            });
        }).start();
    }

    private void closeWeb() {
        currentAccount = -1;
        webArea.setVisibility(View.GONE);
        for (WebView w : webViews.values()) { if (w.getParent() instanceof ViewGroup) ((ViewGroup) w.getParent()).removeView(w); }
    }

    private void closeWebIf(long id) {
        if (currentAccount == id) closeWeb();
    }

    private void download(String url, String ua, String cd, String mt) {
        try {
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            String c = CookieManager.getInstance().getCookie(url);
            if (c != null) req.addRequestHeader("Cookie", c);
            if (mt != null && !mt.isEmpty()) req.setMimeType(mt);
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "bdstudios/" + android.webkit.URLUtil.guessFileName(url, cd, mt));
            ((DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(req);
            toast("Mengunduh ke folder Download/bdstudios");
        } catch (Exception e) { toast("Gagal mengunduh: " + e.getMessage()); }
    }

    private void webMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add("Muat ulang").setOnMenuItemClickListener(i -> { WebView w = webViews.get(currentAccount); if (w != null) w.reload(); return true; });
        pm.getMenu().add("Hapus cookie/sesi akun ini").setOnMenuItemClickListener(i -> {
            Store.Account a = findAccount(currentAccount);
            if (a != null) {
                WebView w = webViews.get(a.id);
                if (w != null) { w.clearCache(true); w.clearHistory(); }
                clearProfile(a);
                toast("Sesi akun dihapus");
            }
            return true;
        });
        pm.getMenu().add("Buka di browser").setOnMenuItemClickListener(i -> {
            Store.Account a = findAccount(currentAccount);
            if (a != null) try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(a.url))); } catch (Exception ignored) { }
            return true;
        });
        pm.show();
    }

    private Store.Account findAccount(long id) { for (Store.Account a : accounts) if (a.id == id) return a; return null; }

    private void popupMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add("Download video (ke folder bdstudios)").setOnMenuItemClickListener(i -> { downloadDialog(); return true; });
        pm.getMenu().add("Impor proxy (TXT)").setOnMenuItemClickListener(i -> { importTxt(); return true; });
        pm.getMenu().add("Tutorial").setOnMenuItemClickListener(i -> { tutorial(); return true; });
        pm.getMenu().add("Tentang & kredit").setOnMenuItemClickListener(i -> { about(); return true; });
        pm.show();
    }

    private void tutorial() {
        new AlertDialog.Builder(this).setTitle("Tutorial singkat")
                .setMessage("1. Tab Akun → \"+ Tambah\": isi nama akun Muse.ai, lalu simpan.\n\n2. Menu VPN di bagian atas → impor file .conf WireGuard atau tempel konfigurasi VPN.\n\n3. Akun → Edit → pilih VPN yang sudah diinput (atau \"Tanpa VPN\").\n\n4. Tekan \"Buka\" → login seperti biasa di web Muse.ai. Jika berhasil, kartu akun menampilkan \"Masuk berhasil\".\n\n5. Pindah akun: tekan ‹ lalu pilih akun lain. Sesi WebView tiap akun tetap tersimpan, jadi tidak perlu login ulang.\n\n6. Ganti VPN akun kapan saja lewat Edit akun.\n\n7. Unduhan video/gambar masuk ke folder Download/bdstudios.")
                .setPositiveButton("Mengerti", null).show();
    }

    private void about() {
        new AlertDialog.Builder(this).setTitle("BD Studios Virtual v1.2")
                .setMessage("Pengelola multi-akun Muse.ai & Manus.\n\nFitur: VPN bawaan (WireGuard), menu download video, sesi tiap akun terpisah, VPN per akun, proxy manual opsional, bar IP keluar, impor proxy TXT.\n\nKredit:\n• Dibuat oleh BD Studios\n• Platform: Android (Java, AndroidX WebKit)\n• Server AI: Muse.ai, Manus\n• WA admin: 089607895115\n\nAplikasi ini tidak mengumpulkan data dan tidak memakai iklan/tracker. Data akun & proxy hanya tersimpan lokal di HP. Gunakan sesuai Ketentuan Layanan masing-masing layanan.")
                .setPositiveButton("Tutup", null).show();
    }

    /* ------------------------------------------------------------ VPN */
    private View vpnCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(18), dp(4), dp(18), dp(4));
        c.setLayoutParams(lp);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tb = new LinearLayout(this);
        tb.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText("VPN bawaan (WireGuard)");
        t.setTextColor(getColor(R.color.text));
        t.setTextSize(15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        vpnStatus = new TextView(this);
        vpnStatus.setTextSize(12);
        tb.addView(t);
        tb.addView(vpnStatus);
        row.addView(tb, new LinearLayout.LayoutParams(0, -2, 1));
        TextView tog = pill("Aktifkan");
        vpnBtn = tog;
        tog.setBackgroundResource(R.drawable.pill_accent);
        tog.setTextColor(Color.BLACK);
        tog.setTextSize(14);
        tog.setPadding(dp(16), dp(6), dp(16), dp(8));
        tog.setOnClickListener(v -> toggleVpn());
        row.addView(tog);
        c.addView(row);
        c.setOnClickListener(v -> vpnDialog());
        return c;
    }

    private TextView vpnBtn;

    private void refreshVpn() {
        if (vpnStatus == null) return;
        final boolean up = Vpn.isUp();
        String cur = "";
        for (Store.Vpn v : vpns) if (v.id == store.getLong("vpnId")) cur = v.name;
        vpnStatus.setText(up ? "● Tersambung · " + Vpn.currentName + " · " + Vpn.stats() : (vpns.isEmpty() ? "Belum ada profil. Tekan kartu ini untuk impor .conf" : "● Mati" + (cur.isEmpty() ? "" : " · profil: " + cur)));
        vpnStatus.setTextColor(up ? getColor(R.color.accent) : getColor(R.color.muted));
        vpnBtn.setText(up ? "Matikan" : "Aktifkan");
        vpnBtn.setBackgroundResource(up ? R.drawable.pill : R.drawable.pill_accent);
        vpnBtn.setTextColor(up ? getColor(R.color.text) : Color.BLACK);
    }

    private void toggleVpn() {
        if (Vpn.isUp()) {
            new Thread(() -> { Vpn.down(); runOnUiThread(this::refreshVpn); }).start();
            return;
        }
        Store.Vpn v = null;
        for (Store.Vpn x : vpns) if (x.id == store.getLong("vpnId")) v = x;
        if (v == null && !vpms_empty()) v = vpns.get(0);
        if (v == null) { vpnDialog(); return; }
        startVpn(v);
    }

    private boolean vpms_empty() { return vpns.isEmpty(); }

    private static final int REQ_VPN = 1001;
    private Store.Vpn pending;
    private Store.Account pendingOpenAccount;

    private void startVpn(Store.Vpn v) {
        Intent prep = android.net.VpnService.prepare(this);
        if (prep != null) { pending = v; try { startActivityForResult(prep, REQ_VPN); } catch (Exception e) { toast("VPN tidak didukung"); } return; }
        launchVpn(v);
    }

    private void launchVpn(final Store.Vpn v) {
        store.putLong("vpnId", v.id);
        vpnStatus.setText("● Menyambungkan…");
        new Thread(() -> {
            String err = null;
            try { Vpn.up(getApplicationContext(), v.name, v.conf); } catch (Exception e) { err = String.valueOf(e.getMessage()); }
            final String fe = err;
            runOnUiThread(() -> {
                if (fe != null) toast("Gagal menyambung VPN: " + fe);
                refreshVpn();
                if (fe == null && pendingOpenAccount != null) {
                    Store.Account next = pendingOpenAccount;
                    pendingOpenAccount = null;
                    openAccount(next);
                }
                h.removeCallbacksAndMessages(null);
                h.postDelayed(tick, 2000);
            });
        }).start();
    }

    private final Runnable tick = new Runnable() { public void run() { refreshVpn(); if (Vpn.isUp()) h.postDelayed(this, 3000); } };


    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_FILE && res == RESULT_OK && data != null && data.getData() != null) {
            try {
                java.io.InputStream in = getContentResolver().openInputStream(data.getData());
                java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[4096]; int n;
                while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
                in.close();
                String t = b.toString("UTF-8").trim();
                if (!t.contains("[Interface]")) { toast("Bukan file WireGuard .conf"); return; }
                String nm = "VPN " + (vpns.size() + 1);
                if (data.getData().getLastPathSegment() != null) nm = data.getData().getLastPathSegment().replace(".conf", "");
                saveConf(nm, t);
            } catch (Exception e) { toast("Gagal membaca file"); }
            return;
        }
        if (req == REQ_VPN) {
            if (res == RESULT_OK && pending != null) launchVpn(pending);
            else {
                pendingOpenAccount = null;
                toast("Izin VPN ditolak");
            }
            pending = null;
        }
    }

    private void vpnDialog() {
        final Store.Vpn[] sel = new Store.Vpn[1];
        for (Store.Vpn x : vpns) if (x.id == store.getLong("vpnId")) sel[0] = x;
        if (sel[0] == null && !vpns.isEmpty()) sel[0] = vpns.get(0);
        new AlertDialog.Builder(this)
                .setTitle("Profil VPN (" + vpns.size() + ")")
                .setItems(vpns.stream().map(x -> x.name).toArray(String[]::new), (d, w) -> { store.putLong("vpnId", vpns.get(w).id); refreshVpn(); })
                .setPositiveButton("Impor .conf", (d, w) -> pickConf())
                .setNeutralButton("Tempel teks", (d, w) -> pasteConf())
                .setNegativeButton("Tutup", null)
                .show();
    }

    private static final int REQ_FILE = 1002;

    private void pickConf() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try { startActivityForResult(i, REQ_FILE); } catch (Exception e) { toast("Tidak ada file manager"); }
    }


    private void saveConf(String name, String text) {
        Store.Vpn v = new Store.Vpn();
        v.name = name; v.conf = text;
        v.id = store.nextId(vpns);
        vpns.add(v);
        store.saveVpns(vpns);
        store.putLong("vpnId", v.id);
        refreshVpn();
        toast("Profil VPN disimpan. Tekan Aktifkan.");
    }

    private void pasteConf() {
        EditText et = new EditText(this);
        et.setHint("[Interface]\nPrivateKey = ...\nAddress = 10.0.0.2/32\nDNS = 1.1.1.1\n\n[Peer]\nPublicKey = ...\nEndpoint = host:51820\nAllowedIPs = 0.0.0.0/0");
        et.setMinLines(10);
        et.setGravity(Gravity.TOP);
        et.setTextColor(getColor(R.color.text));
        et.setHintTextColor(getColor(R.color.muted));
        new AlertDialog.Builder(this).setTitle("Tempel konfigurasi WireGuard").setView(et)
                .setPositiveButton("Simpan", (d, w) -> {
                    String t = et.getText().toString().trim();
                    if (!t.contains("[Interface]") || !t.contains("[Peer]")) { toast("Format .conf WireGuard tidak valid"); return; }
                    saveConf("VPN " + (vpns.size() + 1), t);
                }).setNegativeButton("Batal", null).show();
    }

    /* ------------------------------------------------------------ Download */
    private void downloadDialog() {
        EditText et = new EditText(this);
        et.setHint("Tempel tautan video/gambar (mp4, jpg, …)");
        et.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        et.setTextColor(getColor(R.color.text));
        et.setHintTextColor(getColor(R.color.muted));
        new AlertDialog.Builder(this).setTitle("Download ke folder bdstudios").setView(et)
                .setPositiveButton("Download", (d, w) -> {
                    String u = et.getText().toString().trim();
                    if (!u.startsWith("http")) { toast("Tautan tidak valid"); return; }
                    download(u, null, null, null);
                })
                .setNegativeButton("Batal", null).show();
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    @Override
    public void onBackPressed() {
        if (webArea.getVisibility() == View.VISIBLE) {
            WebView w = currentAccount != -1 ? webViews.get(currentAccount) : null;
            if (w != null && w.canGoBack()) { w.goBack(); return; }
            closeWeb();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        for (WebView w : webViews.values()) w.destroy();
        for (Net.LocalProxy lp : locals.values()) lp.stop();
        super.onDestroy();
    }
}
