// SPDX-License-Identifier: GPL-3.0-or-later
package dev.maildroid.panel;

/** The phone's logical size and the pixels drawn per point, fixed for one boot. */
final class PhoneDisplay {
    static final String PREFS = "phone-display", WIDTH = "points", SCALE = "scale", MANUAL = "manual";
    static final int[] WIDTHS = {320, 346, 390, 460, 520};
    final int points, scale, width, height;

    PhoneDisplay(int requested, int quality) {
        int valid = 390;
        for (int w : WIDTHS) if (w == requested) valid = w;
        points = valid;
        boolean half = quality == 0;
        scale = half ? 1 : (quality == 2 ? 2 : 3);
        if (half) {
            // 0.5×: half the pixels of 1×, the lowest quality the kernel can express.
            width = Math.max(1, points / 2);
            height = Math.max(1, Math.round(points * 422f / 390f) / 2);
        } else {
            width = points * scale;
            // Round in points first so both backing scales have the same layout and even pixels.
            height = 2 * Math.round(points * 422f / 390f) * scale;
        }
    }

    String spec() { return mode() + "@" + scale; }

    PhoneDisplay effective(java.util.List<String> args) {
        int i = args.lastIndexOf("--phone-display");
        if (i < 0) return standard() ? null : this;
        if (i + 1 < args.size()) {
            for (int w : WIDTHS) for (int s = 2; s <= 3; s++) {
                PhoneDisplay candidate = new PhoneDisplay(w, s);
                if (candidate.spec().equals(args.get(i + 1))) return candidate;
            }
        }
        throw new IllegalArgumentException("Invalid --phone-display");
    }

    /** A layout typed by hand: WIDTHxHEIGHT@scale[:PPI], within what the kernel accepts. */
    static boolean valid(String spec) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(\\d{2,4})x(\\d{2,4})@([1-3])(?::(\\d{2,3}))?$").matcher(spec);
        if (!m.matches()) return false;
        int w = Integer.parseInt(m.group(1)), h = Integer.parseInt(m.group(2));
        return w >= 80 && w <= 4096 && h >= 160 && h <= 4096;
    }

    boolean standard() { return points == 390 && scale == 3; }
    String mode() { return width + "x" + height; }
}
