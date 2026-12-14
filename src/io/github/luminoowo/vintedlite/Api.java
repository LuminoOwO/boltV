package io.github.luminoowo.vintedlite;

import android.content.Context;
import android.util.Log;
import android.webkit.CookieManager;
import android.webkit.WebSettings;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Minimal GET client for Vinted's own JSON endpoints (the ones the website calls), using the
 * WebView's cookies and user agent, so requests carry the same session as the app.
 * No retries and no workarounds: if Vinted's bot protection refuses a request, the caller gives up.
 */
final class Api {
    private Api() { }

    static String userAgent;

    /** Returns the response body for HTTP 200, otherwise null. Call off the main thread. */
    static String get(Context ctx, String url) {
        HttpURLConnection c = null;
        try {
            if (userAgent == null) userAgent = WebSettings.getDefaultUserAgent(ctx);
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(15000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("Accept", "application/json, text/plain, */*");
            c.setRequestProperty("User-Agent", userAgent);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) c.setRequestProperty("Cookie", cookies);
            int code = c.getResponseCode();
            if (code != 200) {
                if (BuildConfig.DEBUG) Log.d(MainActivity.TAG, "GET " + new URL(url).getPath() + " -> " + code);
                return null;
            }
            InputStream in = c.getInputStream();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            return out.toString("UTF-8");
        } catch (Exception e) {
            if (BuildConfig.DEBUG) Log.d(MainActivity.TAG, "GET failed: " + e);
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}
