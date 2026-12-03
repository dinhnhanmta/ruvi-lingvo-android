package io.github.ruvi.dictionary;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

@RunWith(AndroidJUnit4.class)
public class DictionarySearchUiTest {
    @Test public void sampleButtonShowsRussianLemmaAndVietnameseMeaning() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        Intent intent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        var activity = instrumentation.startActivitySync(intent);
        View screen = activity.getWindow().getDecorView();
        try {
            View sample = awaitView(instrumentation, screen, "читаю",
                    view -> view instanceof Button button && "читаю".contentEquals(button.getText()));
            instrumentation.runOnMainSync(sample::performClick);

            awaitView(instrumentation, screen, "читаю → читать",
                    view -> view instanceof TextView text && "читаю → читать".contentEquals(text.getText()));
            awaitView(instrumentation, screen, "чита́ть",
                    view -> view instanceof TextView text && "чита́ть".contentEquals(text.getText()));
            awaitView(instrumentation, screen, "đọc",
                    view -> view instanceof TextView text && text.getText().toString().contains("\nđọc\n"));

            View clear = awaitView(instrumentation, screen, "Xóa từ đang tra",
                    view -> view instanceof Button && "Xóa từ đang tra".equals(view.getContentDescription()));
            instrumentation.runOnMainSync(clear::performClick);
            awaitView(instrumentation, screen, "Tra cả từ đã biến đổi", view -> view instanceof TextView);
        } finally {
            instrumentation.runOnMainSync(activity::finish);
        }
    }

    @Test public void importsTheSelectedDocumentAndShowsItsDefinition() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        removeImportedFixture(context);
        var pickerFilter = new IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
        pickerFilter.addCategory(Intent.CATEGORY_OPENABLE);
        pickerFilter.addDataType("*/*");
        Intent selection = new Intent().setData(TestDictionaryProvider.DOCUMENT)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        var monitor = instrumentation.addMonitor(pickerFilter,
                new Instrumentation.ActivityResult(Activity.RESULT_OK, selection), true);
        Intent intent = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        var activity = instrumentation.startActivitySync(intent);
        View screen = activity.getWindow().getDecorView();
        try {
            View open = awaitView(instrumentation, screen, "Nhập từ điển", view -> view instanceof Button);
            instrumentation.runOnMainSync(open::performClick);
            assertEquals(1, monitor.getHits());
            awaitView(instrumentation, screen, "Đã nhập 1 mục từ · " + TestDictionaryProvider.TITLE,
                    view -> view instanceof TextView);

            View sample = awaitView(instrumentation, screen, "читаю",
                    view -> view instanceof Button button && "читаю".contentEquals(button.getText()));
            instrumentation.runOnMainSync(sample::performClick);
            awaitView(instrumentation, screen, "читаю → читать",
                    view -> view instanceof TextView text && "читаю → читать".contentEquals(text.getText()));
            awaitView(instrumentation, screen, TestDictionaryProvider.DEFINITION,
                    view -> view instanceof TextView text
                            && TestDictionaryProvider.DEFINITION.contentEquals(text.getText()));
        } finally {
            instrumentation.removeMonitor(monitor);
            instrumentation.runOnMainSync(activity::finish);
            removeImportedFixture(context);
        }
    }

    @Test public void showsConjugationForRussianQuery() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        Intent intent = new Intent(instrumentation.getTargetContext(), MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        var activity = instrumentation.startActivitySync(intent);
        View screen = activity.getWindow().getDecorView();
        try {
            instrumentation.runOnMainSync(() -> findSearch(screen).setText("играть"));
            View forms = awaitView(instrumentation, screen, "Dạng chia", view -> view instanceof Button);
            instrumentation.runOnMainSync(forms::performClick);

            var automation = instrumentation.getUiAutomation();
            long until = SystemClock.elapsedRealtime() + 30_000;
            do {
                var root = automation.getRootInActiveWindow();
                if (root != null && !root.findAccessibilityNodeInfosByText("Dạng chia · играть").isEmpty()
                        && !root.findAccessibilityNodeInfosByText("играешь").isEmpty()) return;
                SystemClock.sleep(120);
            } while (SystemClock.elapsedRealtime() < until);
            fail("Missing conjugation dialog for играть");
        } finally {
            instrumentation.runOnMainSync(activity::finish);
        }
    }

    private static EditText findSearch(View view) {
        if (view instanceof EditText input) return input;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                EditText search = findSearch(group.getChildAt(i));
                if (search != null) return search;
            }
        }
        return null;
    }

    private static void removeImportedFixture(Context context) {
        try (DictionaryStore store = new DictionaryStore(context)) {
            for (DictionaryStore.Book book : store.books()) {
                if (TestDictionaryProvider.TITLE.equals(book.name())) store.remove(book.id());
            }
        }
    }

    private static View awaitView(Instrumentation instrumentation, View root, String text, Predicate<View> match) {
        long deadline = SystemClock.elapsedRealtime() + 30_000;
        AtomicReference<View> result = new AtomicReference<>();
        do {
            instrumentation.runOnMainSync(() -> {
                var candidates = new ArrayList<View>();
                root.findViewsWithText(candidates, text,
                        View.FIND_VIEWS_WITH_TEXT | View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
                for (View candidate : candidates) {
                    if (candidate.isShown() && match.test(candidate)) {
                        result.set(candidate);
                        break;
                    }
                }
            });
            if (result.get() != null) return result.get();
            SystemClock.sleep(120);
        } while (SystemClock.elapsedRealtime() < deadline);
        fail("Missing visible view: " + text);
        return null;
    }
}
