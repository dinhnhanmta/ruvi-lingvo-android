package io.github.ruvi.dictionary;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

final class DslReader {
    private static final int MAX_LINE = 1024 * 1024;
    private static final int MAX_HEADWORD = 4096;
    private static final long MAX_CHARACTERS = 536870912L;
    private static final Pattern NAME = Pattern.compile("#NAME\\s+\"([^\"]*)\"");
    private static final Pattern CODE_PAGE = Pattern.compile("#SOURCE_CODE_PAGE\\s+\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern MARGIN_OPEN = Pattern.compile("^(?:\\[m[0-9]?])+");
    private static final Pattern MARGIN_CLOSE = Pattern.compile("(?:\\[/m])+$");

    interface Sink {
        void name(String name);
        void article(List<String> headings, String body) throws IOException;
    }

    static void read(File file, Sink sink) throws IOException {
        try (Reader reader = reader(file, encoding(file))) {
            read(reader, sink);
        }
    }

    static void read(Reader reader, Sink sink) throws IOException {
        Lines lines = new Lines(reader);
        String line;
        List<String> headings = new ArrayList<>();
        StringBuilder body = new StringBuilder();
        Comments comments = new Comments();
        while ((line = lines.next()) != null) {
            line = comments.strip(line);
            if (line.trim().isEmpty()) continue;
            if (headings.isEmpty() && line.charAt(0) == '#') {
                Matcher name = NAME.matcher(line);
                if (name.matches()) sink.name(name.group(1).trim());
                continue;
            }
            if (Character.isWhitespace(line.charAt(0))) {
                if (headings.isEmpty()) continue;
                body.append(line.trim()).append('\n');
                if (body.length() > MAX_LINE) throw new IOException("Mục từ DSL vượt quá 1 triệu ký tự.");
            } else {
                if (body.length() > 0) {
                    emit(sink, headings, body.toString().trim());
                    headings.clear();
                    body.setLength(0);
                }
                if (line.length() > MAX_HEADWORD || headings.size() >= 512) {
                    throw new IOException("Tiêu đề DSL vượt quá giới hạn của một mục từ.");
                }
                headings.add(line.trim());
            }
        }
        if (!headings.isEmpty() && body.length() > 0) emit(sink, headings, body.toString().trim());
    }

    private static void emit(Sink sink, List<String> headings, String article) throws IOException {
        StringBuilder main = new StringBuilder();
        StringBuilder sub = new StringBuilder();
        List<String> subHeadings = new ArrayList<>();
        String first = Headwords.display(headings.get(0));
        for (String line : article.split("\n", -1)) {
            String marker = MARGIN_OPEN.matcher(line).replaceFirst("").trim();
            if (marker.startsWith("@")) {
                String title = MARGIN_CLOSE.matcher(marker.substring(1)).replaceFirst("").trim();
                if (sub.length() > 0 || title.isEmpty()) {
                    if (!subHeadings.isEmpty() && sub.length() > 0) {
                        sink.article(new ArrayList<>(subHeadings), sub.toString().trim());
                    }
                    sub.setLength(0);
                    subHeadings.clear();
                }
                if (!title.isEmpty()) {
                    title = title.replace("~", first);
                    subHeadings.add(title);
                    main.append("<<").append(Headwords.display(title)).append(">>\n");
                }
                continue;
            }
            (subHeadings.isEmpty() ? main : sub).append(line).append('\n');
        }
        if (!subHeadings.isEmpty() && sub.length() > 0) sink.article(new ArrayList<>(subHeadings), sub.toString().trim());
        if (main.length() > 0) sink.article(new ArrayList<>(headings), main.toString().trim());
    }

    private static Charset encoding(File file) throws IOException {
        byte[] prefix;
        try (InputStream input = open(file)) {
            prefix = new byte[4096];
            int size = 0;
            for (int read; size < prefix.length && (read = input.read(prefix, size, prefix.length - size)) != -1;) {
                size += read;
            }
            prefix = Arrays.copyOf(prefix, size);
        }
        if (prefix.length >= 2) {
            int a = prefix[0] & 255;
            int b = prefix[1] & 255;
            if (a == 0xFF && b == 0xFE || a == 0xFE && b == 0xFF) return StandardCharsets.UTF_16;
            if (a == '#' && b == 0) return StandardCharsets.UTF_16LE;
            if (a == 0 && b == '#') return StandardCharsets.UTF_16BE;
        }
        if (prefix.length >= 3 && prefix[0] == (byte) 0xEF && prefix[1] == (byte) 0xBB && prefix[2] == (byte) 0xBF) {
            return StandardCharsets.UTF_8;
        }
        try (Reader sample = reader(file, StandardCharsets.UTF_8)) {
            char[] chars = new char[8192];
            long total = 0;
            for (int count; (count = sample.read(chars)) != -1;) {
                total += count;
                if (total > MAX_CHARACTERS) throw new IOException("Từ điển DSL quá lớn.");
            }
            return StandardCharsets.UTF_8;
        } catch (CharacterCodingException ignored) {
            Matcher declared = CODE_PAGE.matcher(new String(prefix, StandardCharsets.ISO_8859_1));
            String page = declared.find() ? declared.group(1).toLowerCase(Locale.ROOT) : "cyrillic";
            return switch (page) {
                case "cyrillic", "windows-1251" -> Charset.forName("windows-1251");
                case "latin", "western", "western european", "windows-1252" -> Charset.forName("windows-1252");
                case "easterneuropean", "east european", "windows-1250" -> Charset.forName("windows-1250");
                case "vietnamese", "windows-1258" -> Charset.forName("windows-1258");
                default -> throw new IOException("Bảng mã DSL chưa được hỗ trợ: " + page);
            };
        }
    }

    private static Reader reader(File file, Charset charset) throws IOException {
        return new InputStreamReader(open(file), charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT));
    }

