package dz.daftaridaght;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.database.sqlite.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

public class MainActivity extends Activity {
    DB db;
    LiquidGlassEngine engine;
    SharedPreferences prefs;

    LiquidGlassComponents.LiquidBackdropView backdrop;
    ScrollView scrollView;
    LinearLayout root;
    LiquidGlassComponents.LiquidGlassTabBar tabBar;

    boolean darkGlass = false;
    boolean reducedEffects = false;

    int activeUserId = -1;
    String activeUserName = "";

    static final int TAB_HOME = 0;
    static final int TAB_HISTORY = 1;
    static final int TAB_STATS = 2;
    static final int TAB_SETTINGS = 3;
    static final int SCREEN_ADD = 10;
    static final int SCREEN_PDF = 11;

    int currentScreen = TAB_HOME;
    int lastMainTab = TAB_HOME;
    int historyPeriodFilter = 0; // 0=الكل, 1=صباحًا, 2=مساءً, 3=وقت آخر
    int statsRangeFilter = 0;    // 0=أسبوع, 1=شهر, 2=الكل

    static final String PREFS_NAME = "daftar_glass_prefs";
    static final String KEY_DARK_GLASS = "dark_glass_mode";
    static final String KEY_REDUCED_FX = "reduced_glass_fx";
    static final String KEY_LAST_USER_ID = "last_active_user_id";

    static final int PDF_REQUEST = 7412;
    static final int OCR_REQUEST = 7413;
    static final int CAMERA_PERMISSION_REQUEST = 7414;

    Uri cameraImageUri = null;
    String pendingPdfText = "";
    TextRecognizer textRecognizer;

