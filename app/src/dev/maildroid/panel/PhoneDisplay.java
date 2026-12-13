// SPDX-License-Identifier: GPL-3.0-or-later
package dev.maildroid.panel;

/** The phone's logical size and the pixels drawn per point, fixed for one boot. */
final class PhoneDisplay {
    static final String PREFS = "phone-display", QUALITY = "quality",
            PTS = "points_override", PPI = "ppi", PPI_PAD = "ppi_pad", MANUAL = "manual";

    /** The seven quality presets: logical width and pixels per point. */
    static final int[] POINTS = {406, 380, 406, 360, 320, 280, 240};
    static final int[] SCALES = {3, 3, 2, 2, 2, 2, 2};
    static final int[] LABELS = {
            R.string.phone_q_max, R.string.phone_q_high, R.string.phone_q_below_high,
            R.string.phone_q_mid, R.string.phone_q_below_mid, R.string.phone_q_low,
            R.string.phone_q_lowest};
    /** What the size row offers: more and less than the presets' own. */
    static final int[] POINTS_LIST = {240, 270, 300, 320, 346, 360, 380, 390, 406, 430, 460, 490, 520};

    final int points, scale, width, height, quality, ppi;

    PhoneDisplay(int quality, int pointsOverride, int ppi) {
        this.quality = Math.max(0, Math.min(POINTS.length - 1, quality));
        this.scale = SCALES[this.quality];
        this.points = pointsOverride > 0 ? pointsOverride : POINTS[this.quality];
        this.ppi = ppi;
        width = points * scale;
        height = Math.round(points * 904f / 406f) * scale;
    }

    /** iPad mini (6th): 1488x2266 at 2x, 326 ppi; the quality presets scale that panel. */
    static final int[] PAD_WIDTHS = {1488, 1400, 1280, 1200, 1120, 1040, 960};

    static String padSpec(int quality, int ppi) {
        int w = PAD_WIDTHS[Math.max(0, Math.min(PAD_WIDTHS.length - 1, quality))];
        return w + "x" + Math.round(w * 2266f / 1488f) + "@" + (ppi > 0 ? ppi : 326);
    }

    /** Apple Watch Series 9 41 mm: 352x430 at 2x, 326 ppi; presets scale that panel too. */
    static final int[] WATCH_WIDTHS = {352, 330, 300, 280, 260, 240, 220};

    static String watchSpec(int quality) {
        int w = WATCH_WIDTHS[Math.max(0, Math.min(WATCH_WIDTHS.length - 1, quality))];
        return w + "x" + Math.round(w * 430f / 352f) + "@326";
    }

    static PhoneDisplay from(android.content.SharedPreferences prefs) {
        return new PhoneDisplay(prefs.getInt(QUALITY, 0), prefs.getInt(PTS, 0), prefs.getInt(PPI, 0));
    }

    static String presetSpec(int i) {
        return new PhoneDisplay(i, 0, 0).spec();
    }

    String spec() {
        return mode() + "@" + scale + (ppi > 0 ? ":" + ppi : "");
    }

    int label() { return LABELS[quality]; }

    PhoneDisplay effective(java.util.List<String> args) {
        int i = args.lastIndexOf("--phone-display");
        if (i >= 0 && i + 1 < args.size() && !validPresetSpec(args.get(i + 1)))
            throw new IllegalArgumentException("Invalid --phone-display");
        return this;
    }

    private static boolean validPresetSpec(String spec) {
        for (int i = 0; i < POINTS.length; i++)
            if (presetSpec(i).equals(spec)) return true;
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

    boolean standard() { return quality == 0 && points == POINTS[0] && ppi == 0; }
    String mode() { return width + "x" + height; }
}
