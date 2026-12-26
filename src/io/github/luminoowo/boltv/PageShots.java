// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.view.PixelCopy;
import android.view.View;
import android.webkit.WebView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The "Fast inbox" mod (assets/mods/fast-inbox): the Inbox, Notifications and each chat as they
 * last looked, a picture of the screen kept on the phone. While the page loads again, the picture
 * is shown in its place (Placeholder), and the live page takes over once its content is in.
 *
 * Pictures are taken from the screen itself (PixelCopy: WebView draws nothing into a bitmap),
 * a moment after such a page is built or shown again, then every 15 seconds while it stays on
 * screen, and when the app goes to the background. PixelCopy copies the next frame, not the one
 * on screen now, so a picture only counts if the same page is still in view when it comes: one
 * taken while leaving would show the next screen under this page's name. They are kept per account, in the
 * app's cache folder, the number the mod's "Pages kept" says; signing out or turning them off
 * deletes them.
 */
final class PageShots {
    private PageShots() { }

    static final String MOD = "fast-inbox";
    static final ExecutorService io = Executors.newSingleThreadExecutor();

    /** The mod's settings, or null while it is off. Pictures off: the ones kept are deleted. */
    static JSONObject settings(MainActivity a) {
        JSONObject o = Mods.ifOn(a, a.prefs, MOD);
        if (o == null || !o.optBoolean("pictures", true)) clearSoon(a);
        return o;
    }

    static boolean on(MainActivity a, String key) {
        JSONObject o = Mods.ifOn(a, a.prefs, MOD);
        return o != null && o.optBoolean(key, true);
    }

    /** The Inbox list, Notifications, or a chat. */
    static boolean wanted(String url) {
        if (url == null) return false;
        String p = Uri.parse(url).getPath();
        return p != null && p.matches("/inbox(/\\d+)?/?|/member/notifications/?");
    }

    static File dir(Context c) { return new File(c.getCacheDir(), "page-shots"); }

    /** One file per page and account: a hash of both, so names say nothing. */
    static File file(MainActivity a, String url) {
        Uri u = Uri.parse(url);
        String login = a.prefs.getString("user_login_" + a.market, "");
        if (login.length() == 0) return null;
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest((login + "|" + u.getHost() + u.getPath()).getBytes("UTF-8"));
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 12; i++) s.append(String.format(Locale.ROOT, "%02x", h[i]));
            return new File(dir(a), s + ".webp");
        } catch (Exception e) {
            return null;
        }
    }

    /** The picture of this page, or null (none, the mod or its pictures are off). */
    static Bitmap load(MainActivity a, String url) {
        if (!wanted(url)) return null;
        JSONObject o = settings(a);
        if (o == null || !o.optBoolean("pictures", true)) return null;
        File f = file(a, url);
        if (f == null || !f.isFile()) return null;
        BitmapFactory.Options op = new BitmapFactory.Options();
        op.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap b = BitmapFactory.decodeFile(f.getPath(), op);
        if (b != null) f.setLastModified(System.currentTimeMillis());
        return b;
    }

    static final int EVERY = 15000;
    static final Runnable[] pending = new Runnable[1];

    /** A picture of the page on screen in ms, then every 15 s while it stays (only Fast inbox pages). */
    static void soon(final MainActivity a, long ms) {
        if (pending[0] != null) a.ui.removeCallbacks(pending[0]);
        pending[0] = new Runnable() {
            @Override public void run() {
                pending[0] = null;
                WebView w = a.visibleWeb();
                if (!MainActivity.foreground || w == null || !wanted(w.getUrl())) return;
                capture(a, w);
                soon(a, EVERY);
            }
        };
        a.ui.postDelayed(pending[0], ms);
    }

    /** w is the page on screen, built, uncovered and still. */
    static boolean inView(MainActivity a, WebView w) {
        return w != null && w == a.visibleWeb() && w.getVisibility() == View.VISIBLE && w.getAlpha() >= 1f
                && w.getWidth() > 0 && w.getHeight() > 0 && a.built(w)
                && a.placeholder.view.getVisibility() != View.VISIBLE && w.getTranslationX() == 0f;
    }

    /** Takes the picture of w as it is on screen now, if it is such a page, built and in view. */
    static void capture(final MainActivity a, final WebView w) {
        if (!inView(a, w)) return;
        final String url = w.getUrl();
        if (!wanted(url)) return;
        // a list scrolled down would not match the page when it opens again (at the top)
        final boolean chat = Uri.parse(url).getPath().matches("/inbox/\\d+/?");
        if (!chat && w.getScrollY() > 8) return;
        final JSONObject o = settings(a);
        if (o == null || !o.optBoolean("pictures", true)) return;
        final File f = file(a, url);
        if (f == null) return;
        int[] at = new int[2];
        w.getLocationInWindow(at);
        final android.graphics.Rect r = new android.graphics.Rect(at[0], at[1], at[0] + w.getWidth(), at[1] + w.getHeight());
        final Bitmap b;
        try {
            b = Bitmap.createBitmap(w.getWidth(), w.getHeight(), Bitmap.Config.ARGB_8888);
            PixelCopy.request(a.getWindow(), r, b, new PixelCopy.OnPixelCopyFinishedListener() {
                @Override public void onPixelCopyFinished(int result) {
                    // the frame copied is the next one: still this page, as it was?
                    if (result != PixelCopy.SUCCESS || !inView(a, w) || !url.equals(w.getUrl())
                            || (!chat && w.getScrollY() > 8) || blank(b)) { b.recycle(); return; }
                    final int keep = Math.max(1, o.optInt("pages", 30));
                    io.execute(new Runnable() {
                        @Override public void run() {
                            save(f, b);
                            trim(f.getParentFile(), keep);
                        }
                    });
                }
            }, new Handler(a.getMainLooper()));
        } catch (Throwable e) { /* no window surface yet */ }
    }

    /** One colour all over (a page not drawn yet): a fine grid, as a near-empty list is mostly one colour. */
    static boolean blank(Bitmap b) {
        int first = b.getPixel(0, 0);
        for (int y = 0; y < 48; y++)
            for (int x = 0; x < 48; x++)
                if (b.getPixel((b.getWidth() - 1) * x / 47, (b.getHeight() - 1) * y / 47) != first) return false;
        return true;
    }

    static void save(File f, Bitmap b) {
        f.getParentFile().mkdirs();
        File tmp = new File(f.getPath() + ".tmp");
        try {
            FileOutputStream out = new FileOutputStream(tmp);
            b.compress(Bitmap.CompressFormat.WEBP, 80, out);
            out.close();
            if (!tmp.renameTo(f)) tmp.delete();
        } catch (Exception e) {
            tmp.delete();
        } finally {
            b.recycle();
        }
    }

    /** Keeps the newest keep pictures (last shown or taken). */
    static void trim(File d, int keep) {
        File[] fs = d == null ? null : d.listFiles();
        if (fs == null || fs.length <= keep) return;
        Arrays.sort(fs, new Comparator<File>() {
            @Override public int compare(File x, File y) { return Long.compare(y.lastModified(), x.lastModified()); }
        });
        for (int i = keep; i < fs.length; i++) fs[i].delete();
    }

    /** Deletes every picture (pictures turned off, signed out, data cleared). */
    static void clearSoon(final Context c) {
        final File d = dir(c);
        if (!d.isDirectory()) return;
        io.execute(new Runnable() {
            @Override public void run() {
                File[] fs = d.listFiles();
                if (fs != null) for (File f : fs) f.delete();
                d.delete();
            }
        });
    }
}
