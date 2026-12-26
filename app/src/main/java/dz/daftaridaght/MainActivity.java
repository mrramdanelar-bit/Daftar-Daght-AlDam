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
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

public class MainActivity extends Activity {
    DB db;
    GlassTheme theme;
    SharedPreferences prefs;
    LinearLayout root;
    ScrollView scrollView;
    boolean darkGlass = false;

    int activeUserId = -1;
    String activeUserName = "";

    static final String PREFS_NAME = "daftar_glass_prefs";
    static final String KEY_DARK_GLASS = "dark_glass_mode";
    static final int PDF_REQUEST = 7412;
    static final int OCR_REQUEST = 7413;
    static final int CAMERA_PERMISSION_REQUEST = 7414;

    Uri cameraImageUri = null;
    String pendingPdfText = "";
    TextRecognizer textRecognizer;

    @Override
    public void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            darkGlass = prefs.getBoolean(KEY_DARK_GLASS, false);
            theme = new GlassTheme(this, darkGlass);
            db = new DB(this);
            try {
                textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            } catch (Throwable ignored) {
                textRecognizer = null;
            }
            showUsers();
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
        l.setBackgroundColor(Color.rgb(243, 247, 246));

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
        if (activeUserId != -1) {
            showUsers();
        } else {
            super.onBackPressed();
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

    void toggleGlassTheme() {
        darkGlass = !darkGlass;
        prefs.edit().putBoolean(KEY_DARK_GLASS, darkGlass).apply();
        theme = new GlassTheme(this, darkGlass);
        applySystemBars();
        if (activeUserId == -1) {
            showUsers();
        } else {
            showProfile();
        }
    }

    int dp(float v) {
        return theme.dp(v);
    }

    TextView text(String value, float sizeSp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(sizeSp);
        t.setTextColor(theme.textPrimary);
        t.setTypeface(null, bold ? Typeface.BOLD : Typeface.NORMAL);
        t.setLineSpacing(dp(2), 1.05f);
        return t;
    }

    TextView muted(String value, float sizeSp) {
        TextView t = text(value, sizeSp, false);
        t.setTextColor(theme.textMuted);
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

    LinearLayout card(float radiusDp) {
        LinearLayout l = column();
        l.setPadding(dp(16), dp(15), dp(16), dp(18));
        l.setBackground(theme.glassCard(radiusDp));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(6), 0, dp(6));
        root.addView(l, p);
        return l;
    }

    LinearLayout card() {
        return card(22f);
    }

    LinearLayout subCard(LinearLayout parent, float radiusDp) {
        LinearLayout l = column();
        l.setPadding(dp(12), dp(10), dp(12), dp(10));
        l.setBackground(theme.glassSubCard(radiusDp));
        parent.addView(l, new LinearLayout.LayoutParams(-1, -2));
        return l;
    }

    View divider(LinearLayout parent, int topDp, int bottomDp) {
        View v = new View(this);
        v.setBackgroundColor(theme.dividerColor);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.8f)));
        p.setMargins(0, dp(topDp), 0, dp(bottomDp));
        parent.addView(v, p);
        return v;
    }

    void space(LinearLayout parent, int heightDp) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(1, dp(heightDp)));
    }

    void hSpace(LinearLayout parent, int widthDp) {
        View v = new View(this);
        parent.addView(v, new LinearLayout.LayoutParams(dp(widthDp), 1));
    }

    Button glassButton(String label, int style) {
        // style: 0 = secondary, 1 = primary, 2 = danger
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(14f);
        b.setTypeface(null, Typeface.BOLD);
        b.setAllCaps(false);
        b.setStateListAnimator(null);
        b.setMinHeight(dp(44));
        b.setMinimumHeight(dp(44));
        b.setPadding(dp(14), dp(8), dp(14), dp(10));
        if (style == 1) {
            b.setTextColor(theme.textOnAccent);
            b.setBackground(theme.glassPrimaryButton(14f));
        } else if (style == 2) {
            b.setTextColor(theme.dangerText);
            b.setBackground(theme.glassDangerButton(14f));
        } else {
            b.setTextColor(theme.dark ? theme.textPrimary : theme.accent);
            b.setBackground(theme.glassSecondaryButton(14f));
        }
        return b;
    }

    LinearLayout.LayoutParams weightedParams(float weight) {
        return new LinearLayout.LayoutParams(0, -2, weight);
    }

    EditText edit(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(15f);
        e.setSingleLine(true);
        e.setTextColor(theme.textPrimary);
        e.setHintTextColor(theme.textMuted);
        e.setInputType(type);
        e.setMinHeight(dp(46));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        e.setBackground(theme.glassInput(14f));
        e.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        e.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        e.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return e;
    }

    LinearLayout statusPill(GlassTheme.BpStatus status) {
        LinearLayout pill = row();
        pill.setPadding(dp(10), dp(4), dp(10), dp(4));
        pill.setBackground(theme.glassPill(status.color));

        View dot = new View(this);
        dot.setBackground(theme.glassCircleDot(status.color));
        LinearLayout.LayoutParams dpDot = new LinearLayout.LayoutParams(dp(8), dp(8));
        pill.addView(dot, dpDot);

        hSpace(pill, 6);

        TextView label = text(status.label, 11.5f, true);
        label.setTextColor(status.textColor);
        pill.addView(label);
        return pill;
    }

    LinearLayout tagPill(String value, int color) {
        LinearLayout pill = row();
        pill.setPadding(dp(10), dp(4), dp(10), dp(4));
        pill.setBackground(theme.glassPill(color));
        TextView t = text(value, 11.5f, true);
        t.setTextColor(color);
        pill.addView(t);
        return pill;
    }

    LinearLayout sectionHeader(String title, String trailing) {
        LinearLayout r = row();
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.setMargins(dp(4), dp(10), dp(4), dp(4));
        TextView t = text(title, 17f, true);
        r.addView(t, weightedParams(1f));
        if (trailing != null && !trailing.isEmpty()) {
            TextView tr = muted(trailing, 12.5f);
            r.addView(tr);
        }
        root.addView(r, rp);
        return r;
    }

    @SuppressWarnings("deprecation")
    void base(String subtitle) {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(theme.backdrop());

        scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);

        root = column();
        root.setPadding(dp(14), dp(14), dp(14), dp(28));
        scrollView.addView(root);
        frame.addView(scrollView, new FrameLayout.LayoutParams(-1, -1));

        // Edge-to-edge WindowInsets support (essential for Android 15 / targetSdk 35)
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = 0, bottom = 0, left = 0, right = 0;
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    int[] s = Api30.readSystemInsets(insets);
                    left = s[0];
                    top = s[1];
                    right = s[2];
                    bottom = s[3];
                } else {
                    top = insets.getSystemWindowInsetTop();
                    bottom = insets.getSystemWindowInsetBottom();
                    left = insets.getSystemWindowInsetLeft();
                    right = insets.getSystemWindowInsetRight();
                }
            } catch (Throwable ignored) {}
            root.setPadding(dp(14) + left, dp(12) + top, dp(14) + right, dp(28) + bottom);
            return insets;
        });

        setContentView(frame);
        frame.requestApplyInsets();

        // Frosted glass header card
        LinearLayout header = column();
        header.setPadding(dp(18), dp(16), dp(18), dp(20));
        header.setBackground(theme.glassHeader(24f));

        LinearLayout headerRow = row();

        // Subtle glass app emblem
        TextView emblem = new TextView(this);
        emblem.setText("♥");
        emblem.setTextSize(20f);
        emblem.setTextColor(Color.WHITE);
        emblem.setGravity(Gravity.CENTER);
        emblem.setBackground(theme.glassHeaderIconButton(15f));
        headerRow.addView(emblem, new LinearLayout.LayoutParams(dp(44), dp(44)));

        hSpace(headerRow, 12);

        LinearLayout titleCol = column();
        TextView h = text("دفتر ضغط الدم", 22f, true);
        h.setTextColor(Color.WHITE);
        titleCol.addView(h);

        TextView sub = text(subtitle, 13f, false);
        sub.setTextColor(Color.argb(225, 224, 248, 246));
        titleCol.addView(sub);
        headerRow.addView(titleCol, weightedParams(1f));

        hSpace(headerRow, 8);

        // Glass mode toggle pill (Light Crystal <-> Dark Aurora)
        Button themeToggle = new Button(this);
        themeToggle.setText(darkGlass ? "☀️" : "🌙");
        themeToggle.setTextSize(17f);
        themeToggle.setAllCaps(false);
        themeToggle.setStateListAnimator(null);
        themeToggle.setPadding(0, 0, 0, 0);
        themeToggle.setBackground(theme.glassHeaderIconButton(15f));
        themeToggle.setContentDescription(darkGlass ? "التبديل إلى الثيم الزجاجي الفاتح" : "التبديل إلى الثيم الزجاجي الداكن");
        themeToggle.setOnClickListener(v -> toggleGlassTheme());
        headerRow.addView(themeToggle, new LinearLayout.LayoutParams(dp(44), dp(44)));

        header.addView(headerRow);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.setMargins(0, 0, 0, dp(8));
        root.addView(header, hp);
    }

    void styleDialog(AlertDialog dialog) {
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(theme.glassDialog(24f));
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    Api31.applyDialogBlur(w, dp(24));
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
            pos.setTextColor(theme.accent);
            pos.setTypeface(null, Typeface.BOLD);
            pos.setAllCaps(false);
        }
        if (neg != null) {
            neg.setTextColor(theme.textMuted);
            neg.setAllCaps(false);
        }
        if (neu != null) {
            neu.setTextColor(theme.accent);
            neu.setAllCaps(false);
        }
    }

    AlertDialog.Builder themedDialogBuilder() {
        int res = darkGlass
            ? android.R.style.Theme_Material_Dialog_Alert
            : android.R.style.Theme_Material_Light_Dialog_Alert;
        return new AlertDialog.Builder(this, res);
    }

    String ltr(String s) {
        return "\u200E" + s + "\u200E";
    }

    String initialLetter(String name) {
        if (name == null) return "؟";
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return "؟";
        int cp = trimmed.codePointAt(0);
        return new String(Character.toChars(cp));
    }

    // ==================== USERS SCREEN ====================

    void showUsers() {
        activeUserId = -1;
        base("متابعة قياساتك المنزلية بوضوح وأناقة");

        LinearLayout hero = card(22f);
        TextView welcome = text("مرحبًا بك 👋", 19f, true);
        hero.addView(welcome);
        space(hero, 4);
        hero.addView(muted("اختر الشخص لفتح سجله الصحي ومشاهدة الرسوم البيانية، أو أضف مستخدمًا جديدًا.", 13.5f));
        space(hero, 14);

        Button add = glassButton("＋  إضافة مستخدم جديد", 1);
        hero.addView(add, new LinearLayout.LayoutParams(-1, -2));
        add.setOnClickListener(v -> addUserDialog());

        Cursor cur = db.getReadableDatabase().rawQuery(
            "SELECT u.id, u.name, " +
                "(SELECT COUNT(*) FROM readings r WHERE r.user_id = u.id) AS cnt, " +
                "(SELECT r2.sys1 || '/' || r2.dia1 FROM readings r2 WHERE r2.user_id = u.id ORDER BY r2.id DESC LIMIT 1) AS last_bp, " +
                "(SELECT r3.created FROM readings r3 WHERE r3.user_id = u.id ORDER BY r3.id DESC LIMIT 1) AS last_date " +
                "FROM users u ORDER BY u.name COLLATE NOCASE",
            null);

        int userCount = cur.getCount();
        sectionHeader("المستخدمون", userCount > 0 ? userCount + " ملف" : "");

        if (!cur.moveToFirst()) {
            LinearLayout empty = card(20f);
            TextView icon = text("🫧", 34f, false);
            icon.setGravity(Gravity.CENTER);
            empty.addView(icon);
            space(empty, 6);
            TextView t = text("لا يوجد مستخدمون بعد", 16f, true);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            space(empty, 4);
            TextView sub = muted("اضغط على زر «إضافة مستخدم جديد» للبدء في تسجيل قياساتك.", 13f);
            sub.setGravity(Gravity.CENTER);
            empty.addView(sub);
        } else {
            do {
                final int id = cur.getInt(0);
                final String name = cur.getString(1);
                final int cnt = cur.getInt(2);
                final String lastBp = cur.isNull(3) ? null : cur.getString(3);
                final String lastDate = cur.isNull(4) ? null : cur.getString(4);

                LinearLayout item = card(20f);
                LinearLayout topRow = row();

                TextView avatar = new TextView(this);
                avatar.setText(initialLetter(name));
                avatar.setTextSize(19f);
                avatar.setTypeface(null, Typeface.BOLD);
                avatar.setTextColor(Color.WHITE);
                avatar.setGravity(Gravity.CENTER);
                avatar.setBackground(theme.glassAvatar(theme.avatarColorFor(name)));
                topRow.addView(avatar, new LinearLayout.LayoutParams(dp(48), dp(48)));

                hSpace(topRow, 12);

                LinearLayout infoCol = column();
                infoCol.addView(text(name, 18f, true));
                space(infoCol, 2);
                if (cnt == 0) {
                    infoCol.addView(muted("لا توجد قياسات مسجلة بعد", 12.5f));
                } else {
                    String summary = cnt + (cnt == 1 ? " قياس" : cnt == 2 ? " قياسان" : " قياسات");
                    if (lastBp != null) summary += "  •  آخر قراءة: " + ltr(lastBp);
                    infoCol.addView(muted(summary, 12.5f));
                }
                topRow.addView(infoCol, weightedParams(1f));

                if (lastBp != null) {
                    String[] parts = lastBp.split("/");
                    if (parts.length == 2) {
                        int ls = parseInt(parts[0]);
                        int ld = parseInt(parts[1]);
                        if (ls > 0 && ld > 0) {
                            topRow.addView(statusPill(theme.classify(ls, ld)));
                        }
                    }
                }

                item.addView(topRow);

                if (lastDate != null && !lastDate.isEmpty()) {
                    space(item, 6);
                    TextView dt = muted("آخر تحديث: " + ltr(lastDate), 11.5f);
                    item.addView(dt);
                }

                space(item, 12);

                LinearLayout actions = row();
                Button open = glassButton("فتح السجل", 1);
                open.setOnClickListener(v -> {
                    activeUserId = id;
                    activeUserName = name;
                    showProfile();
                });
                actions.addView(open, weightedParams(1.6f));

                hSpace(actions, 8);

                Button del = glassButton("حذف", 2);
                del.setOnClickListener(v -> {
                    AlertDialog dlg = themedDialogBuilder()
                        .setTitle("حذف المستخدم")
                        .setMessage("سيتم حذف «" + name + "» وجميع قياساته نهائيًا. هل تريد المتابعة؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف", (d, w) -> {
                            db.deleteUser(id);
                            showUsers();
                        })
                        .create();
                    dlg.show();
                    styleDialog(dlg);
                });
                actions.addView(del, weightedParams(1f));

                item.addView(actions);
            } while (cur.moveToNext());
        }
        cur.close();

        // Subtle disclaimer footer glass pill
        space(root, 6);
        LinearLayout note = card(18f);
        TextView disc = muted(
            "تنبيه: هذا التطبيق دفتر شخصي لتسجيل ومتابعة القراءات المنزلية فقط، ولا يُغني عن استشارة الطبيب أو التشخيص الطبي.",
            12f);
        disc.setGravity(Gravity.CENTER);
        note.addView(disc);
    }

    void addUserDialog() {
        LinearLayout container = column();
        container.setPadding(dp(20), dp(12), dp(20), dp(8));
        container.addView(muted("أدخل اسم الشخص لإنشاء دفتر قياسات مستقل له:", 13f));
        space(container, 10);
        EditText name = edit("مثال: أحمد، والدتي...", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        container.addView(name, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog dlg = themedDialogBuilder()
            .setTitle("إضافة مستخدم جديد")
            .setView(container)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ", (d, w) -> {
                String n = name.getText().toString().trim();
                if (n.isEmpty()) {
                    toast("يرجى كتابة الاسم");
                    return;
                }
                db.addUser(n);
                showUsers();
            })
            .create();
        dlg.show();
        styleDialog(dlg);
    }

    // ==================== PROFILE SCREEN ====================

    void showProfile() {
        base("سجل: " + activeUserName);

        // Side-by-side navigation & export bar
        LinearLayout topActions = row();
        LinearLayout.LayoutParams tap = new LinearLayout.LayoutParams(-1, -2);
        tap.setMargins(0, dp(2), 0, dp(8));

        Button back = glassButton("→  المستخدمون", 0);
        back.setOnClickListener(v -> showUsers());
        topActions.addView(back, weightedParams(1f));

        hSpace(topActions, 10);

        Button pdf = glassButton("📄  تصدير PDF", 1);
        pdf.setOnClickListener(v -> exportPdf());
        topActions.addView(pdf, weightedParams(1f));

        root.addView(topActions, tap);

        // Load readings once to populate stats, chart, and list cleanly
        ArrayList<Reading> readings = loadReadings(activeUserId);

        if (!readings.isEmpty()) {
            addStatsSummaryCard(readings);
        }
        if (readings.size() >= 2) {
            addTrendChartCard(readings);
        }

        // New measurement form card
        addNewMeasurementCard();

        // History section
        sectionHeader("سجل القياسات", readings.isEmpty() ? "" : readings.size() + " قراءة");

        if (readings.isEmpty()) {
            LinearLayout empty = card(20f);
            TextView ic = text("📊", 32f, false);
            ic.setGravity(Gravity.CENTER);
            empty.addView(ic);
            space(empty, 6);
            TextView t = text("لا توجد قياسات مسجلة بعد", 15.5f, true);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            space(empty, 4);
            TextView sub = muted("أدخل أول قراءة في البطاقة أعلاه أو استخدم الكاميرا الذكية.", 12.5f);
            sub.setGravity(Gravity.CENTER);
            empty.addView(sub);
        } else {
            for (Reading r : readings) {
                addReadingCard(r);
            }
        }

        // Measurement tips card
        LinearLayout reminder = card(20f);
        reminder.addView(text("💡  تذكير للقياس الصحيح", 16f, true));
        space(reminder, 6);
        reminder.addView(muted(
            "• استرح بهدوء 5 دقائق قبل القياس.\n" +
                "• اجلس وظهرك مسنود وقدماك مسطحتان على الأرض.\n" +
                "• ضع السوار على الذراع بمستوى القلب.\n" +
                "• تجنب القهوة والتدخين والرياضة قبل القياس بـ 30 دقيقة.",
            13f));
        space(reminder, 6);
        TextView disc = muted(
            "التصنيفات الظاهرة بجانب القراءات استرشادية فقط ولا تُعد تشخيصًا طبيًا.",
            11.5f);
        reminder.addView(disc);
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

    void addStatsSummaryCard(List<Reading> readings) {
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

        int avgSys = (int) Math.round(sumSys / count);
        int avgDia = (int) Math.round(sumDia / count);
        GlassTheme.BpStatus avgStatus = theme.classify(avgSys, avgDia);

        LinearLayout statsCard = card(22f);
        LinearLayout head = row();
        head.addView(text("ملخص الحالة", 16.5f, true), weightedParams(1f));
        head.addView(statusPill(avgStatus));
        statsCard.addView(head);
        space(statsCard, 12);

        LinearLayout grid = row();
        grid.addView(statTile("المتوسط العام", ltr(avgSys + "/" + avgDia), "mmHg", theme.accent), weightedParams(1.25f));
        hSpace(grid, 8);
        grid.addView(statTile("متوسط النبض",
            pulseCount > 0 ? String.valueOf(Math.round(sumPulse / pulseCount)) : "—",
            pulseCount > 0 ? "نبضة/د" : "غير مسجل", theme.pulseColor), weightedParams(1f));
        hSpace(grid, 8);
        grid.addView(statTile("عدد القياسات", String.valueOf(count), "مسجل", theme.textPrimary), weightedParams(0.9f));
        statsCard.addView(grid);
    }

    LinearLayout statTile(String label, String value, String unit, int valueColor) {
        LinearLayout tile = column();
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(8), dp(10), dp(8), dp(10));
        tile.setBackground(theme.glassSubCard(15f));

        TextView lbl = muted(label, 11.2f);
        lbl.setGravity(Gravity.CENTER);
        tile.addView(lbl);

        space(tile, 3);

        TextView val = text(value, 18.5f, true);
        val.setTextColor(valueColor);
        val.setGravity(Gravity.CENTER);
        tile.addView(val);

        TextView u = muted(unit, 10.5f);
        u.setGravity(Gravity.CENTER);
        tile.addView(u);
        return tile;
    }

    void addTrendChartCard(List<Reading> readingsNewestFirst) {
        int limit = Math.min(12, readingsNewestFirst.size());
        ArrayList<int[]> pts = new ArrayList<>();
        for (int i = limit - 1; i >= 0; i--) {
            Reading r = readingsNewestFirst.get(i);
            pts.add(new int[]{(int) Math.round(r.avgSys()), (int) Math.round(r.avgDia())});
        }

        LinearLayout chartCard = card(22f);
        LinearLayout head = row();
        head.addView(text("اتجاه القياسات", 16.5f, true), weightedParams(1f));
        head.addView(muted("آخر " + limit + " قراءة", 12f));
        chartCard.addView(head);
        space(chartCard, 8);

        LinearLayout legend = row();
        legend.addView(tagPill("● الانقباضي SYS", theme.sysColor));
        hSpace(legend, 8);
        legend.addView(tagPill("● الانبساطي DIA", theme.diaColor));
        chartCard.addView(legend);
        space(chartCard, 6);

        GlassTheme.BpTrendChartView chart = new GlassTheme.BpTrendChartView(this, theme, pts);
        chartCard.addView(chart, new LinearLayout.LayoutParams(-1, dp(156)));
    }

    void addNewMeasurementCard() {
        LinearLayout form = card(22f);
        form.addView(text("تسجيل قياس جديد", 19f, true));
        space(form, 2);
        form.addView(muted("أدخل قراءة الجهاز يدويًا أو التقط صورة لشاشة الجهاز.", 13f));
        space(form, 12);

        Button scan = glassButton("📷  القياس الذكي بالكاميرا", 1);
        form.addView(scan, new LinearLayout.LayoutParams(-1, -2));
        scan.setOnClickListener(v -> chooseMeasurementImage());

        divider(form, 14, 10);

        EditText sys1 = edit("SYS مثال 120", InputType.TYPE_CLASS_NUMBER);
        EditText dia1 = edit("DIA مثال 80", InputType.TYPE_CLASS_NUMBER);
        EditText sys2 = edit("SYS (اختياري)", InputType.TYPE_CLASS_NUMBER);
        EditText dia2 = edit("DIA (اختياري)", InputType.TYPE_CLASS_NUMBER);
        EditText pulse = edit("النبض (اختياري)", InputType.TYPE_CLASS_NUMBER);
        EditText note = edit("ملاحظات (اختياري)", InputType.TYPE_CLASS_TEXT);

        form.addView(text("القراءة الأولى", 14f, true));
        space(form, 6);
        LinearLayout r1 = row();
        r1.addView(labeledInput("الانقباضي SYS", sys1), weightedParams(1f));
        hSpace(r1, 10);
        r1.addView(labeledInput("الانبساطي DIA", dia1), weightedParams(1f));
        form.addView(r1);

        space(form, 12);

        form.addView(text("القراءة الثانية (اختيارية)", 14f, true));
        space(form, 6);
        LinearLayout r2 = row();
        r2.addView(labeledInput("الانقباضي SYS", sys2), weightedParams(1f));
        hSpace(r2, 10);
        r2.addView(labeledInput("الانبساطي DIA", dia2), weightedParams(1f));
        form.addView(r2);

        space(form, 12);

        form.addView(labeledInput("النبض (نبضة / دقيقة)", pulse), new LinearLayout.LayoutParams(-1, -2));
        space(form, 10);

        // Glass period selector chips
        form.addView(text("فترة القياس", 14f, true));
        space(form, 6);
        final String[] periods = {"صباحًا", "مساءً", "وقت آخر"};
        final int[] selectedPeriod = {0};
        final Button[] periodBtns = new Button[periods.length];
        LinearLayout periodRow = row();
        for (int i = 0; i < periods.length; i++) {
            final int idx = i;
            Button chip = new Button(this);
            chip.setText(periods[i]);
            chip.setTextSize(13f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setAllCaps(false);
            chip.setStateListAnimator(null);
            chip.setMinHeight(dp(40));
            chip.setPadding(dp(8), dp(6), dp(8), dp(6));
            periodBtns[i] = chip;
            chip.setOnClickListener(v -> {
                selectedPeriod[0] = idx;
                refreshPeriodChips(periodBtns, idx);
            });
            periodRow.addView(chip, weightedParams(1f));
            if (i < periods.length - 1) hSpace(periodRow, 8);
        }
        refreshPeriodChips(periodBtns, 0);
        form.addView(periodRow);

        space(form, 10);
        form.addView(labeledInput("ملاحظات", note), new LinearLayout.LayoutParams(-1, -2));

        // Live calculated average glass banner
        LinearLayout avgBox = subCard(form, 14f);
        avgBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams avgLp = new LinearLayout.LayoutParams(-1, -2);
        avgLp.setMargins(0, dp(12), 0, 0);
        avgBox.setLayoutParams(avgLp);

        LinearLayout avgRow = row();
        TextView avgText = text("", 15f, true);
        avgText.setTextColor(theme.accent);
        avgRow.addView(avgText, weightedParams(1f));
        LinearLayout avgBadgeSlot = row();
        avgRow.addView(avgBadgeSlot);
        avgBox.addView(avgRow);

        TextWatcherHelper watcher = new TextWatcherHelper(sys1, dia1, sys2, dia2, avgBox, avgText, avgBadgeSlot);
        watcher.attach();

        space(form, 14);

        Button save = glassButton("✓  حفظ القياس", 1);
        form.addView(save, new LinearLayout.LayoutParams(-1, -2));

        save.setOnClickListener(v -> {
            try {
                String aText = normalizeDigits(sys1.getText().toString().trim());
                String bText = normalizeDigits(dia1.getText().toString().trim());
                String cText = normalizeDigits(sys2.getText().toString().trim());
                String dText = normalizeDigits(dia2.getText().toString().trim());

                if (aText.isEmpty() || bText.isEmpty()) {
                    toast("أدخل القراءة الأولى");
                    return;
                }

                int a = Integer.parseInt(aText);
                int b = Integer.parseInt(bText);
                Integer c = null, d = null;

                if (!cText.isEmpty() || !dText.isEmpty()) {
                    if (cText.isEmpty() || dText.isEmpty()) {
                        toast("أكمل القراءة الثانية أو اتركها فارغة");
                        return;
                    }
                    c = Integer.parseInt(cText);
                    d = Integer.parseInt(dText);
                }

                if (!valid(a, b) || (c != null && !valid(c, d))) {
                    toast("تحقق من قيم الضغط المدخلة");
                    return;
                }

                Integer p = null;
                String pt = normalizeDigits(pulse.getText().toString().trim());
                if (!pt.isEmpty()) {
                    p = Integer.parseInt(pt);
                    if (p < 20 || p > 250) {
                        toast("تحقق من قيمة النبض");
                        return;
                    }
                }

                db.addMeasure(activeUserId, a, b, c, d, p,
                    periods[selectedPeriod[0]],
                    note.getText().toString().trim());

                toast("تم حفظ القياس بنجاح");
                showProfile();
            } catch (Exception ex) {
                toast("يرجى التأكد من إدخال الأرقام بصورة صحيحة");
            }
        });
    }

    LinearLayout labeledInput(String label, EditText input) {
        LinearLayout box = column();
        TextView lbl = muted(label, 11.5f);
        lbl.setPadding(dp(4), 0, dp(4), dp(3));
        box.addView(lbl);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    void refreshPeriodChips(Button[] buttons, int selectedIdx) {
        for (int i = 0; i < buttons.length; i++) {
            boolean sel = i == selectedIdx;
            buttons[i].setBackground(theme.glassAccentChip(sel, 13f));
            buttons[i].setTextColor(sel ? theme.textOnAccent : theme.textPrimary);
        }
    }

    void addReadingCard(Reading r) {
        LinearLayout item = card(20f);

        int dispSys = (int) Math.round(r.avgSys());
        int dispDia = (int) Math.round(r.avgDia());
        GlassTheme.BpStatus status = theme.classify(dispSys, dispDia);

        // Top row: date + period + BP status pill
        LinearLayout head = row();
        LinearLayout meta = column();
        meta.addView(text(ltr(r.created), 13.5f, true));
        if (r.period != null && !r.period.isEmpty()) {
            meta.addView(muted(r.period, 12f));
        }
        head.addView(meta, weightedParams(1f));
        head.addView(statusPill(status));
        item.addView(head);

        space(item, 8);

        // Main reading value row
        LinearLayout valRow = row();
        String mainReading = r.sys1 + " / " + r.dia1;
        if (r.sys2 != null && r.dia2 != null) {
            mainReading = dispSys + " / " + dispDia;
        }
        TextView val = text(ltr(mainReading), 26f, true);
        val.setTextColor(theme.accent);
        valRow.addView(val);

        hSpace(valRow, 6);

        TextView unit = muted("mmHg", 13f);
        unit.setPadding(0, dp(6), 0, 0);
        valRow.addView(unit);
        item.addView(valRow);

        // Sub-pills: both readings (if two) + pulse
        LinearLayout chipsRow = row();
        LinearLayout.LayoutParams crp = new LinearLayout.LayoutParams(-1, -2);
        crp.setMargins(0, dp(6), 0, 0);
        boolean hasChip = false;

        if (r.sys2 != null && r.dia2 != null) {
            chipsRow.addView(tagPill(
                "القراءتان: " + ltr(r.sys1 + "/" + r.dia1 + "  |  " + r.sys2 + "/" + r.dia2),
                theme.accent));
            hasChip = true;
        }
        if (r.pulse != null) {
            if (hasChip) hSpace(chipsRow, 8);
            chipsRow.addView(tagPill("♥  " + r.pulse + " نبضة/د", theme.pulseColor));
            hasChip = true;
        }
        if (hasChip) {
            item.addView(chipsRow, crp);
        }

        if (r.note != null && !r.note.isEmpty()) {
            space(item, 8);
            LinearLayout noteBox = subCard(item, 12f);
            noteBox.addView(muted("📝  " + r.note, 12.5f));
        }

        divider(item, 12, 10);

        LinearLayout actions = row();
        Button edit = glassButton("✏️  تعديل", 0);
        String pulseStr = r.pulse == null ? "غير مسجل" : String.valueOf(r.pulse);
        edit.setOnClickListener(v -> editMeasureDialog(
            r.id, r.sys1, r.dia1, r.sys2, r.dia2, pulseStr, r.period, r.note));
        actions.addView(edit, weightedParams(1f));

        hSpace(actions, 10);

        Button delete = glassButton("حذف", 2);
        delete.setOnClickListener(v -> {
            AlertDialog dlg = themedDialogBuilder()
                .setTitle("حذف القياس")
                .setMessage("هل تريد حذف هذا القياس نهائيًا؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف", (dd, w) -> {
                    db.deleteMeasure(r.id);
                    showProfile();
                })
                .create();
            dlg.show();
            styleDialog(dlg);
        });
        actions.addView(delete, weightedParams(0.8f));

        item.addView(actions);
    }

    // ==================== CAMERA & OCR ====================

    void chooseMeasurementImage() {
        AlertDialog dlg = themedDialogBuilder()
            .setTitle("القياس الذكي بالكاميرا")
            .setItems(new String[]{
                "📷  التقاط صورة الآن",
                "🖼️  اختيار صورة من المعرض"
            }, (dialog, which) -> {
                if (which == 0) launchCameraCapture();
                else launchGalleryPicker();
            })
            .setNegativeButton("إلغاء", null)
            .create();
        dlg.show();
        styleDialog(dlg);
    }

    void launchGalleryPicker() {
        try {
            Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
            pick.setType("image/*");
            startActivityForResult(
                Intent.createChooser(pick, "اختر صورة جهاز الضغط"),
                OCR_REQUEST);
        } catch (Exception e) {
            toast("تعذر فتح معرض الصور");
        }
    }

    void launchCameraCapture() {
        if (Build.VERSION.SDK_INT <= 28 &&
            checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"},
                CAMERA_PERMISSION_REQUEST);
            return;
        }

        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME,
                "DaftarDaght_" + System.currentTimeMillis() + ".jpg");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");

            if (Build.VERSION.SDK_INT >= 29) {
                values.put(MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/DaftarDaght");
            }

            cameraImageUri = getContentResolver().insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);

            if (cameraImageUri == null) {
                toast("تعذر تجهيز مكان حفظ الصورة");
                return;
            }

            Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            camera.putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri);
            camera.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION |
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

            startActivityForResult(camera, OCR_REQUEST);
        } catch (Exception e) {
            cameraImageUri = null;
            toast("تعذر فتح الكاميرا");
        }
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST) {
            if (grantResults.length > 0 &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED) {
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
        while (w / sample > maxDim || h / sample > maxDim) {
            sample *= 2;
        }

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

        if (requestCode == OCR_REQUEST && resultCode == RESULT_OK &&
            (data != null || cameraImageUri != null)) {
            try {
                Bitmap bitmap = null;
                Uri imageUri = data == null ? null : data.getData();

                if (imageUri == null && cameraImageUri != null) {
                    imageUri = cameraImageUri;
                }

                if (imageUri != null) {
                    bitmap = decodeScaledBitmap(imageUri, 2048);
                }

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
                    .addOnFailureListener(e ->
                        toast("تعذر التعرف على الأرقام. جرّب صورة أوضح."));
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
                if (raw.matches("(?s).*\\bSYS\\b.*") || raw.contains("SYSTOLIC")) {
                    label = 1;
                } else if (raw.matches("(?s).*\\bDIA\\b.*") || raw.contains("DIASTOLIC")) {
                    label = 2;
                } else if (raw.matches("(?s).*\\bPUL\\b.*") || raw.contains("PULSE") || raw.matches("(?s).*\\bPR\\b.*")) {
                    label = 3;
                }

                Matcher matcher = numberPattern.matcher(raw);
                while (matcher.find()) {
                    int value = parseInt(matcher.group());
                    if (value >= 20 && value <= 280) {
                        numbers.add(new int[]{y, order++, value, label});
                    }
                }
            }
        }

        Collections.sort(numbers, (a, b) -> {
            if (a[0] != b[0]) return Integer.compare(a[0], b[0]);
            return Integer.compare(a[1], b[1]);
        });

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

            if (sys == 0 && value >= 50 && value <= 280) {
                sys = value;
            } else if (dia == 0 && value >= 30 && value <= 180) {
                dia = value;
            } else if (pulse == 0 && value >= 20 && value <= 250) {
                pulse = value;
            }
        }

        if (sys < 50 || sys > 280) sys = 0;
        if (dia < 30 || dia > 180) dia = 0;
        if (pulse < 20 || pulse > 250) pulse = 0;
        return new int[]{sys, dia, pulse};
    }

    int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }

    String normalizeDigits(String s) {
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
        layout.setPadding(dp(18), dp(12), dp(18), dp(10));

        layout.addView(muted("راجع الأرقام المستخرجة وعدّلها إن لزم قبل الحفظ.", 13f));
        space(layout, 10);

        EditText sys = edit("SYS", InputType.TYPE_CLASS_NUMBER);
        EditText dia = edit("DIA", InputType.TYPE_CLASS_NUMBER);
        EditText pulse = edit("النبض (اختياري)", InputType.TYPE_CLASS_NUMBER);

        if (sysValue > 0) sys.setText(String.valueOf(sysValue));
        if (diaValue > 0) dia.setText(String.valueOf(diaValue));
        if (pulseValue > 0) pulse.setText(String.valueOf(pulseValue));

        LinearLayout pair = row();
        pair.addView(labeledInput("SYS – الانقباضي", sys), weightedParams(1f));
        hSpace(pair, 10);
        pair.addView(labeledInput("DIA – الانبساطي", dia), weightedParams(1f));
        layout.addView(pair);

        space(layout, 10);
        layout.addView(labeledInput("PULSE – النبض", pulse));

        if (recognized == null || recognized.trim().isEmpty() || sysValue == 0 || diaValue == 0) {
            space(layout, 8);
            TextView warn = muted("لم يتم التعرف على جميع القيم بثقة. أدخلها يدويًا بعد النظر إلى شاشة الجهاز.", 12.5f);
            warn.setTextColor(theme.warningText);
            layout.addView(warn);
        }

        space(layout, 12);
        layout.addView(text("النص الذي قرأه التطبيق:", 12.5f, true));
        space(layout, 4);

        TextView rawText = muted(
            recognized == null || recognized.trim().isEmpty()
                ? "لم يقرأ التطبيق أي نص من الصورة."
                : recognized,
            12f);
        rawText.setTextIsSelectable(true);
        rawText.setBackground(theme.glassSubCard(12f));
        rawText.setPadding(dp(12), dp(10), dp(12), dp(10));
        layout.addView(rawText);

        ScrollView sc = new ScrollView(this);
        sc.addView(layout);

        AlertDialog dlg = themedDialogBuilder()
            .setTitle("مراجعة القياس المستخرج")
            .setView(sc)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("تأكيد وحفظ", (dialog, which) -> {
                try {
                    String st = normalizeDigits(sys.getText().toString().trim());
                    String dt = normalizeDigits(dia.getText().toString().trim());
                    String pt = normalizeDigits(pulse.getText().toString().trim());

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

                    db.addMeasure(activeUserId, s, d, null, null, p,
                        "وقت آخر", "تم إدخال القياس من صورة");

                    toast("تم حفظ القياس المستخرج بنجاح");
                    showProfile();
                } catch (Exception e) {
                    toast("تحقق من الأرقام المدخلة");
                }
            })
            .create();
        dlg.show();
        styleDialog(dlg);
    }

    boolean valid(int s, int d) {
        return s >= 50 && s <= 280 && d >= 30 && d <= 180 && s > d;
    }

    void editMeasureDialog(
        int id, int s1, int d1, Integer s2, Integer d2,
        String pulseValue, String per, String noteValue) {

        LinearLayout layout = column();
        layout.setPadding(dp(18), dp(12), dp(18), dp(10));

        EditText e1 = edit("SYS", InputType.TYPE_CLASS_NUMBER);
        EditText e2 = edit("DIA", InputType.TYPE_CLASS_NUMBER);
        EditText e3 = edit("SYS اختياري", InputType.TYPE_CLASS_NUMBER);
        EditText e4 = edit("DIA اختياري", InputType.TYPE_CLASS_NUMBER);
        EditText ep = edit("النبض (اختياري)", InputType.TYPE_CLASS_NUMBER);
        EditText en = edit("ملاحظات", InputType.TYPE_CLASS_TEXT);

        e1.setText(String.valueOf(s1));
        e2.setText(String.valueOf(d1));
        if (s2 != null) e3.setText(String.valueOf(s2));
        if (d2 != null) e4.setText(String.valueOf(d2));
        if (!"غير مسجل".equals(pulseValue)) ep.setText(pulseValue);
        en.setText(noteValue);

        layout.addView(text("القراءة الأولى", 14f, true));
        space(layout, 4);
        LinearLayout r1 = row();
        r1.addView(labeledInput("الانقباضي SYS", e1), weightedParams(1f));
        hSpace(r1, 10);
        r1.addView(labeledInput("الانبساطي DIA", e2), weightedParams(1f));
        layout.addView(r1);

        space(layout, 10);
        layout.addView(text("القراءة الثانية (اختيارية)", 14f, true));
        space(layout, 4);
        LinearLayout r2 = row();
        r2.addView(labeledInput("الانقباضي SYS", e3), weightedParams(1f));
        hSpace(r2, 10);
        r2.addView(labeledInput("الانبساطي DIA", e4), weightedParams(1f));
        layout.addView(r2);

        space(layout, 10);
        layout.addView(labeledInput("النبض", ep));
        space(layout, 8);
        layout.addView(labeledInput("ملاحظات", en));

        space(layout, 10);
        layout.addView(text("فترة القياس", 13.5f, true));
        space(layout, 6);

        final String[] periods = {"صباحًا", "مساءً", "وقت آخر"};
        int initSel = 0;
        for (int i = 0; i < periods.length; i++) {
            if (periods[i].equals(per)) initSel = i;
        }
        final int[] selectedPeriod = {initSel};
        final Button[] periodBtns = new Button[periods.length];
        LinearLayout periodRow = row();
        for (int i = 0; i < periods.length; i++) {
            final int idx = i;
            Button chip = new Button(this);
            chip.setText(periods[i]);
            chip.setTextSize(12.5f);
            chip.setTypeface(null, Typeface.BOLD);
            chip.setAllCaps(false);
            chip.setStateListAnimator(null);
            chip.setMinHeight(dp(38));
            chip.setPadding(dp(6), dp(5), dp(6), dp(5));
            periodBtns[i] = chip;
            chip.setOnClickListener(v -> {
                selectedPeriod[0] = idx;
                refreshPeriodChips(periodBtns, idx);
            });
            periodRow.addView(chip, weightedParams(1f));
            if (i < periods.length - 1) hSpace(periodRow, 8);
        }
        refreshPeriodChips(periodBtns, initSel);
        layout.addView(periodRow);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);

        AlertDialog dlg = themedDialogBuilder()
            .setTitle("تعديل القياس")
            .setView(scroll)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ التعديلات", (dialog, which) -> {
                try {
                    int a = Integer.parseInt(normalizeDigits(e1.getText().toString().trim()));
                    int b = Integer.parseInt(normalizeDigits(e2.getText().toString().trim()));

                    String ct = normalizeDigits(e3.getText().toString().trim());
                    String dt = normalizeDigits(e4.getText().toString().trim());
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
                    String pv = normalizeDigits(ep.getText().toString().trim());
                    if (!pv.isEmpty()) {
                        p = Integer.parseInt(pv);
                        if (p < 20 || p > 250) {
                            toast("تحقق من قيمة النبض");
                            return;
                        }
                    }

                    db.updateMeasure(id, a, b, c, d, p,
                        periods[selectedPeriod[0]],
                        en.getText().toString().trim());

                    toast("تم تعديل القياس");
                    showProfile();
                } catch (Exception ex) {
                    toast("يرجى التأكد من صحة الأرقام");
                }
            })
            .create();
        dlg.show();
        styleDialog(dlg);
    }

    // ==================== PDF EXPORT ====================

    void exportPdf() {
        Cursor c = db.getReadableDatabase().rawQuery(
            "SELECT created,sys1,dia1,sys2,dia2,pulse,period,note FROM readings WHERE user_id=? ORDER BY id DESC",
            new String[]{String.valueOf(activeUserId)});

        if (!c.moveToFirst()) {
            c.close();
            toast("لا توجد قياسات لتصديرها");
            return;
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

            if (!note.isEmpty()) {
                report.append("ملاحظات: ").append(note).append("\n");
            }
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
        pendingPdfText = report.toString();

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

    // ==================== HELPERS & MODELS ====================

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
        final LinearLayout box;
        final TextView result;
        final LinearLayout badgeSlot;

        TextWatcherHelper(EditText a, EditText b, EditText c, EditText d,
                          LinearLayout box, TextView result, LinearLayout badgeSlot) {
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
                badgeSlot.addView(statusPill(theme.classify(showSys, showDia)));
                box.setVisibility(View.VISIBLE);
            } catch (Exception ex) {
                box.setVisibility(View.GONE);
            }
        }
    }

    // ==================== DATABASE (unchanged schema) ====================

    class DB extends SQLiteOpenHelper {
        DB(Context c) {
            super(c, "pressure_diary_v2.db", null, 1);
        }

        public void onCreate(SQLiteDatabase d) {
            d.execSQL("CREATE TABLE users(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL)");
            d.execSQL("CREATE TABLE readings(id INTEGER PRIMARY KEY AUTOINCREMENT,user_id INTEGER NOT NULL,created TEXT NOT NULL,sys1 INTEGER NOT NULL,dia1 INTEGER NOT NULL,sys2 INTEGER,dia2 INTEGER,pulse INTEGER,period TEXT,note TEXT,FOREIGN KEY(user_id) REFERENCES users(id))");
        }

        public void onUpgrade(SQLiteDatabase d, int oldV, int newV) {}

        void addUser(String name) {
            ContentValues v = new ContentValues();
            v.put("name", name);
            getWritableDatabase().insert("users", null, v);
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
