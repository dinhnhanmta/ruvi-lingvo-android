package io.github.ruvi.dictionary;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import com.chaquo.python.PyException;
import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class RuviEngine {
    private static final long FILE_LIMIT = 1024L * 1024 * 1024;
    private static final Pattern RUSSIAN = Pattern.compile("[а-яё]+(?:-[а-яё]+)*");
    private static final String DEMO_IMPORTED = "demo_initialized";
    private final Context context;
    final DictionaryStore store;

    record Form(String word, String detail) { }
    record FormGroup(String title, List<Form> forms) { }
    record Paradigm(String lemma, String partOfSpeech, List<FormGroup> groups) { }

    RuviEngine(Context context) {
        this.context = context.getApplicationContext();
        store = new DictionaryStore(this.context);
    }

    private PyObject python() {
        synchronized (Python.class) {
            if (!Python.isStarted()) Python.start(new AndroidPlatform(context));
        }
        return Python.getInstance().getModule("ruvi_engine");
    }

    List<String> lemmas(String query) {
        List<String> words = new ArrayList<>();
        if (supportsMorphology(query)) {
            for (PyObject word : python().callAttr("lemmas", query).asList()) words.add(word.toJava(String.class));
        }
        return words;
    }

    static boolean supportsMorphology(String query) {
        return query.length() <= 80 && RUSSIAN.matcher(query).matches();
    }

    List<Paradigm> wordForms(String query) {
        List<Paradigm> paradigms = new ArrayList<>();
        for (PyObject item : python().callAttr("word_forms", query).asList()) {
            List<PyObject> paradigm = item.asList();
            List<FormGroup> groups = new ArrayList<>();
            for (PyObject section : paradigm.get(2).asList()) {
                List<PyObject> group = section.asList();
                List<Form> forms = new ArrayList<>();
                for (PyObject row : group.get(1).asList()) {
                    List<PyObject> form = row.asList();
                    forms.add(new Form(form.get(0).toString(), form.get(1).toString()));
                }
                groups.add(new FormGroup(group.get(0).toString(), forms));
            }
            paradigms.add(new Paradigm(paradigm.get(0).toString(), paradigm.get(1).toString(), groups));
        }
        return paradigms;
    }

    void initialize() throws IOException {
        var prefs = context.getSharedPreferences("ruvi", Context.MODE_PRIVATE);
        if (prefs.getBoolean(DEMO_IMPORTED, false)) return;
        File copy = File.createTempFile("ruvi-demo-", ".dsl", context.getCacheDir());
        try (InputStream input = context.getAssets().open("demo.dsl")) {
            stage(input, copy);
            store.importDsl(copy, "Từ điển mẫu Nga–Việt", "demo-v1");
            prefs.edit().putBoolean(DEMO_IMPORTED, true).apply();
        } finally {
            copy.delete();
        }
    }

    DictionaryStore.ImportResult importUri(Uri uri) throws IOException {
        String filename = displayName(uri);
        String lower = filename.toLowerCase(Locale.ROOT);
        try (InputStream input = context.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Không mở được tệp đã chọn.");
            return importInput(input, filename, lower);
        }
    }

    DictionaryStore.ImportResult importInput(InputStream input, String filename, String lower) throws IOException {
        boolean lsd = lower.endsWith(".lsd");
        if (!lsd && !lower.endsWith(".dsl") && !lower.endsWith(".dsl.dz")) {
            throw new IOException("Hãy chọn một tệp .lsd, .dsl hoặc .dsl.dz.");
        }
        File source = File.createTempFile("ruvi-import-", lsd ? ".lsd" : ".dsl", context.getCacheDir());
        File decoded = null;
        try {
            MessageDigest hash = sha256();
            stage(new DigestInputStream(input, hash), source);
            String digest = hex(hash.digest());
            DictionaryStore.ImportResult existing = store.findImport(digest);
            if (existing != null) return existing;
            File dsl = source;
            if (lsd) {
                decoded = File.createTempFile("ruvi-decoded-", ".dsl", context.getCacheDir());
                try {
                    python().callAttr("unpack_lsd", source.getAbsolutePath(), decoded.getAbsolutePath());
                } catch (PyException error) {
                    String details = error.getMessage();
                    if (details != null && details.startsWith("LsdError: ")) {
                        throw new IOException(details.substring("LsdError: ".length()), error);
                    }
                    throw new IOException("Không giải mã được nội dung từ điển LSD.", error);
                }
                dsl = decoded;
            }
            String base = filename.substring(0, filename.length() - (lower.endsWith(".dsl.dz") ? 7 : 4));
            return store.importDsl(dsl, base, digest);
        } finally {
            source.delete();
            if (decoded != null) decoded.delete();
        }
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
        }
        String path = uri.getLastPathSegment();
        return path == null ? "" : path;
    }

    private static void stage(InputStream input, File file) throws IOException {
        try (OutputStream output = new FileOutputStream(file)) {
            byte[] buffer = new byte[32768];
            long size = 0;
            for (int count; (count = input.read(buffer)) != -1;) {
                size += count;
                if (size > FILE_LIMIT) throw new IOException("Tệp từ điển vượt quá 1 GiB.");
                output.write(buffer, 0, count);
            }
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    private static String hex(byte[] digest) {
        StringBuilder text = new StringBuilder(digest.length * 2);
        for (byte value : digest) {
            text.append(Character.forDigit((value & 0xF0) >>> 4, 16));
            text.append(Character.forDigit(value & 0x0F, 16));
        }
        return text.toString();
    }
}
