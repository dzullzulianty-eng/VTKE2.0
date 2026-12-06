package org.vita3k.emulator;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.SeekBar;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;

/** Android setup dashboard. The real installers and game runtime remain in libVita3K.so. */
public class MainActivity extends Activity {
    private static final int COLOR_WHITE = Color.rgb(245, 249, 255);
    private static final int COLOR_MUTED = Color.rgb(170, 193, 228);
    private static final int COLOR_BLUE = Color.rgb(20, 119, 255);
    private static final int REQUEST_FIRMWARE = 7101;
    private static final int REQUEST_PACKAGE = 7102;
    private static final String RESULT_PENDING = "dashboard.installer.result.pending";
    private static final String RESULT_SUCCESS = "dashboard.installer.result.success";
    private static final String RESULT_MESSAGE = "dashboard.installer.result.message";
    private static final String SETUP_COMPLETED = "dashboard.setup.completed";
    private static final String SETUP_STEP = "dashboard.setup.step";
    private static final String FIRMWARE_INSTALL_RUNNING = "dashboard.firmware.install.running";

    private int wizardStep;
    private boolean hasCompletedInitialResume;
    private File pendingPackageFile;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        android.content.SharedPreferences startupPrefs = PreferenceManager.getDefaultSharedPreferences(this);
        wizardStep = startupPrefs.getInt(SETUP_STEP, 0);
        if (savedInstanceState == null && startupPrefs.getBoolean(FIRMWARE_INSTALL_RUNNING, false)
                && !startupPrefs.getBoolean(RESULT_PENDING, false)) {
            startupPrefs.edit().putBoolean(FIRMWARE_INSTALL_RUNNING, false).apply();
        }
        applySavedOrientation();
        VitaConfigBridge.refreshFromConfig(this);
        enterImmersiveMode();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applySavedOrientation();
        VitaConfigBridge.refreshFromConfig(this);
        enterImmersiveMode();
        consumeInstallerResult();
        if (hasCompletedInitialResume) {
            android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
            if (prefs.getBoolean(FIRMWARE_INSTALL_RUNNING, false)
                    && !prefs.getBoolean(RESULT_PENDING, false)) {
                prefs.edit().putBoolean(FIRMWARE_INSTALL_RUNNING, false).apply();
            }
        }
        hasCompletedInitialResume = true;
        renderLandingScreen();
    }

    @Override
    public void onBackPressed() {
        if (!isSetupCompleted()) {
            if (wizardStep > 0) {
                setWizardStep(wizardStep - 1);
            } else {
                confirmExitSetup();
            }
            return;
        }
        super.onBackPressed();
    }

    private boolean isSetupCompleted() {
        return PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean(SETUP_COMPLETED, false);
    }

    private void renderLandingScreen() {
        if (isSetupCompleted()) {
            buildDashboard();
        } else {
            wizardStep = Math.max(0, Math.min(3,
                    PreferenceManager.getDefaultSharedPreferences(this).getInt(SETUP_STEP, wizardStep)));
            buildSetupWizard();
        }
    }

    private void setWizardStep(int step) {
        wizardStep = Math.max(0, Math.min(3, step));
        PreferenceManager.getDefaultSharedPreferences(this).edit()
                .putInt(SETUP_STEP, wizardStep)
                .commit();
        buildSetupWizard();
    }

    private void confirmExitSetup() {
        new AlertDialog.Builder(this)
                .setTitle("Batalkan persiapan?")
                .setMessage("Pengaturan awal belum selesai. Wizard akan ditampilkan kembali saat aplikasi dibuka berikutnya.")
                .setNegativeButton("LANJUTKAN SETUP", null)
                .setPositiveButton("KELUAR", (dialog, which) -> finish())
                .show();
    }

    private void applySavedOrientation() {
        String mode = PreferenceManager.getDefaultSharedPreferences(this)
                .getString(VitaConfigBridge.KEY_ORIENTATION, "sensor");
        if ("portrait".equals(mode)) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else if ("landscape".equals(mode)) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        }
    }

    private void enterImmersiveMode() {
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    /** First-launch-only onboarding. It never starts the emulator until firmware is installed. */
    private void buildSetupWizard() {
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(2, 8, 30));

        ImageView background = new ImageView(this);
        background.setImageResource(R.drawable.setup_background);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(background, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x18020A25, 0x35020A25, 0x55020A25}));
        root.addView(shade, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22), landscape ? dp(12) : dp(48), dp(22), landscape ? dp(14) : dp(24));

        WizardProgressView progress = new WizardProgressView(this, wizardStep);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(88));
        progressParams.bottomMargin = landscape ? dp(3) : dp(8);
        page.addView(progress, progressParams);

        ScrollView contentScroll = new ScrollView(this);
        contentScroll.setFillViewport(true);
        contentScroll.setVerticalScrollBarEnabled(false);
        contentScroll.setClipToPadding(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(8), landscape ? dp(14) : dp(72), dp(8), dp(12));
        buildWizardStepContent(content, landscape);
        contentScroll.addView(content, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        page.addView(contentScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout navigation = new LinearLayout(this);
        navigation.setOrientation(LinearLayout.HORIZONTAL);
        navigation.setGravity(Gravity.CENTER);

        TextView back = wizardButton(wizardStep == 0 ? "←   Batal" : "←   Kembali", false);
        TextView next = wizardButton(wizardStep == 3 ? "Selesai   ✓" : "Selanjutnya   →", true);
        LinearLayout.LayoutParams navButtonParams = new LinearLayout.LayoutParams(0, dp(58), 1f);
        navigation.addView(back, navButtonParams);
        LinearLayout.LayoutParams nextParams = new LinearLayout.LayoutParams(0, dp(58), 1f);
        nextParams.leftMargin = dp(12);
        navigation.addView(next, nextParams);

        back.setOnClickListener(v -> {
            if (wizardStep == 0) confirmExitSetup();
            else setWizardStep(wizardStep - 1);
        });
        next.setOnClickListener(v -> advanceWizard());
        page.addView(navigation, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(62)));
        root.addView(page, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    private void buildWizardStepContent(LinearLayout content, boolean landscape) {
        if (wizardStep == 0) {
            addWizardHeading(content, "Selamat Datang!",
                    "Ikuti panduan ini untuk menyiapkan emulator.", landscape);
            return;
        }

        if (wizardStep == 1) {
            boolean installed = isFirmwareInstalled();
            addWizardHeading(content, "Persiapan Firmware",
                    "Vita3K memerlukan firmware PlayStation Vita sebelum dapat memuat game.", landscape);

            LinearLayout card = wizardCard();
            TextView status = text(installed ? "✓  Firmware terdeteksi" : "!  Firmware belum terpasang",
                    16, installed ? 0xFF8EF0B4 : 0xFFFFD27D, true);
            card.addView(status, matchWrap());
            TextView path = text(installed
                            ? "Firmware utama os0/vs0 tersedia. Paket font sa0 dan data preinst pd0 dapat dipasang menyusul."
                            : "Pasang PUP firmware utama terlebih dahulu. PUP font sa0 dan preinst pd0 dapat dipasang satu per satu setelahnya.",
                    12, COLOR_MUTED, false);
            LinearLayout.LayoutParams pathParams = matchWrap();
            pathParams.topMargin = dp(8);
            card.addView(path, pathParams);

            TextView choose = wizardButton(installed ? "PASANG / TAMBAH PAKET PUP (.PUP)" : "PILIH FIRMWARE UTAMA (.PUP)", true);
            LinearLayout.LayoutParams chooseParams = matchWrap();
            chooseParams.topMargin = dp(18);
            card.addView(choose, chooseParams);
            choose.setOnClickListener(v -> openDocument(REQUEST_FIRMWARE));
            if (PreferenceManager.getDefaultSharedPreferences(this).getBoolean(FIRMWARE_INSTALL_RUNNING, false)) {
                TextView installing = text("Installer sedang berjalan. Jangan tutup aplikasi.",
                        11, 0xFF9CCBFF, true);
                LinearLayout.LayoutParams installingParams = matchWrap();
                installingParams.topMargin = dp(12);
                card.addView(installing, installingParams);
            }
            content.addView(card, wizardCardParams(landscape));
            return;
        }

        if (wizardStep == 2) {
            addWizardHeading(content, "Pengaturan Awal",
                    "Sesuaikan pilihan dasar. Semua pengaturan dapat diubah kembali dari dashboard.", landscape);
            LinearLayout card = wizardCard();
            addWizardGroupTitle(card, "AUDIO");
            addWizardVolumeRow(card);
            addWizardDivider(card);
            addWizardGroupTitle(card, "GRAFIK");
            addWizardSpinnerRow(card, "Renderer", "dashboard.graphics.renderer",
                    VitaConfigBridge.supportsVulkan(this)
                            ? new String[]{"Vulkan", "OpenGL"} : new String[]{"OpenGL"}, "Vulkan");
            addWizardResolutionRow(card);
            Switch vsync = new Switch(this);
            vsync.setText("V-Sync");
            vsync.setTextColor(COLOR_WHITE);
            vsync.setTextSize(13);
            vsync.setChecked(PreferenceManager.getDefaultSharedPreferences(this)
                    .getBoolean("dashboard.graphics.vsync", true));
            vsync.setOnCheckedChangeListener((button, checked) ->
                    PreferenceManager.getDefaultSharedPreferences(this).edit()
                            .putBoolean("dashboard.graphics.vsync", checked)
                            .putBoolean("dashboard.config.pending", true).apply());
            card.addView(vsync, matchWrap());
            addWizardDivider(card);
            addWizardGroupTitle(card, "KONTROL & TAMPILAN");
            addWizardSpinnerRow(card, "Orientasi layar", VitaConfigBridge.KEY_ORIENTATION,
                    new String[]{"Otomatis", "Portrait", "Landscape"}, "sensor");

            Switch overlay = new Switch(this);
            overlay.setText("Kontrol sentuh di layar");
            overlay.setTextColor(COLOR_WHITE);
            overlay.setTextSize(13);
            overlay.setPadding(0, dp(8), 0, dp(8));
            overlay.setChecked(PreferenceManager.getDefaultSharedPreferences(this)
                    .getBoolean("dashboard.controls.overlay", true));
            overlay.setOnCheckedChangeListener((button, checked) -> {
                PreferenceManager.getDefaultSharedPreferences(this).edit()
                        .putBoolean("dashboard.controls.overlay", checked)
                        .putBoolean("dashboard.config.pending", true).apply();
            });
            card.addView(overlay, matchWrap());

            TextView note = text("Pilihan grafis yang tidak didukung perangkat akan disesuaikan saat emulator dijalankan.",
                    10, COLOR_MUTED, false);
            LinearLayout.LayoutParams noteParams = matchWrap();
            noteParams.topMargin = dp(12);
            card.addView(note, noteParams);
            content.addView(card, wizardCardParams(landscape));
            return;
        }

        addWizardHeading(content, "Persiapan Selesai",
                "Firmware dan pengaturan awal siap. Tekan Selesai untuk membuka dashboard Vita3K.", landscape);
        LinearLayout summary = wizardCard();
        summary.addView(text("✓  Firmware PS Vita terpasang", 15, 0xFF8EF0B4, true), matchWrap());
        addSummaryLine(summary, "Renderer", PreferenceManager.getDefaultSharedPreferences(this)
                .getString("dashboard.graphics.renderer", "Vulkan"));
        addSummaryLine(summary, "Volume", PreferenceManager.getDefaultSharedPreferences(this)
                .getInt("dashboard.audio.volume", 100) + "%");
        addSummaryLine(summary, "Resolusi", String.format(Locale.US, "%.2fx",
                PreferenceManager.getDefaultSharedPreferences(this).getFloat("dashboard.graphics.resolution", 1.0f)));
        String orientation = PreferenceManager.getDefaultSharedPreferences(this)
                .getString(VitaConfigBridge.KEY_ORIENTATION, "sensor");
        addSummaryLine(summary, "Orientasi", "portrait".equals(orientation) ? "Portrait"
                : "landscape".equals(orientation) ? "Landscape" : "Otomatis");
        addSummaryLine(summary, "Game terpasang", Integer.toString(countInstalledGames()));
        content.addView(summary, wizardCardParams(landscape));
    }

    private void addWizardHeading(LinearLayout parent, String title, String description, boolean landscape) {
        TextView heading = text(title, landscape ? 30 : 34, COLOR_WHITE, true);
        heading.setGravity(Gravity.CENTER);
        heading.setLetterSpacing(-0.02f);
        parent.addView(heading, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView subtitle = text(description, landscape ? 15 : 19, 0xFFD0D9F4, false);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                Math.min(getResources().getDisplayMetrics().widthPixels - dp(58), dp(510)),
                LinearLayout.LayoutParams.WRAP_CONTENT);
        subtitleParams.gravity = Gravity.CENTER_HORIZONTAL;
        subtitleParams.topMargin = dp(16);
        subtitleParams.bottomMargin = dp(landscape ? 18 : 26);
        parent.addView(subtitle, subtitleParams);
    }

    private LinearLayout wizardCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.setBackground(roundBackground(0xD9061635, 0x665E8FD8, dp(18)));
        return card;
    }

    private LinearLayout.LayoutParams wizardCardParams(boolean landscape) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                Math.min(getResources().getDisplayMetrics().widthPixels - dp(52), landscape ? dp(620) : dp(520)),
                LinearLayout.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        return params;
    }

    private TextView wizardButton(String label, boolean primary) {
        TextView button = text(label, 16, Color.WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(false);
        button.setPadding(dp(8), dp(8), dp(8), dp(8));
        button.setBackground(roundBackground(primary ? 0xFF0878F5 : 0xFF263B62,
                primary ? 0xFF39A1FF : 0xFF536B99, dp(38)));
        button.setElevation(primary ? dp(5) : dp(2));
        button.setClickable(true);
        button.setFocusable(true);
        return button;
    }

    private void addWizardGroupTitle(LinearLayout parent, String title) {
        TextView heading = text(title, 10, 0xFF83B8FF, true);
        heading.setLetterSpacing(0.12f);
        parent.addView(heading, matchWrap());
    }

    private void addWizardVolumeRow(LinearLayout parent) {
        android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        int initial = prefs.getInt("dashboard.audio.volume", 100);
        TextView label = text("Volume audio: " + initial + "%", 12, COLOR_MUTED, false);
        parent.addView(label, matchWrap());
        SeekBar volume = new SeekBar(this);
        volume.setMax(100);
        volume.setProgress(Math.max(0, Math.min(100, initial)));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                label.setText("Volume audio: " + progress + "%");
                if (fromUser) prefs.edit().putInt("dashboard.audio.volume", progress)
                        .putBoolean("dashboard.config.pending", true).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) { }
            @Override public void onStopTrackingTouch(SeekBar seekBar) { }
        });
        parent.addView(volume, matchWrap());
    }

    private void addWizardResolutionRow(LinearLayout parent) {
        TextView title = text("Skala resolusi", 12, COLOR_MUTED, true);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(8);
        parent.addView(title, titleParams);
        String[] labels = {"50% - Ringan", "75% - Seimbang", "100% - Penuh"};
        float[] values = {0.5f, 0.75f, 1.0f};
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackground(roundBackground(0xFF10264F, 0x665B83C0, dp(10)));
        float current = PreferenceManager.getDefaultSharedPreferences(this)
                .getFloat("dashboard.graphics.resolution", 1.0f);
        int selected = current <= 0.60f ? 0 : current <= 0.85f ? 1 : 2;
        spinner.setSelection(selected);
        final boolean[] initialSelection = {true};
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parentView, View view, int position, long id) {
                if (initialSelection[0]) { initialSelection[0] = false; return; }
                PreferenceManager.getDefaultSharedPreferences(MainActivity.this).edit()
                        .putFloat("dashboard.graphics.resolution", values[position])
                        .putBoolean("dashboard.config.pending", true).apply();
            }
            @Override public void onNothingSelected(AdapterView<?> parentView) { }
        });
        LinearLayout.LayoutParams spinnerParams = matchWrap();
        spinnerParams.topMargin = dp(6);
        parent.addView(spinner, spinnerParams);
    }

    private void addWizardSpinnerRow(LinearLayout parent, String label, String preferenceKey,
                                     String[] options, String defaultValue) {
        TextView title = text(label, 13, COLOR_MUTED, true);
        parent.addView(title, matchWrap());
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setBackground(roundBackground(0xFF10264F, 0x665B83C0, dp(10)));
        String stored = PreferenceManager.getDefaultSharedPreferences(this)
                .getString(preferenceKey, defaultValue);
        int selected = 0;
        for (int i = 0; i < options.length; i++) {
            if (options[i].equalsIgnoreCase(stored)
                    || ("Otomatis".equals(options[i]) && "sensor".equalsIgnoreCase(stored))) {
                selected = i;
                break;
            }
        }
        spinner.setSelection(selected);
        final boolean[] initialSelection = {true};
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parentView, View view, int position, long id) {
                if (initialSelection[0]) { initialSelection[0] = false; return; }
                String value = options[position];
                if (VitaConfigBridge.KEY_ORIENTATION.equals(preferenceKey)) {
                    value = "Portrait".equals(value) ? "portrait"
                            : "Landscape".equals(value) ? "landscape" : "sensor";
                }
                PreferenceManager.getDefaultSharedPreferences(MainActivity.this).edit()
                        .putString(preferenceKey, value).putBoolean("dashboard.config.pending", true).apply();
                if (VitaConfigBridge.KEY_ORIENTATION.equals(preferenceKey)) applySavedOrientation();
            }
            @Override public void onNothingSelected(AdapterView<?> parentView) { }
        });
        LinearLayout.LayoutParams spinnerParams = matchWrap();
        spinnerParams.topMargin = dp(7);
        parent.addView(spinner, spinnerParams);
    }

    private void addWizardDivider(LinearLayout parent) {
        View divider = new View(this);
        divider.setBackgroundColor(0x554F6B9B);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        params.topMargin = dp(14);
        params.bottomMargin = dp(14);
        parent.addView(divider, params);
    }

    private void addSummaryLine(LinearLayout parent, String label, String value) {
        TextView line = text(label + "     " + value, 12, COLOR_MUTED, false);
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(10);
        parent.addView(line, params);
    }

    private void advanceWizard() {
        if (wizardStep == 0) {
            setWizardStep(1);
            return;
        }
        if (wizardStep == 1) {
            if (!isFirmwareInstalled()) {
                Toast.makeText(this, "Pasang firmware PS Vita terlebih dahulu.", Toast.LENGTH_LONG).show();
                return;
            }
            setWizardStep(2);
            return;
        }
        if (wizardStep == 2) {
            if (!isFirmwareInstalled()) {
                setWizardStep(1);
                Toast.makeText(this, "Firmware tidak ditemukan. Silakan pasang kembali.", Toast.LENGTH_LONG).show();
                return;
            }
            if (!VitaConfigBridge.applyBeforeLaunch(this)) {
                Toast.makeText(this, "Pengaturan gagal disimpan. Periksa ruang penyimpanan.", Toast.LENGTH_LONG).show();
                return;
            }
            setWizardStep(3);
            return;
        }
        if (!isFirmwareInstalled()) {
            setWizardStep(1);
            Toast.makeText(this, "Firmware tidak ditemukan. Silakan pasang kembali.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!VitaConfigBridge.applyBeforeLaunch(this)) {
            Toast.makeText(this, "Pengaturan gagal disimpan. Periksa ruang penyimpanan.", Toast.LENGTH_LONG).show();
            return;
        }
        PreferenceManager.getDefaultSharedPreferences(this).edit()
                .putBoolean(SETUP_COMPLETED, true)
                .putInt(SETUP_STEP, 0)
                .putBoolean(FIRMWARE_INSTALL_RUNNING, false)
                .commit();
        wizardStep = 0;
        buildDashboard();
    }

    private void consumeInstallerResult() {
        android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        if (!prefs.getBoolean(RESULT_PENDING, false)) return;
        boolean success = prefs.getBoolean(RESULT_SUCCESS, false);
        String message = prefs.getString(RESULT_MESSAGE, "Proses installer selesai.");
        prefs.edit().putBoolean(RESULT_PENDING, false)
                .putBoolean(FIRMWARE_INSTALL_RUNNING, false).apply();
        boolean firmwareDetected = isFirmwareInstalled();
        boolean anyPupPartitionDetected = isAnyPupPartitionInstalled();
        if (!isSetupCompleted() && wizardStep == 1 && success && firmwareDetected) {
            wizardStep = 2;
            prefs.edit().putInt(SETUP_STEP, wizardStep).commit();
        } else if (success && !anyPupPartitionDetected) {
            message = "Installer melaporkan selesai, tetapi tidak ada partisi PUP (os0/vs0/sa0/pd0) yang terdeteksi. Periksa log Vita3K.";
        }
        // Font-only and preinst-only PUP files are valid add-ons; they do not
        // need to contain the main os0/vs0 pair to be reported as installed.
        if (success && anyPupPartitionDetected) {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Instalasi paket PUP gagal")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    private static final class WizardProgressView extends View {
        private final PaintCompat paint = new PaintCompat();
        private final int currentStep;
        private final String[] labels = {"Welcome", "Firmware", "Settings", "Finish"};

        WizardProgressView(Activity activity, int currentStep) {
            super(activity);
            this.currentStep = currentStep;
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float density = getResources().getDisplayMetrics().density;
            float left = 28f * density;
            float right = getWidth() - left;
            float step = (right - left) / 3f;
            float cy = 29f * density;
            float radius = 22f * density;
            android.graphics.Paint p = paint.value;
            p.setAntiAlias(true);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);

            for (int i = 0; i < 3; i++) {
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(3.2f * density);
                p.setColor(i < currentStep ? 0xFF168BFF : 0xFF71809F);
                canvas.drawLine(left + i * step + radius, cy,
                        left + (i + 1) * step - radius, cy, p);
            }
            for (int i = 0; i < 4; i++) {
                float cx = left + i * step;
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setColor(i <= currentStep ? 0xFF087BFA : 0xFF07132F);
                canvas.drawCircle(cx, cy, radius - 1f, p);
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(3f * density);
                p.setColor(i <= currentStep ? 0xFF288FFF : 0xFF7785A4);
                canvas.drawCircle(cx, cy, radius, p);

                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setTextAlign(android.graphics.Paint.Align.CENTER);
                p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
                p.setTextSize(24f * density);
                p.setColor(Color.WHITE);
                canvas.drawText(Integer.toString(i + 1), cx, cy + 8f * density, p);

                p.setTypeface(Typeface.create("sans-serif", i == currentStep ? Typeface.BOLD : Typeface.NORMAL));
                p.setTextSize(12f * density);
                p.setColor(i <= currentStep ? Color.WHITE : 0xFFA8B4D3);
                canvas.drawText(labels[i], cx, 75f * density, p);
            }
        }

        private static final class PaintCompat {
            final android.graphics.Paint value = new android.graphics.Paint();
        }
    }

    private void buildDashboard() {
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(2, 7, 28));

        ImageView background = new ImageView(this);
        background.setImageResource(R.drawable.dashboard_background);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(background, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x3501081F, 0x18030B2A, 0x50010824}));
        root.addView(shade, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(22), dp(78), dp(22), dp(24));

        TextView title = text("VITA3K", landscape ? 36 : 39, COLOR_WHITE, true);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(0.12f);
        page.addView(title, wrapCenter());

        TextView subtitle = text("PLAYSTATION VITA EMULATOR", 10, COLOR_MUTED, false);
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setLetterSpacing(0.17f);
        LinearLayout.LayoutParams subtitleParams = wrapCenter();
        subtitleParams.topMargin = dp(5);
        page.addView(subtitle, subtitleParams);

        View accent = new View(this);
        accent.setBackground(roundBackground(COLOR_BLUE, COLOR_BLUE, dp(3)));
        LinearLayout.LayoutParams accentParams = new LinearLayout.LayoutParams(dp(48), dp(3));
        accentParams.gravity = Gravity.CENTER_HORIZONTAL;
        accentParams.topMargin = dp(14);
        accentParams.bottomMargin = dp(18);
        page.addView(accent, accentParams);

        if (landscape) {
            LinearLayout columns = new LinearLayout(this);
            columns.setOrientation(LinearLayout.HORIZONTAL);
            columns.setGravity(Gravity.CENTER);

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setGravity(Gravity.CENTER_VERTICAL);
            left.addView(buildStatusCard(), matchWrap());
            columns.addView(left, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout right = buildActionColumn();
            LinearLayout.LayoutParams rightParams = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            rightParams.leftMargin = dp(16);
            columns.addView(right, rightParams);
            page.addView(columns, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        } else {
            page.addView(buildStatusCard(), new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            LinearLayout actions = buildActionColumn();
            LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            actionsParams.topMargin = dp(16);
            page.addView(actions, actionsParams);
        }

        TextView footer = text("ANDROID EDITION  •  VITA3K", 9, 0x99D2E2FF, false);
        footer.setGravity(Gravity.CENTER);
        footer.setLetterSpacing(0.14f);
        LinearLayout.LayoutParams footerParams = wrapCenter();
        footerParams.topMargin = dp(18);
        page.addView(footer, footerParams);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(page);
        root.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView settingsButton = new TextView(this);
        settingsButton.setText("⋮");
        settingsButton.setTextColor(Color.WHITE);
        settingsButton.setTextSize(31);
        settingsButton.setGravity(Gravity.CENTER);
        settingsButton.setTypeface(Typeface.DEFAULT_BOLD);
        settingsButton.setContentDescription("Buka pengaturan");
        settingsButton.setBackground(roundBackground(0xB51A2A52, 0x805C8BEA, dp(30)));
        settingsButton.setElevation(dp(8));
        settingsButton.setOnClickListener(v -> new SettingsDialog(this).show());
        FrameLayout.LayoutParams settingsParams = new FrameLayout.LayoutParams(dp(54), dp(54),
                Gravity.TOP | Gravity.END);
        settingsParams.setMargins(0, dp(18), dp(18), 0);
        root.addView(settingsButton, settingsParams);

        setContentView(root);
    }

    private LinearLayout buildStatusCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(17), dp(15), dp(17), dp(15));
        card.setBackground(roundBackground(0xD90A1838, 0x775D8BD0, dp(16)));

        TextView header = text("STATUS SISTEM", 11, COLOR_MUTED, true);
        header.setLetterSpacing(0.10f);
        card.addView(header);

        boolean firmwareReady = isFirmwareInstalled();
        TextView firmware = text(firmwareReady ? "✓  Firmware PS Vita terpasang" : "!  Firmware belum terpasang",
                15, firmwareReady ? 0xFF8EF0B4 : 0xFFFFD27D, true);
        LinearLayout.LayoutParams firmwareParams = matchWrap();
        firmwareParams.topMargin = dp(9);
        card.addView(firmware, firmwareParams);

        String detail = firmwareReady
                ? "Sistem siap. Game terpasang: " + countInstalledGames()
                : "Instal firmware resmi berformat .PUP sebelum memulai emulator.";
        TextView description = text(detail, 11, COLOR_MUTED, false);
        LinearLayout.LayoutParams detailParams = matchWrap();
        detailParams.topMargin = dp(5);
        card.addView(description, detailParams);
        return card;
    }

    private LinearLayout buildActionColumn() {
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);

        LinearLayout start = actionButton("MULAI VITA3K", "Buka emulator dan daftar game", true);
        start.setOnClickListener(v -> {
            if (!isFirmwareInstalled()) showFirmwareRequiredDialog();
            else launchEmulator(new String[0]);
        });
        actions.addView(start, matchWrap());

        LinearLayout firmware = actionButton("INSTAL FIRMWARE", "Pilih file firmware .PUP", false);
        LinearLayout.LayoutParams firmwareParams = matchWrap();
        firmwareParams.topMargin = dp(10);
        actions.addView(firmware, firmwareParams);
        firmware.setOnClickListener(v -> openDocument(REQUEST_FIRMWARE));

        LinearLayout pkg = actionButton("INSTALL PACKAGE", "Pasang game dari file .PKG", false);
        LinearLayout.LayoutParams pkgParams = matchWrap();
        pkgParams.topMargin = dp(10);
        actions.addView(pkg, pkgParams);
        pkg.setEnabled(isFirmwareInstalled());
        pkg.setAlpha(isFirmwareInstalled() ? 1f : 0.48f);
        pkg.setOnClickListener(v -> {
            if (!isFirmwareInstalled()) showFirmwareRequiredDialog();
            else openDocument(REQUEST_PACKAGE);
        });
        return actions;
    }

    private LinearLayout actionButton(String label, String helper, boolean primary) {
        LinearLayout button = new LinearLayout(this);
        button.setOrientation(LinearLayout.VERTICAL);
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(dp(17), dp(13), dp(17), dp(13));
        button.setBackground(roundBackground(
                primary ? 0xE50968EF : 0xD3112854,
                primary ? 0xFF66B5FF : 0x77638EC8, dp(14)));
        button.setMinimumHeight(dp(primary ? 68 : 62));
        button.setClickable(true);
        button.setFocusable(true);
        button.setElevation(primary ? dp(7) : dp(2));

        TextView title = text(label, 14, Color.WHITE, true);
        title.setLetterSpacing(0.045f);
        TextView sub = text(helper, 10, 0xC9E0F5FF, false);
        LinearLayout.LayoutParams subParams = matchWrap();
        subParams.topMargin = dp(4);
        button.addView(title);
        button.addView(sub, subParams);
        return button;
    }

    private void showFirmwareRequiredDialog() {
        if (isFinishing() || isFirmwareInstalled()) return;
        new AlertDialog.Builder(this)
                .setTitle("Firmware diperlukan")
                .setMessage("Vita3K membutuhkan firmware PlayStation Vita sebelum game dapat dijalankan. Pilih file firmware resmi dengan format .PUP untuk memasangnya.")
                .setCancelable(true)
                .setPositiveButton("PILIH FIRMWARE", (dialog, which) -> openDocument(REQUEST_FIRMWARE))
                .setNegativeButton("NANTI", (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void openDocument(int requestCode) {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        try {
            startActivityForResult(picker, requestCode);
        } catch (RuntimeException error) {
            Toast.makeText(this, "File picker tidak tersedia di perangkat ini.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode != REQUEST_FIRMWARE && requestCode != REQUEST_PACKAGE)
                || resultCode != RESULT_OK || data == null || data.getData() == null) return;

        Uri uri = data.getData();
        String displayName = getDisplayName(uri);
        String requiredExtension = requestCode == REQUEST_FIRMWARE ? ".pup" : ".pkg";
        if (displayName == null || !displayName.toLowerCase(Locale.ROOT).endsWith(requiredExtension)) {
            Toast.makeText(this, "Pilih file dengan ekstensi " + requiredExtension.toUpperCase(Locale.ROOT), Toast.LENGTH_LONG).show();
            return;
        }

        final boolean firmwareRequest = requestCode == REQUEST_FIRMWARE;
        final android.app.ProgressDialog progress = new android.app.ProgressDialog(this);
        progress.setMessage(firmwareRequest ? "Menyalin firmware…" : "Menyalin package…");
        progress.setIndeterminate(true);
        progress.setCancelable(false);
        progress.show();
        new Thread(() -> {
            try {
                File imported = copyIntoPrivateImportDirectory(uri,
                        firmwareRequest ? "firmware.pup" : "game.pkg");
                runOnUiThread(() -> {
                    progress.dismiss();
                    if (isFinishing()) return;
                    if (firmwareRequest) {
                        PreferenceManager.getDefaultSharedPreferences(this).edit()
                                .putBoolean(FIRMWARE_INSTALL_RUNNING, true).commit();
                        Toast.makeText(this, "Firmware disalin. Memulai proses instalasi native…", Toast.LENGTH_LONG).show();
                        launchEmulator(new String[]{"--firmware", imported.getAbsolutePath()});
                    } else {
                        pendingPackageFile = imported;
                        promptForZrif();
                    }
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    progress.dismiss();
                    if (!isFinishing()) Toast.makeText(this, "Gagal menyalin file: " + error.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }, "Vita3K-FileImport").start();
    }

    private String getDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) { }
        return uri.getLastPathSegment();
    }

    private File copyIntoPrivateImportDirectory(Uri uri, String targetName) throws Exception {
        File external = getExternalFilesDir(null);
        if (external == null) throw new IllegalStateException("Penyimpanan aplikasi tidak tersedia");
        File imports = new File(external, "imports");
        if (!imports.exists() && !imports.mkdirs()) throw new IllegalStateException("Tidak dapat membuat folder imports");

        File destination = new File(imports, targetName);
        File temporary = new File(imports, targetName + ".part");
        long copied = 0;
        try (InputStream input = getContentResolver().openInputStream(uri);
             FileOutputStream output = new FileOutputStream(temporary, false)) {
            if (input == null) throw new IllegalStateException("File tidak dapat dibaca");
            byte[] buffer = new byte[1024 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
                copied += read;
            }
            output.flush();
            output.getFD().sync();
        } catch (Exception error) {
            temporary.delete();
            throw error;
        }
        if (copied <= 0) {
            temporary.delete();
            throw new IllegalStateException("File kosong");
        }
        File backup = new File(imports, targetName + ".previous");
        if (backup.exists() && !backup.delete()) {
            temporary.delete();
            throw new IllegalStateException("Tidak dapat membersihkan cadangan impor lama");
        }
        boolean movedOld = false;
        if (destination.exists()) {
            movedOld = destination.renameTo(backup);
            if (!movedOld) {
                temporary.delete();
                throw new IllegalStateException("Tidak dapat mencadangkan file impor lama");
            }
        }
        if (!temporary.renameTo(destination)) {
            temporary.delete();
            if (movedOld) backup.renameTo(destination);
            throw new IllegalStateException("Gagal menyimpan file impor");
        }
        if (backup.exists()) backup.delete();
        return destination;
    }

    private void promptForZrif() {
        if (pendingPackageFile == null) return;
        EditText input = new EditText(this);
        input.setTextSize(13);
        input.setMinLines(3);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint("Tempel kode zRIF di sini");
        int padding = dp(12);
        input.setPadding(padding, padding, padding, padding);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(20), dp(8), dp(20), 0);
        container.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(105)));
        TextView note = text("File .PKG yang memakai lisensi membutuhkan kode zRIF. Untuk lisensi .BIN/.RIF, gunakan Package Installer dari menu native Vita3K setelah menekan MULAI.",
                10, COLOR_MUTED, false);
        LinearLayout.LayoutParams noteParams = matchWrap();
        noteParams.topMargin = dp(9);
        container.addView(note, noteParams);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Lisensi Package")
                .setMessage("Masukkan zRIF untuk package yang dipilih.")
                .setView(container)
                .setCancelable(true)
                .setPositiveButton("INSTAL PACKAGE", null)
                .setNegativeButton("BATAL", (d, w) -> pendingPackageFile = null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String zrif = input.getText().toString().replaceAll("\\s+", "").trim();
            if (zrif.isEmpty()) {
                input.setError("Kode zRIF harus diisi");
                return;
            }
            File pkg = pendingPackageFile;
            pendingPackageFile = null;
            dialog.dismiss();
            launchEmulator(new String[]{"--pkg", pkg.getAbsolutePath(), "--zrif", zrif});
        }));
        dialog.show();
    }

    private boolean isFirmwareInstalled() {
        // The main firmware is complete only when both system partitions exist.
        return isPartitionInstalled("os0") && isPartitionInstalled("vs0");
    }

    private boolean isAnyPupPartitionInstalled() {
        return isPartitionInstalled("os0") || isPartitionInstalled("vs0")
                || isPartitionInstalled("sa0") || isPartitionInstalled("pd0");
    }

    private boolean isPartitionInstalled(String partition) {
        if (!"os0".equals(partition) && !"vs0".equals(partition)
                && !"sa0".equals(partition) && !"pd0".equals(partition)) return false;
        File external = getExternalFilesDir(null);
        return external != null && directoryHasFiles(new File(external, partition));
    }

    private boolean directoryHasFiles(File directory) {
        if (!directory.isDirectory()) return false;
        File[] entries = directory.listFiles();
        return entries != null && entries.length > 0;
    }

    private int countInstalledGames() {
        File external = getExternalFilesDir(null);
        if (external == null) return 0;
        // Keep dashboard game discovery aligned with Vita3K's native pref_path.
        File appRoot = new File(external, "ux0/app");
        File[] titles = appRoot.listFiles();
        if (titles == null) return 0;
        int count = 0;
        for (File title : titles) {
            if (title.isDirectory() && new File(title, "sce_sys/param.sfo").isFile()) count++;
        }
        return count;
    }

    private void launchEmulator(String[] arguments) {
        if (!VitaConfigBridge.applyBeforeLaunch(this)) {
            PreferenceManager.getDefaultSharedPreferences(this).edit()
                    .putBoolean(FIRMWARE_INSTALL_RUNNING, false).apply();
            Toast.makeText(this, "Pengaturan belum dapat disimpan. Periksa ruang penyimpanan.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            Intent intent = new Intent(this, Emulator.class);
            if (arguments != null && arguments.length > 0) {
                intent.putExtra(Emulator.EXTRA_ARGUMENTS, arguments);
            }
            startActivity(intent);
        } catch (RuntimeException error) {
            PreferenceManager.getDefaultSharedPreferences(this).edit()
                    .putBoolean(FIRMWARE_INSTALL_RUNNING, false).apply();
            Toast.makeText(this, "Emulator tidak dapat dibuka. Periksa build native Vita3K.", Toast.LENGTH_LONG).show();
        }
    }



    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return view;
    }

    private LinearLayout.LayoutParams wrapCenter() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        return params;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private GradientDrawable roundBackground(int fill, int stroke, int radiusPx) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(radiusPx);
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
