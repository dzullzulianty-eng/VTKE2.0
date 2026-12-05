package org.vita3k.emulator;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import android.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/** A compact, scrollable settings drawer with grouped emulator options. */
public final class SettingsDialog extends Dialog {
    private static final int BG = Color.rgb(7, 14, 37);
    private static final int CARD = Color.rgb(14, 27, 59);
    private static final int CARD_DARK = Color.rgb(10, 20, 46);
    private static final int TEXT = Color.rgb(244, 248, 255);
    private static final int MUTED = Color.rgb(160, 181, 217);
    private static final int BLUE = Color.rgb(35, 133, 255);
    private static final int LINE = 0x663D5C91;

    private final Context context;
    private final SharedPreferences prefs;
    private ScrollView scrollView;
    private final List<View> sectionViews = new ArrayList<>();
    private boolean changed;

    @Override
    public void dismiss() {
        if (changed) prefs.edit().putBoolean("dashboard.config.pending", true).apply();
        super.dismiss();
    }

    private void markChanged() {
        changed = true;
        prefs.edit().putBoolean("dashboard.config.pending", true).apply();
    }

    public SettingsDialog(Context context) {
        super(context);
        this.context = context;
        this.prefs = PreferenceManager.getDefaultSharedPreferences(context);
    }

    @Override
    public void show() {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        super.show();
        Window window = getWindow();
        if (window == null) return;

        boolean landscape = context.getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        int width;
        if (landscape) {
            width = Math.min(dp(620), Math.round(screenWidth * 0.76f));
        } else {
            width = Math.round(screenWidth * 0.94f);
        }

        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.dimAmount = 0.78f;
        attributes.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        window.setAttributes(attributes);
        window.setLayout(width, WindowManager.LayoutParams.MATCH_PARENT);
        setCanceledOnTouchOutside(true);
        buildContent();
    }

    private void buildContent() {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(14), dp(18), dp(16));
        panel.setBackground(panelBackground());

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("PENGATURAN", 19, TEXT, true);
        title.setLetterSpacing(0.06f);
        TextView description = text("Atur sistem Vita3K", 11, MUTED, false);
        LinearLayout.LayoutParams descriptionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descriptionParams.topMargin = dp(3);
        titles.addView(title);
        titles.addView(description, descriptionParams);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView close = text("×", 27, TEXT, false);
        close.setGravity(Gravity.CENTER);
        close.setBackground(round(0x332E4D81, 0x665A7EBC, dp(13)));
        close.setContentDescription("Tutup pengaturan");
        close.setOnClickListener(v -> dismiss());
        header.addView(close, new LinearLayout.LayoutParams(dp(44), dp(42)));
        panel.addView(header);

        View divider = new View(context);
        divider.setBackgroundColor(LINE);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.topMargin = dp(13);
        dividerParams.bottomMargin = dp(10);
        panel.addView(divider, dividerParams);

