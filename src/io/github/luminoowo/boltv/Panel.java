// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.luminoowo.boltv;

import android.view.View;

/** A native screen shown over the WebView for a bottom-nav tab (Browse, Profile). */
interface Panel {
    View view();
    void show();
    void hide();
    boolean visible();
    /** Handles Back inside the panel (e.g. up one category level); false when there is nothing to go back to. */
    boolean back();
}
