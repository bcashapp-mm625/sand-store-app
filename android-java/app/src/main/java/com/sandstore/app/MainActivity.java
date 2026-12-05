package com.sandstore.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.Gravity;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {

    private static final String HOME = "https://sand-store.vercel.app/";
    private static final String HOST = "sand-store.vercel.app";
    private WebView web;
    private ProgressBar bar;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_REQ = 1001;
    private static final String VERSION = "1.0.8";
    private static final String RELEASES = "https://api.github.com/repos/bcashapp-mm625/sand-store-app/releases/latest";
    private long pausedAt = 0;
    private Dialog dlDialog;
    private ProgressBar dlBar;
    private TextView dlText;
    private volatile boolean downloading = false;
    private File readyApk = null;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#FFFAF2"));

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#FFFAF2"));
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setVisibility(View.GONE);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-1, dp(3));
        bp.topMargin = 0;
        root.addView(bar, bp);

        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportMultipleWindows(false);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(s.getUserAgentString() + " SANDApp/1.0");
        if (Build.VERSION.SDK_INT >= 21) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        }
        CookieManager.getInstance().setAcceptCookie(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return handleUrl(req.getUrl());
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return handleUrl(Uri.parse(url));
            }
            @Override
            public void onPageStarted(WebView v, String url, android.graphics.Bitmap fav) {
                bar.setVisibility(View.VISIBLE);
            }
            @Override
            public void onPageFinished(WebView v, String url) {
                bar.setVisibility(View.GONE);
            }
            @Override
            public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError err) {
                if (req != null && req.isForMainFrame()) showOffline();
            }
            @Override
            public void onReceivedError(WebView v, int code, String desc, String failingUrl) {
                if (Build.VERSION.SDK_INT < 23) showOffline();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int p) {
                bar.setProgress(p);
                bar.setVisibility(p >= 100 ? View.GONE : View.VISIBLE);
            }
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = cb;
                try {
                    Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    startActivityForResult(Intent.createChooser(i, "اختر ملف"), FILE_REQ);
                    return true;
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    return false;
                }
            }
        });

        web.setDownloadListener(new android.webkit.DownloadListener() {
            @Override
            public void onDownloadStart(String url, String ua, String cd, String mime, long len) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (ActivityNotFoundException e) { }
            }
        });

        web.clearCache(true);
        if (state != null) {
            web.restoreState(state);
            web.reload();
        } else {
            web.loadUrl(HOME);
        }
        checkUpdate();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2001);
        }
        try { startForegroundService(new Intent(this, NotifyService.class)); } catch (Exception e) {
            try { startService(new Intent(this, NotifyService.class)); } catch (Exception e2) { }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        NotifyService.active = true;
        NotifyService.lastActive = System.currentTimeMillis();
        if (pausedAt > 0 && System.currentTimeMillis() - pausedAt > 60000 && web != null) {
            web.clearCache(true);
            web.reload();
        }
        pausedAt = 0;
        if (readyApk != null && readyApk.exists() && canInstall()) install(readyApk);
    }

    @Override
    protected void onPause() {
        pausedAt = System.currentTimeMillis();
        NotifyService.active = false;
        NotifyService.lastActive = System.currentTimeMillis();
        super.onPause();
    }

    private void checkUpdate() {
        new Thread(new Runnable() {
            public void run() {
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(RELEASES).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(8000);
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    if (c.getResponseCode() != 200) return;
                    BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                    r.close();
                    String body = sb.toString();
                    String tag = grab(body, "\"tag_name\":\"", "\"");
                    String url = grab(body, "\"browser_download_url\":\"", "\"");
                    if (tag == null || url == null) return;
                    if (!url.endsWith(".apk")) return;
                    final String tv = tag.replace("v", "").trim();
                    final String dl = url.replace("\\/", "/");
                    if (cmp(tv, VERSION) <= 0) return;
                    runOnUiThread(new Runnable() {
                        public void run() { offerUpdate(tv, dl); }
                    });
                } catch (Exception e) {
                } finally {
                    if (c != null) c.disconnect();
                }
            }
        }).start();
    }

    private static String grab(String s, String a, String b) {
        int i = s.indexOf(a);
        if (i < 0) return null;
        int j = s.indexOf(b, i + a.length());
        if (j < 0) return null;
        return s.substring(i + a.length(), j);
    }

    private static int cmp(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? num(x[i]) : 0;
            int q = i < y.length ? num(y[i]) : 0;
            if (p != q) return p - q;
        }
        return 0;
    }

    private static int num(String s) {
        try { return Integer.parseInt(s.replaceAll("[^0-9]", "")); } catch (Exception e) { return 0; }
    }

    private void offerUpdate(final String ver, final String url) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
            .setTitle("نسخة جديدة من التطبيق")
            .setMessage("فيه نسخة " + ver + " متاحة. هنزّلها ونثبّتها هنا من غير ما تخرج من التطبيق.")
            .setPositiveButton("نزّل وثبّت", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) {
                    startDownload(url);
                }
            })
            .setNegativeButton("بعدين", null)
            .show();
    }

    private boolean canInstall() {
        if (Build.VERSION.SDK_INT >= 26) {
            try { return getPackageManager().canRequestPackageInstalls(); } catch (Exception e) { return true; }
        }
        return true;
    }

    private void askInstallPermission() {
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));
            } catch (Exception e2) { }
        }
    }

    private void install(File f) {
        if (!canInstall()) { askInstallPermission(); return; }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(ApkProvider.uriFor(f.getName()), "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            readyApk = null;
        } catch (Exception e) {
            showDownloadFailed("مقدرتش أفتح المثبّت. جرّب تاني.");
        }
    }

    private void showDownloadFailed(final String msg) {
        downloading = false;
        if (dlDialog != null) { try { dlDialog.dismiss(); } catch (Exception e) { } dlDialog = null; }
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
            .setTitle("التحميل مكتملش")
            .setMessage(msg)
            .setPositiveButton("جرّب تاني", new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int w) { startDownload(lastUrl); }
            })
            .setNegativeButton("بعدين", null)
            .show();
    }

    private String lastUrl = null;

    private void startDownload(final String url) {
        if (downloading) return;
        downloading = true;
        lastUrl = url;
        showProgress("بيتم تحميل التحديث…", 0, 0);

        new Thread(new Runnable() {
            public void run() {
                HttpURLConnection c = null;
                InputStream in = null;
                FileOutputStream out = null;
                File tmp = new File(getCacheDir(), "sand-update.apk");
                File part = new File(getCacheDir(), "sand-update.part");
                try {
                    if (part.exists()) part.delete();
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    c.setRequestProperty("Accept", "application/octet-stream");
                    c.setInstanceFollowRedirects(true);
                    int code = c.getResponseCode();
                    if (code != 200) throw new Exception("http " + code);
                    final long total = c.getContentLength();
                    in = c.getInputStream();
                    out = new FileOutputStream(part);
                    byte[] buf = new byte[16384];
                    long got = 0;
                    int n;
                    int lastPct = -1;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        got += n;
                        if (total > 0) {
                            final int pct = (int) (got * 100 / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                final String kb = (got / 1024) + " / " + (total / 1024) + " كيلوبايت";
                                runOnUiThread(new Runnable() {
                                    public void run() { showProgress("بيتم تحميل التحديث…", pct, 0); if (dlText != null) dlText.setText("بيتم تحميل التحديث…  " + pct + "%\n" + kb); }
                                });
                            }
                        }
                    }
                    out.flush();
                    out.close();
                    out = null;
                    in.close();
                    in = null;
                    if (part.length() < 1000) throw new Exception("short file");
                    if (tmp.exists()) tmp.delete();
                    if (!part.renameTo(tmp)) throw new Exception("rename failed");
                    final File done = tmp;
                    runOnUiThread(new Runnable() {
                        public void run() {
                            downloading = false;
                            if (dlText != null) dlText.setText("خلص التحميل. جاري التثبيت…");
                            if (dlBar != null) dlBar.setProgress(100);
                            readyApk = done;
                            if (canInstall()) {
                                if (dlDialog != null) { try { dlDialog.dismiss(); } catch (Exception e) { } dlDialog = null; }
                                install(done);
                            } else {
                                if (dlDialog != null) { try { dlDialog.dismiss(); } catch (Exception e) { } dlDialog = null; }
                                new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("محتاج إذن التثبيت")
                                    .setMessage("فعّل «السماح من هذا المصدر» لتطبيق سند، وبعدها هنثبّت التحديث لوحده.")
                                    .setPositiveButton("افتح الإعدادات", new android.content.DialogInterface.OnClickListener() {
                                        public void onClick(android.content.DialogInterface d, int w) { askInstallPermission(); }
                                    })
                                    .setNegativeButton("بعدين", null)
                                    .show();
                            }
                        }
                    });
                } catch (Exception e) {
                    final String m = e.getMessage() == null ? "" : e.getMessage();
                    runOnUiThread(new Runnable() {
                        public void run() { showDownloadFailed("التحميل وقف (" + m + "). اتأكد من النت وجرّب تاني."); }
                    });
                } finally {
                    try { if (out != null) out.close(); } catch (Exception e) { }
                    try { if (in != null) in.close(); } catch (Exception e) { }
                    if (c != null) c.disconnect();
                    downloading = false;
                }
            }
        }).start();
    }

    private void showProgress(String msg, int pct, int unused) {
        if (isFinishing()) return;
        if (dlDialog != null) {
            if (dlText != null) dlText.setText(msg);
            if (dlBar != null && pct > 0) dlBar.setProgress(pct);
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(18), dp(22), dp(8));
        dlText = new TextView(this);
        dlText.setText(msg);
        dlText.setTextSize(15);
        dlText.setGravity(Gravity.CENTER);
        dlText.setPadding(0, 0, 0, dp(14));
        box.addView(dlText);
        dlBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        dlBar.setMax(100);
        dlBar.setProgress(pct);
        box.addView(dlBar, new LinearLayout.LayoutParams(-1, dp(10)));
        Dialog d = new Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        d.setContentView(box);
        d.setCancelable(false);
        d.setCanceledOnTouchOutside(false);
        dlDialog = d;
        try { d.show(); } catch (Exception e) { dlDialog = null; }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private boolean handleUrl(Uri u) {
        if (u == null) return false;
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase();
        String host = u.getHost() == null ? "" : u.getHost().toLowerCase();
        if (scheme.equals("http") || scheme.equals("https")) {
            if (host.equals(HOST) || host.endsWith("." + HOST)) return false;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, u));
            } catch (ActivityNotFoundException e) { }
            return true;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, u);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException e) { }
        return true;
    }

    private void showOffline() {
        String html = "<!doctype html><html dir='rtl' lang='ar'><head><meta charset='utf-8'>"
            + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>body{font-family:system-ui,Tahoma,sans-serif;background:#FFFAF2;color:#2B1A08;"
            + "display:flex;align-items:center;justify-content:center;height:100vh;margin:0;text-align:center}"
            + "div{padding:24px}h1{font-size:1.3rem;margin:0 0 10px}p{color:#7a6a55;line-height:1.9;margin:0 0 18px}"
            + "button{font:inherit;font-size:1rem;background:#B8873B;color:#fff;border:0;border-radius:12px;padding:12px 28px}"
            + "</style></head><body><div><h1>مفيش اتصال بالإنترنت</h1>"
            + "<p>اتأكد من الشبكة وجرّب تاني.</p>"
            + "<button onclick='AndroidRetry()'>حاول تاني</button></div>"
            + "<script>function AndroidRetry(){window.location.href='" + HOME + "'}</script>"
            + "</body></html>";
        web.loadDataWithBaseURL(HOME, html, "text/html", "utf-8", HOME);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == FILE_REQ) {
            Uri[] out = null;
            if (res == RESULT_OK && data != null) {
                if (data.getData() != null) out = new Uri[]{data.getData()};
                else if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    out = new Uri[n];
                    for (int i = 0; i < n; i++) out[i] = data.getClipData().getItemAt(i).getUri();
                }
            }
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(out);
                filePathCallback = null;
            }
            return;
        }
        super.onActivityResult(req, res, data);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        if (keyCode == KeyEvent.KEYCODE_BACK && web != null && web.canGoBack()) {
            web.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, e);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (web != null) web.saveState(out);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
