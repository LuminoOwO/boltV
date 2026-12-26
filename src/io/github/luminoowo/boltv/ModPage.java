// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;

/**
 * The settings page of a mod, drawn natively from the settings its mod.json declares
 * (docs/MODS.md): switches, choices, multiple choice grids and lists of entries (e.g. brands, found
 * with the site's own brand search), each with fields of their own.
 */
final class ModPage {
    final SettingsPanel s;
    final MainActivity a;
    final Mods.Mod m;
    JSONObject values;

    ModPage(SettingsPanel s, Mods.Mod m) {
        this.s = s;
        this.a = s.a;
        this.m = m;
    }

    void open() {
        values = Mods.values(a.prefs, m);
        s.go(m.name, new Runnable() { @Override public void run() { main(); } });
    }

    void save() {
        Mods.save(a.prefs, m, values);
        s.modsChanged = true;
        if (FavStore.MOD.equals(m.id)) FavJob.schedule(a);
    }

    void main() {
        LinearLayout col = s.subCol;
        if (m.description.length() > 0) s.info(col, m.description);
        final SharedPreferences p = a.prefs;
        final Ui.Toggle sw = s.newToggle();
        View r = s.switchRow(col, a.getString(R.string.mod_use), null, sw, Mods.enabled(p, m));
        r.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                s.setMod(m, !sw.isChecked(), new Runnable() { @Override public void run() { s.rerender(); } });
            }
        });
        boolean on = Mods.enabled(p, m);
        int before = col.getChildCount();
        if (m.settings != null) fields(col, m.settings, values);
        if (!on) for (int i = before; i < col.getChildCount(); i++) col.getChildAt(i).setAlpha(0.4f);
        if (!m.builtIn) {
            s.section(col, "", false);
            s.nav(col, a.getString(R.string.mi_remove), null, new Runnable() {
                @Override public void run() {
                    new android.app.AlertDialog.Builder(a)
                            .setMessage(a.getString(R.string.mi_remove_q, m.name))
                            .setPositiveButton(R.string.mi_remove, new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                    ModImport.remove(a, m.id.substring("user-".length()));
                                    p.edit().remove("mod_" + m.id).remove("mod_ok_" + m.id).remove("modset_" + m.id).apply();
                                    s.modsChanged = true;
                                    android.widget.Toast.makeText(a, a.getString(R.string.mi_removed, m.name), android.widget.Toast.LENGTH_SHORT).show();
                                    s.back();
                                }
                            })
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                }
            });
        }
    }

    /** Rows for fields; their values live in target (the mod's values or a list entry). */
    void fields(LinearLayout col, JSONArray fields, final JSONObject target) {
        for (int i = 0; fields != null && i < fields.length(); i++) {
            final JSONObject f = fields.optJSONObject(i);
            if (f == null) continue;
            final String type = f.optString("type"), key = f.optString("key"), title = f.optString("title");
            if (type.equals("section")) {
                s.section(col, title, false);
            } else if (type.equals("page")) {
                // a page of its own for a group of fields; "state" names a switch whose On/Off the row shows
                String state = f.optString("state", "");
                boolean on = target.optBoolean(state, false);
                s.nav(col, title, state.length() > 0 ? a.getString(on ? R.string.on : R.string.off) : f.optString("sub", null),
                        new Runnable() { @Override public void run() { subPage(f, target); } });
            } else if (type.equals("info")) {
                s.info(col, f.optString("text"));
            } else if (type.equals("switch")) {
                final Ui.Toggle sw = s.newToggle();
                View r = s.switchRow(col, title, f.optString("sub", null), sw, target.optBoolean(key, f.optBoolean("default")));
                r.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        boolean on = !sw.isChecked();
                        put(target, key, on);
                        sw.setChecked(on);
                        save();
                    }
                });
            } else if (type.equals("choice")) {
                s.nav(col, title, optionTitle(f, target.optString(key, f.optString("default"))), new Runnable() {
                    @Override public void run() { choicePage(f, target); }
                });
            } else if (type.equals("multi")) {
                s.nav(col, title, summary(f, target.optJSONArray(key)), new Runnable() {
                    @Override public void run() { multiPage(f, target); }
                });
            } else if (type.equals("words")) {
                JSONArray w = target.optJSONArray(key);
                s.nav(col, title, w == null || w.length() == 0 ? a.getString(R.string.mod_none) : join(w),
                        new Runnable() { @Override public void run() { wordsPage(f, target); } });
            } else if (type.equals("fav-usage")) {
                // the fav-offline mod: what is saved, and a way to delete it
                final FavStore fs = FavStore.get(a);
                int[] n = fs.counts();
                String used = android.text.format.Formatter.formatShortFileSize(a, fs.bytes());
                String of = android.text.format.Formatter.formatShortFileSize(a, fs.limit());
                s.nav(col, title, a.getString(R.string.fav_usage, n[0], n[1], used, of), null);
                if (n[0] > 0) s.nav(col, a.getString(R.string.fav_delete), null, new Runnable() {
                    @Override public void run() {
                        new android.app.AlertDialog.Builder(a)
                                .setMessage(R.string.fav_delete_q)
                                .setPositiveButton(R.string.fav_delete, new android.content.DialogInterface.OnClickListener() {
                                    @Override public void onClick(android.content.DialogInterface d, int w) {
                                        new Thread(new Runnable() {
                                            @Override public void run() {
                                                fs.clear();
                                                a.runOnUiThread(new Runnable() { @Override public void run() { s.rerender(); } });
                                            }
                                        }).start();
                                    }
                                })
                                .setNegativeButton(android.R.string.cancel, null)
                                .show();
                    }
                });
            } else if (type.equals("push-access")) {
                // the official-push mod: whether Android lets boltV see the official app's notifications
                boolean ok = OfficialPush.allowed(a);
                if (!OfficialPush.installed(a)) s.info(col, a.getString(R.string.op_not_installed));
                s.nav(col, title, a.getString(ok ? R.string.op_allowed : R.string.op_not_allowed), new Runnable() {
                    @Override public void run() { if (OfficialPush.on(a)) OfficialPush.openAccess(a); }
                });
            } else if (type.equals("folder")) {
                String uri = target.optString(key, "");
                s.nav(col, title, uri.length() == 0 ? f.optString("default_title", a.getString(R.string.mod_folder_default)) : PhotoSave.folderName(uri),
                        new Runnable() { @Override public void run() { folderPage(f, target); } });
            } else if (type.equals("list")) {
                JSONArray list = target.optJSONArray(key);
                int n = list == null ? 0 : list.length();
                s.nav(col, title, n == 0 ? a.getString(R.string.mod_none) : a.getResources().getQuantityString(R.plurals.mod_entries, n, n),
                        new Runnable() { @Override public void run() { listPage(f, target); } });
            }
        }
    }

    /** A "page" entry: its fields on a page of their own; their values live beside the others. */
    void subPage(final JSONObject f, final JSONObject target) {
        s.go(f.optString("title"), new Runnable() {
            @Override public void run() {
                if (f.has("info")) s.info(s.subCol, f.optString("info"));
                fields(s.subCol, f.optJSONArray("fields"), target);
            }
        });
    }

    static void put(JSONObject o, String k, Object v) {
        try { o.put(k, v); } catch (Exception ignored) { }
    }

    // ---------- Choice ----------

    static String optionTitle(JSONObject f, String value) {
        JSONArray opts = f.optJSONArray("options");
        for (int i = 0; opts != null && i < opts.length(); i++) {
            JSONObject o = opts.optJSONObject(i);
            if (o != null && o.optString("value").equals(value)) return o.optString("title");
        }
        JSONObject cu = f.optJSONObject("custom");
        return cu != null ? value + " " + cu.optString("unit") : value;
    }

    static boolean isOption(JSONObject f, String value) {
        JSONArray opts = f.optJSONArray("options");
        for (int i = 0; opts != null && i < opts.length(); i++) {
            JSONObject o = opts.optJSONObject(i);
            if (o != null && o.optString("value").equals(value)) return true;
        }
        return false;
    }

    void choicePage(final JSONObject f, final JSONObject target) {
        s.go(f.optString("title"), new Runnable() {
            @Override public void run() {
                if (f.has("info")) s.info(s.subCol, f.optString("info"));
                JSONArray opts = f.optJSONArray("options");
                String cur = target.optString(f.optString("key"), f.optString("default"));
                for (int i = 0; opts != null && i < opts.length(); i++) {
                    final JSONObject o = opts.optJSONObject(i);
                    if (o == null) continue;
                    s.radio(s.subCol, o.optString("title"), o.optString("sub", null), 0, o.optString("value").equals(cur), new Runnable() {
                        @Override public void run() {
                            put(target, f.optString("key"), o.optString("value"));
                            save();
                            s.back();
                        }
                    });
                }
                // "custom": {"unit": "MB", "min": 50, "max": 50000}: any whole number in that range too
                final JSONObject cu = f.optJSONObject("custom");
                if (cu != null) {
                    final boolean mine = !isOption(f, cur);
                    int n = 0;
                    try { n = Integer.parseInt(cur); } catch (NumberFormatException ignored) { }
                    final int now = n;
                    s.radio(s.subCol, mine ? optionTitle(f, cur) : a.getString(R.string.s_custom),
                            mine ? a.getString(R.string.s_custom) : null, 0, mine, new Runnable() {
                        @Override public void run() {
                            s.askNumber(f.optString("title"), cu.optString("unit"), now, cu.optInt("min", 1), cu.optInt("max", 100000), new SettingsPanel.IntPick() {
                                @Override public void pick(int v) {
                                    put(target, f.optString("key"), String.valueOf(v));
                                    save();
                                    s.back();
                                }
                            });
                        }
                    });
                }
            }
        });
    }

    // ---------- Folder (picked with the system's folder picker) ----------

    void folderPage(final JSONObject f, final JSONObject target) {
        s.go(f.optString("title"), new Runnable() {
            @Override public void run() {
                final String key = f.optString("key");
                String cur = target.optString(key, "");
                if (f.has("info")) s.info(s.subCol, f.optString("info"));
                s.radio(s.subCol, f.optString("default_title", a.getString(R.string.mod_folder_default)), null, 0, cur.length() == 0, new Runnable() {
                    @Override public void run() {
                        put(target, key, "");
                        save();
                        s.back();
                    }
                });
                if (cur.length() > 0) s.radio(s.subCol, PhotoSave.folderName(cur), null, 0, true, new Runnable() {
                    @Override public void run() { s.back(); }
                });
                s.nav(s.subCol, a.getString(R.string.mod_folder_pick), null, new Runnable() {
                    @Override public void run() {
                        a.pickFolder(new MainActivity.Picked() {
                            @Override public void picked(android.net.Uri u) {
                                put(target, key, u.toString());
                                save();
                                s.back();
                            }
                        });
                    }
                });
            }
        });
    }

    // ---------- Multiple choice (a grid of chips) ----------

    /** "40–42, 44.5": selected options in their order, runs of neighbours joined. */
    String summary(JSONObject f, JSONArray sel) {
        JSONArray opts = f.optJSONArray("options");
        if (opts == null || sel == null || sel.length() == 0) return a.getString(R.string.mod_none_selected);
        java.util.Set<String> on = new java.util.HashSet<String>();
        for (int i = 0; i < sel.length(); i++) on.add(sel.optString(i));
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < opts.length()) {
            if (!on.contains(opts.optString(i))) { i++; continue; }
            int j = i;
            while (j + 1 < opts.length() && on.contains(opts.optString(j + 1))) j++;
            if (sb.length() > 0) sb.append(", ");
            sb.append(opts.optString(i));
            if (j > i) sb.append(j == i + 1 ? ", " : "–").append(opts.optString(j));
            i = j + 1;
        }
        return sb.toString();
    }

    void multiPage(final JSONObject f, final JSONObject target) {
        s.go(f.optString("title"), new Runnable() {
            @Override public void run() {
                final String key = f.optString("key");
                if (f.has("info")) s.info(s.subCol, f.optString("info"));
                JSONArray opts = f.optJSONArray("options");
                JSONArray sel = target.optJSONArray(key);
                final java.util.LinkedHashSet<String> on = new java.util.LinkedHashSet<String>();
                for (int i = 0; sel != null && i < sel.length(); i++) on.add(sel.optString(i));
                int cols = Math.max(1, f.optInt("columns", 4));
                LinearLayout grid = s.column();
                grid.setPadding(a.dp(12), a.dp(8), a.dp(12), a.dp(8));
                LinearLayout row = null;
                for (int i = 0; opts != null && i < opts.length(); i++) {
                    if (i % cols == 0) {
                        row = new LinearLayout(a);
                        grid.addView(row, new LinearLayout.LayoutParams(-1, -2));
                    }
                    final String o = opts.optString(i);
                    final TextView chip = new TextView(a);
                    chip.setText(o);
                    chip.setGravity(Gravity.CENTER);
                    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                    style(chip, on.contains(o));
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            if (!on.remove(o)) on.add(o);
                            style(chip, on.contains(o));
                            put(target, key, ordered(f, on));
                            save();
                        }
                    });
                    LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, a.dp(44), 1f);
                    cl.setMargins(a.dp(4), a.dp(4), a.dp(4), a.dp(4));
                    row.addView(chip, cl);
                }
                // keep the last row's chips the same width as the others
                while (row != null && row.getChildCount() < cols) row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
                s.subCol.addView(grid);
                s.nav(s.subCol, a.getString(R.string.mod_clear_selection), null, new Runnable() {
                    @Override public void run() {
                        put(target, key, new JSONArray());
                        save();
                        s.rerender();
                    }
                });
            }
        });
    }

    static JSONArray ordered(JSONObject f, java.util.Set<String> on) {
        JSONArray out = new JSONArray();
        JSONArray opts = f.optJSONArray("options");
        for (int i = 0; opts != null && i < opts.length(); i++) if (on.contains(opts.optString(i))) out.put(opts.optString(i));
        return out;
    }

    void style(TextView chip, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(a.dp(8));
        if (on) {
            g.setColor(a.accent);
            chip.setTextColor(0xFFFFFFFF);
        } else {
            g.setStroke(a.dp(1), a.col(R.color.divider));
            chip.setTextColor(s.text);
        }
        chip.setBackground(g);
    }

    // ---------- Words (a list of typed texts, e.g. keywords) ----------

    static String join(JSONArray w) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < w.length(); i++) { if (i > 0) sb.append(", "); sb.append(w.optString(i)); }
        return sb.length() > 60 ? sb.substring(0, 58) + "…" : sb.toString();
    }

    void wordsPage(final JSONObject f, final JSONObject target) {
        s.go(f.optString("title"), new Runnable() {
            @Override public void run() {
                final String key = f.optString("key");
                if (f.has("info")) s.info(s.subCol, f.optString("info"));
                final JSONArray list = target.optJSONArray(key) != null ? target.optJSONArray(key) : new JSONArray();
                put(target, key, list);
                final EditText q = new EditText(a);
                q.setHint(f.optString("add", a.getString(R.string.mod_add)));
                q.setSingleLine(true);
                q.setInputType(InputType.TYPE_CLASS_TEXT);
                q.setImeOptions(EditorInfo.IME_ACTION_DONE);
                q.setTextColor(s.text);
                q.setHintTextColor(s.muted);
                q.setBackgroundTintList(android.content.res.ColorStateList.valueOf(a.accent));
                LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(-1, -2);
                ql.setMargins(a.dp(16), a.dp(12), a.dp(16), a.dp(4));
                s.subCol.addView(q, ql);
                q.setOnEditorActionListener(new android.widget.TextView.OnEditorActionListener() {
                    @Override public boolean onEditorAction(android.widget.TextView v, int id, android.view.KeyEvent ev) {
                        String w = q.getText().toString().trim();
                        if (w.length() == 0) return true;
                        for (int i = 0; i < list.length(); i++) if (list.optString(i).equalsIgnoreCase(w)) { q.setText(""); return true; }
                        list.put(w);
                        save();
                        s.rerender();
                        return true;
                    }
                });
                for (int i = 0; i < list.length(); i++) {
                    final int at = i;
                    s.nav(s.subCol, list.optString(i), a.getString(R.string.mod_tap_remove), new Runnable() {
                        @Override public void run() { list.remove(at); save(); s.rerender(); }
                    });
                }
            }
        });
    }

    // ---------- Lists (e.g. one entry per brand) ----------

    void listPage(final JSONObject f, final JSONObject target) {
        s.go(f.optString("title"), new Runnable() {
            @Override public void run() {
                final String key = f.optString("key");
                if (f.has("info")) s.info(s.subCol, f.optString("info"));
                final JSONArray list = target.optJSONArray(key) != null ? target.optJSONArray(key) : new JSONArray();
                put(target, key, list);
                for (int i = 0; i < list.length(); i++) {
                    final JSONObject e = list.optJSONObject(i);
                    if (e == null) continue;
                    s.nav(s.subCol, e.optString("title"), entrySummary(f, e), new Runnable() {
                        @Override public void run() { entryPage(f, list, e); }
                    });
                }
                s.nav(s.subCol, f.optString("add", a.getString(R.string.mod_add)), null, new Runnable() {
                    @Override public void run() { searchPage(f, list); }
                });
            }
        });
    }

    String entrySummary(JSONObject f, JSONObject e) {
        JSONArray fs = f.optJSONArray("fields");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; fs != null && i < fs.length(); i++) {
            JSONObject x = fs.optJSONObject(i);
            if (x == null || !x.optString("type").equals("multi")) continue;
            JSONArray sel = e.optJSONArray(x.optString("key"));
            if (sel == null || sel.length() == 0) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(x.optString("short", x.optString("title"))).append(": ").append(summary(x, sel));
        }
        return sb.length() > 0 ? sb.toString() : f.optString("empty", "");
    }

    void entryPage(final JSONObject f, final JSONArray list, final JSONObject e) {
        s.go(e.optString("title"), new Runnable() {
            @Override public void run() {
                if (f.has("entry_info")) s.info(s.subCol, f.optString("entry_info"));
                fields(s.subCol, f.optJSONArray("fields"), e);
                s.section(s.subCol, "", false);
                s.nav(s.subCol, a.getString(R.string.mod_remove, e.optString("title")), null, new Runnable() {
                    @Override public void run() {
                        for (int i = 0; i < list.length(); i++) if (list.optJSONObject(i) == e) { list.remove(i); break; }
                        save();
                        s.back();
                    }
                });
            }
        });
    }

    /** Adds an entry: brands come from the site's own brand search. */
    void searchPage(final JSONObject f, final JSONArray list) {
        s.go(f.optString("add", a.getString(R.string.mod_add)), new Runnable() {
            @Override public void run() {
                final EditText q = new EditText(a);
                q.setHint(f.optString("search_hint", a.getString(R.string.mod_search)));
                q.setSingleLine(true);
                q.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                q.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
                q.setTextColor(s.text);
                q.setHintTextColor(s.muted);
                q.setBackgroundTintList(android.content.res.ColorStateList.valueOf(a.accent));
                LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(-1, -2);
                ql.setMargins(a.dp(16), a.dp(12), a.dp(16), a.dp(4));
                s.subCol.addView(q, ql);
                final LinearLayout results = s.column();
                s.subCol.addView(results, new LinearLayout.LayoutParams(-1, -2));
                final Runnable[] pending = new Runnable[1];
                q.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence c, int x, int y, int z) { }
                    @Override public void onTextChanged(CharSequence c, int x, int y, int z) { }
                    @Override public void afterTextChanged(final Editable e) {
                        if (pending[0] != null) a.ui.removeCallbacks(pending[0]);
                        pending[0] = new Runnable() {
                            @Override public void run() { search(f, list, e.toString().trim(), results); }
                        };
                        a.ui.postDelayed(pending[0], 350); // one request when typing pauses
                    }
                });
                q.requestFocus();
                q.postDelayed(new Runnable() {
                    @Override public void run() {
                        ((android.view.inputmethod.InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE))
                                .showSoftInput(q, 0);
                    }
                }, 200);
            }
        });
    }

    int searchSeq;

    void search(final JSONObject f, final JSONArray list, final String text, final LinearLayout results) {
        final int seq = ++searchSeq;
        results.removeAllViews();
        if (text.length() < 2) return;
        final android.webkit.WebView w = a.anyVintedWeb();
        if (w == null) { s.info(results, a.getString(R.string.mod_search_offline)); return; }
        final WebFetch fetch = WebFetch.on(w, Notifier.headers(a.getApplicationContext(), a.market));
        final String url;
        try {
            url = a.base() + "/api/v2/brands?per_page=20&keyword=" + URLEncoder.encode(text, "UTF-8");
        } catch (Exception e) {
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                final String body = fetch.get(url);
                a.ui.post(new Runnable() {
                    @Override public void run() {
                        if (seq != searchSeq) return;
                        results.removeAllViews();
                        JSONArray brands = null;
                        try { brands = new JSONObject(body).optJSONArray("brands"); } catch (Exception ignored) { }
                        if (brands == null) { s.info(results, a.getString(R.string.mod_search_failed)); return; }
                        if (brands.length() == 0) { s.info(results, a.getString(R.string.mod_search_none)); return; }
                        for (int i = 0; i < brands.length(); i++) {
                            final JSONObject b = brands.optJSONObject(i);
                            if (b == null) continue;
                            boolean have = false;
                            for (int k = 0; k < list.length(); k++)
                                if (list.optJSONObject(k) != null && list.optJSONObject(k).optLong("id") == b.optLong("id")) have = true;
                            String sub = have ? a.getString(R.string.mod_added) : b.optString("pretty_item_count", "");
                            if (!have && sub.length() > 0) sub = a.getString(R.string.mod_items, sub);
                            final boolean already = have;
                            s.nav(results, b.optString("title"), sub, already ? null : new Runnable() {
                                @Override public void run() { add(f, list, b); }
                            });
                        }
                    }
                });
            }
        }).start();
    }

    void add(JSONObject f, JSONArray list, JSONObject brand) {
        JSONObject e = new JSONObject();
        put(e, "id", brand.optLong("id"));
        put(e, "title", brand.optString("title"));
        try { Mods.defaults(f.optJSONArray("fields") == null ? new JSONArray() : f.optJSONArray("fields"), e); } catch (Exception ignored) { }
        list.put(e);
        save();
        android.view.View focus = a.getCurrentFocus();
        if (focus != null) ((android.view.inputmethod.InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(focus.getWindowToken(), 0);
        s.back();
        entryPage(f, list, e);
    }
}
