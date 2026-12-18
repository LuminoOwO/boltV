// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.webkit.ValueCallback;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;

/**
 * The Browse tab: category tiles, then category lists, like the official app. The category tree
 * comes from the site itself: every page embeds it in its Next.js data; the app reads it once a day
 * (evaluateJavascript, no JS bridge) and keeps it in a file per market.
 */
final class BrowsePanel implements Panel {

    /**
     * Returns the site's category tree as a JSON array string, or "" (runs in the page). Decodes the
     * inline self.__next_f.push([1,"..."]) scripts (Next.js empties __next_f itself after hydration).
     */
    static final String JS_TREE = "(function(){var s='';var ss=document.scripts;for(var i=0;i<ss.length;i++){var t=ss[i].text;var k=t.i"
            + "ndexOf('self.__next_f.push([1,\"');if(k<0)continue;var e=t.lastIndexOf('\"])');if(e<k)continue;try{s"
            + "+=JSON.parse(t.slice(k+22,e+1))}catch(x){}}var k=s.indexOf('\"tree\":[{\"id\":');if(k<0)return '';va"
            + "r j=k+7,d=0,q=false,es=false;for(var p=j;p<s.length;p++){var c=s[p];if(q){if(es)es=false;else if(c=="
            + "'\\\\')es=true;else if(c=='\"')q=false;continue}if(c=='\"')q=true;else if(c=='['||c=='{')d++;else if"
            + "(c==']'||c=='}'){d--;if(d==0)return s.slice(j,p+1)}}return ''})()";
    static final long MAX_AGE_MS = 24 * 60 * 60 * 1000L;

    final MainActivity a;
    final ScrollView view;
    final LinearLayout col;
    int text, muted;
    JSONArray tree;
    String treeMarket;
    /** Path of open categories; empty = the tile grid. */
    final ArrayList<JSONObject> stack = new ArrayList<JSONObject>();

    BrowsePanel(MainActivity act) {
        a = act;
        text = a.nativeTextColor();
        muted = a.nativeMutedColor();
        view = new ScrollView(a);
        view.setBackgroundColor(a.nativePageColor());
        view.setVisibility(View.GONE);
        col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        view.addView(col);
    }

    File file(String market) {
        return new File(a.getFilesDir(), "catalog_" + market.replace('.', '_') + ".json");
    }

