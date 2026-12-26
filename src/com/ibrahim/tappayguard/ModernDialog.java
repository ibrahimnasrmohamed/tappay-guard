package com.ibrahim.tappayguard;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sleek dark rounded bottom-sheet-style dialogs with full Arabic (RTL) & English (LTR) support.
 */
public class ModernDialog {

    public interface BankSaveCallback {
        void onSave(List<PayModeController.BankApp> selected);
    }

    public interface ManualPairCallback {
        void onSubmit(int port, String code);
    }

    public static class PickerItem {
        public final String label;
        public final String pkg;
        public final boolean recommended;
        public boolean checked;

        public PickerItem(String label, String pkg, boolean recommended, boolean checked) {
            this.label = label;
            this.pkg = pkg;
            this.recommended = recommended;
            this.checked = checked;
        }
    }

    private static Dialog createBaseDialog(Activity act, View content) {
        Dialog dlg = new Dialog(act);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(content);
        dlg.setCancelable(true);
        dlg.setCanceledOnTouchOutside(true);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = WindowManager.LayoutParams.MATCH_PARENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.dimAmount = 0.68f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        return dlg;
    }

    private static LinearLayout createSheetRoot(Activity act) {
        LinearLayout outer = new LinearLayout(act);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(act, 12), dp(act, 12), dp(act, 12), dp(act, 16));

        LinearLayout sheet = new LinearLayout(act);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackgroundResource(R.drawable.bg_dialog);
        sheet.setPadding(dp(act, 20), dp(act, 12), dp(act, 20), dp(act, 18));
        sheet.setLayoutDirection(Lang.isEn(act) ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);

        View handle = new View(act);
        GradientDrawable hBg = new GradientDrawable();
        hBg.setColor(Color.parseColor("#334155"));
        hBg.setCornerRadius(dp(act, 4));
        handle.setBackground(hBg);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(dp(act, 40), dp(act, 4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(act, 14);
        sheet.addView(handle, hlp);

        outer.addView(sheet, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        outer.setTag(sheet);
        return outer;
    }

    private static void addHeader(Activity act, LinearLayout sheet, String title, String subtitle) {
        TextView tvTitle = new TextView(act);
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.parseColor("#F8FAFC"));
        tvTitle.setTextSize(18f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        sheet.addView(tvTitle);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView tvSub = new TextView(act);
            tvSub.setText(subtitle);
            tvSub.setTextColor(Color.parseColor("#94A3B8"));
            tvSub.setTextSize(12f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(act, 4);
            sheet.addView(tvSub, lp);
        }
    }

    private static Button makeButton(Activity act, String text, int bgRes, String textColorHex, int heightDp) {
        Button b = new Button(act);
        b.setText(text);
        b.setAllCaps(false);
        b.setStateListAnimator(null);
        b.setTextColor(Color.parseColor(textColorHex));
        b.setTextSize(13.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackgroundResource(bgRes);
        b.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, heightDp)));
        return b;
    }

