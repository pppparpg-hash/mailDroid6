// SPDX-License-Identifier: GPL-3.0-or-later
package dev.maildroid.panel;

/** The phone's logical size and the pixels drawn per point, fixed for one boot. */
final class PhoneDisplay {
    static final String PREFS = "phone-display", WIDTH = "points", SCALE = "scale",
            MANUAL = "manual", QUALITY = "quality";

    /**
     * The seven quality presets: logical width and pixels per point. The height keeps the
     * panel's shape (904 points for 406), which is this screen's: 1218x2712 at the maximum.
     */
    static final int[] POINTS = {406, 380, 406, 360, 320, 280, 240};
    static final int[] SCALES = {3, 3, 2, 2, 2, 2, 2};
    static final int[] LABELS = {
            R.string.phone_q_max, R.string.phone_q_high, R.string.phone_q_below_high,
            R.string.phone_q_mid, R.string.phone_q_below_mid, R.string.phone_q_low,
            R.string.phone_q_lowest};

    final int points, scale, width, height, quality;

    PhoneDisplay(int quality) {
        this.quality = Math.max(0, Math.min(POINTS.length - 1, quality));
        points = POINTS[this.quality];
        scale = SCALES[this.quality];
        width = points * scale;
        height = Math.round(points * 904f / 406f) * scale;
    }

    static PhoneDisplay from(android.content.SharedPreferences prefs) {
        return new PhoneDisplay(prefs.getInt(QUALITY, 0));
    }

    static String specAt(int i) {
        PhoneDisplay d = new PhoneDisplay(i);
        return d.spec();
    }

    String spec() { return mode() + "@" + scale; }

    int label() { return LABELS[quality]; }

    PhoneDisplay effective(java.util.List<String> args) {
        int i = args.lastIndexOf("--phone-display");
        if (i >= 0 && i + 1 < args.size() && !validPresetSpec(args.get(i + 1)))
            throw new IllegalArgumentException("Invalid --phone-display");
        return this;
    }

    private static boolean validPresetSpec(String spec) {
        for (int i = 0; i < POINTS.length; i++)
            if (specAt(i).equals(spec)) return true;
        return false;
    }

    /** A layout typed by hand: WIDTHxHEIGHT@scale[:PPI], within what the kernel accepts. */
    static boolean valid(String spec) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(\\d{2,4})x(\\d{2,4})@([1-3])(?::(\\d{2,3}))?$").matcher(spec);
        if (!m.matches()) return false;
        int w = Integer.parseInt(m.group(1)), h = Integer.parseInt(m.group(2));
        return w >= 80 && w <= 4096 && h >= 160 && h <= 4096;
    }

    boolean standard() { return quality == 0; }
    String mode() { return width + "x" + height; }
}
