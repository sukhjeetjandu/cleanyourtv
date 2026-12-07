package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The optional XMB home screen (config.xml / theme {@code xmb_home}). A WebView shows
 * {@code assets/xmb/index.html}, a cross-media bar whose layout and motion follow OpenXMB (GPL-3.0), and a small
 * bridge, {@code window.XmbHost}, gives it the TV's apps and inputs and opens them. The page is local: no network,
 * and the WebView may not navigate anywhere else. MainActivity hands its lifecycle and keys here when this is on.
 */
final class XmbHome {
    private static final String TAG = "TvHome.Xmb";
    private static final String PAGE = "file:///android_asset/xmb/index.html";
    private static final int ICON_PX = 144;

    private final Activity activity;
    private final String liveTvPkg;
    private WebView web;
    private String signature = "";

    XmbHome(Activity activity, String liveTvPkg) {
        this.activity = activity;
        this.liveTvPkg = liveTvPkg == null ? "" : liveTvPkg.trim();
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    void attach() {
        web = new WebView(activity);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);        // the page remembers its theme and clock choices
        s.setAllowFileAccess(false);         // assets still load; the rest of the file system does not
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;   // stay on the home page; apps open through the bridge
            }
        });
        web.addJavascriptInterface(new Host(), "XmbHost");
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        activity.setContentView(web);
        signature = signature();
        web.loadUrl(PAGE);
        web.requestFocus();
    }

    void onResume() {
        if (web == null) return;
        web.onResume();
        web.resumeTimers();
        String now = signature();
        if (!now.equals(signature)) {   // an app was installed, removed or switched on or off
            signature = now;
            web.reload();
        }
        web.requestFocus();
    }

    void onPause() {
        if (web == null) return;
        web.onPause();
        web.pauseTimers();   // stops the wave while an app is in front
    }

    void onDestroy() {
        if (web == null) return;
        web.removeJavascriptInterface("XmbHost");
        web.destroy();
        web = null;
    }

    void onBack() { js("window.xmbKey&&window.xmbKey('back')"); }

    void onHome() { js("window.xmbHome&&window.xmbHome()"); }

    /** OK and the gamepad's A and B buttons go to the page as one command each; arrows reach the WebView as keys. */
    boolean dispatch(KeyEvent event) {
        String cmd;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                cmd = "ok";
                break;
            case KeyEvent.KEYCODE_BUTTON_B:
                cmd = "back";
                break;
            default:
                return false;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            js("window.xmbKey&&window.xmbKey('" + cmd + "')");
        }
        return true;
    }

    private void js(String code) {
        if (web != null) web.evaluateJavascript(code, null);
    }

    /** What the page can ask for. Called on the WebView's bridge thread; launches hop to the UI thread. */
    private final class Host {
        @JavascriptInterface
        public String apps() { return appsJson(); }

        @JavascriptInterface
        public String inputs() { return inputsJson(); }

        @JavascriptInterface
        public String liveTv() {
            return !liveTvPkg.isEmpty() && launchIntent(liveTvPkg) != null ? liveTvPkg : "";
        }

        @JavascriptInterface
        public void launch(String pkg) { activity.runOnUiThread(() -> launchPackage(pkg)); }

        @JavascriptInterface
        public void input(String id) { activity.runOnUiThread(() -> openInput(id)); }

        @JavascriptInterface
        public void settings(String which) { activity.runOnUiThread(() -> openSettings(which)); }
    }

    private List<ResolveInfo> tvApps() {
        PackageManager pm = activity.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(main, 0);
        return list == null ? Collections.emptyList() : list;
    }

    private String signature() {
        List<String> names = new ArrayList<>();
        for (ResolveInfo ri : tvApps()) names.add(ri.activityInfo.packageName);
        Collections.sort(names);
        return String.join(",", names);
    }

    private String appsJson() {
        PackageManager pm = activity.getPackageManager();
        Set<String> seen = new HashSet<>();
        seen.add(activity.getPackageName());
        if (!liveTvPkg.isEmpty()) seen.add(liveTvPkg);   // listed under TV instead
        Set<String> browsers = browsers(pm);
        JSONArray out = new JSONArray();
        for (ResolveInfo ri : tvApps()) {
            String pkg = ri.activityInfo.packageName;
            if (!seen.add(pkg)) continue;
            try {
                JSONObject o = new JSONObject();
                o.put("pkg", pkg);
                o.put("label", String.valueOf(ri.loadLabel(pm)));
                o.put("cat", category(ri.activityInfo.applicationInfo, pkg, browsers));
                o.put("icon", iconData(ri.loadIcon(pm)));
                out.put(o);
            } catch (JSONException | RuntimeException e) {
                Log.w(TAG, "Leaving out " + pkg, e);
            }
        }
        return out.toString();
    }

    private static Set<String> browsers(PackageManager pm) {
        Set<String> out = new HashSet<>();
        List<ResolveInfo> list = pm.queryIntentActivities(
                new Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")), 0);
        if (list != null) for (ResolveInfo ri : list) out.add(ri.activityInfo.packageName);
        return out;
    }

    /** "music", "net", "game" or "video"; the page puts games under Video. */
    static String category(ApplicationInfo ai, String pkg, Set<String> browsers) {
        if (browsers.contains(pkg)) return "net";
        if (ai != null && ai.category == ApplicationInfo.CATEGORY_AUDIO) return "music";
        String p = pkg.toLowerCase(Locale.ROOT);
        for (String word : new String[]{"music", "spotify", "pandora", "tidal", "deezer", "soundcloud",
                "audible", "podcast", "radio", "prism"}) {
            if (p.contains(word)) return "music";
        }
        if (ai != null && ai.category == ApplicationInfo.CATEGORY_GAME) return "game";
        return "video";
    }

    private static String iconData(Drawable d) {
        if (d == null) return "";
        Bitmap bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, ICON_PX, ICON_PX);
        d.draw(c);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, png);
        bmp.recycle();
        return "data:image/png;base64," + Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP);
    }

    private String inputsJson() {
        JSONArray out = new JSONArray();
        TvInputManager tim = (TvInputManager) activity.getSystemService(Context.TV_INPUT_SERVICE);
        if (tim == null) return "[]";
        try {
            for (TvInputInfo info : tim.getTvInputList()) {
                if (!info.isPassthroughInput() || info.isHidden(activity)) continue;
                CharSequence label = info.loadCustomLabel(activity);
                if (label == null || label.length() == 0) label = info.loadLabel(activity);
                JSONObject o = new JSONObject();
                o.put("id", info.getId());
                o.put("label", label == null ? info.getId() : label.toString());
                out.put(o);
            }
        } catch (JSONException | RuntimeException e) {
            Log.w(TAG, "Could not list inputs", e);
        }
        return out.toString();
    }

    private Intent launchIntent(String pkg) {
        PackageManager pm = activity.getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : pm.getLaunchIntentForPackage(pkg);
    }

    private void launchPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        Intent i = launchIntent(pkg);
        if (i == null) { failed(pkg); return; }
        start(i, pkg);
    }

    private void openInput(String id) {
        if (id == null || id.isEmpty()) return;
        start(new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id)), id);
    }

    private void openSettings(String which) {
        String action = "wifi".equals(which) ? Settings.ACTION_WIFI_SETTINGS : Settings.ACTION_SETTINGS;
        start(new Intent(action), action);
    }

    private void start(Intent i, String name) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            activity.startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "Could not open " + i, e);
            failed(name);
        }
    }

    private void failed(String name) {
        Toast.makeText(activity, activity.getString(R.string.cant_open, name), Toast.LENGTH_SHORT).show();
    }
}