    /** Called after a Vinted page finished loading: refreshes the cached tree when it is missing or old. */
    void maybeCapture(android.webkit.WebView web) {
        final String m = a.market;
        File f = file(m);
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < MAX_AGE_MS) return;
        web.evaluateJavascript(JS_TREE, new ValueCallback<String>() {
            @Override public void onReceiveValue(String res) {
                try {
                    Object v = new JSONTokener(res).nextValue();
                    if (!(v instanceof String) || ((String) v).length() < 2) return;
                    JSONArray t = new JSONArray((String) v);
                    if (t.length() == 0) return;
                    FileOutputStream out = new FileOutputStream(file(m));
                    out.write(((String) v).getBytes("UTF-8"));
                    out.close();
                    if (m.equals(a.market)) { tree = t; treeMarket = m; if (visible()) render(); }
                } catch (Exception ignored) { }
            }
        });
    }

    boolean load() {
        if (tree != null && a.market.equals(treeMarket)) return true;
        try {
            File f = file(a.market);
            if (!f.exists()) return false;
            byte[] b = new byte[(int) f.length()];
            FileInputStream in = new FileInputStream(f);
            int off = 0, n;
            while (off < b.length && (n = in.read(b, off, b.length - off)) > 0) off += n;
            in.close();
            tree = new JSONArray(new String(b, "UTF-8"));
            treeMarket = a.market;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override public View view() { return view; }

    @Override public boolean visible() { return view.getVisibility() == View.VISIBLE; }

    void applyTheme() {
        text = a.nativeTextColor();
        muted = a.nativeMutedColor();
        view.setBackgroundColor(a.nativePageColor());
        if (visible() && tree != null) render();
    }

    /** Shows the tile grid; false (and nothing shown) when the tree is not known yet. */
    @Override public void show() {
        stack.clear();
        if (!load()) {
            a.openFromPanel("/catalog");
            return;
        }
        render();
        view.setVisibility(View.VISIBLE);
    }

    @Override public void hide() { view.setVisibility(View.GONE); }

    @Override public boolean back() {
        if (stack.isEmpty()) return false;
        stack.remove(stack.size() - 1);
        render();
        return true;
    }

    void render() {
        col.removeAllViews();
        view.scrollTo(0, 0);
        col.addView(searchField());
        if (stack.isEmpty()) {
            renderTiles();
            return;
        }
        JSONObject cur = stack.get(stack.size() - 1);
        TextView title = label(cur.optString("title"), 18, text);
        Ui.font(title, Ui.MEDIUM);
        title.setPadding(a.dp(16), a.dp(8), a.dp(16), a.dp(8));
        col.addView(title);
        col.addView(row(a.getString(R.string.b_all, cur.optString("title")), cur, true));
        JSONArray kids = cur.optJSONArray("catalogs");
        for (int i = 0; kids != null && i < kids.length(); i++) {
            line();
            col.addView(row(kids.optJSONObject(i).optString("title"), kids.optJSONObject(i), false));
        }
        View end = new View(a);
        col.addView(end, new LinearLayout.LayoutParams(-1, a.dp(24)));
        Ui.apply(col);
    }

    View searchField() {
        LinearLayout box = new LinearLayout(a);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(a.dp(12), 0, a.dp(12), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(a.dp(8));
        bg.setColor(a.nativeGapColor());
        box.setBackground(bg);
        ImageView i = new ImageView(a);
        i.setImageResource(R.drawable.ic_p_search);
        i.setImageTintList(ColorStateList.valueOf(muted));
        box.addView(i, new LinearLayout.LayoutParams(a.dp(20), a.dp(20)));
        TextView t = label(a.getString(R.string.b_search), 16, muted);
        t.setPadding(a.dp(10), 0, 0, 0);
        box.addView(t);
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.openSearch(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, a.dp(44));
        lp.setMargins(a.dp(16), a.dp(12), a.dp(16), a.dp(12));
        box.setLayoutParams(lp);
        return box;
    }

    void renderTiles() {
        LinearLayout pair = null;
        for (int i = 0; i < tree.length(); i++) {
            final JSONObject c = tree.optJSONObject(i);
            if (c == null) continue;
            if (pair == null) {
                pair = new LinearLayout(a);
                pair.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, a.dp(104));
                pl.setMargins(a.dp(12), 0, a.dp(12), a.dp(8));
                col.addView(pair, pl);
            }
            TextView tile = label(c.optString("title"), 16, text);
            Ui.font(tile, Ui.MEDIUM);
            tile.setSingleLine(false);
            tile.setMaxLines(2);
            tile.setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(a.dp(8));
            bg.setColor(a.nativeGapColor());
            tile.setBackground(bg);
            tile.setForeground(ripple());
            tile.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { open(c); }
            });
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -1, 1f);
            tl.setMargins(a.dp(4), 0, a.dp(4), 0);
            pair.addView(tile, tl);
            if (pair.getChildCount() == 2) pair = null;
        }
        if (pair != null) pair.addView(new View(a), new LinearLayout.LayoutParams(0, -1, 1f));
    }

    void open(JSONObject c) {
        JSONArray kids = c.optJSONArray("catalogs");
        if (kids == null || kids.length() == 0) {
            a.openFromPanel(c.optString("url"));
            return;
        }
        stack.add(c);
        render();
    }

    View row(String s, final JSONObject c, final boolean all) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(a.dp(16), 0, a.dp(12), 0);
        r.setBackground(ripple());
        TextView t = label(s, 16, all ? a.accent : text);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        JSONArray kids = c.optJSONArray("catalogs");
        if (!all && kids != null && kids.length() > 0) {
            ImageView chev = new ImageView(a);
            chev.setImageResource(R.drawable.ic_p_chevron);
            chev.setImageTintList(ColorStateList.valueOf(muted));
            r.addView(chev, new LinearLayout.LayoutParams(a.dp(24), a.dp(24)));
        }
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (all) a.openFromPanel(c.optString("url"));
                else open(c);
            }
        });
        r.setLayoutParams(new LinearLayout.LayoutParams(-1, a.dp(52)));
        return r;
    }

    void line() {
        View l = new View(a);
        l.setBackgroundColor(a.nativeDividerColor());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
        lp.leftMargin = a.dp(16);
        col.addView(l, lp);
    }

    android.graphics.drawable.Drawable ripple() {
        TypedValue v = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, v, true);
        return a.getDrawable(v.resourceId);
    }

    TextView label(String s, int sp, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setSingleLine(true);
        return t;
    }
}
