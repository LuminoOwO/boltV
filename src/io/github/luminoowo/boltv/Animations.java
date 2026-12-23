// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import org.json.JSONObject;

/**
 * The "Animations" mod (assets/mods/animations): the app's own part. Each animation has its own
 * switch; the page's part (photos fading in, press feedback, the heart) is its mod.js and mod.css.
 */
final class Animations {
    private Animations() { }

    static final String MOD = "animations";

    /** The mod's settings, or null while it is off. Outlines off: the ones measured are deleted. */
    static JSONObject settings(MainActivity a) {
        JSONObject o = Mods.ifOn(a, a.prefs, MOD);
        if ((o == null || !o.optBoolean("outline", true)) && Skeleton.store(a).getAll().size() > 0)
            Skeleton.store(a).edit().clear().apply();
        return o;
    }

    /** Whether the animation with this key (mod.json) is wanted. */
    static boolean on(MainActivity a, String key) {
        JSONObject o = Mods.ifOn(a, a.prefs, MOD);
        return o != null && o.optBoolean(key, true);
    }
}
