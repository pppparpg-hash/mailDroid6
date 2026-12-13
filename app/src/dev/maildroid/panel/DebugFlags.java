// SPDX-License-Identifier: GPL-3.0-or-later
package dev.maildroid.panel;

/**
 * Flags handed to every guest program as --guest-env KEY=1. iOS ignores the ones it does
 * not know: these are for experiments (blur, backdrops, Core Animation timing), not promises.
 * ikernel takes at most 16 --guest-env in one launch; the rest are dropped by it, so the
 * page says how many are on.
 */
final class DebugFlags {
    static final String PREF = "dbg_";

    static final String[] KEYS = {
            "CA_DEBUG_TRANSACTIONS",
            "CA_COLOR_OPAQUE",
            "CA_COLOR_FLUSH",
            "CA_COPY_ON_DRAW",
            "CA_USE_SURFACE_IMAGE",
            "CA_FORCE_SURFACE_IMAGE",
            "CA_LAYER_SURFACE",
            "CA_ENABLE_BACKDROP_HINT",
            "CA_DISABLE_BACKDROP_BLUR",
            "CA_DISABLE_LIQUID_GLASS",
            "CA_FORCE_GLASS",
            "CA_GLASS_SAMPLES",
            "CA_BACKDROP_BLUR",
            "CA_BACKDROP_SAMPLES",
            "CA_BACKDROP_DOWNSCALE",
            "CA_DISABLE_BACKDROP_CACHE",
            "CA_DISABLE_EDR",
            "CA_ENABLE_EDR",
            "CA_DISABLE_VIDEO",
            "CA_DISABLE_SURFACE_CACHE",
            "CA_SURFACE_CACHE_SIZE",
            "CA_RENDERER_SOFTWARE",
            "CA_RENDERER_GLES",
            "CA_DISABLE_METAL",
            "CA_DISABLE_METAL_COMPUTE",
            "CA_DISABLE_LAYER_COMPRESSION",
            "CA_DISABLE_DISPLAY_LINK",
            "CA_FRAME_RATE_FLOOR",
            "CA_FRAME_RATE_CEIL",
            "CA_DISABLE_ANIMATIONS",
            "CA_ANIMATION_DURATION",
            "RB_DISABLE_BLUR",
            "RB_DISABLE_BACKDROP",
            "RB_DISABLE_COMPUTE",
            "RB_DISABLE_SURFACE",
            "RB_FORCE_SOFTWARE",
            "QT_DISABLE_GPU",
            "QT_FORCE_SOFTWARE",
            "MTL_DEBUG_LAYER",
            "MTL_SHADER_VALIDATION"
    };

    static boolean on(android.content.SharedPreferences prefs, String key) {
        return prefs.getBoolean(PREF + key, false);
    }

    static java.util.List<String> enabled(android.content.SharedPreferences prefs) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String key : KEYS) if (on(prefs, key)) out.add(key + "=1");
        return out;
    }
}