    private static InputStream open(File file) throws IOException {
        BufferedInputStream stream = new BufferedInputStream(new FileInputStream(file));
        try {
            stream.mark(2);
            boolean gzip = stream.read() == 0x1F && stream.read() == 0x8B;
            stream.reset();
            return gzip ? new GZIPInputStream(stream, 32768) : stream;
        } catch (IOException error) {
            stream.close();
            throw error;
        }
    }

    private static final class Lines {
        private final Reader reader;
        private final char[] buffer = new char[8192];
        private int offset;
        private int valid;
        private long total;
        private boolean skipLf;

        Lines(Reader reader) { this.reader = reader; }

        String next() throws IOException {
            StringBuilder line = new StringBuilder();
            while (true) {
                if (offset >= valid) {
                    valid = reader.read(buffer);
                    offset = 0;
                    if (valid < 0) return line.length() == 0 ? null : line.toString();
                }
                char ch = buffer[offset++];
                if (++total > MAX_CHARACTERS) throw new IOException("Từ điển DSL quá lớn.");
                if (total == 1 && ch == '\uFEFF') continue;
                if (skipLf) {
                    skipLf = false;
                    if (ch == '\n') continue;
                }
                if (ch == '\r' || ch == '\n') {
                    skipLf = ch == '\r';
                    return line.toString();
                }
                if (line.length() >= MAX_LINE) throw new IOException("Dòng DSL quá dài.");
                line.append(ch);
            }
        }
    }

    private static final class Comments {
        private boolean inside;

        String strip(String line) {
            if (!inside && !line.contains("{{")) return line;
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < line.length(); i++) {
                char ch = line.charAt(i);
                char next = i + 1 < line.length() ? line.charAt(i + 1) : 0;
                if (!inside && ch == '\\' && next != 0) {
                    result.append(ch).append(next);
                    i++;
                } else if (!inside && ch == '{' && next == '{' || inside && ch == '}' && next == '}') {
                    inside = !inside;
                    i++;
                } else if (!inside) {
                    result.append(ch);
                }
            }
            return result.toString();
        }
    }
}
