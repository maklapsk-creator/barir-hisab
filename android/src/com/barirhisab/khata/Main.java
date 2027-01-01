package com.barirhisab.khata;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.telephony.*;
import android.util.Base64;
import android.webkit.*;
import android.widget.Toast;
import java.io.*;
import java.security.SecureRandom;
import java.util.*;
import org.json.*;

/**
 * ওয়েবসাইটটাই অ্যাপের ভেতরে চলে; তাই ওয়েবসাইট বদলালে অ্যাপও নিজে থেকে নতুন হয়।
 * এখানে শুধু সেইটুকু আছে যা ব্রাউজার পারে না: নিজে নিজে SMS, ছবি শেয়ার, ফাইল রাখা, মনে করানো।
 */
public class Main extends Activity {
  static final String BASE = "https://maklapsk-creator.github.io/barir-hisab/";
  static final int SMS = 1, SIMS = 2, NOTE = 3, FILE = 4;
  private WebView web;
  private final List<String[]> waiting = new ArrayList<>(); // অনুমতির অপেক্ষায় থাকা SMS
  private ValueCallback<Uri[]> picker;
  private volatile String token;
  private BroadcastReceiver sent;
  private final Map<String, int[]> left = new HashMap<>(); // id -> {বাকি অংশ, ভুলের কোড}

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    web = new WebView(this);
    web.setBackgroundColor(0xffb4121f);
    setContentView(web);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setAllowFileAccess(false);
    s.setAllowContentAccess(true);
    web.addJavascriptInterface(new Bridge(), "BarirApp");
    web.setWebViewClient(new WebViewClient() {
      // শুধু এই অ্যাপের পাতা ভেতরে খোলে; বাকি সব (WhatsApp, SMS, অন্য সাইট) বাইরে
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        if (!r.isForMainFrame()) return false;
        if (r.getUrl().toString().startsWith(BASE)) return false;
        String k = r.getUrl().getScheme();
        if (Arrays.asList("https", "http", "sms", "smsto", "tel", "mailto").contains(k)) view(r.getUrl(), null);
        return true;
      }
      // ফোনে মেমোরি কমে ভেতরের ব্রাউজার বন্ধ হলে অ্যাপ বন্ধ না হয়ে পাতা নতুন করে খোলে
      @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { recreate(); return true; }
      @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
        if (r.isForMainFrame()) v.loadDataWithBaseURL(null, "<meta name=viewport content='width=device-width'><body style='font:18px sans-serif;text-align:center;padding:30vh 24px 0'><p>ইন্টারনেট পাওয়া যাচ্ছে না।</p><p><a style='background:#b4121f;color:#fff;padding:12px 20px;border-radius:8px;text-decoration:none' href='" + BASE + "'>আবার চেষ্টা করুন</a></p>", "text/html", "utf-8", null);
      }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (picker != null) picker.onReceiveValue(null);
        picker = cb;
        try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), FILE); }
        catch (ActivityNotFoundException e) { picker = null; return false; }
        return true;
      }
    });
    sent = new BroadcastReceiver() {
      @Override public void onReceive(Context c, Intent i) {
        String id = i.getStringExtra("id"); int[] x = left.get(id);
        if (x == null) return;
        if (getResultCode() != RESULT_OK) x[1] = getResultCode() == 0 ? -99 : getResultCode();
        if (--x[0] == 0) { left.remove(id); done(id, x[1] == 0, x[1] == SmsManager.RESULT_ERROR_NO_SERVICE || x[1] == SmsManager.RESULT_ERROR_RADIO_OFF ? "net" : "code" + x[1]); }
      }
    };
    IntentFilter f = new IntentFilter("com.barirhisab.khata.SENT"); f.addDataScheme("barirsms");
    String self = "com.barirhisab.khata.SELF"; // শুধু এই অ্যাপ নিজে খবর পাঠাতে পারে
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(sent, f, self, null, RECEIVER_NOT_EXPORTED); else registerReceiver(sent, f, self, null);
    Remind.schedule(this);
    login(getIntent());
    web.loadUrl(BASE);
  }

  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (login(i)) js("window.appToken&&appToken()"); }
  @Override protected void onDestroy() { unregisterReceiver(sent); web.destroy(); super.onDestroy(); }
  @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }

  private SharedPreferences prefs() { return Remind.prefs(this); }
  private void js(String s) { runOnUiThread(() -> web.evaluateJavascript(s, null)); }
  private void done(String id, boolean ok, String why) { js("window.smsDone&&smsDone(" + JSONObject.quote(id) + "," + ok + "," + JSONObject.quote(why) + ")"); }
  private boolean has(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }
  private boolean view(Uri u, String pkg) {
    try { startActivity(new Intent(Intent.ACTION_VIEW, u).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
    catch (ActivityNotFoundException | SecurityException e) { if (pkg == null) Toast.makeText(this, "এটা খোলার মতো অ্যাপ ফোনে নেই।", Toast.LENGTH_LONG).show(); return false; }
  }

  /** Chrome থেকে ফেরা লগইন। state না মিললে বাদ, যাতে অন্য কোনো পাতা ভুয়া লগইন ঢোকাতে না পারে। */
  private boolean login(Intent i) {
    Uri u = i == null ? null : i.getData();
    if (u == null || !"barirhisab".equals(u.getScheme())) return false;
    String want = prefs().getString("state", "");
    i.setData(null);
    if (want.isEmpty() || !want.equals(u.getQueryParameter("s"))) return false;
    prefs().edit().remove("state").apply();
    token = u.getQueryParameter("t");
    return token != null;
  }

  private void send(String id, String num, String text) {
    try {
      int sim = prefs().getInt("sim", -1);
      if (sim < 0) sim = SmsManager.getDefaultSmsSubscriptionId();
      if (sim < 0) { // দুই সিম আর "প্রতিবার জিজ্ঞেস" থাকলে: প্রথম সিম
        JSONArray a = simList(); if (a.length() > 0) sim = a.getJSONObject(0).getInt("id");
      }
      SmsManager m = sim < 0 ? SmsManager.getDefault() : SmsManager.getSmsManagerForSubscriptionId(sim);
      ArrayList<String> parts = m.divideMessage(text);
      ArrayList<PendingIntent> p = new ArrayList<>();
      left.put(id, new int[]{parts.size(), 0});
      for (int k = 0; k < parts.size(); k++)
        p.add(PendingIntent.getBroadcast(this, 0, new Intent("com.barirhisab.khata.SENT", Uri.parse("barirsms://" + id + "/" + k)).setPackage(getPackageName()).putExtra("id", id), PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE));
      m.sendMultipartTextMessage(num, null, parts, p, null);
    } catch (Exception e) { left.remove(id); done(id, false, has(Manifest.permission.SEND_SMS) ? "sim" : "perm"); }
  }

  private JSONArray simList() {
    JSONArray a = new JSONArray();
    if (!has(Manifest.permission.READ_PHONE_STATE)) return a;
    try {
      List<SubscriptionInfo> l = getSystemService(SubscriptionManager.class).getActiveSubscriptionInfoList();
      if (l != null) for (SubscriptionInfo s : l) a.put(new JSONObject().put("id", s.getSubscriptionId()).put("name", "সিম " + (s.getSimSlotIndex() + 1) + ": " + s.getDisplayName()));
    } catch (Exception e) { /* সিম পড়া না গেলে খালি তালিকা */ }
    return a;
  }

  @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
    if (c == SMS) {
      List<String[]> w = new ArrayList<>(waiting); waiting.clear();
      for (String[] x : w) if (has(Manifest.permission.SEND_SMS)) send(x[0], x[1], x[2]); else done(x[0], false, "perm");
      if (!has(Manifest.permission.SEND_SMS) && !shouldShowRequestPermissionRationale(Manifest.permission.SEND_SMS)) new AlertDialog.Builder(this)
          .setMessage("মেসেজ পাঠানোর অনুমতি বন্ধ আছে। সেটিং খুলে Permissions > SMS > Allow করুন। চাপতে না দিলে আগে উপরের তিন ফোঁটা (⋮) থেকে \"Allow restricted settings\" চাপুন।")
          .setPositiveButton("সেটিং খুলুন", (d, k) -> startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())))).setNegativeButton("পরে", null).show();
    } else if (c == SIMS) js("window.simsReady&&simsReady()");
  }

  @Override protected void onActivityResult(int c, int r, Intent d) {
    if (c == FILE && picker != null) { picker.onReceiveValue(r == RESULT_OK && d != null && d.getData() != null ? new Uri[]{d.getData()} : null); picker = null; }
  }

  /** ওয়েব পাতা যা যা ডাকতে পারে */
  class Bridge {
    @JavascriptInterface public void sms(String id, String num, String text) {
      runOnUiThread(() -> {
        if (!id.matches("\\w{1,40}")) return;
        if (!num.matches("\\+\\d{10,15}") || text.isEmpty() || text.length() > 1000) { done(id, false, "num"); return; }
        if (has(Manifest.permission.SEND_SMS)) { send(id, num, text); return; }
        waiting.add(new String[]{id, num, text});
        if (waiting.size() == 1) requestPermissions(new String[]{Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE}, SMS);
      });
    }
    @JavascriptInterface public String sims() { return simList().toString(); }
    @JavascriptInterface public void askSims() { runOnUiThread(() -> { if (has(Manifest.permission.READ_PHONE_STATE)) Toast.makeText(Main.this, "ফোনে কোনো সিম পাওয়া যায়নি।", Toast.LENGTH_LONG).show(); else requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE}, SIMS); }); }
    @JavascriptInterface public int sim() { return prefs().getInt("sim", -1); }
    @JavascriptInterface public void setSim(int id) { prefs().edit().putInt("sim", id).apply(); }

    @JavascriptInterface public void login() {
      byte[] r = new byte[16]; new SecureRandom().nextBytes(r);
      StringBuilder s = new StringBuilder(); for (byte x : r) s.append(String.format(Locale.US, "%02x", x));
      prefs().edit().putString("state", s.toString()).apply();
      Uri u = Uri.parse(BASE + "?applogin=" + s);
      runOnUiThread(() -> { if (!view(u, "com.android.chrome")) view(u, null); });
    }
    @JavascriptInterface public String takeToken() { String t = token; token = null; return t; }

    @JavascriptInterface public void copy(String t) { runOnUiThread(() -> getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("", t))); }
    @JavascriptInterface public void shareText(String t) { runOnUiThread(() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null))); }
    @JavascriptInterface public void share(String b64, String name, String mime) {
      try {
        File[] old = Files.dir(Main.this).listFiles(); if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 864e5) f.delete();
        String n = name.replaceAll("[^\\w.-]", "_");
        try (OutputStream o = new FileOutputStream(new File(Files.dir(Main.this), n))) { o.write(Base64.decode(b64, Base64.DEFAULT)); }
        Uri u = Files.uri(n);
        Intent i = new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", u));
        runOnUiThread(() -> startActivity(Intent.createChooser(i, null)));
      } catch (Exception e) { say("পাঠানো যায়নি।"); }
    }
    /** ফোনের Downloads ফোল্ডারে রাখে */
    @JavascriptInterface public void save(String b64, String name, String mime) {
      try {
        byte[] d = Base64.decode(b64, Base64.DEFAULT); String n = name.replaceAll("[^\\w.-]", "_");
        if (Build.VERSION.SDK_INT >= 29) {
          ContentValues v = new ContentValues(); v.put(MediaStore.Downloads.DISPLAY_NAME, n); v.put(MediaStore.Downloads.MIME_TYPE, mime);
          Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
          try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(d); }
          say("Downloads ফোল্ডারে রাখা হয়েছে: " + n);
        } else {
          File f = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), n);
          try (OutputStream o = new FileOutputStream(f)) { o.write(d); }
          say("রাখা হয়েছে: " + f.getPath());
        }
      } catch (Exception e) { say("ফাইল রাখা যায়নি।"); }
    }
    private void say(String t) { runOnUiThread(() -> Toast.makeText(Main.this, t, Toast.LENGTH_LONG).show()); }

    @JavascriptInterface public boolean reminder() { return prefs().getBoolean("remind", false); }
    @JavascriptInterface public void setReminder(boolean on) {
      prefs().edit().putBoolean("remind", on).apply();
      runOnUiThread(() -> { Remind.schedule(Main.this); if (on && Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTE); });
    }
    @JavascriptInterface public void wrote(String d) { prefs().edit().putString("wrote", d).apply(); }
  }
}