    int sysInsetLeft = 0, sysInsetTop = 0, sysInsetRight = 0, sysInsetBottom = 0;

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            darkGlass = prefs.getBoolean(KEY_DARK_GLASS, false);
            reducedEffects = prefs.getBoolean(KEY_REDUCED_FX, false);
            engine = new LiquidGlassEngine(this, darkGlass, reducedEffects);
            db = new DB(this);
            try {
                textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            } catch (Throwable ignored) {
                textRecognizer = null;
            }
            ensureActiveUserSelected();
            initShell();
            renderCurrentScreen();
            applySystemBars();
        } catch (Throwable t) {
            showStartupError(t);
        }
    }

    void showStartupError(Throwable t) {
        ScrollView sv = new ScrollView(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(36, 96, 36, 64);
        l.setBackgroundColor(Color.rgb(240, 247, 248));

        TextView title = new TextView(this);
        title.setText("تعذر فتح الواجهة — تفاصيل الخطأ:");
        title.setTextSize(17f);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(Color.rgb(190, 18, 60));
        l.addView(title);

        StringBuilder sb = new StringBuilder();
        sb.append(t.getClass().getName()).append(": ").append(t.getMessage()).append("\n\n");
        for (StackTraceElement el : t.getStackTrace()) {
            sb.append(el.toString()).append("\n");
        }
        TextView detail = new TextView(this);
        detail.setText(sb.toString());
        detail.setTextSize(11f);
        detail.setTextColor(Color.BLACK);
        detail.setTextIsSelectable(true);
        detail.setPadding(0, 20, 0, 20);
        l.addView(detail);

        sv.addView(l);
        setContentView(sv);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (currentScreen == SCREEN_ADD || currentScreen == SCREEN_PDF) {
            navigateTo(lastMainTab);
        } else if (currentScreen != TAB_HOME) {
            navigateTo(TAB_HOME);
        } else {
            super.onBackPressed();
        }
    }

    // ==================== SHELL & NAVIGATION ====================

    void initShell() {
        backdrop = new LiquidGlassComponents.LiquidBackdropView(this, engine);

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);
        scrollView.setOnScrollChangeListener((v, sx, sy, osx, osy) -> invalidateGlassViews(root));

        root = column();
        scrollView.addView(root, new ScrollView.LayoutParams(-1, -2));
        backdrop.addView(scrollView, new FrameLayout.LayoutParams(-1, -1));

        LiquidGlassComponents.TabItem[] navItems = {
            new LiquidGlassComponents.TabItem(TAB_HOME, "الرئيسية", LiquidGlassComponents.IconKind.HOME),
            new LiquidGlassComponents.TabItem(TAB_HISTORY, "السجل", LiquidGlassComponents.IconKind.HISTORY),
            new LiquidGlassComponents.TabItem(TAB_STATS, "الإحصائيات", LiquidGlassComponents.IconKind.STATS),
            new LiquidGlassComponents.TabItem(TAB_SETTINGS, "الإعدادات", LiquidGlassComponents.IconKind.SETTINGS)
        };
        tabBar = new LiquidGlassComponents.LiquidGlassTabBar(this, engine, navItems, 0);
        tabBar.setOnTabSelectedListener(this::navigateTo);

        FrameLayout.LayoutParams tbp = new FrameLayout.LayoutParams(-1, -2);
        tbp.gravity = Gravity.BOTTOM;
        backdrop.addView(tabBar, tbp);

        backdrop.setOnApplyWindowInsetsListener((v, insets) -> {
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    int[] s = Api30.readSystemInsets(insets);
                    sysInsetLeft = s[0];
                    sysInsetTop = s[1];
                    sysInsetRight = s[2];
                    sysInsetBottom = s[3];
                } else {
                    sysInsetLeft = insets.getSystemWindowInsetLeft();
                    sysInsetTop = insets.getSystemWindowInsetTop();
                    sysInsetRight = insets.getSystemWindowInsetRight();
                    sysInsetBottom = insets.getSystemWindowInsetBottom();
                }
            } catch (Throwable ignored) {}
            applyContainerInsets();
            return insets;
        });

        setContentView(backdrop);
        backdrop.requestApplyInsets();
        applyContainerInsets();
    }

    void applyContainerInsets() {
        if (root == null || tabBar == null) return;
        boolean showDock = currentScreen >= TAB_HOME && currentScreen <= TAB_SETTINGS;
        int dockPad = showDock ? dp(94f) : dp(28f);
        root.setPadding(
            dp(14f) + sysInsetLeft,
            dp(10f) + sysInsetTop,
            dp(14f) + sysInsetRight,
            dockPad + sysInsetBottom
        );

        FrameLayout.LayoutParams tbp = (FrameLayout.LayoutParams) tabBar.getLayoutParams();
        if (tbp != null) {
            tbp.setMargins(dp(14f) + sysInsetLeft, 0, dp(14f) + sysInsetRight, dp(10f) + sysInsetBottom);
            tabBar.setLayoutParams(tbp);
        }
        tabBar.setVisibility(showDock ? View.VISIBLE : View.GONE);
    }

    void navigateTo(int screenId) {
        if (screenId >= TAB_HOME && screenId <= TAB_SETTINGS) {
            lastMainTab = screenId;
            if (tabBar != null) tabBar.setSelectedTabId(screenId);
            if (backdrop != null) backdrop.animatePhaseTo(screenId * 0.25f);
        }
        currentScreen = screenId;
        applyContainerInsets();
        renderCurrentScreen();
        if (scrollView != null) scrollView.scrollTo(0, 0);
    }

    void rebuildThemeShell() {
        engine = new LiquidGlassEngine(this, darkGlass, reducedEffects);
        initShell();
        if (currentScreen >= TAB_HOME && currentScreen <= TAB_SETTINGS) {
            tabBar.setSelectedTabId(currentScreen);
        }
        renderCurrentScreen();
        applySystemBars();
    }

    void invalidateGlassViews(View v) {
        if (v == null || engine.reducedEffects) return;
        if (v instanceof LiquidGlassComponents.LiquidGlassCard
            || v instanceof LiquidGlassComponents.LiquidGlassButton
            || v instanceof LiquidGlassComponents.LiquidGlassTabs
            || v instanceof LiquidGlassComponents.LiquidGlassInput
            || v instanceof LiquidGlassComponents.LiquidGlassBadge) {
            v.invalidate();
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                invalidateGlassViews(vg.getChildAt(i));
            }
        }
    }

    @SuppressWarnings("deprecation")
    void applySystemBars() {
        try {
            Window window = getWindow();
            if (window == null) return;
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);

            if (Build.VERSION.SDK_INT >= 30) {
                Api30.configureBars(window, darkGlass);
            } else {
                int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                if (!darkGlass) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= 26) {
                        flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                }
                View decor = window.getDecorView();
                if (decor != null) decor.setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {}
    }

    private static final class Api30 {
        static void configureBars(Window window, boolean darkGlass) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController ctrl = window.getInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(darkGlass ? 0 : mask, mask);
            }
        }

        static int[] readSystemInsets(WindowInsets insets) {
            android.graphics.Insets sys = insets.getInsets(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            return new int[]{sys.left, sys.top, sys.right, sys.bottom};
        }
    }

    private static final class Api31 {
        static void applyDialogBlur(Window window, int radiusPx) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            window.setBackgroundBlurRadius(radiusPx);
        }
    }

    // ==================== USER SELECTION HELPERS ====================

    void ensureActiveUserSelected() {
        int savedId = prefs.getInt(KEY_LAST_USER_ID, -1);
        ArrayList<UserItem> users = loadUsers();
        if (users.isEmpty()) {
            activeUserId = -1;
            activeUserName = "";
            return;
        }
        for (UserItem u : users) {
            if (u.id == savedId) {
                activeUserId = u.id;
                activeUserName = u.name;
                return;
            }
        }
        activeUserId = users.get(0).id;
        activeUserName = users.get(0).name;
        prefs.edit().putInt(KEY_LAST_USER_ID, activeUserId).apply();
    }

    void setActiveUser(int id, String name) {
        activeUserId = id;
        activeUserName = name;
        prefs.edit().putInt(KEY_LAST_USER_ID, id).apply();
        renderCurrentScreen();
    }

    // ==================== RENDER DISPATCHER ====================

    void renderCurrentScreen() {
        root.removeAllViews();
        switch (currentScreen) {
            case TAB_HOME:
                renderHomeScreen();
                break;
            case TAB_HISTORY:
                renderHistoryScreen();
                break;
            case TAB_STATS:
                renderStatsScreen();
                break;
            case TAB_SETTINGS:
                renderSettingsScreen();
                break;
            case SCREEN_ADD:
                renderAddScreen();
                break;
            case SCREEN_PDF:
                renderPdfScreen();
                break;
        }
    }

    // ==================== UI PRIMITIVES ====================

    int dp(float v) {
        return engine.dp(v);
    }

    TextView text(String value, float sizeSp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(sizeSp);
        t.setTextColor(engine.textPrimary);
        t.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setLineSpacing(dp(2f), 1.08f);
        return t;
    }

    TextView muted(String value, float sizeSp) {
        TextView t = text(value, sizeSp, false);
        t.setTextColor(engine.textMuted);
        return t;
    }

    TextView muted(String value) {
        return muted(value, 13f);
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return l;
    }

    LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return l;
    }

    LiquidGlassComponents.LiquidGlassCard glassCard(float radiusDp) {
        LiquidGlassComponents.LiquidGlassCard card =
            new LiquidGlassComponents.LiquidGlassCard(this, engine)
                .surface(LiquidGlassEngine.SurfaceKind.HYBRID)
                .radius(radiusDp);
        card.setPadding(dp(16f), dp(15f), dp(16f), dp(18f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(5f), 0, dp(7f));
        root.addView(card, lp);
        return card;
    }

    LinearLayout innerBox(LiquidGlassComponents.LiquidGlassCard card) {
        LinearLayout inner = column();
        card.addView(inner, new FrameLayout.LayoutParams(-1, -2));
        return inner;
    }

    LiquidGlassComponents.LiquidGlassCard subGlassBox(LinearLayout parent, float radiusDp) {
        LiquidGlassComponents.LiquidGlassCard box =
            new LiquidGlassComponents.LiquidGlassCard(this, engine)
                .surface(LiquidGlassEngine.SurfaceKind.FROSTED)
                .radius(radiusDp);
        box.setPadding(dp(12f), dp(10f), dp(12f), dp(12f));
        parent.addView(box, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    LiquidGlassComponents.LiquidGlassButton glassButton(
        String label, LiquidGlassComponents.IconKind icon, boolean tinted, int color) {
        return new LiquidGlassComponents.LiquidGlassButton(this, engine, label, icon, tinted, color);
    }

    LiquidGlassComponents.LiquidGlassButton iconButton(
        LiquidGlassComponents.IconKind icon, int tintColor) {
        LiquidGlassComponents.LiquidGlassButton b =
            new LiquidGlassComponents.LiquidGlassButton(this, engine, "", icon, false, tintColor);
        b.setIconOnlyPadding();
        b.setCornerRadiusDp(14f);
        return b;
    }

    LiquidGlassComponents.LiquidGlassBadge statusBadge(LiquidGlassEngine.BpStatus st) {
        return new LiquidGlassComponents.LiquidGlassBadge(
            this, engine, st.label, st.color, st.textColor, true);
    }

    LiquidGlassComponents.LiquidGlassBadge infoBadge(String label, int color) {
        return new LiquidGlassComponents.LiquidGlassBadge(
            this, engine, label, color, color, false);
    }

    void space(LinearLayout parent, float heightDp) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    void hSpace(LinearLayout parent, float widthDp) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(dp(widthDp), 1));
    }

    void divider(LinearLayout parent, float topDp, float bottomDp) {
        View v = new View(this);
        v.setBackgroundColor(engine.dividerColor);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.8f)));
        p.setMargins(0, dp(topDp), 0, dp(bottomDp));
        parent.addView(v, p);
    }

    LinearLayout.LayoutParams weighted(float w) {
        return new LinearLayout.LayoutParams(0, -2, w);
    }

    void sectionTitle(String title, String trailing) {
        LinearLayout r = row();
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(dp(4f), dp(8f), dp(4f), dp(4f));
        r.addView(text(title, 16f, true), weighted(1f));
        if (trailing != null && !trailing.isEmpty()) {
            r.addView(muted(trailing, 12f));
        }
        root.addView(r, p);
    }

    String ltr(String s) {
        return "\u200E" + s + "\u200E";
    }

    String initialLetter(String name) {
        if (name == null) return "؟";
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return "؟";
        return new String(Character.toChars(trimmed.codePointAt(0)));
    }

    // ==================== HEADER BAR ====================

    void addTopHeader(String subtitle, boolean isSubScreen) {
        LiquidGlassComponents.LiquidGlassCard headerCard =
            new LiquidGlassComponents.LiquidGlassCard(this, engine)
                .surface(LiquidGlassEngine.SurfaceKind.HYBRID)
                .floating(true)
                .radius(24f);
        headerCard.setPadding(dp(14f), dp(12f), dp(14f), dp(14f));
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.setMargins(0, 0, 0, dp(8f));
        root.addView(headerCard, hp);

        LinearLayout headerRow = row();
        headerCard.addView(headerRow, new FrameLayout.LayoutParams(-1, -2));

        if (isSubScreen) {
            LiquidGlassComponents.LiquidGlassButton backBtn =
                iconButton(LiquidGlassComponents.IconKind.BACK, engine.textPrimary);
            backBtn.setOnClickListener(v -> navigateTo(lastMainTab));
            headerRow.addView(backBtn, new LinearLayout.LayoutParams(dp(40f), dp(40f)));
            hSpace(headerRow, 10f);
        } else {
            // App heart emblem in clear tinted glass
            LiquidGlassComponents.LiquidGlassCard emblem =
                new LiquidGlassComponents.LiquidGlassCard(this, engine)
                    .surface(LiquidGlassEngine.SurfaceKind.TINTED)
                    .tint(engine.accent, engine.dark ? 0.65f : 0.85f)
                    .radius(14f);
            emblem.setPadding(dp(9f), dp(9f), dp(9f), dp(11f));
            LiquidGlassComponents.GlassIconView hv =
                new LiquidGlassComponents.GlassIconView(this, LiquidGlassComponents.IconKind.HEART, Color.WHITE);
            emblem.addView(hv, new FrameLayout.LayoutParams(-1, -1));
            headerRow.addView(emblem, new LinearLayout.LayoutParams(dp(42f), dp(42f)));
            hSpace(headerRow, 10f);
        }

        LinearLayout titleCol = column();
        titleCol.addView(text("دفتر ضغط الدم", 19.5f, true));
        if (subtitle != null && !subtitle.isEmpty()) {
            titleCol.addView(muted(subtitle, 12f));
        }
        headerRow.addView(titleCol, weighted(1f));

        if (!isSubScreen && activeUserId != -1) {
            // Compact user switcher glass pill
            LiquidGlassComponents.LiquidGlassButton userChip = glassButton(
                activeUserName + " ▾", LiquidGlassComponents.IconKind.USER, false, engine.accent);
            userChip.setCornerRadiusDp(16f);
            userChip.setMaxLabelWidthDp(86f);
            userChip.setOnClickListener(v -> showUserSwitcherDialog());
            headerRow.addView(userChip, new LinearLayout.LayoutParams(-2, dp(38f)));
            hSpace(headerRow, 6f);
        }

        LiquidGlassComponents.LiquidGlassButton themeBtn = iconButton(
            darkGlass ? LiquidGlassComponents.IconKind.SUN : LiquidGlassComponents.IconKind.MOON,
            engine.accent);
        themeBtn.setContentDescription(darkGlass ? "الوضع الفاتح" : "الوضع الداكن");
        themeBtn.setOnClickListener(v -> {
            darkGlass = !darkGlass;
            prefs.edit().putBoolean(KEY_DARK_GLASS, darkGlass).apply();
            rebuildThemeShell();
        });
        headerRow.addView(themeBtn, new LinearLayout.LayoutParams(dp(40f), dp(40f)));
    }

    // ==================== 1. MAIN SCREEN (HOME) ====================

    void renderHomeScreen() {
        addTopHeader("متابعة ضغط الدم اليومية", false);

        if (activeUserId == -1) {
            renderEmptyUsersOnboarding();
            return;
        }

        ArrayList<Reading> readings = loadReadings(activeUserId);

        // Hero Card: Latest BP Reading + Visual Indicator + Heart Rate
        LiquidGlassComponents.LiquidGlassCard heroCard = glassCard(24f);
        heroCard.floating(true);
        LinearLayout hero = innerBox(heroCard);

        LinearLayout topMeta = row();
        topMeta.addView(text("آخر قراءة مسجلة", 15f, true), weighted(1f));
        if (!readings.isEmpty()) {
            Reading latest = readings.get(0);
            int s = (int) Math.round(latest.avgSys());
            int d = (int) Math.round(latest.avgDia());
            topMeta.addView(statusBadge(engine.classify(s, d)));
        }
        hero.addView(topMeta);
        space(hero, 10f);

        if (readings.isEmpty()) {
            TextView emptyTitle = text("لا توجد قياسات مسجلة بعد", 18f, true);
            emptyTitle.setGravity(Gravity.CENTER);
            hero.addView(emptyTitle);
            space(hero, 4f);
            TextView emptySub = muted("سجّل أول قياس لضغط الدم يدويًا أو باستخدام الكاميرا الذكية.", 13f);
            emptySub.setGravity(Gravity.CENTER);
            hero.addView(emptySub);
            space(hero, 14f);
            LiquidGlassComponents.LiquidGlassButton startBtn =
                glassButton("تسجيل أول قياس", LiquidGlassComponents.IconKind.PLUS, true, engine.accent);
            startBtn.setOnClickListener(v -> navigateTo(SCREEN_ADD));
            hero.addView(startBtn, new LinearLayout.LayoutParams(-1, dp(44f)));
        } else {
            Reading latest = readings.get(0);
            int dispSys = (int) Math.round(latest.avgSys());
            int dispDia = (int) Math.round(latest.avgDia());
            LiquidGlassEngine.BpStatus status = engine.classify(dispSys, dispDia);

            // Large BP readout + SYS / DIA split tiles
            LinearLayout mainRow = row();
            LinearLayout valCol = column();
            LinearLayout numRow = row();
            TextView bigVal = text(ltr(dispSys + " / " + dispDia), 34f, true);
            bigVal.setTextColor(engine.accent);
            numRow.addView(bigVal);
            hSpace(numRow, 6f);
            TextView unit = muted("mmHg", 13f);
            unit.setPadding(0, dp(10f), 0, 0);
            numRow.addView(unit);
            valCol.addView(numRow);

            String timeMeta = ltr(latest.created) + (latest.period.isEmpty() ? "" : "  •  " + latest.period);
            valCol.addView(muted(timeMeta, 12f));
            mainRow.addView(valCol, weighted(1f));

            // Pulse pill
            LiquidGlassComponents.LiquidGlassCard pulseTile =
                new LiquidGlassComponents.LiquidGlassCard(this, engine)
                    .surface(LiquidGlassEngine.SurfaceKind.FROSTED)
                    .tint(engine.pulseColor, engine.dark ? 0.16f : 0.10f)
                    .radius(16f);
            pulseTile.setPadding(dp(12f), dp(8f), dp(12f), dp(10f));
            LinearLayout ptInner = column();
            ptInner.setGravity(Gravity.CENTER);
            LinearLayout hrHead = row();
            hrHead.setGravity(Gravity.CENTER);
            hrHead.addView(new LiquidGlassComponents.GlassIconView(
                this, LiquidGlassComponents.IconKind.HEART, engine.pulseColor),
                new LinearLayout.LayoutParams(dp(14f), dp(14f)));
            hSpace(hrHead, 4f);
            hrHead.addView(muted("النبض", 11f));
            ptInner.addView(hrHead);
            TextView hrVal = text(latest.pulse != null ? String.valueOf(latest.pulse) : "—", 19f, true);
            hrVal.setTextColor(engine.pulseColor);
            hrVal.setGravity(Gravity.CENTER);
            ptInner.addView(hrVal);
            pulseTile.addView(ptInner, new FrameLayout.LayoutParams(-2, -2));
            mainRow.addView(pulseTile);
            hero.addView(mainRow);

            space(hero, 10f);

            // SYS / DIA breakdown row
            LinearLayout splitRow = row();
            splitRow.addView(metricSubTile("الضغط الانقباضي (SYS)", String.valueOf(dispSys), engine.sysColor), weighted(1f));
            hSpace(splitRow, 8f);
            splitRow.addView(metricSubTile("الضغط الانبساطي (DIA)", String.valueOf(dispDia), engine.diaColor), weighted(1f));
            hero.addView(splitRow);

            if (latest.sys2 != null && latest.dia2 != null) {
                space(hero, 8f);
                hero.addView(infoBadge(
                    "متوسط قراءتين: " + ltr(latest.sys1 + "/" + latest.dia1 + "  |  " + latest.sys2 + "/" + latest.dia2),
                    engine.accent));
            }

            space(hero, 10f);
            // Visual BP gauge bar
            hero.addView(muted("المؤشر البصري لمستوى القراءة", 11.5f));
            space(hero, 3f);
            hero.addView(new LiquidGlassComponents.LiquidBpGaugeView(
                this, engine, status.gaugeFraction, status.color));
        }

        // Quick Action Glass Controls (compact, well-spaced >= 8dp per Liquid Glass layout rules)
        LinearLayout actionsRow = row();
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(-1, -2);
        arp.setMargins(0, dp(2f), 0, dp(8f));

        LiquidGlassComponents.LiquidGlassButton addBtn =
            glassButton("قياس جديد", LiquidGlassComponents.IconKind.PLUS, true, engine.accent);
        addBtn.setOnClickListener(v -> navigateTo(SCREEN_ADD));
        actionsRow.addView(addBtn, weighted(1.25f));

        hSpace(actionsRow, 8f);

        LiquidGlassComponents.LiquidGlassButton camBtn =
            glassButton("كاميرا", LiquidGlassComponents.IconKind.CAMERA, false, engine.accent);
        camBtn.setOnClickListener(v -> chooseMeasurementImage());
        actionsRow.addView(camBtn, weighted(0.95f));

        hSpace(actionsRow, 8f);

        LiquidGlassComponents.LiquidGlassButton pdfBtn =
            glassButton("PDF", LiquidGlassComponents.IconKind.PDF, false, engine.accent);
        pdfBtn.setOnClickListener(v -> navigateTo(SCREEN_PDF));
        actionsRow.addView(pdfBtn, weighted(0.8f));

        root.addView(actionsRow, arp);

        // Quick Trend Preview on Home if >= 2 readings
        if (readings.size() >= 2) {
            LiquidGlassComponents.LiquidGlassCard chartCard = glassCard(22f);
            LinearLayout cc = innerBox(chartCard);
            LinearLayout ch = row();
            ch.addView(text("ملخص الاتجاه الأخير", 15f, true), weighted(1f));
            LiquidGlassComponents.LiquidGlassButton moreStats =
                glassButton("التفاصيل", null, false, engine.accent);
            moreStats.setMinimumHeight(dp(34f));
            moreStats.setOnClickListener(v -> navigateTo(TAB_STATS));
            ch.addView(moreStats, new LinearLayout.LayoutParams(-2, dp(36f)));
            cc.addView(ch);
            space(cc, 6f);
            List<LiquidGlassComponents.ChartPoint> pts = buildChartPoints(readings, 2, 8);
            LiquidGlassComponents.LiquidBpChartView miniChart =
                new LiquidGlassComponents.LiquidBpChartView(this, engine, pts);
            cc.addView(miniChart, new LinearLayout.LayoutParams(-1, dp(158f)));
        }

        // Measurement tips card
        LiquidGlassComponents.LiquidGlassCard tipsCard = glassCard(20f);
        LinearLayout tips = innerBox(tipsCard);
        tips.addView(text("إرشادات القياس الدقيق", 14.5f, true));
        space(tips, 5f);
        tips.addView(muted(
            "• استرح 5 دقائق بهدوء قبل القياس واجلس بظهر مسنود.\n" +
                "• ضع السوار على الذراع بمستوى القلب دون ملابس ضيقة.\n" +
                "• تجنب القهوة والتدخين والمجهود قبل القياس بـ 30 دقيقة.",
            12.3f));
        space(tips, 5f);
        tips.addView(muted("التصنيفات الظاهرة استرشادية لمتابعة القراءات وليست تشخيصًا طبيًا.", 11.2f));
    }

    LinearLayout metricSubTile(String label, String value, int accentColor) {
        LiquidGlassComponents.LiquidGlassCard tile =
            new LiquidGlassComponents.LiquidGlassCard(this, engine)
                .surface(LiquidGlassEngine.SurfaceKind.FROSTED)
                .radius(15f);
        tile.setPadding(dp(10f), dp(8f), dp(10f), dp(10f));
        LinearLayout box = column();
        box.setGravity(Gravity.CENTER);
        TextView lbl = muted(label, 11f);
        lbl.setGravity(Gravity.CENTER);
        box.addView(lbl);
        space(box, 2f);
        TextView val = text(value, 20f, true);
        val.setTextColor(accentColor);
        val.setGravity(Gravity.CENTER);
        box.addView(val);
        tile.addView(box, new FrameLayout.LayoutParams(-1, -2));
        return wrapInContainer(tile);
    }

    LinearLayout wrapInContainer(View child) {
        LinearLayout wrap = column();
        wrap.addView(child, new LinearLayout.LayoutParams(-1, -2));
        return wrap;
    }

    void renderEmptyUsersOnboarding() {
        LiquidGlassComponents.LiquidGlassCard card = glassCard(24f);
        card.floating(true);
        LinearLayout box = innerBox(card);
        box.addView(text("مرحبًا بك في دفتر ضغط الدم", 19f, true));
        space(box, 6f);
        box.addView(muted("أنشئ ملفك الشخصي الأول للبدء بتسجيل قياسات الضغط والرسوم البيانية وتقارير PDF.", 13.5f));
        space(box, 14f);

        LiquidGlassComponents.LiquidGlassInput nameInput =
            new LiquidGlassComponents.LiquidGlassInput(
                this, engine, "اسم المستخدم", "مثال: أحمد، والدتي...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        box.addView(nameInput);
        space(box, 14f);

        LiquidGlassComponents.LiquidGlassButton start =
            glassButton("إنشاء الملف والبدء", LiquidGlassComponents.IconKind.CHECK, true, engine.accent);
        start.setOnClickListener(v -> {
            String n = nameInput.text();
            if (n.isEmpty()) {
                nameInput.shake();
                toast("يرجى كتابة الاسم");
                return;
            }
            long newId = db.addUser(n);
            setActiveUser((int) newId, n);
        });
        box.addView(start, new LinearLayout.LayoutParams(-1, dp(44f)));
    }

    // ==================== 2. ADD MEASUREMENT SCREEN ====================

    void renderAddScreen() {
        addTopHeader("إضافة قياس جديد" + (activeUserName.isEmpty() ? "" : " • " + activeUserName), true);

        if (activeUserId == -1) {
            renderEmptyUsersOnboarding();
            return;
        }

        // Smart OCR Camera Card
        LiquidGlassComponents.LiquidGlassCard ocrCard = glassCard(20f);
        LinearLayout oc = innerBox(ocrCard);
        LinearLayout ocRow = row();
        LinearLayout ocText = column();
        ocText.addView(text("القياس الذكي بالكاميرا", 15f, true));
        ocText.addView(muted("التقط صورة لشاشة جهاز الضغط لاستخراج الأرقام تلقائيًا.", 12f));
        ocRow.addView(ocText, weighted(1f));
        hSpace(ocRow, 10f);
        LiquidGlassComponents.LiquidGlassButton scanBtn =
            glassButton("مسح", LiquidGlassComponents.IconKind.CAMERA, true, engine.accent);
        scanBtn.setOnClickListener(v -> chooseMeasurementImage());
        ocRow.addView(scanBtn, new LinearLayout.LayoutParams(-2, dp(42f)));
        oc.addView(ocRow);

        // Main Frosted Form Card
        LiquidGlassComponents.LiquidGlassCard formCard = glassCard(22f);
        LinearLayout form = innerBox(formCard);

        form.addView(text("القراءة الأولى", 15f, true));
        space(form, 6f);

        LiquidGlassComponents.LiquidGlassInput sys1 =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "الانقباضي (SYS)", "مثال 120", InputType.TYPE_CLASS_NUMBER);
        LiquidGlassComponents.LiquidGlassInput dia1 =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "الانبساطي (DIA)", "مثال 80", InputType.TYPE_CLASS_NUMBER);

        LinearLayout r1 = row();
        r1.addView(sys1, weighted(1f));
        hSpace(r1, 10f);
        r1.addView(dia1, weighted(1f));
        form.addView(r1);

        space(form, 14f);
        form.addView(text("القراءة الثانية (اختيارية)", 15f, true));
        space(form, 6f);

        LiquidGlassComponents.LiquidGlassInput sys2 =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "SYS اختياري", "—", InputType.TYPE_CLASS_NUMBER);
        LiquidGlassComponents.LiquidGlassInput dia2 =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "DIA اختياري", "—", InputType.TYPE_CLASS_NUMBER);

        LinearLayout r2 = row();
        r2.addView(sys2, weighted(1f));
        hSpace(r2, 10f);
        r2.addView(dia2, weighted(1f));
        form.addView(r2);

        space(form, 12f);
        LiquidGlassComponents.LiquidGlassInput pulse =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "معدل النبض (اختياري)", "نبضة / دقيقة — مثال 72", InputType.TYPE_CLASS_NUMBER);
        form.addView(pulse);

        space(form, 12f);
        form.addView(text("فترة القياس", 13.5f, true));
        space(form, 6f);
        final String[] periods = {"صباحًا", "مساءً", "وقت آخر"};
        LiquidGlassComponents.LiquidGlassTabs periodTabs =
            new LiquidGlassComponents.LiquidGlassTabs(this, engine, periods, 0);
        form.addView(periodTabs, new LinearLayout.LayoutParams(-1, -2));

        space(form, 12f);
        LiquidGlassComponents.LiquidGlassInput note =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "ملاحظات (اختياري)", "أعراض، دواء، راحة...", InputType.TYPE_CLASS_TEXT);
        form.addView(note);

        // Live Average & Status Preview Banner
        space(form, 12f);
        LiquidGlassComponents.LiquidGlassCard avgBox = subGlassBox(form, 16f);
        avgBox.setVisibility(View.GONE);
        LinearLayout avgRow = row();
        TextView avgText = text("", 14.5f, true);
        avgText.setTextColor(engine.accent);
        avgRow.addView(avgText, weighted(1f));
        LinearLayout badgeSlot = row();
        avgRow.addView(badgeSlot);
        avgBox.addView(avgRow, new FrameLayout.LayoutParams(-1, -2));

        TextWatcherHelper watcher = new TextWatcherHelper(
            sys1.editText, dia1.editText, sys2.editText, dia2.editText, avgBox, avgText, badgeSlot);
        watcher.attach();

        space(form, 16f);
        LinearLayout btnRow = row();
        LiquidGlassComponents.LiquidGlassButton saveBtn =
            glassButton("حفظ القياس", LiquidGlassComponents.IconKind.CHECK, true, engine.accent);
        saveBtn.setOnClickListener(v -> {
            try {
                String aText = normalizeDigits(sys1.text());
                String bText = normalizeDigits(dia1.text());
                String cText = normalizeDigits(sys2.text());
                String dText = normalizeDigits(dia2.text());

                if (aText.isEmpty() || bText.isEmpty()) {
                    if (aText.isEmpty()) sys1.shake();
                    if (bText.isEmpty()) dia1.shake();
                    toast("أدخل القراءة الأولى");
                    return;
                }

                int a = Integer.parseInt(aText);
                int b = Integer.parseInt(bText);
                Integer c = null, d = null;

                if (!cText.isEmpty() || !dText.isEmpty()) {
                    if (cText.isEmpty() || dText.isEmpty()) {
                        if (cText.isEmpty()) sys2.shake();
                        if (dText.isEmpty()) dia2.shake();
                        toast("أكمل القراءة الثانية أو اتركها فارغة");
                        return;
                    }
                    c = Integer.parseInt(cText);
                    d = Integer.parseInt(dText);
                }

                if (!valid(a, b) || (c != null && !valid(c, d))) {
                    sys1.shake();
                    dia1.shake();
                    toast("تحقق من قيم الضغط المدخلة");
                    return;
                }

                Integer p = null;
                String pt = normalizeDigits(pulse.text());
                if (!pt.isEmpty()) {
                    p = Integer.parseInt(pt);
                    if (p < 20 || p > 250) {
                        pulse.shake();
                        toast("تحقق من قيمة النبض");
                        return;
                    }
                }

                db.addMeasure(activeUserId, a, b, c, d, p,
                    periods[periodTabs.getSelectedIndex()],
                    note.text());

                toast("تم حفظ القياس بنجاح");
                navigateTo(lastMainTab);
            } catch (Exception ex) {
                toast("يرجى التأكد من إدخال الأرقام بصورة صحيحة");
            }
        });
        btnRow.addView(saveBtn, weighted(1.5f));

        hSpace(btnRow, 8f);

        LiquidGlassComponents.LiquidGlassButton cancelBtn =
            glassButton("إلغاء", null, false, engine.textPrimary);
        cancelBtn.setOnClickListener(v -> navigateTo(lastMainTab));
        btnRow.addView(cancelBtn, weighted(0.9f));

        form.addView(btnRow);
    }

    // ==================== 3. HISTORY SCREEN ====================

    void renderHistoryScreen() {
        addTopHeader("سجل القراءات • " + (activeUserName.isEmpty() ? "—" : activeUserName), false);

        if (activeUserId == -1) {
            renderEmptyUsersOnboarding();
            return;
        }

        LinearLayout actionRow = row();
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(-1, -2);
        arp.setMargins(0, dp(2f), 0, dp(8f));
        LiquidGlassComponents.LiquidGlassButton addBtn =
            glassButton("إضافة قراءة", LiquidGlassComponents.IconKind.PLUS, true, engine.accent);
        addBtn.setOnClickListener(v -> navigateTo(SCREEN_ADD));
        actionRow.addView(addBtn, weighted(1.2f));
        hSpace(actionRow, 8f);
        LiquidGlassComponents.LiquidGlassButton pdfBtn =
            glassButton("تقرير PDF", LiquidGlassComponents.IconKind.PDF, false, engine.accent);
        pdfBtn.setOnClickListener(v -> navigateTo(SCREEN_PDF));
        actionRow.addView(pdfBtn, weighted(1f));
        root.addView(actionRow, arp);

        final String[] filterLabels = {"الكل", "صباحًا", "مساءً", "وقت آخر"};
        LiquidGlassComponents.LiquidGlassTabs filterTabs =
            new LiquidGlassComponents.LiquidGlassTabs(this, engine, filterLabels, historyPeriodFilter);
        filterTabs.setOnOptionSelectedListener(idx -> {
            historyPeriodFilter = idx;
            renderCurrentScreen();
        });
        LinearLayout.LayoutParams ftp = new LinearLayout.LayoutParams(-1, -2);
        ftp.setMargins(0, 0, 0, dp(8f));
        root.addView(filterTabs, ftp);

        ArrayList<Reading> allReadings = loadReadings(activeUserId);
        ArrayList<Reading> filtered = new ArrayList<>();
        for (Reading r : allReadings) {
            if (historyPeriodFilter == 0 || filterLabels[historyPeriodFilter].equals(r.period)) {
                filtered.add(r);
            }
        }

        sectionTitle("القراءات المحفوظة", filtered.isEmpty() ? "" : filtered.size() + " قراءة");

        if (filtered.isEmpty()) {
            LiquidGlassComponents.LiquidGlassCard emptyCard = glassCard(20f);
            LinearLayout empty = innerBox(emptyCard);
            TextView t = text("لا توجد قياسات مطابقة", 15.5f, true);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            space(empty, 4f);
            TextView sub = muted("اضغط على «إضافة قراءة» لتسجيل قراءة جديدة.", 12.5f);
            sub.setGravity(Gravity.CENTER);
            empty.addView(sub);
            return;
        }

        for (Reading r : filtered) {
            addHistoryCard(r);
        }
    }

    void addHistoryCard(Reading r) {
        LiquidGlassComponents.LiquidGlassCard itemCard = glassCard(20f);
        itemCard.setClickable(true);
        itemCard.setOnClickListener(v -> showReadingDetailsDialog(r));

        LinearLayout item = innerBox(itemCard);
        int dispSys = (int) Math.round(r.avgSys());
        int dispDia = (int) Math.round(r.avgDia());
        LiquidGlassEngine.BpStatus status = engine.classify(dispSys, dispDia);

        // Top meta: date + period + status badge
        LinearLayout head = row();
        LinearLayout meta = column();
        meta.addView(text(ltr(r.created), 13f, true));
        if (!r.period.isEmpty()) meta.addView(muted(r.period, 11.5f));
        head.addView(meta, weighted(1f));
        head.addView(statusBadge(status));
        item.addView(head);

        space(item, 8f);

        // Value row + pulse badge
        LinearLayout valRow = row();
        TextView val = text(ltr(dispSys + " / " + dispDia), 24f, true);
        val.setTextColor(engine.accent);
        valRow.addView(val);
        hSpace(valRow, 5f);
        TextView unit = muted("mmHg", 12f);
        unit.setPadding(0, dp(5f), 0, 0);
        valRow.addView(unit);

        View spacer = new View(this);
        valRow.addView(spacer, weighted(1f));

        if (r.pulse != null) {
            valRow.addView(infoBadge("♥ " + r.pulse + " نبضة/د", engine.pulseColor));
        }
        item.addView(valRow);

        if (r.sys2 != null && r.dia2 != null) {
            space(item, 6f);
            item.addView(muted("القراءتان: " + ltr(r.sys1 + "/" + r.dia1 + "  •  " + r.sys2 + "/" + r.dia2), 11.5f));
        }

        if (!r.note.isEmpty()) {
            space(item, 6f);
            item.addView(muted("ملاحظة: " + r.note, 12f));
        }
    }

    void showReadingDetailsDialog(Reading r) {
        LinearLayout layout = column();
        layout.setPadding(dp(20f), dp(14f), dp(20f), dp(10f));

        int dispSys = (int) Math.round(r.avgSys());
        int dispDia = (int) Math.round(r.avgDia());
        LiquidGlassEngine.BpStatus status = engine.classify(dispSys, dispDia);

        LinearLayout head = row();
        head.addView(text(ltr(dispSys + " / " + dispDia + " mmHg"), 22f, true), weighted(1f));
        head.addView(statusBadge(status));
        layout.addView(head);
        space(layout, 8f);

        layout.addView(muted("التاريخ والوقت: " + ltr(r.created), 13f));
        if (!r.period.isEmpty()) layout.addView(muted("الفترة: " + r.period, 13f));
        layout.addView(muted("القراءة الأولى: " + ltr(r.sys1 + " / " + r.dia1 + " mmHg"), 13f));
        if (r.sys2 != null && r.dia2 != null) {
            layout.addView(muted("القراءة الثانية: " + ltr(r.sys2 + " / " + r.dia2 + " mmHg"), 13f));
            layout.addView(muted("متوسط القراءتين: " + ltr(dispSys + " / " + dispDia + " mmHg"), 13f));
        }
        layout.addView(muted("النبض: " + (r.pulse == null ? "غير مسجل" : r.pulse + " نبضة/دقيقة"), 13f));
        if (!r.note.isEmpty()) {
            space(layout, 6f);
            layout.addView(muted("ملاحظات: " + r.note, 13f));
        }

        String pulseStr = r.pulse == null ? "غير مسجل" : String.valueOf(r.pulse);

        AlertDialog dlg = themedDialogBuilder()
            .setTitle("تفاصيل القياس")
            .setView(layout)
            .setNeutralButton("حذف", (d, w) -> confirmDeleteReading(r.id))
            .setNegativeButton("إغلاق", null)
            .setPositiveButton("تعديل", (d, w) ->
                editMeasureDialog(r.id, r.sys1, r.dia1, r.sys2, r.dia2, pulseStr, r.period, r.note))
            .create();
        dlg.show();
        styleDialog(dlg, true);
    }

    void confirmDeleteReading(int id) {
        AlertDialog dlg = themedDialogBuilder()
            .setTitle("حذف القياس")
            .setMessage("هل تريد حذف هذا القياس نهائيًا؟")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حذف", (d, w) -> {
                db.deleteMeasure(id);
                toast("تم حذف القياس");
                renderCurrentScreen();
            })
            .create();
        dlg.show();
        styleDialog(dlg, false);
    }

    // ==================== 4. CHARTS & STATISTICS SCREEN ====================

    void renderStatsScreen() {
        addTopHeader("الإحصائيات والرسوم البيانية", false);

        if (activeUserId == -1) {
            renderEmptyUsersOnboarding();
            return;
        }

        final String[] ranges = {"أسبوع (7 أيام)", "شهر (30 يوم)", "الكل"};
        LiquidGlassComponents.LiquidGlassTabs rangeTabs =
            new LiquidGlassComponents.LiquidGlassTabs(this, engine, ranges, statsRangeFilter);
        rangeTabs.setOnOptionSelectedListener(idx -> {
            statsRangeFilter = idx;
            renderCurrentScreen();
        });
        LinearLayout.LayoutParams rtp = new LinearLayout.LayoutParams(-1, -2);
        rtp.setMargins(0, dp(2f), 0, dp(8f));
        root.addView(rangeTabs, rtp);

        ArrayList<Reading> allReadings = loadReadings(activeUserId);
        ArrayList<Reading> ranged = filterReadingsByRange(allReadings, statsRangeFilter);

        if (ranged.isEmpty()) {
            LiquidGlassComponents.LiquidGlassCard emptyCard = glassCard(20f);
            LinearLayout empty = innerBox(emptyCard);
            TextView t = text("لا توجد قياسات في هذا النطاق", 16f, true);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            space(empty, 4f);
            TextView sub = muted("اختر نطاقًا أوسع أو أضف قياسًا جديدًا لعرض الإحصائيات.", 12.5f);
            sub.setGravity(Gravity.CENTER);
            empty.addView(sub);
            return;
        }

        int count = ranged.size();
        double sumSys = 0, sumDia = 0, sumPulse = 0;
        int pulseCount = 0;
        int maxSys = 0, minSys = 999, maxDia = 0, minDia = 999;
        int normalCnt = 0, elevatedCnt = 0, lowCnt = 0;

        for (Reading r : ranged) {
            int s = (int) Math.round(r.avgSys());
            int d = (int) Math.round(r.avgDia());
            sumSys += r.avgSys();
            sumDia += r.avgDia();
            maxSys = Math.max(maxSys, s);
            minSys = Math.min(minSys, s);
            maxDia = Math.max(maxDia, d);
            minDia = Math.min(minDia, d);
            if (r.pulse != null) {
                sumPulse += r.pulse;
                pulseCount++;
            }
            if (s < 90 || d < 60) lowCnt++;
            else if (s < 120 && d < 80) normalCnt++;
            else elevatedCnt++;
        }

        int avgSys = (int) Math.round(sumSys / count);
        int avgDia = (int) Math.round(sumDia / count);
        LiquidGlassEngine.BpStatus avgStatus = engine.classify(avgSys, avgDia);

        // Transparent statistical overview card
        LiquidGlassComponents.LiquidGlassCard statsCard = glassCard(22f);
        LinearLayout sc = innerBox(statsCard);
        LinearLayout sh = row();
        sh.addView(text("ملخص الفترة", 15.5f, true), weighted(1f));
        sh.addView(statusBadge(avgStatus));
        sc.addView(sh);
        space(sc, 10f);

        LinearLayout grid1 = row();
        grid1.addView(metricSubTile("متوسط الضغط", ltr(avgSys + "/" + avgDia), engine.accent), weighted(1f));
        hSpace(grid1, 8f);
        grid1.addView(metricSubTile("متوسط النبض",
            pulseCount > 0 ? Math.round(sumPulse / pulseCount) + " bpm" : "—", engine.pulseColor), weighted(1f));
        sc.addView(grid1);

        space(sc, 8f);
        LinearLayout grid2 = row();
        grid2.addView(metricSubTile("أعلى قراءة", ltr(maxSys + "/" + maxDia), engine.sysColor), weighted(1f));
        hSpace(grid2, 8f);
        grid2.addView(metricSubTile("أدنى قراءة", ltr(minSys + "/" + minDia), engine.diaColor), weighted(1f));
        hSpace(grid2, 8f);
        grid2.addView(metricSubTile("العدد", String.valueOf(count), engine.textPrimary), weighted(0.8f));
        sc.addView(grid2);

        space(sc, 10f);
        LinearLayout distRow = row();
        distRow.addView(infoBadge("طبيعي: " + normalCnt, Color.rgb(16, 185, 129)), weighted(1f));
        hSpace(distRow, 6f);
        distRow.addView(infoBadge("مرتفع: " + elevatedCnt, Color.rgb(234, 88, 12)), weighted(1f));
        hSpace(distRow, 6f);
        distRow.addView(infoBadge("منخفض: " + lowCnt, Color.rgb(2, 132, 199)), weighted(1f));
        sc.addView(distRow);

        // Trend chart card
        if (ranged.size() >= 2) {
            LiquidGlassComponents.LiquidGlassCard chartCard = glassCard(22f);
            LinearLayout cc = innerBox(chartCard);
            LinearLayout ch = row();
            ch.addView(text("تطور ضغط الدم", 15.5f, true), weighted(1f));
            ch.addView(muted("اسحب أو اضغط للمعاينة", 11.5f));
            cc.addView(ch);
            space(cc, 6f);

            LinearLayout legend = row();
            legend.addView(infoBadge("● الانقباضي SYS", engine.sysColor));
            hSpace(legend, 8f);
            legend.addView(infoBadge("● الانبساطي DIA", engine.diaColor));
            cc.addView(legend);
            space(cc, 6f);

            List<LiquidGlassComponents.ChartPoint> pts = buildChartPoints(allReadings, statsRangeFilter, 30);
            LiquidGlassComponents.LiquidBpChartView chart =
                new LiquidGlassComponents.LiquidBpChartView(this, engine, pts);
            cc.addView(chart, new LinearLayout.LayoutParams(-1, dp(215f)));
        } else {
            LiquidGlassComponents.LiquidGlassCard hintCard = glassCard(20f);
            LinearLayout hc = innerBox(hintCard);
            hc.addView(muted("أضف قراءتين على الأقل في هذا النطاق لعرض المنحنى البياني.", 13f));
        }
    }

    ArrayList<Reading> filterReadingsByRange(List<Reading> readings, int rangeIdx) {
        if (rangeIdx == 2) return new ArrayList<>(readings); // الكل
        long days = rangeIdx == 0 ? 7L : 30L;
        long cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L;
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        ArrayList<Reading> out = new ArrayList<>();
        for (Reading r : readings) {
            try {
                Date d = fmt.parse(r.created);
                if (d != null && d.getTime() >= cutoff) {
                    out.add(r);
                }
            } catch (ParseException ignored) {
                out.add(r);
            }
        }
        return out;
    }

    List<LiquidGlassComponents.ChartPoint> buildChartPoints(List<Reading> newestFirst, int rangeIdx, int maxPoints) {
        ArrayList<Reading> ranged = filterReadingsByRange(newestFirst, rangeIdx);
        int take = Math.min(maxPoints, ranged.size());
        ArrayList<LiquidGlassComponents.ChartPoint> pts = new ArrayList<>(take);
        for (int i = take - 1; i >= 0; i--) {
            Reading r = ranged.get(i);
            String shortDate = r.created != null && r.created.length() >= 10
                ? r.created.substring(5, 10)
                : (r.created == null ? "" : r.created);
            pts.add(new LiquidGlassComponents.ChartPoint(
                (int) Math.round(r.avgSys()),
                (int) Math.round(r.avgDia()),
                r.pulse,
                shortDate));
        }
        return pts;
    }

    // ==================== 5. PDF REPORT SCREEN ====================

    void renderPdfScreen() {
        addTopHeader("تقرير PDF الطبي • " + (activeUserName.isEmpty() ? "—" : activeUserName), true);

        if (activeUserId == -1) {
            renderEmptyUsersOnboarding();
            return;
        }

        ArrayList<Reading> readings = loadReadings(activeUserId);

        LiquidGlassComponents.LiquidGlassCard summaryCard = glassCard(22f);
        LinearLayout sc = innerBox(summaryCard);
        sc.addView(text("ملخص التقرير الجاهز للتصدير", 16f, true));
        space(sc, 4f);
        sc.addView(muted("سيتم إنشاء ملف PDF باللغة العربية يتضمن كافة القياسات المسجلة والإحصائيات.", 12.8f));
        space(sc, 12f);

        if (readings.isEmpty()) {
            TextView empty = muted("لا توجد قياسات لتضمينها في التقرير بعد.", 13.5f);
            sc.addView(empty);
            return;
        }

        int count = readings.size();
        double sumSys = 0, sumDia = 0, sumPulse = 0;
        int pulseCount = 0;
        for (Reading r : readings) {
            sumSys += r.avgSys();
            sumDia += r.avgDia();
            if (r.pulse != null) {
                sumPulse += r.pulse;
                pulseCount++;
            }
        }

        LinearLayout row1 = row();
        row1.addView(metricSubTile("عدد القياسات", String.valueOf(count), engine.textPrimary), weighted(1f));
        hSpace(row1, 8f);
        row1.addView(metricSubTile("متوسط الضغط",
            ltr(Math.round(sumSys / count) + "/" + Math.round(sumDia / count)), engine.accent), weighted(1.2f));
        hSpace(row1, 8f);
        row1.addView(metricSubTile("متوسط النبض",
            pulseCount > 0 ? String.valueOf(Math.round(sumPulse / pulseCount)) : "—", engine.pulseColor), weighted(1f));
        sc.addView(row1);

        space(sc, 14f);
        LiquidGlassComponents.LiquidGlassButton exportBtn =
            glassButton("إنشاء وحفظ تقرير PDF", LiquidGlassComponents.IconKind.PDF, true, engine.accent);
        exportBtn.setOnClickListener(v -> exportPdf());
        sc.addView(exportBtn, new LinearLayout.LayoutParams(-1, dp(46f)));

        // Frosted preview of the report text
        LiquidGlassComponents.LiquidGlassCard previewCard = glassCard(20f);
        LinearLayout pc = innerBox(previewCard);
        pc.addView(text("معاينة محتوى التقرير", 14.5f, true));
        space(pc, 8f);
        String previewBody = buildPdfReportText();
        if (previewBody.length() > 750) {
            previewBody = previewBody.substring(0, 750) + "\n...";
        }
        TextView previewTv = muted(previewBody, 12f);
        pc.addView(previewTv);
    }

    // ==================== 6. SETTINGS SCREEN ====================

    void renderSettingsScreen() {
        addTopHeader("الإعدادات والمستخدمون", false);

        // Theme & Visual Effects Card
        LiquidGlassComponents.LiquidGlassCard appearanceCard = glassCard(22f);
        LinearLayout ac = innerBox(appearanceCard);
        ac.addView(text("المظهر والتصميم الزجاجي", 16f, true));
        space(ac, 10f);

        final String[] themes = {"الوضع الفاتح", "الوضع الداكن"};
        LiquidGlassComponents.LiquidGlassTabs themeTabs =
            new LiquidGlassComponents.LiquidGlassTabs(this, engine, themes, darkGlass ? 1 : 0);
        themeTabs.setOnOptionSelectedListener(idx -> {
            boolean wantDark = idx == 1;
            if (wantDark != darkGlass) {
                darkGlass = wantDark;
                prefs.edit().putBoolean(KEY_DARK_GLASS, darkGlass).apply();
                rebuildThemeShell();
            }
        });
        ac.addView(themeTabs, new LinearLayout.LayoutParams(-1, -2));

        divider(ac, 14f, 12f);

        LinearLayout fxRow = row();
        LinearLayout fxText = column();
        fxText.addView(text("انكسار الزجاج والحركة الفائقة", 14f, true));
        fxText.addView(muted("أوقفه لتوفير البطارية على الأجهزة الضعيفة.", 11.8f));
        fxRow.addView(fxText, weighted(1f));
        hSpace(fxRow, 10f);
        LiquidGlassComponents.LiquidGlassSwitch fxSwitch =
            new LiquidGlassComponents.LiquidGlassSwitch(this, engine, !reducedEffects);
        fxSwitch.setOnCheckedChangeListener(checked -> {
            reducedEffects = !checked;
            prefs.edit().putBoolean(KEY_REDUCED_FX, reducedEffects).apply();
            rebuildThemeShell();
        });
        fxRow.addView(fxSwitch);
        ac.addView(fxRow);

        // Users Management Card
        LiquidGlassComponents.LiquidGlassCard usersCard = glassCard(22f);
        LinearLayout uc = innerBox(usersCard);
        LinearLayout uh = row();
        uh.addView(text("ملفات المستخدمين", 16f, true), weighted(1f));
        LiquidGlassComponents.LiquidGlassButton addUserBtn =
            glassButton("مستخدم جديد", LiquidGlassComponents.IconKind.PLUS, true, engine.accent);
        addUserBtn.setMinimumHeight(dp(38f));
        addUserBtn.setOnClickListener(v -> addUserDialog());
        uh.addView(addUserBtn, new LinearLayout.LayoutParams(-2, dp(38f)));
        uc.addView(uh);
        space(uc, 10f);

        ArrayList<UserItem> users = loadUsers();
        if (users.isEmpty()) {
            uc.addView(muted("لا يوجد مستخدمون مسجلون بعد.", 13f));
        } else {
            for (int i = 0; i < users.size(); i++) {
                UserItem u = users.get(i);
                boolean isActive = u.id == activeUserId;

                LiquidGlassComponents.LiquidGlassCard uRowCard = subGlassBox(uc, 16f);
                if (isActive) {
                    uRowCard.tint(engine.accent, engine.dark ? 0.22f : 0.12f);
                }
                LinearLayout uRow = row();
                uRow.setClickable(true);
                uRow.setOnClickListener(v -> setActiveUser(u.id, u.name));

                TextView avatar = new TextView(this);
                avatar.setText(initialLetter(u.name));
                avatar.setTextSize(16f);
                avatar.setTypeface(null, Typeface.BOLD);
                avatar.setTextColor(Color.WHITE);
                avatar.setGravity(Gravity.CENTER);
                GradientDrawable avBg = new GradientDrawable();
                avBg.setShape(GradientDrawable.OVAL);
                avBg.setColor(engine.avatarColorFor(u.name));
                avatar.setBackground(avBg);
                uRow.addView(avatar, new LinearLayout.LayoutParams(dp(38f), dp(38f)));

                hSpace(uRow, 10f);
                LinearLayout uInfo = column();
                uInfo.addView(text(u.name + (isActive ? "  (النشط)" : ""), 14.5f, true));
                uInfo.addView(muted(u.count + " قياس", 11.5f));
                uRow.addView(uInfo, weighted(1f));

                if (!isActive) {
                    LiquidGlassComponents.LiquidGlassButton switchBtn =
                        glassButton("اختيار", null, false, engine.accent);
                    switchBtn.setMinimumHeight(dp(34f));
                    switchBtn.setOnClickListener(v -> setActiveUser(u.id, u.name));
                    uRow.addView(switchBtn, new LinearLayout.LayoutParams(-2, dp(34f)));
                    hSpace(uRow, 6f);
                }

                LiquidGlassComponents.LiquidGlassButton delBtn =
                    iconButton(LiquidGlassComponents.IconKind.TRASH, engine.dangerText);
                delBtn.setMinimumHeight(dp(34f));
                delBtn.setOnClickListener(v -> confirmDeleteUser(u));
                uRow.addView(delBtn, new LinearLayout.LayoutParams(dp(36f), dp(34f)));

                uRowCard.addView(uRow, new FrameLayout.LayoutParams(-1, -2));
                if (i < users.size() - 1) space(uc, 8f);
            }
        }

        // About & Medical Disclaimer Card
        LiquidGlassComponents.LiquidGlassCard aboutCard = glassCard(20f);
        LinearLayout ab = innerBox(aboutCard);
        ab.addView(text("عن التطبيق", 15f, true));
        space(ab, 4f);
        ab.addView(muted("دفتر ضغط الدم • الإصدار 1.3.0 (Liquid Glass UI)", 12.5f));
        space(ab, 4f);
        ab.addView(muted(
            "تطبيق محلي يحفظ قياساتك على هاتفك باستخدام SQLite دون اتصال بالإنترنت. " +
                "النتائج والتصنيفات للمتابعة الشخصية فقط ولا تُعد تشخيصًا طبيًا.",
            12f));
    }

    // ==================== USER DIALOGS ====================

    void showUserSwitcherDialog() {
        ArrayList<UserItem> users = loadUsers();
        LinearLayout box = column();
        box.setPadding(dp(18f), dp(10f), dp(18f), dp(6f));

        final AlertDialog[] holder = new AlertDialog[1];
        for (int i = 0; i < users.size(); i++) {
            UserItem u = users.get(i);
            boolean sel = u.id == activeUserId;
            LiquidGlassComponents.LiquidGlassButton btn = glassButton(
                u.name + " (" + u.count + ")",
                sel ? LiquidGlassComponents.IconKind.CHECK : LiquidGlassComponents.IconKind.USER,
                sel, engine.accent);
            btn.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                setActiveUser(u.id, u.name);
            });
            box.addView(btn, new LinearLayout.LayoutParams(-1, dp(44f)));
            space(box, 6f);
        }

        AlertDialog dlg = themedDialogBuilder()
            .setTitle("اختيار المستخدم")
            .setView(box)
            .setNeutralButton("＋ مستخدم جديد", (d, w) -> addUserDialog())
            .setNegativeButton("إغلاق", null)
            .create();
        holder[0] = dlg;
        dlg.show();
        styleDialog(dlg, false);
    }

    void addUserDialog() {
        LinearLayout container = column();
        container.setPadding(dp(20f), dp(12f), dp(20f), dp(8f));
        LiquidGlassComponents.LiquidGlassInput nameInput =
            new LiquidGlassComponents.LiquidGlassInput(
                this, engine, "اسم المستخدم", "مثال: أحمد، والدتي...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        container.addView(nameInput);

        AlertDialog dlg = themedDialogBuilder()
            .setTitle("إضافة مستخدم جديد")
            .setView(container)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ", (d, w) -> {
                String n = nameInput.text();
                if (n.isEmpty()) {
                    toast("يرجى كتابة الاسم");
                    return;
                }
                long id = db.addUser(n);
                setActiveUser((int) id, n);
            })
            .create();
        dlg.show();
        styleDialog(dlg, false);
    }

    void confirmDeleteUser(UserItem u) {
        AlertDialog dlg = themedDialogBuilder()
            .setTitle("حذف المستخدم")
            .setMessage("سيتم حذف «" + u.name + "» وجميع قياساته نهائيًا. هل تريد المتابعة؟")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حذف", (d, w) -> {
                db.deleteUser(u.id);
                if (activeUserId == u.id) {
                    activeUserId = -1;
                    activeUserName = "";
                    ensureActiveUserSelected();
                }
                renderCurrentScreen();
            })
            .create();
        dlg.show();
        styleDialog(dlg, false);
    }

    // ==================== GLASS DIALOG STYLING ====================

    AlertDialog.Builder themedDialogBuilder() {
        int res = darkGlass
            ? android.R.style.Theme_Material_Dialog_Alert
            : android.R.style.Theme_Material_Light_Dialog_Alert;
        return new AlertDialog.Builder(this, res);
    }

    void styleDialog(AlertDialog dialog, boolean hasDangerNeutral) {
        Window w = dialog.getWindow();
        if (w != null) {
            GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                darkGlass
                    ? new int[]{Color.argb(238, 12, 34, 44), Color.argb(228, 8, 24, 32)}
                    : new int[]{Color.argb(246, 242, 250, 251), Color.argb(236, 226, 242, 246)});
            bg.setCornerRadius(dp(24f));
            bg.setStroke(dp(1.2f), darkGlass ? Color.argb(90, 255, 255, 255) : Color.argb(240, 255, 255, 255));
            w.setBackgroundDrawable(bg);
            if (Build.VERSION.SDK_INT >= 31 && !reducedEffects) {
                try {
                    Api31.applyDialogBlur(w, dp(24f));
                } catch (Throwable ignored) {}
            }
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.90f);
            w.setAttributes(lp);
        }
        Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Button neg = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        Button neu = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (pos != null) {
            pos.setTextColor(engine.accent);
            pos.setTypeface(null, Typeface.BOLD);
            pos.setAllCaps(false);
        }
        if (neg != null) {
            neg.setTextColor(engine.textMuted);
            neg.setAllCaps(false);
        }
        if (neu != null) {
            neu.setTextColor(hasDangerNeutral ? engine.dangerText : engine.accent);
            neu.setAllCaps(false);
        }
    }

    // ==================== CAMERA & OCR (PRESERVED) ====================

    void chooseMeasurementImage() {
        AlertDialog dlg = themedDialogBuilder()
            .setTitle("القياس الذكي بالكاميرا")
            .setItems(new String[]{
                "التقاط صورة الآن",
                "اختيار صورة من المعرض"
            }, (dialog, which) -> {
                if (which == 0) launchCameraCapture();
                else launchGalleryPicker();
            })
            .setNegativeButton("إلغاء", null)
            .create();
        dlg.show();
        styleDialog(dlg, false);
    }

    void launchGalleryPicker() {
        try {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            startActivityForResult(Intent.createChooser(pick, "اختر صورة جهاز الضغط"), OCR_REQUEST);
        } catch (Exception e) {
            toast("تعذر فتح معرض الصور");
        }
    }

    void launchCameraCapture() {
        if (Build.VERSION.SDK_INT <= 28 &&
            checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, CAMERA_PERMISSION_REQUEST);
            return;
        }
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, "DaftarDaght_" + System.currentTimeMillis() + ".jpg");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) {
                values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/DaftarDaght");
            }
            cameraImageUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (cameraImageUri == null) {
                toast("تعذر تجهيز مكان حفظ الصورة");
                return;
            }
            Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            camera.putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri);
            camera.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(camera, OCR_REQUEST);
        } catch (Exception e) {
            cameraImageUri = null;
            toast("تعذر فتح الكاميرا");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                launchCameraCapture();
            } else {
                toast("يلزم السماح بحفظ الصورة لالتقاط صورة كاملة الدقة");
            }
        }
    }

    Bitmap decodeScaledBitmap(Uri uri, int maxDim) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in != null) BitmapFactory.decodeStream(in, null, bounds);
        }
        int sample = 1;
        int w = bounds.outWidth;
        int h = bounds.outHeight;
        while (w / sample > maxDim || h / sample > maxDim) sample *= 2;

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            return BitmapFactory.decodeStream(in, null, opts);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == OCR_REQUEST && resultCode != RESULT_OK) {
            cameraImageUri = null;
        }

        if (requestCode == OCR_REQUEST && resultCode == RESULT_OK && (data != null || cameraImageUri != null)) {
            try {
                Bitmap bitmap = null;
                Uri imageUri = data == null ? null : data.getData();
                if (imageUri == null && cameraImageUri != null) imageUri = cameraImageUri;
                if (imageUri != null) bitmap = decodeScaledBitmap(imageUri, 2048);
                if (bitmap == null && data != null && data.getExtras() != null) {
                    Object extra = data.getExtras().get("data");
                    if (extra instanceof Bitmap) bitmap = (Bitmap) extra;
                }
                cameraImageUri = null;

                if (bitmap == null) {
                    toast("لم نتمكن من قراءة الصورة. حاول التقاطها من جديد.");
                    return;
                }
                if (textRecognizer == null) {
                    toast("ميزة قراءة الصور غير متاحة على هذا الجهاز حاليًا");
                    return;
                }
                toast("جارٍ قراءة الأرقام من الصورة...");
                InputImage image = InputImage.fromBitmap(bitmap, 0);
                textRecognizer.process(image)
                    .addOnSuccessListener(result -> {
                        int[] values = parseOcrValues(result);
                        showOcrReview(result.getText(), values[0], values[1], values[2]);
                    })
                    .addOnFailureListener(e -> toast("تعذر التعرف على الأرقام. جرّب صورة أوضح."));
            } catch (Exception e) {
                toast("حدث خطأ أثناء فتح الصورة");
            }
        }

        if (requestCode == PDF_REQUEST && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) {
                toast("لم يتم اختيار مكان الحفظ");
                return;
            }
            try {
                createPdf(uri, pendingPdfText);
                toast("تم إنشاء تقرير PDF بنجاح");
            } catch (Exception e) {
                toast("تعذر إنشاء ملف PDF");
            }
        }
    }

    int[] parseOcrValues(Text result) {
        int sys = 0, dia = 0, pulse = 0;
        ArrayList<int[]> numbers = new ArrayList<>();
        int order = 0;
        Pattern numberPattern = Pattern.compile("[0-9]{2,3}");

        for (Text.TextBlock block : result.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                String raw = normalizeDigits(line.getText()).toUpperCase(Locale.ROOT);
                android.graphics.Rect bounds = line.getBoundingBox();
                int y = bounds == null ? order * 1000 : (bounds.top + bounds.bottom) / 2;

                int label = 0;
                if (raw.matches("(?s).*\\bSYS\\b.*") || raw.contains("SYSTOLIC")) label = 1;
                else if (raw.matches("(?s).*\\bDIA\\b.*") || raw.contains("DIASTOLIC")) label = 2;
                else if (raw.matches("(?s).*\\bPUL\\b.*") || raw.contains("PULSE") || raw.matches("(?s).*\\bPR\\b.*")) label = 3;

                Matcher matcher = numberPattern.matcher(raw);
                while (matcher.find()) {
                    int value = parseInt(matcher.group());
                    if (value >= 20 && value <= 280) numbers.add(new int[]{y, order++, value, label});
                }
            }
        }

        Collections.sort(numbers, (a, b) -> a[0] != b[0] ? Integer.compare(a[0], b[0]) : Integer.compare(a[1], b[1]));

        for (int[] item : numbers) {
            int value = item[2];
            if (item[3] == 1 && value >= 50 && value <= 280) sys = value;
            if (item[3] == 2 && value >= 30 && value <= 180) dia = value;
            if (item[3] == 3 && value >= 20 && value <= 250) pulse = value;
        }

        int lastValue = -1;
        for (int[] item : numbers) {
            int value = item[2];
            if (value == lastValue) continue;
            lastValue = value;
            if (item[3] != 0) continue;
            if (sys == 0 && value >= 50 && value <= 280) sys = value;
            else if (dia == 0 && value >= 30 && value <= 180) dia = value;
            else if (pulse == 0 && value >= 20 && value <= 250) pulse = value;
        }

        if (sys < 50 || sys > 280) sys = 0;
        if (dia < 30 || dia > 180) dia = 0;
        if (pulse < 20 || pulse > 250) pulse = 0;
        return new int[]{sys, dia, pulse};
    }

    int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (Exception e) { return 0; }
    }

    static String normalizeDigits(String s) {
        return s.replace('٠', '0').replace('١', '1')
            .replace('٢', '2').replace('٣', '3')
            .replace('٤', '4').replace('٥', '5')
            .replace('٦', '6').replace('٧', '7')
            .replace('٨', '8').replace('٩', '9')
            .replace('۰', '0').replace('۱', '1')
            .replace('۲', '2').replace('۳', '3')
            .replace('۴', '4').replace('۵', '5')
            .replace('۶', '6').replace('۷', '7')
            .replace('۸', '8').replace('۹', '9');
    }

    void showOcrReview(String recognized, int sysValue, int diaValue, int pulseValue) {
        LinearLayout layout = column();
        layout.setPadding(dp(18f), dp(12f), dp(18f), dp(10f));
        layout.addView(muted("راجع الأرقام المستخرجة وعدّلها إن لزم قبل الحفظ.", 13f));
        space(layout, 10f);

        LiquidGlassComponents.LiquidGlassInput sys =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "SYS – الانقباضي", "SYS", InputType.TYPE_CLASS_NUMBER);
        LiquidGlassComponents.LiquidGlassInput dia =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "DIA – الانبساطي", "DIA", InputType.TYPE_CLASS_NUMBER);
        LiquidGlassComponents.LiquidGlassInput pulse =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "PULSE – النبض", "اختياري", InputType.TYPE_CLASS_NUMBER);

        if (sysValue > 0) sys.setText(String.valueOf(sysValue));
        if (diaValue > 0) dia.setText(String.valueOf(diaValue));
        if (pulseValue > 0) pulse.setText(String.valueOf(pulseValue));

        LinearLayout pair = row();
        pair.addView(sys, weighted(1f));
        hSpace(pair, 10f);
        pair.addView(dia, weighted(1f));
        layout.addView(pair);
        space(layout, 10f);
        layout.addView(pulse);

        if (recognized == null || recognized.trim().isEmpty() || sysValue == 0 || diaValue == 0) {
            space(layout, 8f);
            TextView warn = muted("لم يتم التعرف على جميع القيم بثقة. أدخلها يدويًا بعد النظر إلى شاشة الجهاز.", 12.5f);
            warn.setTextColor(engine.warningText);
            layout.addView(warn);
        }

        space(layout, 10f);
        layout.addView(text("النص الذي قرأه التطبيق:", 12.5f, true));
        space(layout, 4f);
        TextView rawText = muted(
            recognized == null || recognized.trim().isEmpty() ? "لم يقرأ التطبيق أي نص من الصورة." : recognized, 12f);
        rawText.setTextIsSelectable(true);
        rawText.setPadding(dp(10f), dp(8f), dp(10f), dp(8f));
        layout.addView(rawText);

        ScrollView sc = new ScrollView(this);
        sc.addView(layout);

        AlertDialog dlg = themedDialogBuilder()
            .setTitle("مراجعة القياس المستخرج")
            .setView(sc)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("تأكيد وحفظ", (dialog, which) -> {
                try {
                    String st = normalizeDigits(sys.text());
                    String dt = normalizeDigits(dia.text());
                    String pt = normalizeDigits(pulse.text());
                    if (st.isEmpty() || dt.isEmpty()) {
                        toast("أدخل الانقباضي والانبساطي");
                        return;
                    }
                    int s = Integer.parseInt(st);
                    int d = Integer.parseInt(dt);
                    if (!valid(s, d)) {
                        toast("القيم غير منطقية؛ راجع الأرقام على شاشة الجهاز");
                        return;
                    }
                    Integer p = null;
                    if (!pt.isEmpty()) {
                        p = Integer.parseInt(pt);
                        if (p < 20 || p > 250) {
                            toast("تحقق من قيمة النبض");
                            return;
                        }
                    }
                    db.addMeasure(activeUserId, s, d, null, null, p, "وقت آخر", "تم إدخال القياس من صورة");
                    toast("تم حفظ القياس المستخرج بنجاح");
                    navigateTo(TAB_HOME);
                } catch (Exception e) {
                    toast("تحقق من الأرقام المدخلة");
                }
            })
            .create();
        dlg.show();
        styleDialog(dlg, false);
    }

    static boolean valid(int s, int d) {
        return s >= 50 && s <= 280 && d >= 30 && d <= 180 && s > d;
    }

    void editMeasureDialog(int id, int s1, int d1, Integer s2, Integer d2,
                           String pulseValue, String per, String noteValue) {
        LinearLayout layout = column();
        layout.setPadding(dp(18f), dp(12f), dp(18f), dp(10f));

        LiquidGlassComponents.LiquidGlassInput e1 =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "الانقباضي SYS", "SYS", InputType.TYPE_CLASS_NUMBER);
        LiquidGlassComponents.LiquidGlassInput e2 =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "الانبساطي DIA", "DIA", InputType.TYPE_CLASS_NUMBER);
        LiquidGlassComponents.LiquidGlassInput e3 =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "SYS اختياري", "—", InputType.TYPE_CLASS_NUMBER);
        LiquidGlassComponents.LiquidGlassInput e4 =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "DIA اختياري", "—", InputType.TYPE_CLASS_NUMBER);
        LiquidGlassComponents.LiquidGlassInput ep =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "النبض (اختياري)", "—", InputType.TYPE_CLASS_NUMBER);
        LiquidGlassComponents.LiquidGlassInput en =
            new LiquidGlassComponents.LiquidGlassInput(this, engine, "ملاحظات", "—", InputType.TYPE_CLASS_TEXT);

        e1.setText(String.valueOf(s1));
        e2.setText(String.valueOf(d1));
        if (s2 != null) e3.setText(String.valueOf(s2));
        if (d2 != null) e4.setText(String.valueOf(d2));
        if (!"غير مسجل".equals(pulseValue)) ep.setText(pulseValue);
        en.setText(noteValue);

        layout.addView(text("القراءة الأولى", 14f, true));
        space(layout, 4f);
        LinearLayout r1 = row();
        r1.addView(e1, weighted(1f));
        hSpace(r1, 10f);
        r1.addView(e2, weighted(1f));
        layout.addView(r1);

        space(layout, 10f);
        layout.addView(text("القراءة الثانية (اختيارية)", 14f, true));
        space(layout, 4f);
        LinearLayout r2 = row();
        r2.addView(e3, weighted(1f));
        hSpace(r2, 10f);
        r2.addView(e4, weighted(1f));
        layout.addView(r2);

        space(layout, 10f);
        layout.addView(ep);
        space(layout, 8f);
        layout.addView(en);

        space(layout, 10f);
        layout.addView(text("فترة القياس", 13.5f, true));
        space(layout, 6f);
        final String[] periods = {"صباحًا", "مساءً", "وقت آخر"};
        int initSel = 0;
        for (int i = 0; i < periods.length; i++) if (periods[i].equals(per)) initSel = i;
        LiquidGlassComponents.LiquidGlassTabs periodTabs =
            new LiquidGlassComponents.LiquidGlassTabs(this, engine, periods, initSel);
        layout.addView(periodTabs, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);

        AlertDialog dlg = themedDialogBuilder()
            .setTitle("تعديل القياس")
            .setView(scroll)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ التعديلات", (dialog, which) -> {
                try {
                    int a = Integer.parseInt(normalizeDigits(e1.text()));
                    int b = Integer.parseInt(normalizeDigits(e2.text()));
                    String ct = normalizeDigits(e3.text());
                    String dt = normalizeDigits(e4.text());
                    Integer c = null, d = null;
                    if (!ct.isEmpty() || !dt.isEmpty()) {
                        if (ct.isEmpty() || dt.isEmpty()) {
                            toast("أكمل القراءة الثانية أو اتركها فارغة");
                            return;
                        }
                        c = Integer.parseInt(ct);
                        d = Integer.parseInt(dt);
                    }
                    if (!valid(a, b) || (c != null && !valid(c, d))) {
                        toast("تحقق من قيم الضغط");
                        return;
                    }
                    Integer p = null;
                    String pv = normalizeDigits(ep.text());
                    if (!pv.isEmpty()) {
                        p = Integer.parseInt(pv);
                        if (p < 20 || p > 250) {
                            toast("تحقق من قيمة النبض");
                            return;
                        }
                    }
                    db.updateMeasure(id, a, b, c, d, p, periods[periodTabs.getSelectedIndex()], en.text());
                    toast("تم تعديل القياس");
                    renderCurrentScreen();
                } catch (Exception ex) {
                    toast("يرجى التأكد من صحة الأرقام");
                }
            })
            .create();
        dlg.show();
        styleDialog(dlg, false);
    }

    // ==================== PDF EXPORT (PRESERVED LOGIC) ====================

    String buildPdfReportText() {
        Cursor c = db.getReadableDatabase().rawQuery(
            "SELECT created,sys1,dia1,sys2,dia2,pulse,period,note FROM readings WHERE user_id=? ORDER BY id DESC",
            new String[]{String.valueOf(activeUserId)});
        if (!c.moveToFirst()) {
            c.close();
            return "";
        }

        int count = 0;
        double sumSys = 0, sumDia = 0, sumPulse = 0;
        int pulseCount = 0;

        StringBuilder report = new StringBuilder();
        report.append("دفتر ضغط الدم\nتقرير قياسات المستخدم: ")
            .append(activeUserName)
            .append("\nتاريخ إنشاء التقرير: ")
            .append(new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()))
            .append("\n========================================\n\n");

        do {
            String date = c.getString(0);
            int s1 = c.getInt(1), d1 = c.getInt(2);
            Integer s2 = c.isNull(3) ? null : c.getInt(3);
            Integer d2 = c.isNull(4) ? null : c.getInt(4);
            Integer pulse = c.isNull(5) ? null : c.getInt(5);
            String period = c.isNull(6) ? "" : c.getString(6);
            String note = c.isNull(7) ? "" : c.getString(7);

            double avgS = s2 == null ? s1 : (s1 + s2) / 2.0;
            double avgD = d2 == null ? d1 : (d1 + d2) / 2.0;
            sumSys += avgS;
            sumDia += avgD;
            count++;

            report.append("القياس رقم ").append(count)
                .append("\nالتاريخ والوقت: ").append(date)
                .append("\nالفترة: ").append(period)
                .append("\nالقراءة الأولى: ").append(s1).append(" / ").append(d1).append(" mmHg\n");

            if (s2 != null) {
                report.append("القراءة الثانية: ").append(s2).append(" / ").append(d2)
                    .append(" mmHg\nمتوسط القراءتين: ")
                    .append(Math.round(avgS)).append(" / ").append(Math.round(avgD)).append(" mmHg\n");
            }

            if (pulse != null) {
                report.append("النبض: ").append(pulse).append(" نبضة/دقيقة\n");
                sumPulse += pulse;
                pulseCount++;
            } else {
                report.append("النبض: غير مسجل\n");
            }

            if (!note.isEmpty()) report.append("ملاحظات: ").append(note).append("\n");
            report.append("----------------------------------------\n\n");
        } while (c.moveToNext());

        c.close();

        report.append("\nملخص وإحصائيات المستخدم\n")
            .append("عدد القياسات: ").append(count)
            .append("\nمتوسط الضغط الانقباضي: ").append(Math.round(sumSys / count)).append(" mmHg")
            .append("\nمتوسط الضغط الانبساطي: ").append(Math.round(sumDia / count)).append(" mmHg\n");

        if (pulseCount > 0) {
            report.append("متوسط النبض: ").append(Math.round(sumPulse / pulseCount)).append(" نبضة/دقيقة\n");
        } else {
            report.append("متوسط النبض: لا توجد بيانات\n");
        }

        report.append("\nهذا التقرير يعرض القياسات المسجلة في التطبيق ولا يُعد تشخيصًا طبيًا.");
        return report.toString();
    }

    void exportPdf() {
        String textReport = buildPdfReportText();
        if (textReport.isEmpty()) {
            toast("لا توجد قياسات لتصديرها");
            return;
        }
        pendingPdfText = textReport;

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.putExtra(Intent.EXTRA_TITLE, "تقرير ضغط الدم - " + activeUserName + ".pdf");
        try {
            startActivityForResult(intent, PDF_REQUEST);
        } catch (Exception e) {
            toast("تعذر فتح نافذة حفظ ملف PDF");
        }
    }

    void createPdf(Uri uri, String content) throws IOException {
        PdfDocument document = new PdfDocument();
        TextPaint paint = new TextPaint();
        paint.setColor(Color.BLACK);
        paint.setTextSize(12);
        paint.setAntiAlias(true);

        int pageWidth = 595, pageHeight = 842, margin = 42;
        int contentWidth = pageWidth - margin * 2;

        StaticLayout layout = StaticLayout.Builder.obtain(
            content, 0, content.length(), paint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(5, 1.15f)
            .setIncludePad(true)
            .build();

        int usableHeight = pageHeight - margin * 2;
        int totalHeight = layout.getHeight();
        int pages = Math.max(1, (int) Math.ceil(totalHeight / (double) usableHeight));

        for (int i = 0; i < pages; i++) {
            PdfDocument.PageInfo info =
                new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, i + 1).create();
            PdfDocument.Page page = document.startPage(info);
            Canvas canvas = page.getCanvas();

            canvas.drawColor(Color.WHITE);
            canvas.save();
            canvas.clipRect(margin, margin, pageWidth - margin, pageHeight - margin);
            canvas.translate(margin, margin - i * usableHeight);
            layout.draw(canvas);
            canvas.restore();

            TextPaint footer = new TextPaint();
            footer.setColor(Color.GRAY);
            footer.setTextSize(9);
            footer.setAntiAlias(true);
            canvas.drawText("Daftar Daght AlDam - Page " + (i + 1) + " / " + pages,
                margin, pageHeight - 18, footer);
            document.finishPage(page);
        }

        try (OutputStream out = getContentResolver().openOutputStream(uri)) {
            if (out == null) throw new IOException("تعذر فتح الملف");
            document.writeTo(out);
        } finally {
            document.close();
        }
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    // ==================== DATA MODELS & QUERIES ====================

    static final class UserItem {
        final int id;
        final String name;
        final int count;

        UserItem(int id, String name, int count) {
            this.id = id;
            this.name = name;
            this.count = count;
        }
    }

    ArrayList<UserItem> loadUsers() {
        ArrayList<UserItem> list = new ArrayList<>();
        Cursor cur = db.getReadableDatabase().rawQuery(
            "SELECT u.id, u.name, (SELECT COUNT(*) FROM readings r WHERE r.user_id = u.id) AS cnt " +
                "FROM users u ORDER BY u.name COLLATE NOCASE",
            null);
        if (cur.moveToFirst()) {
            do {
                list.add(new UserItem(cur.getInt(0), cur.getString(1), cur.getInt(2)));
            } while (cur.moveToNext());
        }
        cur.close();
        return list;
    }

    ArrayList<Reading> loadReadings(int userId) {
        ArrayList<Reading> list = new ArrayList<>();
        Cursor cur = db.getReadableDatabase().rawQuery(
            "SELECT id,created,sys1,dia1,sys2,dia2,pulse,period,note FROM readings WHERE user_id=? ORDER BY id DESC",
            new String[]{String.valueOf(userId)});
        if (cur.moveToFirst()) {
            do {
                list.add(new Reading(
                    cur.getInt(0),
                    cur.getString(1),
                    cur.getInt(2),
                    cur.getInt(3),
                    cur.isNull(4) ? null : cur.getInt(4),
                    cur.isNull(5) ? null : cur.getInt(5),
                    cur.isNull(6) ? null : cur.getInt(6),
                    cur.isNull(7) ? "" : cur.getString(7),
                    cur.isNull(8) ? "" : cur.getString(8)
                ));
            } while (cur.moveToNext());
        }
        cur.close();
        return list;
    }

    static final class Reading {
        final int id;
        final String created;
        final int sys1, dia1;
        final Integer sys2, dia2, pulse;
        final String period, note;

        Reading(int id, String created, int sys1, int dia1,
                Integer sys2, Integer dia2, Integer pulse,
                String period, String note) {
            this.id = id;
            this.created = created;
            this.sys1 = sys1;
            this.dia1 = dia1;
            this.sys2 = sys2;
            this.dia2 = dia2;
            this.pulse = pulse;
            this.period = period;
            this.note = note;
        }

        double avgSys() {
            return sys2 == null ? sys1 : (sys1 + sys2) / 2.0;
        }

        double avgDia() {
            return dia2 == null ? dia1 : (dia1 + dia2) / 2.0;
        }
    }

    class TextWatcherHelper {
        final EditText a, b, c, d;
        final View box;
        final TextView result;
        final LinearLayout badgeSlot;

        TextWatcherHelper(EditText a, EditText b, EditText c, EditText d,
                          View box, TextView result, LinearLayout badgeSlot) {
            this.a = a;
            this.b = b;
            this.c = c;
            this.d = d;
            this.box = box;
            this.result = result;
            this.badgeSlot = badgeSlot;
        }

        void attach() {
            TextWatcher w = new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                public void onTextChanged(CharSequence s, int start, int before, int count) { calculate(); }
                public void afterTextChanged(Editable e) {}
            };
            a.addTextChangedListener(w);
            b.addTextChangedListener(w);
            c.addTextChangedListener(w);
            d.addTextChangedListener(w);
        }

        void calculate() {
            try {
                String av = normalizeDigits(a.getText().toString().trim());
                String bv = normalizeDigits(b.getText().toString().trim());
                String cv = normalizeDigits(c.getText().toString().trim());
                String dv = normalizeDigits(d.getText().toString().trim());

                if (av.isEmpty() || bv.isEmpty()) {
                    box.setVisibility(View.GONE);
                    return;
                }

                int x = Integer.parseInt(av);
                int y = Integer.parseInt(bv);
                if (!valid(x, y)) {
                    box.setVisibility(View.GONE);
                    return;
                }

                int showSys = x;
                int showDia = y;
                String prefix = "القراءة: ";

                if (!cv.isEmpty() && !dv.isEmpty()) {
                    int z = Integer.parseInt(cv);
                    int q = Integer.parseInt(dv);
                    if (valid(z, q)) {
                        showSys = (int) Math.round((x + z) / 2.0);
                        showDia = (int) Math.round((y + q) / 2.0);
                        prefix = "متوسط القراءتين: ";
                    }
                }

                result.setText(prefix + ltr(showSys + " / " + showDia + " mmHg"));
                badgeSlot.removeAllViews();
                badgeSlot.addView(statusBadge(engine.classify(showSys, showDia)));
                box.setVisibility(View.VISIBLE);
            } catch (Exception ex) {
                box.setVisibility(View.GONE);
            }
        }
    }

    // ==================== DATABASE (UNCHANGED SCHEMA) ====================

    class DB extends SQLiteOpenHelper {
        DB(Context c) {
            super(c, "pressure_diary_v2.db", null, 1);
        }

        public void onCreate(SQLiteDatabase d) {
            d.execSQL("CREATE TABLE users(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL)");
            d.execSQL("CREATE TABLE readings(id INTEGER PRIMARY KEY AUTOINCREMENT,user_id INTEGER NOT NULL,created TEXT NOT NULL,sys1 INTEGER NOT NULL,dia1 INTEGER NOT NULL,sys2 INTEGER,dia2 INTEGER,pulse INTEGER,period TEXT,note TEXT,FOREIGN KEY(user_id) REFERENCES users(id))");
        }

        public void onUpgrade(SQLiteDatabase d, int oldV, int newV) {}

        long addUser(String name) {
            ContentValues v = new ContentValues();
            v.put("name", name);
            return getWritableDatabase().insert("users", null, v);
        }

        void deleteUser(int id) {
            SQLiteDatabase d = getWritableDatabase();
            d.delete("readings", "user_id=?", new String[]{String.valueOf(id)});
            d.delete("users", "id=?", new String[]{String.valueOf(id)});
        }

        void deleteMeasure(int id) {
            getWritableDatabase().delete("readings", "id=?", new String[]{String.valueOf(id)});
        }

        void addMeasure(int uid, int s1, int d1, Integer s2, Integer d2,
                        Integer pulse, String period, String note) {
            ContentValues v = new ContentValues();
            v.put("user_id", uid);
            v.put("created", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()));
            v.put("sys1", s1);
            v.put("dia1", d1);
            if (s2 != null) v.put("sys2", s2);
            if (d2 != null) v.put("dia2", d2);
            if (pulse != null) v.put("pulse", pulse);
            v.put("period", period);
            v.put("note", note);
            getWritableDatabase().insert("readings", null, v);
        }

        void updateMeasure(int id, int s1, int d1, Integer s2, Integer d2,
                           Integer pulse, String period, String note) {
            ContentValues v = new ContentValues();
            v.put("sys1", s1);
            v.put("dia1", d1);
            if (s2 == null) v.putNull("sys2"); else v.put("sys2", s2);
            if (d2 == null) v.putNull("dia2"); else v.put("dia2", d2);
            if (pulse == null) v.putNull("pulse"); else v.put("pulse", pulse);
            v.put("period", period);
            v.put("note", note);
            getWritableDatabase().update("readings", v, "id=?", new String[]{String.valueOf(id)});
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (textRecognizer != null) textRecognizer.close();
        if (db != null) db.close();
    }
}
