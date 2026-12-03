package io.github.ruvi.dictionary;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteStatement;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class DictionaryStore extends SQLiteOpenHelper {
    private static final int MAX_RESULTS = 80;
    private static final String DEMO_ID = "demo-v1";
    private static final String RESULT_QUERY = "SELECT entry.id, keyword.heading, entry.body, dictionary.name "
            + "FROM keyword JOIN entry ON entry.id=keyword.entry_id JOIN dictionary ON dictionary.id=entry.dictionary_id "
            + "WHERE ";

    record Hit(long id, String heading, String body, String dictionary, String matchedKey) { }
    record Book(long id, String name, int entries) { }
    record ImportResult(String name, int entries, boolean existing) { }
    record Result(List<Hit> articles, List<String> suggestions) { }

    DictionaryStore(Context context) {
        super(context.getApplicationContext(), "ruvi-dictionaries.db", null, 1);
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE dictionary (id INTEGER PRIMARY KEY, digest TEXT NOT NULL UNIQUE, "
                + "name TEXT NOT NULL, entries INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE entry (id INTEGER PRIMARY KEY, dictionary_id INTEGER NOT NULL "
                + "REFERENCES dictionary(id) ON DELETE CASCADE, body TEXT NOT NULL)");
        db.execSQL("CREATE INDEX entry_dictionary ON entry(dictionary_id)");
        db.execSQL("CREATE TABLE keyword (entry_id INTEGER NOT NULL REFERENCES entry(id) ON DELETE CASCADE, "
                + "key TEXT NOT NULL, folded TEXT NOT NULL, heading TEXT NOT NULL, PRIMARY KEY(entry_id,key))");
        db.execSQL("CREATE INDEX keyword_key ON keyword(key)");
        db.execSQL("CREATE INDEX keyword_folded ON keyword(folded)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException("Missing database migration from " + oldVersion + " to " + newVersion);
    }

    ImportResult findImport(String digest) {
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT name, entries FROM dictionary WHERE digest=?", new String[]{digest})) {
            if (cursor.moveToFirst()) return new ImportResult(cursor.getString(0), cursor.getInt(1), true);
        }
        return null;
    }

    ImportResult importDsl(File file, String fallbackName, String digest) throws IOException {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ImportResult existing = findImport(digest);
            if (existing != null) return existing;
            ContentValues values = new ContentValues();
            values.put("digest", digest);
            values.put("name", fallbackName);
            long bookId = db.insertOrThrow("dictionary", null, values);
            try (SQLiteStatement entry = db.compileStatement("INSERT INTO entry(dictionary_id,body) VALUES(?,?)");
                 SQLiteStatement keyword = db.compileStatement(
                         "INSERT INTO keyword(entry_id,key,folded,heading) VALUES(?,?,?,?)")) {
                ImportSink importer = new ImportSink(bookId, fallbackName, entry, keyword);
                DslReader.read(file, importer);
                if (importer.count == 0) throw new IOException("Không tìm thấy mục từ có nội dung trong tệp này.");
                values.clear();
                values.put("name", importer.name);
                values.put("entries", importer.count);
                db.update("dictionary", values, "id=?", new String[]{Long.toString(bookId)});
                db.setTransactionSuccessful();
                return new ImportResult(importer.name, importer.count, false);
            }
        } finally {
            db.endTransaction();
        }
    }

    List<Book> books() {
        List<Book> books = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT id, name, entries FROM dictionary ORDER BY digest=? ASC, id DESC", new String[]{DEMO_ID})) {
            while (cursor.moveToNext()) books.add(new Book(cursor.getLong(0), cursor.getString(1), cursor.getInt(2)));
        }
        return books;
    }

    int remove(long bookId) {
        return getWritableDatabase().delete("dictionary", "id=?", new String[]{Long.toString(bookId)});
    }

    Result lookup(String query, List<String> lemmas) {
        Set<String> keys = new LinkedHashSet<>();
        keys.add(query);
        for (String lemma : lemmas) {
            String key = Headwords.key(lemma);
            if (!key.isEmpty()) keys.add(key);
        }
        Map<Long, Hit> results = new LinkedHashMap<>();
        List<String> missingKeys = new ArrayList<>();
        for (String key : keys) {
            if (!collect(key, "keyword.key=?", key, results)) missingKeys.add(key);
        }
        // A hit for one form must not suppress the spelling fallback for another.
        for (String key : missingKeys) collect(key, "keyword.folded=?", Headwords.fold(key), results);

        List<String> suggestions = results.isEmpty() ? suggestions(query) : new ArrayList<>();
        return new Result(new ArrayList<>(results.values()), suggestions);
    }

    private boolean collect(String key, String predicate, String parameter, Map<Long, Hit> results) {
        if (results.size() >= MAX_RESULTS) return true;
        String sql = RESULT_QUERY + predicate + " ORDER BY dictionary.digest=? ASC, entry.id LIMIT " + MAX_RESULTS;
        try (Cursor cursor = getReadableDatabase().rawQuery(sql, new String[]{parameter, DEMO_ID})) {
            if (!cursor.moveToFirst()) return false;
            do {
                long id = cursor.getLong(0);
                if (!results.containsKey(id)) {
                    results.put(id, new Hit(id, cursor.getString(1), cursor.getString(2), cursor.getString(3), key));
                }
            } while (results.size() < MAX_RESULTS && cursor.moveToNext());
            return true;
        }
    }

    private List<String> suggestions(String query) {
        List<String> values = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT key FROM keyword WHERE key>=? AND key<? GROUP BY key ORDER BY key LIMIT 8",
                new String[]{query, query + '\uffff'})) {
            while (cursor.moveToNext()) values.add(cursor.getString(0));
        }
        return values;
    }

    private static final class ImportSink implements DslReader.Sink {
        private final long bookId;
        private final SQLiteStatement entry;
        private final SQLiteStatement keyword;
        private String name;
        private int count;

        ImportSink(long bookId, String name, SQLiteStatement entry, SQLiteStatement keyword) {
            this.bookId = bookId;
            this.name = name;
            this.entry = entry;
            this.keyword = keyword;
        }

        @Override public void name(String name) {
            if (!name.isEmpty()) this.name = name;
        }

        @Override public void article(List<String> headings, String body) {
            Map<String, String> words = new LinkedHashMap<>();
            for (String heading : headings) {
                String display = Headwords.display(heading);
                for (String key : Headwords.keys(heading)) words.putIfAbsent(key, display);
            }
            if (words.isEmpty()) return;
            entry.bindLong(1, bookId);
            entry.bindString(2, body);
            long id = entry.executeInsert();
            for (Map.Entry<String, String> word : words.entrySet()) {
                keyword.bindLong(1, id);
                keyword.bindString(2, word.getKey());
                keyword.bindString(3, Headwords.fold(word.getKey()));
                keyword.bindString(4, word.getValue());
                keyword.executeInsert();
            }
            count++;
        }
    }
}