        HorizontalScrollView categoryScroll = new HorizontalScrollView(context);
        categoryScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout categories = new LinearLayout(context);
        categories.setOrientation(LinearLayout.HORIZONTAL);
        String[] categoryNames = {"AUDIO", "GRAFIK", "KONTROL", "SISTEM"};
        for (int i = 0; i < categoryNames.length; i++) {
            final int index = i;
            TextView chip = text(categoryNames[i], 10, TEXT, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(14), dp(10), dp(14), dp(10));
            chip.setBackground(round(0x332C67BE, 0x664C88D7, dp(15)));
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
            if (i > 0) chipParams.leftMargin = dp(8);
            categories.addView(chip, chipParams);
            chip.setOnClickListener(v -> {
                if (index < sectionViews.size()) {
                    View target = sectionViews.get(index);
                    scrollView.post(() -> scrollView.smoothScrollTo(0, target.getTop()));
                }
            });
        }
        categoryScroll.addView(categories);
        LinearLayout.LayoutParams categoryParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(40));
        categoryParams.bottomMargin = dp(10);
        panel.addView(categoryScroll, categoryParams);

        scrollView = new ScrollView(context);
        scrollView.setFillViewport(false);
        scrollView.setClipToPadding(false);
        scrollView.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);

        sectionViews.clear();
        sectionViews.add(buildAudioSection());
        sectionViews.add(buildGraphicsSection());
        sectionViews.add(buildControlsSection());
        sectionViews.add(buildSystemSection());
        for (View section : sectionViews) {
            LinearLayout.LayoutParams sectionParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            sectionParams.bottomMargin = dp(12);
            content.addView(section, sectionParams);
        }
        scrollView.addView(content);
        panel.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        TextView note = text("Audio dan grafik diterapkan saat emulator dijalankan kembali. Orientasi berubah langsung.",
                10, MUTED, false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(8), dp(11), dp(8), dp(8));
        panel.addView(note);

        TextView done = text("SIMPAN  •  SELESAI", 12, Color.WHITE, true);
        done.setGravity(Gravity.CENTER);
        done.setLetterSpacing(0.06f);
        done.setBackground(round(BLUE, 0xFF66B0FF, dp(14)));
        done.setOnClickListener(v -> {
            Toast.makeText(context, "Pengaturan tersimpan", Toast.LENGTH_SHORT).show();
            dismiss();
        });
        LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        doneParams.topMargin = dp(5);
        panel.addView(done, doneParams);

        setContentView(panel);
    }

    private View buildAudioSection() {
        LinearLayout card = sectionCard("AUDIO", "Volume suara dan sistem audio emulator");
        addSeekRow(card, "Volume audio", "Atur volume keluaran audio Vita3K", 0, 100,
                prefs.getInt("dashboard.audio.volume", 100), value ->
                        prefs.edit().putInt("dashboard.audio.volume", value).apply(), value -> value + "%");
        addSwitchRow(card, "NGS Audio", "Aktifkan sistem audio NGS", "dashboard.audio.ngs", true);
        return card;
    }

    private View buildGraphicsSection() {
        LinearLayout card = sectionCard("GRAFIK", "Kualitas gambar dan perilaku renderer");
        boolean vulkanSupported = context.getPackageManager().hasSystemFeature(
                "android.hardware.vulkan.version", 0x00400000);
        String[] rendererChoices = vulkanSupported ? new String[]{"Vulkan", "OpenGL"} : new String[]{"OpenGL"};
        String selectedRenderer = prefs.getString("dashboard.graphics.renderer", "Vulkan");
        if (!vulkanSupported && "Vulkan".equalsIgnoreCase(selectedRenderer)) {
            selectedRenderer = "OpenGL";
            prefs.edit().putString("dashboard.graphics.renderer", selectedRenderer).apply();
        }
        addSpinnerRow(card, "Backend renderer", "Pilih jalur grafis perangkat", rendererChoices,
                selectedRenderer, value -> prefs.edit().putString("dashboard.graphics.renderer", value).apply());
        addSeekRow(card, "Resolusi internal", "Nilai tinggi menghasilkan gambar lebih tajam dan beban lebih berat",
                0, 6, resolutionToProgress(prefs.getFloat("dashboard.graphics.resolution", 1.0f)), value ->
                        prefs.edit().putFloat("dashboard.graphics.resolution", 0.5f + value * 0.25f).apply(),
                value -> String.format(Locale.US, "%.2fx", 0.5f + value * 0.25f));
        addSwitchRow(card, "V-Sync", "Sinkronkan frame dengan refresh layar", "dashboard.graphics.vsync", true);
        addSpinnerRow(card, "Anisotropic filtering", "Detail tekstur pada sudut miring", new String[]{"1x", "2x", "4x", "8x"},
                anisotropicLabel(prefs.getInt("dashboard.graphics.anisotropic", 1)), value -> {
                    int level = Integer.parseInt(value.substring(0, value.length() - 1));
                    prefs.edit().putInt("dashboard.graphics.anisotropic", level).apply();
                });
        addSwitchRow(card, "Async shader compilation", "Kurangi jeda saat shader diproses", "dashboard.graphics.async", true);
        return card;
    }

    private View buildControlsSection() {
        LinearLayout card = sectionCard("KONTROL", "Atur tombol sentuh di layar permainan");
        addSwitchRow(card, "Tampilkan kontrol sentuh", "Tampilkan tombol virtual saat bermain", "dashboard.controls.overlay", true);
        addSeekRow(card, "Ukuran tombol", "Skala seluruh kontrol virtual", 0, 15,
                scaleToProgress(prefs.getFloat("dashboard.controls.scale", 1.0f)), value ->
                        prefs.edit().putFloat("dashboard.controls.scale", 0.25f + value * 0.25f).apply(),
                value -> String.format(Locale.US, "%.2fx", 0.25f + value * 0.25f));
        addSeekRow(card, "Transparansi tombol", "Atur tingkat keterlihatan kontrol", 0, 100,
                prefs.getInt("dashboard.controls.opacity", 100), value ->
                        prefs.edit().putInt("dashboard.controls.opacity", value).apply(), value -> value + "%");
        addSwitchRow(card, "Tombol layar sentuh depan/belakang", "Tampilkan tombol untuk mengganti layar sentuh", "dashboard.controls.touchswitch", false);
        return card;
    }

    private View buildSystemSection() {
        LinearLayout card = sectionCard("SISTEM", "Proses emulasi dan orientasi antarmuka");
        // This Android build sets USE_UNICORN=FALSE in the root CMake project.
        // Do not show an unavailable backend in the dashboard.
        addSpinnerRow(card, "CPU backend", "Backend CPU yang tersedia pada build Android ini", new String[]{"Dynarmic"},
                "Dynarmic", value -> prefs.edit().putString("dashboard.system.cpu", "Dynarmic").apply());
        addSwitchRow(card, "Optimasi CPU", "Aktifkan optimasi backend CPU bila didukung", "dashboard.system.cpuopt", true);

        String[] orientations = {"Ikuti rotasi perangkat", "Portrait", "Landscape"};
        String current = prefs.getString(VitaConfigBridge.KEY_ORIENTATION, "sensor");
        String selected = "portrait".equals(current) ? "Portrait"
                : "landscape".equals(current) ? "Landscape" : orientations[0];
        addSpinnerRow(card, "Orientasi layar", "Pilih otomatis atau kunci arah layar", orientations, selected, value -> {
            String mode = "Portrait".equals(value) ? "portrait"
                    : "Landscape".equals(value) ? "landscape" : "sensor";
            prefs.edit().putString(VitaConfigBridge.KEY_ORIENTATION, mode).apply();
            applyOrientation(mode);
        });
        return card;
    }

    private void applyOrientation(String mode) {
        if (!(context instanceof android.app.Activity)) return;
        android.app.Activity activity = (android.app.Activity) context;
        if ("portrait".equals(mode)) {
            activity.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else if ("landscape".equals(mode)) {
            activity.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        } else {
            activity.setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        }
    }

    private LinearLayout sectionCard(String title, String subtitle) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(15), dp(15), dp(13));
        card.setBackground(round(CARD, LINE, dp(17)));

        TextView heading = text(title, 12, Color.rgb(105, 173, 255), true);
        heading.setLetterSpacing(0.12f);
        card.addView(heading);
        TextView sub = text(subtitle, 10, MUTED, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = dp(4);
        subParams.bottomMargin = dp(5);
        card.addView(sub, subParams);
        return card;
    }

    private void addSwitchRow(LinearLayout card, String title, String subtitle,
                              String preferenceKey, boolean defaultValue) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(title, 12, TEXT, true));
        TextView details = text(subtitle, 10, MUTED, false);
        LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        detailsParams.topMargin = dp(3);
        labels.addView(details, detailsParams);
        row.addView(labels, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        Switch toggle = new Switch(context);
        toggle.setChecked(prefs.getBoolean(preferenceKey, defaultValue));
        toggle.setThumbTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{BLUE, 0xFFBBC9E2}));
        toggle.setTrackTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{0xAA2A82F4, 0xFF53627C}));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            markChanged();
            prefs.edit().putBoolean(preferenceKey, checked).apply();
        });
        row.addView(toggle, new LinearLayout.LayoutParams(dp(54), dp(42)));
        card.addView(row);
        addThinDivider(card);
    }

    private void addSeekRow(LinearLayout card, String title, String subtitle,
                            int min, int max, int initial, IntConsumer onChanged,
                            ValueFormatter formatter) {
        LinearLayout block = new LinearLayout(context);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(0, dp(9), 0, dp(7));

        LinearLayout heading = new LinearLayout(context);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = text(title, 12, TEXT, true);
        heading.addView(label, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView value = text(formatter.format(initial), 11, Color.rgb(103, 177, 255), true);
        heading.addView(value);
        block.addView(heading);

        TextView detail = text(subtitle, 10, MUTED, false);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = dp(3);
        block.addView(detail, detailParams);

        SeekBar seek = new SeekBar(context);
        seek.setMax(Math.max(1, max - min));
        seek.setProgress(Math.max(0, Math.min(max - min, initial - min)));
        seek.setProgressTintList(ColorStateList.valueOf(BLUE));
        seek.setThumbTintList(ColorStateList.valueOf(Color.rgb(220, 238, 255)));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0xFF435475));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int actual = progress + min;
                value.setText(formatter.format(actual));
                if (fromUser) {
                    markChanged();
                    onChanged.accept(actual);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        LinearLayout.LayoutParams seekParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(34));
        seekParams.topMargin = dp(4);
        block.addView(seek, seekParams);
        card.addView(block);
        addThinDivider(card);
    }

    private void addSpinnerRow(LinearLayout card, String title, String subtitle,
                               String[] choices, String selected, StringConsumer onSelected) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(10), 0, dp(9));
        row.addView(text(title, 12, TEXT, true));
        TextView detail = text(subtitle, 10, MUTED, false);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = dp(3);
        row.addView(detail, detailParams);

        Spinner spinner = new Spinner(context);
        spinner.setAdapter(new DarkSpinnerAdapter(context, choices));
        int selectedIndex = 0;
        for (int i = 0; i < choices.length; i++) {
            if (choices[i].equals(selected)) selectedIndex = i;
        }
        spinner.setSelection(selectedIndex);
        spinner.setPopupBackgroundDrawable(round(CARD_DARK, LINE, dp(12)));
        spinner.setPadding(dp(8), 0, dp(30), 0);
        spinner.setBackground(round(CARD_DARK, 0xFF35517F, dp(10)));
        FrameLayout spinnerFrame = new FrameLayout(context);
        spinnerFrame.addView(spinner, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        TextView arrow = text("⌄", 18, MUTED, true);
        arrow.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams arrowParams = new FrameLayout.LayoutParams(dp(38),
                FrameLayout.LayoutParams.MATCH_PARENT, Gravity.END | Gravity.CENTER_VERTICAL);
        arrow.setClickable(false);
        spinnerFrame.addView(arrow, arrowParams);
        final boolean[] firstSelection = {true};
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view,
                                                 int position, long id) {
                if (firstSelection[0]) {
                    firstSelection[0] = false;
                    return;
                }
                markChanged();
                onSelected.accept(choices[position]);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        LinearLayout.LayoutParams spinnerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(43));
        spinnerParams.topMargin = dp(8);
        row.addView(spinnerFrame, spinnerParams);
        card.addView(row);
        addThinDivider(card);
    }

    private void addThinDivider(LinearLayout parent) {
        View divider = new View(context);
        divider.setBackgroundColor(0x332E4C7B);
        parent.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setIncludeFontPadding(true);
        return view;
    }

    private GradientDrawable panelBackground() {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(BG);
        drawable.setCornerRadius(dp(24));
        drawable.setStroke(dp(1), 0xAA284577);
        return drawable;
    }

    private GradientDrawable round(int fill, int stroke, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(radius);
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private int resolutionToProgress(float value) {
        return Math.max(0, Math.min(6, Math.round((value - 0.5f) / 0.25f)));
    }

    private int scaleToProgress(float value) {
        return Math.max(0, Math.min(15, Math.round((value - 0.25f) / 0.25f)));
    }

    private String anisotropicLabel(int value) {
        return value + "x";
    }

    private interface ValueFormatter { String format(int value); }
    private interface StringConsumer { void accept(String value); }

    private static final class DarkSpinnerAdapter extends ArrayAdapter<String> {
        private final Context context;
        DarkSpinnerAdapter(Context context, String[] values) {
            super(context, android.R.layout.simple_spinner_item, values);
            this.context = context;
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        }

        @Override public View getView(int position, View convertView, android.view.ViewGroup parent) {
            return makeTextView(position, false);
        }

        @Override public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
            return makeTextView(position, true);
        }

        private TextView makeTextView(int position, boolean dropdown) {
            TextView view = new TextView(context);
            view.setText(getItem(position));
            view.setTextColor(TEXT);
            view.setTextSize(12);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setPadding(dp(12), dp(dropdown ? 11 : 8), dp(12), dp(dropdown ? 11 : 8));
            if (dropdown) view.setBackgroundColor(CARD_DARK);
            return view;
        }

        private int dp(float value) {
            return Math.round(value * context.getResources().getDisplayMetrics().density);
        }
    }
}
