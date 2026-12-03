package io.github.ruvi.dictionary;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.GZIPOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class DslReaderTest {
    private static final String TEXT = "#NAME \"Nga–Việt\"\r\n"
            + "чита́ть\r\nчитать{ вслух}\r\n\t[m1]đọc[/m]\r\n"
            + "\t@ ~ книгу\r\n\tđọc sách\r\n\t@\r\n";

    @Test public void extractsAliasesAndSubarticles() throws IOException {
        Sink sink = new Sink();
        DslReader.read(new StringReader(TEXT), sink);
        assertEquals("Nga–Việt", sink.name);
        assertEquals(List.of("чита́ть книгу"), sink.headings.get(0));
        assertEquals(List.of("чита́ть", "читать{ вслух}"), sink.headings.get(1));
        assertTrue(sink.bodies.get(1).contains("[m1]đọc[/m]"));
        assertTrue(sink.bodies.get(1).contains("<<чита́ть книгу>>"));
    }

    @Test public void recognizesGzipUtf16AndLegacyCyrillic() throws IOException {
        File fixture = File.createTempFile("ruvi-test", ".dsl.dz");
        try {
            try (GZIPOutputStream gzip = new GZIPOutputStream(Files.newOutputStream(fixture.toPath()))) {
                gzip.write(TEXT.getBytes(StandardCharsets.UTF_16LE));
            }
            Sink sink = new Sink();
            DslReader.read(fixture, sink);
            assertEquals("Nga–Việt", sink.name);
            assertTrue(sink.bodies.get(0).contains("đọc sách"));

            String cyrillic = "#NAME \"Словарь\"\n#SOURCE_CODE_PAGE \"Cyrillic\"\nкнига\n\tтекст\n";
            Files.write(fixture.toPath(), cyrillic.getBytes(Charset.forName("windows-1251")));
            sink = new Sink();
            DslReader.read(fixture, sink);
            assertEquals("Словарь", sink.name);
            assertEquals(List.of("текст"), sink.bodies);
        } finally {
            Files.deleteIfExists(fixture.toPath());
        }
    }

    @Test public void normalizesRussianStressWithoutLosingVietnameseTones() {
        assertEquals("читать", Headwords.key("  ЧИТА́ТЬ  "));
        assertEquals("đọc", Headwords.key("ĐỌC"));
        assertEquals(Set.of("книга", "книга новая"), Headwords.keys("книга( новая){ метка}"));
        assertEquals("береза", Headwords.fold(Headwords.key("Берёза")));
    }

    private static final class Sink implements DslReader.Sink {
        String name;
        final List<List<String>> headings = new ArrayList<>();
        final List<String> bodies = new ArrayList<>();
        @Override public void name(String name) { this.name = name; }
        @Override public void article(List<String> aliases, String body) {
            headings.add(aliases);
            bodies.add(body);
        }
    }
}
