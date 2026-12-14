package com.gathin.tvhome;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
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
import android.view.inputmethod.EditorInfo;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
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
    /** How long OK is held before it opens the focused item's options (hide the app). */
    private static final long LONG_PRESS_MS = 600;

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
        s.setMediaPlaybackRequiresUserGesture(false);   // the page's own click sounds (made in the page, nothing loaded)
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

    /** Set once a held OK has opened the options, so its release does not also open the item. */
    private boolean okLongPressed;

    /**
     * OK and the gamepad's A and B buttons go to the page as one command each; arrows reach the WebView as keys.
     * OK opens on release, so that holding it (or pressing Menu) can open the item's options instead.
     */
    boolean dispatch(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
                if (down) {
                    if (event.getRepeatCount() == 0) okLongPressed = false;
                    else if (!okLongPressed && (event.isLongPress()
                            || event.getEventTime() - event.getDownTime() >= LONG_PRESS_MS)) {
                        okLongPressed = true;
                        command("menu");
                    }
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    if (!okLongPressed && !event.isCanceled()) command("ok");
                    okLongPressed = false;
                }
                return true;
            case KeyEvent.KEYCODE_MENU:
                if (down && event.getRepeatCount() == 0) command("menu");
                return true;
            // The remote's gear (TCL G08: NOTIFICATION, 83) and a Settings key open the TV's settings from this screen.
            case KeyEvent.KEYCODE_NOTIFICATION:
            case KeyEvent.KEYCODE_SETTINGS:
                if (down && event.getRepeatCount() == 0) activity.runOnUiThread(() -> openSettings("tv"));
                return true;
            case KeyEvent.KEYCODE_BUTTON_B:
                if (down && event.getRepeatCount() == 0) command("back");
                return true;
            default:
                return false;
        }
    }

    private void command(String cmd) {
        js("window.xmbKey&&window.xmbKey('" + cmd + "')");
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

        /** Asks for a new name with the TV's keyboard; the page stores it (empty brings the app's own name back). */
        @JavascriptInterface
        public void rename(String pkg, String current) { activity.runOnUiThread(() -> askName(pkg, current)); }

        /**
         * True once after each boot of the TV (the startup intro): Android's boot count, compared with the last one
         * this screen saw. Opening Home again, or after an app, says false.
         */
        @JavascriptInterface
        public boolean introDue() {
            int boot = Settings.Global.getInt(activity.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
            android.content.SharedPreferences p = activity.getSharedPreferences("xmb", Context.MODE_PRIVATE);
            if (boot < 0 || p.getInt("introBoot", -1) == boot) return false;
            p.edit().putInt("introBoot", boot).apply();
            return true;
        }

        /** The page rebuilds its lists after hiding or showing an app. */
        @JavascriptInterface
        public void reload() { activity.runOnUiThread(() -> { if (web != null) web.reload(); }); }
    }

    private void askName(String pkg, String current) {
        if (web == null || activity.isFinishing()) return;
        EditText field = new EditText(activity);
        field.setSingleLine(true);
        field.setText(current);
        field.setSelectAllOnFocus(true);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Rename")
                .setView(field)
                .setPositiveButton(android.R.string.ok, (d, w) -> named(pkg, field.getText().toString()))
                .setNeutralButton("Original name", (d, w) -> named(pkg, ""))
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        field.setOnEditorActionListener((v, id, ev) -> {
            if (id != EditorInfo.IME_ACTION_DONE) return false;
            named(pkg, field.getText().toString());
            dialog.dismiss();
            return true;
        });
        dialog.show();
        field.requestFocus();
    }

    private void named(String pkg, String name) {
        js("window.xmbRenamed&&window.xmbRenamed(" + JSONObject.quote(pkg) + "," + JSONObject.quote(name.trim()) + ")");
    }

    /**
     * The apps on the home screen: every TV app, plus web browsers that only have a phone launcher entry
     * (Firefox for Android has no TV banner, yet it's the browser that runs uBlock Origin). Other phone-only
     * apps stay off, so the system's phone activities don't flood the menu.
     */
    private List<ResolveInfo> tvApps() {
        PackageManager pm = activity.getPackageManager();
        List<ResolveInfo> out = new ArrayList<>();
        Set<String> pkgs = new HashSet<>();
        List<ResolveInfo> tv = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0);
        if (tv != null) for (ResolveInfo ri : tv) if (pkgs.add(ri.activityInfo.packageName)) out.add(ri);
        Set<String> browsers = browsers(pm);
        List<ResolveInfo> phone = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        if (phone != null) for (ResolveInfo ri : phone) {
            String pkg = ri.activityInfo.packageName;
            if (browsers.contains(pkg) && pkgs.add(pkg)) out.add(ri);
        }
        return out;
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
        seen.add("com.android.tv.settings");             // Settings > TV settings opens it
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

    /** Words in a package name that mark a video or streaming app; anything not matched goes under Apps. */
    private static final String[] VIDEO_WORDS = {"tube", "netflix", "kodi", "xbmc", "stremio", "stream", "vlc",
            "pluto", "tubi", "videos", "plex", "hulu", "disney", "amazonvideo", "hbo", "crunchyroll", "jellyfin",
            "emby", "twitch", "mediacenter", "tvplus", "tv.plus", "paramount", "peacock", "crave", "sling", "fubo",
            "roku", "vimeo", "dailymotion", "player"};

    /** "music", "net", "video" or "app" (games included); the page files each under its own category. */
    static String category(ApplicationInfo ai, String pkg, Set<String> browsers) {
        if (browsers.contains(pkg)) return "net";
        if (ai != null && ai.category == ApplicationInfo.CATEGORY_AUDIO) return "music";
        String p = pkg.toLowerCase(Locale.ROOT);
        for (String word : new String[]{"music", "spotify", "pandora", "tidal", "deezer", "soundcloud",
                "audible", "podcast", "radio", "prism"}) {
            if (p.contains(word)) return "music";
        }
        if (ai != null && ai.category == ApplicationInfo.CATEGORY_VIDEO) return "video";
        for (String word : VIDEO_WORDS) {
            if (p.contains(word)) return "video";
        }
        return "app";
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