    public static void showBatteryHealth(Activity act, Runnable onEnable, Runnable onOpenSettings) {
        LinearLayout outer = createSheetRoot(act);
        LinearLayout sheet = (LinearLayout) outer.getTag();
        addHeader(act, sheet,
                Lang.t(act, "صحة البطارية والشحن المتقدم", "Battery Health & Smart Charging"),
                Lang.t(act, "تفعيل الميزات المخفية على أجهزة Honor / MagicOS",
                        "Unlock hidden Battery Health & charging features on Honor / MagicOS"));

        Intent st = act.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = -1;
        float tempC = 0f;
        float voltV = 0f;
        if (st != null) {
            int raw = st.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = st.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            if (raw >= 0 && scale > 0) level = (raw * 100) / scale;
            tempC = st.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            voltV = st.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f;
        }
        int healthVal = BatteryHealthHelper.getCurrentHealthValue(act);

        LinearLayout statsRow = new LinearLayout(act);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.topMargin = dp(act, 14);
        srLp.bottomMargin = dp(act, 12);
        sheet.addView(statsRow, srLp);

        statsRow.addView(makeStatTile(act, level >= 0 ? (level + "%") : "—", Lang.t(act, "الشحن", "Charge"), "#34D399", true));
        statsRow.addView(makeStatTile(act, String.format(Locale.ROOT, "%.1f°C", tempC), Lang.t(act, "الحرارة", "Temp"), "#60A5FA", true));
        statsRow.addView(makeStatTile(act, String.format(Locale.ROOT, "%.2fV", voltV), Lang.t(act, "الفولت", "Voltage"), "#FBBF24", false));

        LinearLayout statusBox = new LinearLayout(act);
        statusBox.setOrientation(LinearLayout.VERTICAL);
        statusBox.setBackgroundResource(R.drawable.bg_stat_tile);
        statusBox.setPadding(dp(act, 14), dp(act, 12), dp(act, 14), dp(act, 12));
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.bottomMargin = dp(act, 14);
        sheet.addView(statusBox, sbLp);

        addStatusLine(act, statusBox, Lang.t(act, "حالة صحة البطارية (النظام)", "System Battery Health"),
                healthVal > 0 ? (healthVal + "% ✓") : Lang.t(act, "غير مفعّلة", "Disabled"), healthVal > 0);
        boolean active = BatteryHealthHelper.isFeatureActive(act);
        addStatusLine(act, statusBox, Lang.t(act, "ميزات البطارية والشحن الذكي", "Smart Charging Features"),
                active ? Lang.t(act, "مفعّلة ✓", "Enabled ✓") : Lang.t(act, "مقفولة", "Off"), active);

        TextView note = new TextView(act);
        note.setText(Lang.t(act,
                "ملحوظة: النسبة الظاهرة في البداية (100%) بتفتحلك القائمة وخيارات حماية البطارية والشحن الذكي، وبعدها النظام نفسه يحدّثها حسب دورات الشحن لو جهازك بيدعم حساس السعة.",
                "Note: The initial 100% value unlocks the hidden Battery Health & 80% protection menu; the OS updates it over charge cycles if supported by your battery fuel-gauge."));
        note.setTextColor(Color.parseColor("#94A3B8"));
        note.setTextSize(11f);
        note.setLineSpacing(dp(act, 2), 1f);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.topMargin = dp(act, 8);
        statusBox.addView(note, nLp);

        Dialog dlg = createBaseDialog(act, outer);

        Button btnEnable = makeButton(act,
                Lang.t(act, "تفعيل صحة البطارية والشحن المتقدم (13 إعداد)", "Enable Battery Health & Smart Charging (13 keys)"),
                R.drawable.bg_btn_pay, "#FFFFFF", 48);
        btnEnable.setOnClickListener(v -> {
            dlg.dismiss();
            onEnable.run();
        });
        sheet.addView(btnEnable);

        LinearLayout row2 = new LinearLayout(act);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = dp(act, 8);
        sheet.addView(row2, r2Lp);

        Button btnSettings = makeButton(act, Lang.t(act, "فتح إعدادات البطارية", "Open Battery Settings"), R.drawable.bg_pill_on, "#E0F2FE", 42);
        LinearLayout.LayoutParams bsLp = new LinearLayout.LayoutParams(0, dp(act, 42), 1.3f);
        bsLp.setMarginEnd(dp(act, 8));
        btnSettings.setLayoutParams(bsLp);
        btnSettings.setOnClickListener(v -> {
            dlg.dismiss();
            onOpenSettings.run();
        });
        row2.addView(btnSettings);

        Button btnClose = makeButton(act, Lang.t(act, "إغلاق", "Close"), R.drawable.bg_chip_idle, "#CBD5E1", 42);
        btnClose.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 42), 0.7f));
        btnClose.setOnClickListener(v -> dlg.dismiss());
        row2.addView(btnClose);

        dlg.show();
    }

    public static void showGuide(Activity act, Runnable onOpenDevSettings) {
        final boolean en = Lang.isEn(act);
        final int[] stepRes = en
                ? new int[]{
                        R.drawable.img_step_1_en, R.drawable.img_step_2_en, R.drawable.img_step_3_en,
                        R.drawable.img_step_4_en, R.drawable.img_step_5_en, R.drawable.img_step_6_en
                }
                : new int[]{
                        R.drawable.img_step_1, R.drawable.img_step_2, R.drawable.img_step_3,
                        R.drawable.img_step_4, R.drawable.img_step_5, R.drawable.img_step_6
                };
        final int[] curIdx = new int[]{0};

        LinearLayout outer = createSheetRoot(act);
        LinearLayout sheet = (LinearLayout) outer.getTag();
        addHeader(act, sheet,
                en ? "Visual Setup Guide (6 Steps)" : "التعليمات المصوّرة (6 خطوات)",
                en ? "Swipe or tap 1–6 to see every screen from setup to 1-tap payments"
                        : "قلّب بين الـ 6 صور من أول فتح التطبيق لحد ما يرجع يشتغل للأبد");

        LinearLayout imgCard = new LinearLayout(act);
        imgCard.setOrientation(LinearLayout.VERTICAL);
        imgCard.setBackgroundResource(R.drawable.bg_stat_tile);
        imgCard.setPadding(dp(act, 6), dp(act, 6), dp(act, 6), dp(act, 8));

        ImageView iv = new ImageView(act);
        iv.setImageResource(stepRes[0]);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imgCard.addView(iv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 360)));

        TextView tapHint = new TextView(act);
        tapHint.setText(en ? "Tap image to view fullscreen" : "اضغط على الصورة لتكبيرها ملء الشاشة");
        tapHint.setTextColor(Color.parseColor("#34D399"));
        tapHint.setTextSize(11.5f);
        tapHint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams thLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        thLp.topMargin = dp(act, 6);
        imgCard.addView(tapHint, thLp);

        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        icLp.topMargin = dp(act, 12);
        icLp.bottomMargin = dp(act, 10);
        sheet.addView(imgCard, icLp);

        LinearLayout dotsRow = new LinearLayout(act);
        dotsRow.setOrientation(LinearLayout.HORIZONTAL);
        dotsRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams drLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        drLp.bottomMargin = dp(act, 10);
        sheet.addView(dotsRow, drLp);

        final Button[] stepChips = new Button[stepRes.length];
        for (int i = 0; i < stepRes.length; i++) {
            Button chip = new Button(act);
            chip.setText(String.valueOf(i + 1));
            chip.setAllCaps(false);
            chip.setStateListAnimator(null);
            chip.setTextSize(13f);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, dp(act, 34), 1f);
            if (i < stepRes.length - 1) clp.setMarginEnd(dp(act, 5));
            dotsRow.addView(chip, clp);
            stepChips[i] = chip;
        }

        LinearLayout navRow = new LinearLayout(act);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams nrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nrLp.bottomMargin = dp(act, 10);
        sheet.addView(navRow, nrLp);

        Button btnPrev = makeButton(act, en ? "◂ Prev" : "▸ السابق", R.drawable.bg_chip_idle, "#E2E8F0", 42);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(0, dp(act, 42), 1f);
        prLp.setMarginEnd(dp(act, 8));
        btnPrev.setLayoutParams(prLp);
        navRow.addView(btnPrev);

        Button btnNext = makeButton(act, en ? "Next (2/6) ▸" : "التالي (2/6) ◂", R.drawable.bg_btn_pay, "#FFFFFF", 42);
        btnNext.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 42), 1.3f));
        navRow.addView(btnNext);

        Runnable renderStep = () -> {
            int i = curIdx[0];
            iv.setImageResource(stepRes[i]);
            for (int k = 0; k < stepChips.length; k++) {
                boolean active = (k == i);
                stepChips[k].setBackgroundResource(active ? R.drawable.bg_chip_selected : R.drawable.bg_chip_idle);
                stepChips[k].setTextColor(Color.parseColor(active ? "#FFFFFF" : "#94A3B8"));
            }
            btnPrev.setEnabled(i > 0);
            btnPrev.setAlpha(i > 0 ? 1f : 0.4f);
            if (i < stepRes.length - 1) {
                btnNext.setText(en ? ("Next (" + (i + 2) + "/6) ▸") : ("التالي (" + (i + 2) + "/6) ◂"));
            } else {
                btnNext.setText(en ? "Restart (1/6) ↺" : "البداية (1/6) ↺");
            }
        };

        for (int i = 0; i < stepChips.length; i++) {
            final int idx = i;
            stepChips[i].setOnClickListener(v -> {
                curIdx[0] = idx;
                renderStep.run();
            });
        }
        btnPrev.setOnClickListener(v -> {
            if (curIdx[0] > 0) {
                curIdx[0]--;
                renderStep.run();
            }
        });
        btnNext.setOnClickListener(v -> {
            curIdx[0] = (curIdx[0] + 1) % stepRes.length;
            renderStep.run();
        });
        imgCard.setOnClickListener(v -> showFullscreenGallery(act, stepRes, curIdx[0]));
        renderStep.run();

        Dialog dlg = createBaseDialog(act, outer);

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        sheet.addView(row);

        Button btnDev = makeButton(act, en ? "Open Developer Options" : "افتح خيارات المطور", R.drawable.bg_pill_on, "#E0F2FE", 44);
        LinearLayout.LayoutParams devLp = new LinearLayout.LayoutParams(0, dp(act, 44), 1.2f);
        devLp.setMarginEnd(dp(act, 8));
        btnDev.setLayoutParams(devLp);
        btnDev.setOnClickListener(v -> {
            dlg.dismiss();
            onOpenDevSettings.run();
        });
        row.addView(btnDev);

        Button btnOk = makeButton(act, en ? "Close" : "إغلاق", R.drawable.bg_chip_idle, "#CBD5E1", 44);
        btnOk.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 44), 0.8f));
        btnOk.setOnClickListener(v -> dlg.dismiss());
        row.addView(btnOk);

        dlg.show();
    }

    public static void showFullscreenGallery(Activity act, int[] resIds, int startIndex) {
        final boolean en = Lang.isEn(act);
        final int[] idx = new int[]{startIndex};
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#F5070B14"));
        root.setPadding(dp(act, 10), dp(act, 28), dp(act, 10), dp(act, 24));
        root.setLayoutDirection(en ? View.LAYOUT_DIRECTION_LTR : View.LAYOUT_DIRECTION_RTL);

        ScrollView sc = new ScrollView(act);
        ImageView iv = new ImageView(act);
        iv.setImageResource(resIds[idx[0]]);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        sc.addView(iv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sc, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Dialog dlg = new Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setContentView(root);
        dlg.setCancelable(true);

        LinearLayout nav = new LinearLayout(act);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.topMargin = dp(act, 10);
        root.addView(nav, nLp);

        Button btnPrev = makeButton(act, en ? "◂ Prev" : "▸ السابق", R.drawable.bg_chip_idle, "#E2E8F0", 44);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(act, 44), 1f);
        pLp.setMarginEnd(dp(act, 6));
        btnPrev.setLayoutParams(pLp);
        nav.addView(btnPrev);

        Button btnNext = makeButton(act, en ? "Next ▸" : "التالي ◂", R.drawable.bg_btn_pay, "#FFFFFF", 44);
        LinearLayout.LayoutParams nxLp = new LinearLayout.LayoutParams(0, dp(act, 44), 1f);
        nxLp.setMarginEnd(dp(act, 6));
        btnNext.setLayoutParams(nxLp);
        nav.addView(btnNext);

        Button btnClose = makeButton(act, en ? "Close" : "إغلاق", R.drawable.bg_pill_warn, "#FEF3C7", 44);
        btnClose.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 44), 0.7f));
        nav.addView(btnClose);

        Runnable sync = () -> {
            iv.setImageResource(resIds[idx[0]]);
            btnPrev.setEnabled(idx[0] > 0);
            btnPrev.setAlpha(idx[0] > 0 ? 1f : 0.4f);
            if (idx[0] < resIds.length - 1) {
                btnNext.setText(en
                        ? ("Next (" + (idx[0] + 2) + "/" + resIds.length + ") ▸")
                        : ("التالي (" + (idx[0] + 2) + "/" + resIds.length + ") ◂"));
            } else {
                btnNext.setText(en ? "Restart ↺" : "البداية ↺");
            }
        };

        btnPrev.setOnClickListener(v -> { if (idx[0] > 0) { idx[0]--; sync.run(); } });
        btnNext.setOnClickListener(v -> { idx[0] = (idx[0] + 1) % resIds.length; sync.run(); });
        btnClose.setOnClickListener(v -> dlg.dismiss());
        sync.run();

        dlg.show();
    }

    public static void showLog(Activity act, String logText, Runnable onCopy, Runnable onClear) {
        LinearLayout outer = createSheetRoot(act);
        LinearLayout sheet = (LinearLayout) outer.getTag();
        addHeader(act, sheet,
                Lang.t(act, "سجل العمليات التشخيصي", "Diagnostic Activity Log"),
                Lang.t(act, "تتبع دقيق لكل عملية قفل ورجوع قبل وبعد", "Exact before/after readback for every toggle"));

        ScrollView scroll = new ScrollView(act);
        scroll.setBackgroundResource(R.drawable.bg_stat_tile);
        scroll.setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10));

        TextView tv = new TextView(act);
        tv.setText(logText);
        tv.setTextColor(Color.parseColor("#CBD5E1"));
        tv.setTextSize(11f);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        tv.setLineSpacing(dp(act, 3), 1f);
        scroll.addView(tv);

        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 240));
        scLp.topMargin = dp(act, 12);
        scLp.bottomMargin = dp(act, 12);
        sheet.addView(scroll, scLp);

        Dialog dlg = createBaseDialog(act, outer);

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        sheet.addView(row);

        Button btnCopy = makeButton(act, Lang.t(act, "نسخ", "Copy"), R.drawable.bg_pill_on, "#E0F2FE", 42);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, dp(act, 42), 1f);
        cLp.setMarginEnd(dp(act, 6));
        btnCopy.setLayoutParams(cLp);
        btnCopy.setOnClickListener(v -> onCopy.run());
        row.addView(btnCopy);

        Button btnClear = makeButton(act, Lang.t(act, "مسح", "Clear"), R.drawable.bg_pill_warn, "#FEF3C7", 42);
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(0, dp(act, 42), 1f);
        clLp.setMarginEnd(dp(act, 6));
        btnClear.setLayoutParams(clLp);
        btnClear.setOnClickListener(v -> {
            onClear.run();
            dlg.dismiss();
        });
        row.addView(btnClear);

        Button btnClose = makeButton(act, Lang.t(act, "إغلاق", "Close"), R.drawable.bg_chip_idle, "#CBD5E1", 42);
        btnClose.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 42), 1f));
        btnClose.setOnClickListener(v -> dlg.dismiss());
        row.addView(btnClose);

        dlg.show();
    }

    public static void showBankPicker(Activity act, List<PickerItem> items, BankSaveCallback cb) {
        LinearLayout outer = createSheetRoot(act);
        LinearLayout sheet = (LinearLayout) outer.getTag();
        addHeader(act, sheet,
                Lang.t(act, "اختيار التطبيقات البنكية", "Select Banking Apps"),
                Lang.t(act, "علّم على التطبيقات اللي عايزها في الشريط السريع", "Pick apps to show in the Quick Bank Launcher"));

        ScrollView scroll = new ScrollView(act);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);

        LinearLayout.LayoutParams scLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(act, 320));
        scLp.topMargin = dp(act, 12);
        scLp.bottomMargin = dp(act, 12);
        sheet.addView(scroll, scLp);

        ColorStateList tint = ColorStateList.valueOf(Color.parseColor("#10B981"));
        for (int i = 0; i < items.size(); i++) {
            final PickerItem item = items.get(i);
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_stat_tile);
            row.setPadding(dp(act, 12), dp(act, 8), dp(act, 12), dp(act, 8));

            CheckBox check = new CheckBox(act);
            check.setChecked(item.checked);
            check.setButtonTintList(tint);
            check.setText((item.recommended ? "★ " : "") + item.label);
            check.setTextColor(Color.parseColor("#F1F5F9"));
            check.setTextSize(13.5f);
            check.setOnCheckedChangeListener((b, isChecked) -> item.checked = isChecked);

            row.addView(check, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.setOnClickListener(v -> check.setChecked(!check.isChecked()));

            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rlp.topMargin = dp(act, 6);
            list.addView(row, rlp);
        }

        Dialog dlg = createBaseDialog(act, outer);

        LinearLayout btns = new LinearLayout(act);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        sheet.addView(btns);

        Button btnSave = makeButton(act, Lang.t(act, "حفظ الاختيارات", "Save Selection"), R.drawable.bg_btn_pay, "#FFFFFF", 46);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, dp(act, 46), 1.4f);
        sLp.setMarginEnd(dp(act, 8));
        btnSave.setLayoutParams(sLp);
        btnSave.setOnClickListener(v -> {
            List<PayModeController.BankApp> selected = new ArrayList<>();
            for (PickerItem item : items) {
                if (item.checked) {
                    selected.add(new PayModeController.BankApp(item.pkg, item.label));
                }
            }
            dlg.dismiss();
            cb.onSave(selected);
        });
        btns.addView(btnSave);

        Button btnCancel = makeButton(act, Lang.t(act, "إلغاء", "Cancel"), R.drawable.bg_chip_idle, "#CBD5E1", 46);
        btnCancel.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 46), 0.7f));
        btnCancel.setOnClickListener(v -> dlg.dismiss());
        btns.addView(btnCancel);

        dlg.show();
    }

    public static void showConfirmAction(Activity act, String title, String message, String primaryText, Runnable onPrimary) {
        LinearLayout outer = createSheetRoot(act);
        LinearLayout sheet = (LinearLayout) outer.getTag();
        addHeader(act, sheet, title, null);

        TextView tv = new TextView(act);
        tv.setText(message);
        tv.setTextColor(Color.parseColor("#CBD5E1"));
        tv.setTextSize(13f);
        tv.setLineSpacing(dp(act, 3), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(act, 10);
        lp.bottomMargin = dp(act, 16);
        sheet.addView(tv, lp);

        Dialog dlg = createBaseDialog(act, outer);

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        sheet.addView(row);

        Button btnPrimary = makeButton(act, primaryText, R.drawable.bg_btn_pay, "#FFFFFF", 44);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(act, 44), 1.3f);
        pLp.setMarginEnd(dp(act, 8));
        btnPrimary.setLayoutParams(pLp);
        btnPrimary.setOnClickListener(v -> {
            dlg.dismiss();
            onPrimary.run();
        });
        row.addView(btnPrimary);

        Button btnCancel = makeButton(act, Lang.t(act, "إلغاء", "Cancel"), R.drawable.bg_chip_idle, "#CBD5E1", 44);
        btnCancel.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 44), 0.7f));
        btnCancel.setOnClickListener(v -> dlg.dismiss());
        row.addView(btnCancel);

        dlg.show();
    }

    public static void showWirelessWizard(Activity act, Runnable onOpenDevSettings, Runnable onManual) {
        LinearLayout outer = createSheetRoot(act);
        LinearLayout sheet = (LinearLayout) outer.getTag();
        addHeader(act, sheet,
                Lang.t(act, "التفعيل المباشر بدون كمبيوتر", "Direct Wireless Activation"),
                Lang.t(act, "مُفعِّل لاسلكي مدمج — يعمل على أندرويد 11+ مرة واحدة فقط",
                        "Built-in Android 11+ wireless pairing — one-time setup, no PC needed"));

        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.topMargin = dp(act, 14);
        lLp.bottomMargin = dp(act, 14);
        sheet.addView(list, lLp);

        addGuideStep(act, list, "1",
                Lang.t(act, "افتح التصحيح اللاسلكي", "Enable Wireless Debugging"),
                Lang.t(act, "دوس «افتح خيارات المطور» تحت، فعّل «التصحيح اللاسلكي» (لازم تكون على Wi-Fi)، وادخل عليه.",
                        "Tap \"Open Developer Options\" below, turn ON Wireless Debugging (Wi-Fi required), and open it."));
        addGuideStep(act, list, "2",
                Lang.t(act, "اختار «إقران الجهاز برمز إقران»", "Tap \"Pair device with pairing code\""),
                Lang.t(act, "هيظهرلك كود من 6 أرقام، وفي نفس اللحظة هيظهرلك إشعار من تطبيقنا في الشريط العلوي.",
                        "A 6-digit code will appear and our app's notification will immediately pop up."));
        addGuideStep(act, list, "3",
                Lang.t(act, "اكتب الـ 6 أرقام في الإشعار", "Enter the 6 digits in the notification"),
                Lang.t(act, "اسحب شريط الإشعارات، دوس «أدخل الكود» واكتب الـ 6 أرقام — التطبيق هيفعّل نفسه تلقائياً في ثانيتين!",
                        "Pull down the shade, tap \"Enter Code\", type the 6 digits — permissions activate automatically in 2 seconds!"));

        Dialog dlg = createBaseDialog(act, outer);

        Button btnOpen = makeButton(act, Lang.t(act, "افتح خيارات المطور الآن", "Open Developer Options Now"), R.drawable.bg_btn_pay, "#FFFFFF", 48);
        btnOpen.setOnClickListener(v -> {
            dlg.dismiss();
            onOpenDevSettings.run();
        });
        sheet.addView(btnOpen);

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = dp(act, 8);
        sheet.addView(row, rLp);

        Button btnManual = makeButton(act, Lang.t(act, "إدخال البورت والكود يدوياً", "Enter Port & Code Manually"), R.drawable.bg_pill_on, "#E0F2FE", 42);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, dp(act, 42), 1.3f);
        mLp.setMarginEnd(dp(act, 8));
        btnManual.setLayoutParams(mLp);
        btnManual.setOnClickListener(v -> {
            dlg.dismiss();
            onManual.run();
        });
        row.addView(btnManual);

        Button btnClose = makeButton(act, Lang.t(act, "إغلاق", "Close"), R.drawable.bg_chip_idle, "#CBD5E1", 42);
        btnClose.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 42), 0.7f));
        btnClose.setOnClickListener(v -> dlg.dismiss());
        row.addView(btnClose);

        dlg.show();
    }

    public static void showManualPairInput(Activity act, int prefillPort, String prefillCode, ManualPairCallback cb) {
        LinearLayout outer = createSheetRoot(act);
        LinearLayout sheet = (LinearLayout) outer.getTag();
        addHeader(act, sheet,
                Lang.t(act, "إدخال كود الإقران يدوياً", "Manual Pairing Code Entry"),
                Lang.t(act, "البورت والكود المنسوخ بيتملوا تلقائياً لو متاحين — عدّلهم لو محتاج",
                        "Detected port & copied code auto-fill when available"));

        EditText etPort = new EditText(act);
        etPort.setHint(Lang.t(act, "رقم البورت (مثال: 37419)", "Pairing Port (e.g. 37419)"));
        if (prefillPort > 0) etPort.setText(String.valueOf(prefillPort));
        etPort.setHintTextColor(Color.parseColor("#64748B"));
        etPort.setTextColor(Color.parseColor("#F8FAFC"));
        etPort.setTextSize(14f);
        etPort.setInputType(InputType.TYPE_CLASS_NUMBER);
        etPort.setBackgroundResource(R.drawable.bg_stat_tile);
        etPort.setPadding(dp(act, 14), dp(act, 12), dp(act, 14), dp(act, 12));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.topMargin = dp(act, 14);
        sheet.addView(etPort, pLp);

        EditText etCode = new EditText(act);
        etCode.setHint(Lang.t(act, "كود الإقران (6 أرقام)", "6-digit Pairing Code"));
        if (prefillCode != null && !prefillCode.isEmpty()) etCode.setText(prefillCode);
        etCode.setHintTextColor(Color.parseColor("#64748B"));
        etCode.setTextColor(Color.parseColor("#F8FAFC"));
        etCode.setTextSize(14f);
        etCode.setInputType(InputType.TYPE_CLASS_NUMBER);
        etCode.setBackgroundResource(R.drawable.bg_stat_tile);
        etCode.setPadding(dp(act, 14), dp(act, 12), dp(act, 14), dp(act, 12));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = dp(act, 10);
        cLp.bottomMargin = dp(act, 14);
        sheet.addView(etCode, cLp);

        Dialog dlg = createBaseDialog(act, outer);

        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        sheet.addView(row);

        Button btnGo = makeButton(act, Lang.t(act, "إقران وتفعيل الآن", "Pair & Activate Now"), R.drawable.bg_btn_pay, "#FFFFFF", 46);
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(0, dp(act, 46), 1.3f);
        gLp.setMarginEnd(dp(act, 8));
        btnGo.setLayoutParams(gLp);
        btnGo.setOnClickListener(v -> {
            String pStr = etPort.getText().toString().trim();
            String code = etCode.getText().toString().trim();
            int port = -1;
            try { port = Integer.parseInt(pStr); } catch (Throwable ignored) {}
            if (port <= 0 || code.length() < 6) {
                etCode.setError(Lang.t(act, "أدخل البورت والكود (6 أرقام)", "Enter valid port and 6-digit code"));
                return;
            }
            dlg.dismiss();
            cb.onSubmit(port, code);
        });
        row.addView(btnGo);

        Button btnCancel = makeButton(act, Lang.t(act, "إلغاء", "Cancel"), R.drawable.bg_chip_idle, "#CBD5E1", 46);
        btnCancel.setLayoutParams(new LinearLayout.LayoutParams(0, dp(act, 46), 0.7f));
        btnCancel.setOnClickListener(v -> dlg.dismiss());
        row.addView(btnCancel);

        dlg.show();
    }

    private static LinearLayout makeStatTile(Activity act, String value, String label, String colorHex, boolean addMarginEnd) {
        LinearLayout tile = new LinearLayout(act);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackgroundResource(R.drawable.bg_stat_tile);
        tile.setPadding(dp(act, 8), dp(act, 12), dp(act, 8), dp(act, 12));

        TextView vTv = new TextView(act);
        vTv.setText(value);
        vTv.setTextColor(Color.parseColor(colorHex));
        vTv.setTextSize(16f);
        vTv.setTypeface(Typeface.DEFAULT_BOLD);
        tile.addView(vTv);

        TextView lTv = new TextView(act);
        lTv.setText(label);
        lTv.setTextColor(Color.parseColor("#94A3B8"));
        lTv.setTextSize(11f);
        tile.addView(lTv);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (addMarginEnd) lp.setMarginEnd(dp(act, 8));
        tile.setLayoutParams(lp);
        return tile;
    }

    private static void addStatusLine(Activity act, LinearLayout parent, String label, String value, boolean good) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(act, 4), 0, dp(act, 4));

        TextView lTv = new TextView(act);
        lTv.setText(label);
        lTv.setTextColor(Color.parseColor("#E2E8F0"));
        lTv.setTextSize(12.5f);
        row.addView(lTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView vTv = new TextView(act);
        vTv.setText(value);
        vTv.setTextSize(11.5f);
        vTv.setTypeface(Typeface.DEFAULT_BOLD);
        vTv.setPadding(dp(act, 10), dp(act, 3), dp(act, 10), dp(act, 3));
        vTv.setBackgroundResource(good ? R.drawable.bg_pill_off : R.drawable.bg_pill_warn);
        vTv.setTextColor(Color.parseColor(good ? "#A7F3D0" : "#FEF3C7"));
        row.addView(vTv);

        parent.addView(row);
    }

    private static void addGuideStep(Activity act, LinearLayout parent, String num, String title, String body) {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setBackgroundResource(R.drawable.bg_stat_tile);
        card.setPadding(dp(act, 12), dp(act, 10), dp(act, 12), dp(act, 10));

        TextView badge = new TextView(act);
        badge.setText(num);
        badge.setTextColor(Color.parseColor("#FFFFFF"));
        badge.setTextSize(13f);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setBackgroundResource(R.drawable.bg_pill_off);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(dp(act, 28), dp(act, 28));
        bLp.setMarginEnd(dp(act, 10));
        card.addView(badge, bLp);

        LinearLayout textCol = new LinearLayout(act);
        textCol.setOrientation(LinearLayout.VERTICAL);

        TextView tTv = new TextView(act);
        tTv.setText(title);
        tTv.setTextColor(Color.parseColor("#F8FAFC"));
        tTv.setTextSize(13.5f);
        tTv.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(tTv);

        TextView bodyTv = new TextView(act);
        bodyTv.setText(body);
        bodyTv.setTextColor(Color.parseColor("#94A3B8"));
        bodyTv.setTextSize(11.5f);
        bodyTv.setLineSpacing(dp(act, 2), 1f);
        LinearLayout.LayoutParams bdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bdLp.topMargin = dp(act, 3);
        textCol.addView(bodyTv, bdLp);

        card.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.bottomMargin = dp(act, 8);
        parent.addView(card, cLp);
    }

    private static int dp(Activity act, int v) {
        return Math.round(v * act.getResources().getDisplayMetrics().density);
    }
}
