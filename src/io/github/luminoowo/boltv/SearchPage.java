package io.github.luminoowo.boltv;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.Locale;

/**
 * The search page, like the official app's: a page of its own with the search field, Items |
 * Members, the recent searches (each can be deleted, or all at once) and, while typing, the
 * site's own suggestions. Recent searches are kept on the device, per Vinted site.
 */
final class SearchPage {
    static final int MAX_RECENT = 25;

    final MainActivity a;
    final LinearLayout view, list;
    final LinearLayout field;
    final ScrollView scroll;
    final EditText q;
    final ImageView back, glass, clear;
    final TextView tabItems, tabMembers;
    final View lineItems, lineMembers, tabsDivider;
    final GradientDrawable fieldBg;
    int text, muted;
    boolean members;
    int seq;
    Runnable pending;

    SearchPage(MainActivity act) {
        a = act;
        text = a.nativeTextColor();
        muted = a.nativeMutedColor();
        view = new LinearLayout(a);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setBackgroundColor(a.nativePageColor());
        view.setVisibility(View.GONE);
        view.setClickable(true);

        // Back, field, clear
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(a.dp(4), 0, a.dp(16), 0);
        back = icon(R.drawable.ic_back, text);
        back.setContentDescription(a.getString(R.string.it_back));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hide(); }
        });
        bar.addView(back, new LinearLayout.LayoutParams(a.dp(48), a.dp(48)));
        field = new LinearLayout(a);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setPadding(a.dp(10), 0, a.dp(4), 0);
        fieldBg = new GradientDrawable();
        fieldBg.setCornerRadius(a.dp(8));
        fieldBg.setColor(a.oledBlackEnabled() ? a.nativeGapColor() : a.getColor(R.color.field));
        field.setBackground(fieldBg);
        glass = icon(R.drawable.ic_p_search, muted);
        field.addView(glass, new LinearLayout.LayoutParams(a.dp(20), a.dp(20)));
        q = new EditText(a);
        q.setHint(R.string.sr_hint);
        q.setSingleLine(true);
        q.setBackground(null);
        q.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        q.setTextColor(text);
        q.setHintTextColor(muted);
        q.setPadding(a.dp(8), 0, a.dp(4), 0);
        q.setInputType(InputType.TYPE_CLASS_TEXT);
        q.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.addView(q, new LinearLayout.LayoutParams(0, a.dp(44), 1f));
        clear = icon(R.drawable.ic_s_close, text);
        clear.setContentDescription(a.getString(R.string.sr_clear));
        clear.setPadding(a.dp(8), a.dp(8), a.dp(8), a.dp(8));
        clear.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { q.setText(""); keyboard(true); }
        });
        field.addView(clear, new LinearLayout.LayoutParams(a.dp(40), a.dp(40)));
        bar.addView(field, new LinearLayout.LayoutParams(0, a.dp(44), 1f));
        view.addView(bar, new LinearLayout.LayoutParams(-1, a.dp(56)));

        // Items | Members
        LinearLayout tabs = new LinearLayout(a);
        LinearLayout ti = tabCell(), tm = tabCell();
        tabItems = (TextView) ti.getChildAt(0);
        lineItems = ti.getChildAt(1);
        tabMembers = (TextView) tm.getChildAt(0);
        lineMembers = tm.getChildAt(1);
        tabItems.setText(R.string.sr_items);
        tabMembers.setText(R.string.sr_members);
        ti.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { members = false; render(); }
        });
        tm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { members = true; render(); }
        });
        tabs.addView(ti, new LinearLayout.LayoutParams(0, a.dp(48), 1f));
        tabs.addView(tm, new LinearLayout.LayoutParams(0, a.dp(48), 1f));
        view.addView(tabs, new LinearLayout.LayoutParams(-1, a.dp(48)));
        tabsDivider = line();
        view.addView(tabsDivider, new LinearLayout.LayoutParams(-1, 1));

        scroll = new ScrollView(a);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        view.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        q.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence c, int x, int y, int z) { }
            @Override public void afterTextChanged(Editable e) { render(); }
        });
        q.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int id, KeyEvent ev) {
                submit(q.getText().toString(), null);
                return true;
            }
        });
    }

    View view() { return view; }

    boolean visible() { return view.getVisibility() == View.VISIBLE; }

    void applyTheme() {
        text = a.nativeTextColor();
        muted = a.nativeMutedColor();
        view.setBackgroundColor(a.nativePageColor());
        fieldBg.setColor(a.oledBlackEnabled() ? a.nativeGapColor() : a.getColor(R.color.field));
        back.setImageTintList(ColorStateList.valueOf(text));
        glass.setImageTintList(ColorStateList.valueOf(muted));
        clear.setImageTintList(ColorStateList.valueOf(text));
        q.setTextColor(text);
        q.setHintTextColor(muted);
        tabsDivider.setBackgroundColor(a.nativeDividerColor());
        if (visible()) render();
    }

    /** Opens the page with text in the field (the current search, or empty). */
    void show(String start, boolean memberSearch) {
        members = memberSearch;
        q.setText(start == null ? "" : start);
        q.setSelection(q.getText().length());
        view.setVisibility(View.VISIBLE);
        view.bringToFront();
        a.updateChrome();
        render();
        q.requestFocus();
        q.postDelayed(new Runnable() { @Override public void run() { keyboard(true); } }, 120);
    }

    void hide() {
        if (!visible()) return;
        keyboard(false);
        view.setVisibility(View.GONE);
        if (pending != null) a.ui.removeCallbacks(pending);
        seq++;
        a.updateChrome();
    }

    void keyboard(boolean on) {
        InputMethodManager im = (InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (on) im.showSoftInput(q, 0);
        else im.hideSoftInputFromWindow(q.getWindowToken(), 0);
    }

    // ---------- Contents ----------

    void render() {
        tabItems.setTextColor(members ? muted : text);
        tabMembers.setTextColor(members ? text : muted);
        lineItems.setBackgroundColor(members ? 0 : a.accent);
        lineMembers.setBackgroundColor(members ? a.accent : 0);
        String t = q.getText().toString().trim();
        clear.setVisibility(t.length() > 0 ? View.VISIBLE : View.GONE);
        if (pending != null) a.ui.removeCallbacks(pending);
        seq++;
        list.removeAllViews();
        if (t.length() == 0) { recent(); return; }
        if (members) {
            row(a.getString(R.string.sr_members) + ": " + t, null, 0, null, new Runnable() {
                @Override public void run() { submit(q.getText().toString(), null); }
            });
            return;
        }
        // keep what's there until the suggestions come
        final String text = t;
        final int my = seq;
        pending = new Runnable() { @Override public void run() { suggest(text, my); } };
        a.ui.postDelayed(pending, 200);
    }

    void recent() {
        final JSONArray h = history();
        int shown = 0;
        for (int i = 0; i < h.length(); i++) {
            final JSONObject e = h.optJSONObject(i);
            if (e == null || e.optBoolean("m") != members) continue;
            if (shown++ == 0) header();
            final int at = i;
            row(e.optString("t"), e.optBoolean("m") ? a.getString(R.string.sr_member) : e.optString("s", a.getString(R.string.sr_no_filters)),
                    R.drawable.ic_s_close, new Runnable() {
                        @Override public void run() { h.remove(at); save(h); render(); }
                    }, new Runnable() {
                        @Override public void run() { submit(e.optString("t"), e.optString("u", null)); }
                    });
        }
        if (shown == 0) {
            TextView none = label(a.getString(R.string.sr_none), 14, muted);
            none.setPadding(a.dp(16), a.dp(24), a.dp(16), a.dp(24));
            none.setGravity(Gravity.CENTER);
            Ui.apply(none);
            list.addView(none, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    void header() {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(a.dp(16), a.dp(8), a.dp(4), 0);
        TextView t = label(a.getString(R.string.sr_recent), 14, muted);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView all = label(a.getString(R.string.sr_clear_all), 14, a.accent);
        all.setPadding(a.dp(12), a.dp(12), a.dp(12), a.dp(12));
        all.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new AlertDialog.Builder(a).setMessage(R.string.sr_clear_q)
                        .setPositiveButton(R.string.sr_delete, new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                JSONArray h = history(), keep = new JSONArray();
                                for (int i = 0; i < h.length(); i++) {
                                    JSONObject e = h.optJSONObject(i);
                                    if (e != null && e.optBoolean("m") != members) keep.put(e);
                                }
                                save(keep);
                                render();
                            }
                        })
                        .setNegativeButton(android.R.string.cancel, null).show();
            }
        });
        r.addView(all);
        Ui.apply(r);
        list.addView(r, new LinearLayout.LayoutParams(-1, -2));
    }

    /** The site's own suggestions request (the one its search field makes while typing). */
    void suggest(final String t, final int my) {
        final android.webkit.WebView w = a.anyVintedWeb();
        if (w == null) return;
        final WebFetch f = WebFetch.on(w, Notifier.headers(a.getApplicationContext(), a.market));
        final String url;
        try {
            url = "https://api.vinted." + a.market + "/search-bar/v2/suggestions?search_text=" + URLEncoder.encode(t, "UTF-8");
        } catch (Exception e) { return; }
        new Thread(new Runnable() {
            @Override public void run() {
                final String body = f.get(url);
                a.ui.post(new Runnable() {
                    @Override public void run() {
                        if (my != seq || !visible()) return;
                        list.removeAllViews();
                        JSONArray res = null;
                        try { res = new JSONObject(body).optJSONArray("results"); } catch (Exception ignored) { }
                        for (int i = 0; res != null && i < res.length(); i++) {
                            JSONObject r = res.optJSONObject(i);
                            final String s = r == null ? "" : r.optString("title");
                            if (s.length() == 0 || s.equalsIgnoreCase(t)) continue;
                            row(s, null, R.drawable.ic_s_fill_arrow, new Runnable() {
                                @Override public void run() { q.setText(s + " "); q.setSelection(q.getText().length()); }
                            }, new Runnable() { @Override public void run() { submit(s, null); } });
                        }
                    }
                });
            }
        }).start();
    }

    // ---------- Search ----------

    void submit(String t, String url) {
        t = t == null ? "" : t.trim();
        if (t.length() == 0) {
            // Search with nothing typed: all items, to filter by brand, size, … (not kept as a recent search)
            if (members || url != null) return;
            String sizes = defaultSizes();
            hide();
            a.searchFor(a.base() + "/catalog" + (sizes.length() > 0 ? "?" + sizes.substring(1) : ""));
            return;
        }
        String u = url;
        if (u == null) {
            try {
                u = a.base() + (members ? "/member/general/search?search_text=" : "/catalog?search_text=") + URLEncoder.encode(t, "UTF-8");
            } catch (Exception e) { return; }
            if (!members) u += defaultSizes();
        }
        remember(t, members, u);
        hide();
        a.searchFor(u);
    }

    /**
     * The "Default sizes" mod: "&size_ids[]=..." for a new search, so the site's own size filter
     * shows them picked. Only new searches get them: what the user changes there stays.
     */
    String defaultSizes() {
        Mods.Mod m = Mods.builtIn(a, "search-sizes");
        if (m == null || !Mods.enabled(a.prefs, m)) return "";
        JSONObject v = Mods.values(a.prefs, m), ids = m.json.optJSONObject("size_ids");
        StringBuilder sb = new StringBuilder();
        java.util.Iterator<String> groups = ids == null ? null : ids.keys();
        while (groups != null && groups.hasNext()) {
            String g = groups.next();
            JSONArray sel = v.optJSONArray(g);
            JSONObject map = ids.optJSONObject(g);
            for (int i = 0; sel != null && map != null && i < sel.length(); i++) {
                int id = map.optInt(sel.optString(i), 0);
                if (id > 0) sb.append("&size_ids%5B%5D=").append(id);
            }
        }
        return sb.toString();
    }

    JSONArray history() {
        try { return new JSONArray(a.prefs.getString("search_history_" + a.market, "[]")); } catch (Exception e) { return new JSONArray(); }
    }

    void save(JSONArray h) {
        a.prefs.edit().putString("search_history_" + a.market, h.toString()).apply();
    }

    /** Puts a search on top of the recent list (one entry per text). */
    void remember(String t, boolean m, String url) {
        JSONArray h = history(), out = new JSONArray();
        JSONObject e = new JSONObject();
        try {
            e.put("t", t);
            e.put("m", m);
            e.put("u", url);
            e.put("s", filters(url));
        } catch (Exception ignored) { }
        out.put(e);
        for (int i = 0; i < h.length() && out.length() < MAX_RECENT; i++) {
            JSONObject x = h.optJSONObject(i);
            if (x == null || (x.optBoolean("m") == m && x.optString("t").equalsIgnoreCase(t))) continue;
            out.put(x);
        }
        save(out);
    }

    /** A results page changed (filters picked there): the recent entry for its text keeps them. */
    void resultsShown(String url) {
        Uri u = Uri.parse(url);
        if (!"/catalog".equals(u.getPath())) return;
        String t = u.getQueryParameter("search_text");
        if (t == null || t.trim().length() == 0) return;
        JSONArray h = history();
        for (int i = 0; i < h.length(); i++) {
            JSONObject x = h.optJSONObject(i);
            if (x == null || x.optBoolean("m") || !x.optString("t").equalsIgnoreCase(t.trim())) continue;
            try {
                x.put("u", url.replaceAll("[&?]search_id=\\d+", ""));
                x.put("s", filters(url));
            } catch (Exception ignored) { }
            save(h);
            return;
        }
    }

    String filters(String url) {
        Uri u = Uri.parse(url);
        java.util.Set<String> seen = new java.util.HashSet<String>();
        for (String k : u.getQueryParameterNames()) {
            String n = k.replace("[]", "").toLowerCase(Locale.ROOT);
            if (n.equals("search_text") || n.equals("search_id") || n.equals("page") || n.equals("time") || n.equals("currency") || n.equals("search_by_image_uuid")) continue;
            seen.add(n);
        }
        return seen.isEmpty() ? a.getString(R.string.sr_no_filters)
                : a.getResources().getQuantityString(R.plurals.sr_filters, seen.size(), seen.size());
    }

    // ---------- Views ----------

    void row(String title, String sub, int actionIcon, final Runnable action, final Runnable tap) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(a.dp(16), 0, a.dp(4), 0);
        r.setMinimumHeight(a.dp(sub == null ? 55 : 66));
        TypedValue ripple = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        r.setBackgroundResource(ripple.resourceId);
        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = label(title, 16, text);
        texts.addView(t);
        if (sub != null) texts.addView(label(sub, 14, muted));
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        if (actionIcon != 0) {
            ImageView i = icon(actionIcon, muted);
            i.setPadding(a.dp(12), a.dp(12), a.dp(12), a.dp(12));
            i.setContentDescription(a.getString(actionIcon == R.drawable.ic_s_close ? R.string.sr_delete : R.string.sr_fill));
            i.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { action.run(); }
            });
            r.addView(i, new LinearLayout.LayoutParams(a.dp(48), a.dp(48)));
        }
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { tap.run(); }
        });
        Ui.apply(r);
        list.addView(r, new LinearLayout.LayoutParams(-1, -2));
        list.addView(line(), new LinearLayout.LayoutParams(-1, 1));
    }

    LinearLayout tabCell() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        TypedValue ripple = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        c.setBackgroundResource(ripple.resourceId);
        TextView t = label("", 15, text);
        t.setGravity(Gravity.CENTER);
        c.addView(t, new LinearLayout.LayoutParams(-1, 0, 1f));
        c.addView(new View(a), new LinearLayout.LayoutParams(-1, a.dp(2)));
        return c;
    }

    View line() {
        View v = new View(a);
        v.setBackgroundColor(a.nativeDividerColor());
        return v;
    }

    ImageView icon(int res, int tint) {
        ImageView i = new ImageView(a);
        i.setImageResource(res);
        i.setImageTintList(ColorStateList.valueOf(tint));
        i.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        return i;
    }

    TextView label(String s, int sp, int color) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setTypeface(Typeface.DEFAULT);
        return t;
    }
}
