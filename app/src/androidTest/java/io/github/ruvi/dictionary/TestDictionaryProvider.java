package io.github.ruvi.dictionary;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public final class TestDictionaryProvider extends ContentProvider {
    static final Uri DOCUMENT = Uri.parse("content://io.github.ruvi.dictionary.test.documents/document/7");
    static final String TITLE = "RuVi test tài liệu Android";
    static final String DEFINITION = "đọc từ tài liệu Android";
    private static final String MIME_TYPE = "application/octet-stream";
    private static final byte[] CONTENT = ("#NAME \"" + TITLE + "\"\nчитать\n\t" + DEFINITION + "\n")
            .getBytes(StandardCharsets.UTF_8);

    @Override public boolean onCreate() {
        return true;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                                  String sortOrder) {
        String[] columns = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        var cursor = new MatrixCursor(columns);
        if (!DOCUMENT.equals(uri)) return cursor;
        var row = cursor.newRow();
        for (String column : columns) {
            row.add(switch (column) {
                case OpenableColumns.DISPLAY_NAME -> "Tu-dien-thu-nghiem.DSL";
                case OpenableColumns.SIZE -> CONTENT.length;
                default -> null;
            });
        }
        return cursor;
    }

    @Override public String getType(Uri uri) {
        return DOCUMENT.equals(uri) ? MIME_TYPE : null;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!DOCUMENT.equals(uri) || !"r".equals(mode)) throw new FileNotFoundException(uri.toString());
        return openPipeHelper(uri, MIME_TYPE, null, CONTENT, (output, requested, mime, opts, data) -> {
            try (var stream = new ParcelFileDescriptor.AutoCloseOutputStream(output)) {
                stream.write(data);
            } catch (IOException ignored) {
                // A canceled import may close the reader first.
            }
        });
    }

    @Override public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }

    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }
}
