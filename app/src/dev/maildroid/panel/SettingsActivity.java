// SPDX-License-Identifier: GPL-3.0-or-later

package dev.maildroid.panel;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * The app's settings: what the launcher's shortcut opens (a long press on the app's icon,
 * res/xml/shortcuts.xml). Checking for a new version (UpdateCheck), reporting a problem on
 * GitHub, about the app, and the licenses. A task of its
 * own (AndroidManifest.xml), so that opening it leaves iOS's where it is.
 */
public final class SettingsActivity extends Activity {
    private enum Page { MAIN, ABOUT, LICENSES, TEXT, DEBUG }

    private Ui ui;
    private int WHITE, GREY, GREEN, RED;  // the palette (Ui), under the names the code reads
    static final String SITE = "https://idroid.run";
    static final String SOURCE = "https://github.com/" + UpdateCheck.REPO;

    private Page page = Page.MAIN;
    private String textAsset;  // the TEXT page's: an asset of the APK (the licenses)
    private String hint;       // a choice just made, said under the card it belongs to
    private TextView back, title;
    private LinearLayout body;
    private ScrollView scroll;
    private TextView updateDetail, logsDetail;
    private final BootDiagnostics diagnostics = new BootDiagnostics();

    @Override protected void onStart() {
        super.onStart();
        diagnostics.resume();
    }

    @Override protected void onStop() {
        diagnostics.pause();
        super.onStop();
    }
    private boolean checking, collecting;

