package io.github.ruvi.dictionary;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PAPER = 0xfff3f6f0;
    private static final int WHITE = 0xffffffff;
    private static final int INK = 0xff152820;
    private static final int SECONDARY = 0xff496357;
    private static final int TEAL = 0xff126d61;
    private static final int PALE = 0xffe6f1e4;
    private static final int OUTLINE = 0xffd5e0d4;
    private static final int PICK_DICTIONARY = 101;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final NumberFormat number = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"));
    private RuviEngine engine;
    private EditText search;
    private Button library;
    private Button clear;
    private TextView status;
    private ProgressBar progress;
    private LinearLayout results;
    private ScrollView scroll;
    private int generation;
    private Runnable pendingSearch;
    private boolean importing;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        engine = new RuviEngine(this);
        buildScreen();
        if (state != null) search.setText(state.getString("query", ""));
        worker.execute(() -> {
            try {
                engine.initialize();
                List<DictionaryStore.Book> books = engine.store.books();
                post(() -> status.setText(sourceCount(books.size())));
            } catch (IOException | RuntimeException error) {
                post(() -> status.setText("Không mở được dữ liệu từ điển."));
            }
        });
    }

    private void buildScreen() {
        LinearLayout root = column();
        root.setBackgroundColor(PAPER);
        root.setFocusableInTouchMode(true);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var system = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                var ime = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(system.left, system.top, system.right, Math.max(system.bottom, ime.bottom));
            } else {
                view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(20), dp(12), dp(16), dp(12));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_dictionary);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        header.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout branding = column();
        branding.setPadding(dp(10), 0, dp(6), 0);
        TextView title = text("Từ điển Nga–Việt", 18, INK, true);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        branding.addView(title);
        TextView subtitle = text("Tra cứu ngoại tuyến", 12, SECONDARY, false);
        branding.addView(subtitle);
        header.addView(branding, new LinearLayout.LayoutParams(0, -2, 1));
        library = button("Từ điển", TEAL, PALE);
        library.setContentDescription("Quản lý từ điển");
        library.setOnClickListener(v -> showDictionaries());
        header.addView(library, new LinearLayout.LayoutParams(-2, dp(48)));
        root.addView(header);

        LinearLayout searchRow = row();
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(14), 0, dp(5), 0);
        searchRow.setBackground(shape(WHITE, OUTLINE, 16));
        TextView searchIcon = text("⌕", 27, TEAL, false);
        searchIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchRow.addView(searchIcon, new LinearLayout.LayoutParams(dp(24), -2));
        search = new EditText(this);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        search.setTextSize(19);
        search.setTextColor(INK);
        search.setHintTextColor(SECONDARY);
        search.setHint("Nhập từ muốn tra");
        search.setBackgroundColor(Color.TRANSPARENT);
        search.setPadding(dp(4), 0, dp(4), 0);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, dp(56), 1));
        clear = button("×", TEAL, WHITE);
        clear.setTextSize(24);
        clear.setPadding(0, 0, 0, 0);
        clear.setContentDescription("Xóa từ đang tra");
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> search.setText(""));
        searchRow.addView(clear, new LinearLayout.LayoutParams(dp(46), dp(48)));
        root.addView(searchRow, spaced(-1, dp(58), 18, 4, 18, 0));

        status = text("Đang mở từ điển…", 13, SECONDARY, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status, spaced(-1, -2, 22, 8, 22, 10));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        root.addView(progress, spaced(-1, dp(4), 20, 0, 20, 6));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        results = column();
        results.setPadding(dp(18), dp(4), dp(18), dp(26));
        scroll.addView(results, new FrameLayout.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        root.requestFocus();

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                clear.setVisibility(value.length() == 0 ? View.GONE : View.VISIBLE);
                scheduleSearch(170);
            }
            @Override public void afterTextChanged(Editable value) { }
        });
        search.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            hideKeyboard();
            scheduleSearch(0);
            return true;
        });
        renderWelcome();
    }

    private void scheduleSearch(long delay) {
        if (pendingSearch != null) ui.removeCallbacks(pendingSearch);
        String entered = search.getText().toString().trim();
        String query = Headwords.key(entered);
        int request = ++generation;
        if (query.isEmpty()) {
            renderWelcome();
            return;
        }
        pendingSearch = () -> worker.execute(() -> {
            List<String> lemmas;
            boolean analyzed;
            try {
                lemmas = engine.lemmas(query);
                analyzed = true;
            } catch (RuntimeException error) {
                lemmas = new ArrayList<>();
                analyzed = false;
            }
            final boolean complete = analyzed;
            try {
                DictionaryStore.Result response = engine.store.lookup(query, lemmas);
                post(() -> {
                    if (request == generation) renderResults(entered, query, response, complete);
                });
            } catch (RuntimeException error) {
                post(() -> {
                    if (request == generation) showNotice("Lỗi tra cứu", "Không đọc được mục từ.");
                });
            }
        });
        ui.postDelayed(pendingSearch, delay);
    }

    private void renderWelcome() {
        results.removeAllViews();
        LinearLayout card = card(PALE);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_dictionary);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        card.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView heading = text("Tra cả từ đã biến đổi", 27, INK, false);
        heading.setTypeface(Typeface.SERIF);
        card.addView(heading, spaced(-1, -2, 0, 12, 0, 0));
        TextView hint = text("Nhập читаю để xem nghĩa của читать. Bạn cũng có thể nhập tệp từ điển Lingvo của mình.",
                16, SECONDARY, false);
        card.addView(hint, spaced(-1, -2, 0, 8, 0, 14));
        card.addView(exampleButton("читаю"), new LinearLayout.LayoutParams(-2, dp(48)));
        results.addView(card);
        Button add = button("+  Nhập từ điển", WHITE, TEAL);
        add.setOnClickListener(v -> pickDictionary());
        results.addView(add, spaced(-1, dp(50), 0, 14, 0, 0));
        scroll.scrollTo(0, 0);
    }

    private void renderResults(String entered, String query, DictionaryStore.Result response, boolean analyzed) {
        results.removeAllViews();
        scroll.scrollTo(0, 0);
        if (!analyzed) results.addView(text("Bộ phân tích hình thái chưa khả dụng. Đang hiển thị kết quả tra trực tiếp.",
                14, SECONDARY, false));
        if (analyzed && RuviEngine.supportsMorphology(query)) {
            Button forms = button("Dạng chia", TEAL, PALE);
            forms.setOnClickListener(v -> loadWordForms(forms, query));
            results.addView(forms, spaced(-2, dp(48), 0, 0, 0, 8));
        }
        if (response.articles().isEmpty()) {
            showNotice("Chưa tìm thấy mục từ", "Từ “" + entered + "” chưa có trong các từ điển đã nhập.");
            for (String suggestion : response.suggestions()) {
                results.addView(exampleButton(suggestion), spaced(-2, dp(48), 0, 4, 0, 0));
            }
            return;
        }
        TextView count = text(number.format(response.articles().size()) + " kết quả", 14, SECONDARY, true);
        results.addView(count, spaced(-1, -2, 2, 2, 0, 10));
        for (DictionaryStore.Hit article : response.articles()) {
            LinearLayout card = card(WHITE);
            TextView source = text(article.dictionary(), 13, TEAL, true);
            card.addView(source);
            TextView heading = text(article.heading(), 32, INK, false);
            heading.setTypeface(Typeface.SERIF);
            if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
            card.addView(heading, spaced(-1, -2, 0, 3, 0, 0));
            if (!article.matchedKey().equals(query)) {
                card.addView(text(entered + " → " + article.matchedKey(), 14, TEAL, true),
                        spaced(-1, -2, 0, 2, 0, 0));
            }
            View line = new View(this);
            line.setBackgroundColor(OUTLINE);
            card.addView(line, spaced(-1, dp(1), 0, 12, 0, 9));
            TextView body = text("", 17, INK, false);
            body.setLineSpacing(dp(2), 1.05f);
            body.setTextIsSelectable(true);
            body.setMovementMethod(LinkMovementMethod.getInstance());
            body.setText(DslMarkup.render(article.body(), article.heading(), dp(12), this::searchFor));
            card.addView(body);
            results.addView(card, spaced(-1, -2, 0, 0, 0, 10));
        }
    }

    private void loadWordForms(Button button, String query) {
        hideKeyboard();
        button.setEnabled(false);
        int request = generation;
        worker.execute(() -> {
            List<RuviEngine.Paradigm> paradigms;
            try {
                paradigms = engine.wordForms(query);
            } catch (RuntimeException error) {
                post(() -> {
                    button.setEnabled(true);
                    if (request == generation) alert("Dạng chia", "Không đọc được dữ liệu hình thái.");
                });
                return;
            }
            post(() -> {
                button.setEnabled(true);
                if (request == generation) showWordForms(query, paradigms);
            });
        });
    }

    private void showWordForms(String query, List<RuviEngine.Paradigm> paradigms) {
        String title = "Dạng chia · " + query;
        if (paradigms.isEmpty()) {
            alert(title, "Không có bảng biến đổi cho từ này trong dữ liệu hình thái.");
            return;
        }
        ScrollView panel = new ScrollView(this);
        LinearLayout content = column();
        content.setPadding(dp(24), dp(12), dp(24), dp(16));
        panel.addView(content);
        for (RuviEngine.Paradigm paradigm : paradigms) {
            TextView heading = text(paradigm.lemma() + " · " + paradigm.partOfSpeech(), 18, INK, true);
            if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
            content.addView(heading, spaced(-1, -2, 0, 4, 0, 8));
            for (RuviEngine.FormGroup group : paradigm.groups()) {
                TextView label = text(group.title(), 15, TEAL, true);
                if (Build.VERSION.SDK_INT >= 28) label.setAccessibilityHeading(true);
                content.addView(label, spaced(-1, -2, 0, 0, 0, 4));
                StringBuilder rows = new StringBuilder();
                for (RuviEngine.Form form : group.forms()) {
                    if (rows.length() > 0) rows.append('\n');
                    rows.append(form.word());
                    if (!form.detail().isEmpty()) rows.append("  ·  ").append(form.detail());
                }
                TextView values = text(rows.toString(), 16, INK, false);
                values.setTextIsSelectable(true);
                values.setLineSpacing(dp(4), 1);
                content.addView(values, spaced(-1, -2, 0, 0, 0, 10));
            }
        }
        new AlertDialog.Builder(this).setTitle(title).setView(panel).setPositiveButton("Đóng", null).show();
    }

    private void showNotice(String title, String detail) {
        LinearLayout card = card(WHITE);
        card.addView(text(title, 19, INK, true));
        card.addView(text(detail, 15, SECONDARY, false), spaced(-1, -2, 0, 6, 0, 0));
        results.addView(card, spaced(-1, -2, 0, 5, 0, 5));
    }

    private Button exampleButton(String word) {
        Button sample = button(word, TEAL, WHITE);
        sample.setOnClickListener(v -> searchFor(word));
        return sample;
    }

    private void searchFor(String value) {
        search.setText(value);
        search.setSelection(search.length());
        hideKeyboard();
        scheduleSearch(0);
    }

    private void hideKeyboard() {
        var keyboard = getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(search.getWindowToken(), 0);
    }

    private void pickDictionary() {
        if (importing) return;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("*/*");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(picker, PICK_DICTIONARY);
        } catch (android.content.ActivityNotFoundException error) {
            alert("Không mở được trình chọn tệp", "Thiết bị chưa có ứng dụng quản lý tệp.");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_DICTIONARY || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        var uri = data.getData();
        setImporting(true);
        worker.execute(() -> {
            try {
                DictionaryStore.ImportResult info = engine.importUri(uri);
                post(() -> {
                    setImporting(false);
                    status.setText(info.existing() ? "Từ điển này đã có trên thiết bị."
                            : "Đã nhập " + number.format(info.entries()) + " mục từ · " + info.name());
                    scheduleSearch(0);
                });
            } catch (IOException | RuntimeException error) {
                post(() -> {
                    setImporting(false);
                    status.setText("Nhập từ điển chưa thành công.");
                    String cause = error instanceof IOException ? error.getMessage() : "Không thể lưu dữ liệu từ điển.";
                    alert("Không nhập được từ điển", cause);
                });
            }
        });
    }

    private void setImporting(boolean active) {
        importing = active;
        library.setEnabled(!active);
        progress.setVisibility(active ? View.VISIBLE : View.GONE);
        if (active) status.setText("Đang đọc và lập chỉ mục từ điển…");
    }

    private void showDictionaries() {
        hideKeyboard();
        worker.execute(() -> {
            List<DictionaryStore.Book> books = engine.store.books();
            post(() -> {
                String[] choices = new String[books.size()];
                for (int i = 0; i < books.size(); i++) {
                    var book = books.get(i);
                    choices[i] = book.name() + " · " + number.format(book.entries()) + " mục từ";
                }
                AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle("Từ điển trên thiết bị")
                        .setNegativeButton("Đóng", null)
                        .setNeutralButton("Giấy phép", (d, w) -> showLicenses())
                        .setPositiveButton("Nhập tệp", (d, w) -> pickDictionary());
                if (books.isEmpty()) dialog.setMessage("Chưa có từ điển. Nhập tệp .lsd, .dsl hoặc .dsl.dz để bắt đầu.");
                else dialog.setItems(choices, (d, position) -> confirmRemove(books.get(position)));
                dialog.show();
            });
        });
    }

    private void showLicenses() {
        worker.execute(() -> {
            StringBuilder licenses = new StringBuilder();
            String[] files = {"NOTICE.txt", "lsdreader-LICENSE.txt", "pymorphy3-LICENSE.txt", "dawg2-python-LICENSE.txt"};
            try {
                for (String file : files) {
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(getAssets().open(file),
                            StandardCharsets.UTF_8))) {
                        for (String line; (line = reader.readLine()) != null;) licenses.append(line).append('\n');
                        licenses.append('\n');
                    }
                }
                post(() -> alert("Giấy phép", licenses.toString()));
            } catch (IOException error) {
                post(() -> alert("Giấy phép", "Không mở được thông tin giấy phép."));
            }
        });
    }

    private void confirmRemove(DictionaryStore.Book book) {
        new AlertDialog.Builder(this).setTitle(book.name())
                .setMessage("Gỡ các mục từ đã nhập khỏi ứng dụng?")
                .setNegativeButton("Giữ lại", null)
                .setPositiveButton("Gỡ từ điển", (dialog, button) -> worker.execute(() -> {
                    engine.store.remove(book.id());
                    int remaining = engine.store.books().size();
                    post(() -> {
                        status.setText(sourceCount(remaining));
                        scheduleSearch(0);
                    });
                })).show();
    }

    private void alert(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("Đóng", null).show();
    }

    private String sourceCount(int count) {
        return number.format(count) + " từ điển trên thiết bị";
    }

    private void post(Runnable action) {
        ui.post(() -> { if (!isFinishing() && !isDestroyed()) action.run(); });
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("query", search.getText().toString());
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        worker.execute(engine.store::close);
        worker.shutdown();
        super.onDestroy();
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(String value, int textColor, int fill) {
        Button view = new Button(this);
        view.setText(value);
        view.setAllCaps(false);
        view.setTextColor(textColor);
        view.setTextSize(14);
        view.setMinWidth(0);
        view.setMinimumWidth(0);
        view.setMinHeight(0);
        view.setMinimumHeight(0);
        view.setPadding(dp(14), 0, dp(14), 0);
        view.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x33126d61),
                shape(fill, Color.TRANSPARENT, 14), new ColorDrawable(WHITE)));
        return view;
    }

    private LinearLayout card(int fill) {
        LinearLayout card = column();
        card.setBackground(shape(fill, fill == WHITE ? OUTLINE : PALE, 18));
        card.setPadding(dp(17), dp(16), dp(17), dp(16));
        return card;
    }

    private GradientDrawable shape(int fill, int stroke, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radius));
        if (stroke != Color.TRANSPARENT) shape.setStroke(dp(1), stroke);
        return shape;
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setLayoutParams(new ViewGroup.LayoutParams(-1, -2));
        return view;
    }

    private LinearLayout row() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.HORIZONTAL);
        return view;
    }

    private LinearLayout.LayoutParams spaced(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