    @Override
    protected void onActivityResult(int request, int result, android.content.Intent data) {
        super.onActivityResult(request, result, data);
        InstallActivity.picked(this, request, result, data);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        WindowBrightness.apply(this);
        ui = new Ui(this);
        WHITE = ui.textPrimary;
        GREY = ui.textSecondary;
        GREEN = ui.ok;
        RED = ui.error;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ui.bg);
        root.setFitsSystemWindows(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(12), dp(16), dp(4));
        back = new TextView(this);
        back.setText("вЂ№");
        back.setTextSize(34);
        back.setTextColor(GREEN);
        back.setPadding(dp(8), 0, dp(12), dp(4));
        back.setContentDescription(getString(R.string.back));
        back.setOnClickListener(v -> goBack());
        bar.addView(back);
        title = new TextView(this);
        title.setTextSize(28);
        title.setTextColor(WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(title);
        root.addView(bar);

        scroll = new ScrollView(this);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), dp(8), dp(16), dp(24));
        scroll.addView(body);
        ui.column(body);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        if (saved != null) {
            page = Page.valueOf(saved.getString("page", Page.MAIN.name()));
            textAsset = saved.getString("text");
        }
        if (Build.VERSION.SDK_INT >= 33) takeBack();
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("page", page.name());
        out.putString("text", textAsset);
    }

    @android.annotation.TargetApi(33)
    private void takeBack() {
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {  // before Android 13
        goBack();
    }

    private void goBack() {
        switch (page) {
            case MAIN: finish(); return;
            case TEXT: go(Page.LICENSES); return;
            default: go(Page.MAIN);
        }
    }

    private void go(Page p) {
        page = p;
        hint = null;  // a choice's note belongs to the page it was made on
        render();
        scroll.scrollTo(0, 0);
    }

    private void render() {
        body.removeAllViews();
        updateDetail = logsDetail = null;
        switch (page) {
            case MAIN: main(); break;
            case ABOUT: about(); break;
            case DEBUG: debug(); break;
            case LICENSES: licenses(); break;
            case TEXT: text(); break;
        }
    }

    // ---- the pages ----

    private void main() {
        title.setText(R.string.settings_title);
        LinearLayout g = group(null);
        updateDetail = row(g, getString(R.string.settings_update), getString(R.string.settings_version, version()), v -> checkUpdate());
        if (checking) updateDetail.setText(R.string.update_checking);
        g = group(getString(R.string.settings_device));
        Device current = Device.current(this);
        for (Device d : Device.listed()) {
            boolean now = d == current;
            String detail = d.system + " " + d.version + (now ? " · " + getString(R.string.settings_device_current) : "");
            row(g, d.name, detail, v -> { if (!now) switchTo(d); });
        }
        if (current.ios()) {
            row(g, getString(R.string.ipa_pick), getString(R.string.ipa_pick_detail, current.system),
                    v -> InstallActivity.pick(this));
            row(g, getString(R.string.ipa_history), getString(R.string.ipa_history_detail),
                    v -> { Installer.recover(this); InstallHistory.show(this); });
        }
        if (current == Device.PHONE && MainActivity.hasPip(this)) {
            android.content.SharedPreferences prefs = getSharedPreferences("panel", MODE_PRIVATE);
            boolean on = prefs.getBoolean(MainActivity.PIP, false);
            ui.switchRow(g, getString(R.string.settings_pip),
                    getString(on ? R.string.settings_pip_on : R.string.settings_pip_off, current.words(current.kind)), on,
                    (button, checked) -> {
                        prefs.edit().putBoolean(MainActivity.PIP, checked).apply();
                        button.post(this::render);  // (not inside the switch's own callback)
                    });
        }
        if (current == Device.WATCH) {
            // On a wrist by default: a watch on its charger shows Nightstand mode when left alone.
            boolean on = BatteryLink.watchOnCharger(this);
            ui.switchRow(g, getString(R.string.settings_watch_charger),
                    getString(on ? R.string.settings_watch_charger_on : R.string.settings_watch_charger_off), on,
                    (button, checked) -> {
                        BatteryLink.setWatchOnCharger(this, checked);
                        button.post(this::render);
                    });
        }
        if (Device.current(this).ios() || Device.current(this) == Device.WATCH) {
            boolean phone = Device.current(this) == Device.PHONE;
            boolean watch = Device.current(this) == Device.WATCH;
            android.content.SharedPreferences prefs = getSharedPreferences(PhoneDisplay.PREFS, MODE_PRIVATE);
            PhoneDisplay display = PhoneDisplay.from(prefs);
            LinearLayout screen = group(getString(R.string.phone_display));
            int padPpi = prefs.getInt(PhoneDisplay.PPI_PAD, 0);
            row(screen, getString(R.string.phone_quality),
                    phone ? getString(display.label()) + " · " + display.scale + "× · " + display.mode()
                            : getString(display.label()) + " · "
                            + (watch ? PhoneDisplay.watchSpec(display.quality) : PhoneDisplay.padSpec(display.quality, padPpi)),
                    v -> chooseDisplay(prefs, display));
            if (phone) {
                row(screen, getString(R.string.phone_size), display.points + " pt",
                        v -> choosePoints(prefs, display));
                row(screen, getString(R.string.phone_ppi),
                        display.ppi > 0 ? display.ppi + " ppi" : getString(R.string.phone_ppi_auto),
                        v -> choosePpi(prefs, PhoneDisplay.PPI, display.ppi));
                String manual = prefs.getString(PhoneDisplay.MANUAL, "");
                row(screen, getString(R.string.phone_manual),
                        manual.isEmpty() ? getString(R.string.phone_manual_off) : manual,
                        v -> chooseManual(prefs, manual.isEmpty() ? display.spec() : manual));
            }
            if (!phone && !watch) {
                row(screen, getString(R.string.phone_ppi),
                        padPpi > 0 ? padPpi + " ppi" : getString(R.string.phone_ppi_auto),
                        v -> choosePpi(prefs, PhoneDisplay.PPI_PAD, padPpi));
            }
            // The default is worth knowing only while these still are; a choice just made says what it takes.
            ui.footer(screen, hint != null ? hint : getString(R.string.display_next_boot));
        }
        android.content.SharedPreferences uiPrefs = getSharedPreferences("panel", MODE_PRIVATE);
        boolean glass = uiPrefs.getBoolean("glass", true);
        LinearLayout glassGroup = group(null);
        ui.switchRow(glassGroup, getString(R.string.settings_glass),
                getString(glass ? R.string.settings_glass_on : R.string.settings_glass_off), glass,
                (button, checked) -> {
                    uiPrefs.edit().putBoolean("glass", checked).apply();
                    button.post(this::render);
                });
        g = group(getString(R.string.panel_brightness));
        android.widget.SeekBar brightness = new android.widget.SeekBar(this);
        android.widget.Switch follow = WindowBrightness.controls(this, null, brightness);
        follow.setText(null);
        ui.controlRow(g, getString(R.string.panel_brightness_follow), null, follow, null);
        LinearLayout.LayoutParams bar = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        bar.leftMargin = bar.rightMargin = dp(16);
        bar.bottomMargin = dp(12);
        g.addView(brightness, bar);
        if (Gpu.carriesTurnip(this)) {
            Gpu.TurnipMode mode = Gpu.TurnipMode.current(this);
            LinearLayout gpu = group(null);
            row(gpu, getString(R.string.settings_turnip_mode),
                    getString(R.string.settings_turnip_detail, getString(mode.label)), v -> chooseTurnipMode(mode));
            ui.footer(gpu, Device.current(this).words(getString(R.string.display_next_boot)));
        }
        if (Device.current(this) == Device.PHONE) {
            // The features of the running iOS, apart from how it is shown.
            LinearLayout guest = group(null);
            row(guest, getString(R.string.nav_title), getString(R.string.nav_detail), v -> {
                startActivity(new android.content.Intent(this, MainActivity.class)
                        .setAction(GuestQuickActions.ACTION)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
                                | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP));
            });
            row(guest, getString(R.string.clip_title), getString(R.string.clip_detail), v -> GuestClipboard.menu(this));
        }
        g = group(null);
        row(g, getString(R.string.settings_feedback), getString(R.string.settings_feedback_detail), v -> feedback());
        logsDetail = row(g, getString(R.string.settings_logs), getString(R.string.settings_logs_detail), v -> shareLogs());
        if (collecting) logsDetail.setText(R.string.logs_collecting);
        row(g, getString(R.string.diag_title), null, v -> diagnostics.show(this));
        row(g, getString(R.string.exit_title), getString(R.string.exit_detail), v -> ExitReport.preview(this));
        g = group(null);
        row(g, getString(R.string.settings_debug), getString(R.string.settings_debug_detail, DebugFlags.enabled(
                getSharedPreferences(PhoneDisplay.PREFS, MODE_PRIVATE)).size(), DebugFlags.KEYS.length),
                v -> go(Page.DEBUG));
        row(g, getString(R.string.settings_about), null, v -> go(Page.ABOUT));
        row(g, getString(R.string.settings_licenses), null, v -> go(Page.LICENSES));
    }

    private void chooseTurnipMode(Gpu.TurnipMode current) {
        Gpu.TurnipMode[] modes = Gpu.TurnipMode.values();
        String[] labels = new String[modes.length];
        for (int i = 0; i < modes.length; i++) labels[i] = getString(modes[i].label);
        ui.choose(getString(R.string.settings_turnip_mode), labels, current.ordinal(), which -> {
            modes[which].save(this);
            render();
        });
    }

    /**
     * Makes the app the other device: the one that runs is powered off, and the app opens
     * again as the other, at the guide's firmware step if that one has none yet. Not while a
     * firmware is downloaded or installed: that is the current device's.
     */
    private void switchTo(Device d) {
        if (DownloadService.running()) {
            android.widget.Toast.makeText(this, R.string.settings_device_busy, android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(getString(R.string.settings_device_switch, d.name))
                .setMessage(getString(R.string.settings_device_switch_detail, Device.current(this).name))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    final android.content.Context app = getApplicationContext();
                    new Thread(() -> {
                        Kernel.switchTo(app, d);
                        runOnUiThread(() -> {
                            startActivity(new android.content.Intent(app, MainActivity.class)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                                            | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
                            finish();
                        });
                    }, "switch device").start();
                })
                .show();
    }

    private void choosePoints(android.content.SharedPreferences prefs, PhoneDisplay current) {
        int[] list = PhoneDisplay.POINTS_LIST;
        String[] labels = new String[list.length];
        int checked = 0;
        for (int i = 0; i < list.length; i++) {
            labels[i] = list[i] + " pt";
            if (list[i] == current.points) checked = i;
        }
        ui.choose(getString(R.string.phone_size), labels, checked, which -> {
            prefs.edit().putInt(PhoneDisplay.PTS, list[which]).apply();
            hint = getString(R.string.phone_next_boot);
            render();
        });
    }

    private void choosePpi(android.content.SharedPreferences prefs, String key, int currentPpi) {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        if (currentPpi > 0) input.setText(String.valueOf(currentPpi));
        input.setHint(getString(R.string.phone_ppi_auto));
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.phone_ppi)
                .setMessage(R.string.phone_ppi_hint)
                .setView(input)
                .setNegativeButton(R.string.phone_manual_reset, (dialog, which) -> {
                    prefs.edit().remove(key).apply();
                    hint = getString(R.string.phone_next_boot);
                    render();
                })
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    int v = 0;
                    try { v = Integer.parseInt(input.getText().toString().trim()); } catch (NumberFormatException ignored) { }
                    if (v != 0 && (v < 100 || v > 1000)) {
                        android.widget.Toast.makeText(this, R.string.phone_ppi_bad,
                                android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (v == 0) prefs.edit().remove(key).apply();
                    else prefs.edit().putInt(key, v).apply();
                    hint = getString(R.string.phone_next_boot);
                    render();
                })
                .setNeutralButton(android.R.string.cancel, null)
                .show();
    }

    private void chooseDisplay(android.content.SharedPreferences prefs, PhoneDisplay current) {
        String[] labels = new String[PhoneDisplay.POINTS.length];
        for (int i = 0; i < labels.length; i++)
            labels[i] = getString(PhoneDisplay.LABELS[i]) + " · " + PhoneDisplay.presetSpec(i);
        ui.choose(getString(R.string.phone_quality), labels, current.quality, which -> {
            prefs.edit().putInt(PhoneDisplay.QUALITY, which).apply();
            hint = getString(R.string.phone_next_boot);
            render();
        });
    }

    /** A layout typed by hand: the row keeps it until reset, and the kernel takes it as is. */
    private void chooseManual(android.content.SharedPreferences prefs, String current) {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setText(current);
        input.setSingleLine(true);
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.phone_manual)
                .setMessage(R.string.phone_manual_hint)
                .setView(input)
                .setNegativeButton(R.string.phone_manual_reset, (dialog, which) -> {
                    prefs.edit().remove(PhoneDisplay.MANUAL).apply();
                    hint = getString(R.string.phone_next_boot);
                    render();
                })
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String spec = input.getText().toString().trim();
                    if (!PhoneDisplay.valid(spec)) {
                        android.widget.Toast.makeText(this, R.string.phone_manual_bad,
                                android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    prefs.edit().putString(PhoneDisplay.MANUAL, spec).apply();
                    hint = getString(R.string.phone_next_boot);
                    render();
                })
                .setNeutralButton(android.R.string.cancel, null)
                .show();
    }

    /** Experiments: every flag is handed to the guest as --guest-env; iOS honours what it knows. */
    private void debug() {
        title.setText(R.string.settings_debug);
        android.content.SharedPreferences prefs = getSharedPreferences(PhoneDisplay.PREFS, MODE_PRIVATE);
        LinearLayout g = group(getString(R.string.settings_debug));
        for (String key : DebugFlags.KEYS) {
            boolean on = DebugFlags.on(prefs, key);
            ui.switchRow(g, key, getString(on ? R.string.settings_debug_on : R.string.settings_debug_off), on,
                    (button, checked) -> {
                        prefs.edit().putBoolean(DebugFlags.PREF + key, checked).apply();
                        button.post(this::render);
                    });
        }
        ui.footer(g, getString(R.string.settings_debug_hint));
    }

    private void about() {
        title.setText(R.string.settings_about);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.setPadding(0, dp(16), 0, dp(8));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        head.addView(icon, new LinearLayout.LayoutParams(dp(88), dp(88)));
        TextView name = label(head, "iDroid", 24, WHITE);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setPadding(0, dp(10), 0, 0);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        label(head, getString(R.string.settings_version, version()), 14, GREY).setGravity(Gravity.CENTER_HORIZONTAL);
        body.addView(head);

        paragraph(getString(R.string.about_body));
        LinearLayout g = group(null);
        row(g, getString(R.string.about_site), "idroid.run", v -> UpdateCheck.open(this, SITE));
        row(g, getString(R.string.about_source), "github.com/" + UpdateCheck.REPO, v -> UpdateCheck.open(this, SOURCE));
        row(g, getString(R.string.about_releases), null, v -> UpdateCheck.open(this, SOURCE + "/releases"));
        paragraph(getString(R.string.about_firmware));
        paragraph(getString(R.string.about_trademark));
    }

    private void licenses() {
        title.setText(R.string.settings_licenses);
        paragraph(getString(R.string.licenses_body));
        LinearLayout g = group(null);
        row(g, getString(R.string.licenses_gpl), "GPL-3.0-or-later", v -> showText("LICENSE"));
        if (hasAsset("NOTICES.txt"))
            row(g, getString(R.string.licenses_notices), null, v -> showText("NOTICES.txt"));

        g = group(getString(R.string.licenses_components));
        row(g, "reims-vgpu", "GPL-2.0-or-later OR LGPL-3.0-or-later",
                v -> UpdateCheck.open(this, "https://github.com/steelbrain/reims-vgpu"));
        row(g, "metal2vulkan", "GPL-2.0-or-later OR LGPL-3.0-or-later",
                v -> UpdateCheck.open(this, "https://github.com/steelbrain/metal2vulkan"));
        row(g, "go-apfs", "Apache-2.0", v -> UpdateCheck.open(this, "https://github.com/blacktop/go-apfs"));
        row(g, "lzfse-cgo (LZFSE)", "MIT, BSD-3-Clause", v -> UpdateCheck.open(this, "https://github.com/blacktop/lzfse-cgo"));
        row(g, "go-plist", "BSD", v -> UpdateCheck.open(this, "https://github.com/blacktop/go-plist"));
        row(g, "golang-lru", "MPL-2.0", v -> UpdateCheck.open(this, "https://github.com/hashicorp/golang-lru"));
        row(g, "Go", "BSD-3-Clause", v -> UpdateCheck.open(this, "https://go.dev/LICENSE"));
        row(g, getString(R.string.licenses_robot), "CC BY 3.0",
                v -> UpdateCheck.open(this, "https://developer.android.com/distribute/marketing-tools/brand-guidelines"));
    }

    private void showText(String asset) {
        textAsset = asset;
        go(Page.TEXT);
    }

    private void text() {
        title.setText("LICENSE".equals(textAsset) ? R.string.licenses_gpl : R.string.licenses_notices);
        TextView t = label(body, reflow(readAsset(textAsset)), 13, WHITE);
        t.setTextIsSelectable(true);
    }

    /**
     * A license file's lines, broken for a terminal's 80 columns, made into paragraphs that the
     * screen breaks: a line goes on the one before it unless it is blank, or indented (a
     * paragraph's or a section's start), or the one before is blank or a part's heading
     * ("== name", scripts/build-apk.sh).
     */
    static String reflow(String text) {
        StringBuilder out = new StringBuilder();
        String before = "";
        for (String line : text.replace("\r\n", "\n").split("\n", -1)) {
            boolean joins = !before.trim().isEmpty() && !line.trim().isEmpty() && !line.startsWith(" ")
                    && !line.startsWith("\t") && !line.startsWith("==") && !before.startsWith("==");
            if (joins) out.append(' ').append(line.trim());
            else out.append(out.length() > 0 ? "\n" : "").append(line.trim());
            before = line;
        }
        return out.toString();
    }

    // ---- what the rows do ----

    private void checkUpdate() {
        if (checking) return;
        checking = true;
        if (updateDetail != null) {
            updateDetail.setText(R.string.update_checking);
            updateDetail.setTextColor(GREY);
        }
        UpdateCheck.check(this, (newer, error) -> {
            checking = false;
            if (isFinishing() || isDestroyed()) return;
            if (updateDetail != null) {
                if (error != null) {
                    updateDetail.setText(getString(R.string.update_failed, error));
                    updateDetail.setTextColor(RED);
                } else if (newer == null) {
                    updateDetail.setText(getString(R.string.update_latest, version()));
                    updateDetail.setTextColor(GREEN);
                } else {
                    updateDetail.setText(getString(R.string.update_available, newer.version));
                    updateDetail.setTextColor(GREEN);
                }
            }
            if (newer != null) UpdateCheck.offer(this, newer, false);
        });
    }

    /** The logs in an archive (LogShare), made on a thread of its own, then the share sheet. */
    private void shareLogs() {
        if (collecting) return;
        collecting = true;
        if (logsDetail != null) {
            logsDetail.setText(R.string.logs_collecting);
            logsDetail.setTextColor(GREY);
        }
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            java.io.File zip = null;
            String error = null;
            try {
                zip = LogShare.collect(app);
            } catch (IOException | RuntimeException e) {
                error = String.valueOf(e.getMessage());
            }
            final java.io.File z = zip;
            final String err = error;
            runOnUiThread(() -> {
                collecting = false;
                if (isFinishing() || isDestroyed()) return;
                if (logsDetail != null) {
                    logsDetail.setText(z != null ? getString(R.string.settings_logs_detail) : getString(R.string.logs_failed, err));
                    logsDetail.setTextColor(z != null ? GREY : RED);
                }
                if (z != null) LogShare.share(this, z);
            });
        }, "logs").start();
    }

    /**
     * GitHub's chooser of what to open: the bug form (ISSUE_TEMPLATE/bug.yml), or Discussions
     * for a question or an idea. Not issues/new with a text, which opens a blank issue past the
     * form. The device's facts reach the report in the logs' device.txt.
     */
    private void feedback() {
        UpdateCheck.open(this, SOURCE + "/issues/new/choose");
    }

    /** This device and app, as a Markdown list: the logs' device.txt. */
    static String device(android.content.Context c) {
        StringBuilder s = new StringBuilder();
        s.append("- iDroid: ").append(UpdateCheck.currentVersion(c)).append('\n');
        s.append("- Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" (").append(Build.DEVICE).append(")\n");
        if (Build.VERSION.SDK_INT >= 31) s.append("- SoC: ").append(Build.SOC_MANUFACTURER).append(' ').append(Build.SOC_MODEL).append('\n');
        else s.append("- Hardware: ").append(Build.HARDWARE).append('\n');
        s.append("- Android: ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        s.append("- ROM: ").append(Build.DISPLAY).append('\n');
        s.append("- Kernel: ").append(Setup.kernelRelease()).append('\n');
        s.append("- Memory: ").append(Setup.bytes(Setup.totalMemory(c))).append('\n');
        Setup.CpuCheck cpu = Setup.checkCpu();
        String missing = cpu.missingRequired;
        s.append("- CPU: ").append(missing == null ? "ok" : missing.isEmpty() ? "not arm64" : "missing " + missing)
                .append(cpu.emulated == null ? "" : ", in software: " + cpu.emulated).append('\n');
        s.append("- Setup: ").append(Setup.needed(c) ? "not done" : "done")
                .append(", firmware ").append(Kernel.hasFirmware(c) ? "installed" : "not installed").append('\n');
        return s.toString();
    }

    private String version() {
        return UpdateCheck.currentVersion(this);
    }

    // ---- the pieces ----

    private int dp(float v) {
        return ui.dp(v);
    }

    private TextView label(LinearLayout parent, CharSequence s, float sp, int color) {
        return ui.label(parent, s, sp, color);
    }

    private void paragraph(CharSequence s) {
        ui.paragraph(body, s);
    }

    /** A card of rows, with a heading above it if one is given. */
    private LinearLayout group(String heading) {
        return ui.card(body, heading);
    }

    /** A row of a card: its label, a line under it if given (returned, to change), and a chevron. */
    private TextView row(LinearLayout group, String label, String detail, View.OnClickListener click) {
        return ui.row(group, label, detail, click);
    }

    private boolean hasAsset(String name) {
        try (InputStream in = getAssets().open(name)) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private String readAsset(String name) {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (IOException e) {
            return getString(R.string.licenses_missing, name);
        }
    }
}

