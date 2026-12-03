package io.github.ruvi.dictionary;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class DictionaryIntegrationTest {
    @Test public void indexesAndLooksUpRussianWordFormsOffline() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        RuviEngine engine = new RuviEngine(instrumentation.getTargetContext());
        try {
            engine.initialize();
            var results = engine.store.lookup("читаю", engine.lemmas("читаю"));
            assertTrue(results.articles().stream().anyMatch(hit -> hit.dictionary().equals("Từ điển mẫu Nga–Việt")
                    && hit.matchedKey().equals("читать") && hit.body().contains("đọc")));
            var ambiguous = engine.store.lookup("шли", engine.lemmas("шли"));
            assertTrue(ambiguous.articles().stream().anyMatch(hit -> hit.matchedKey().equals("идти")));
            assertTrue(ambiguous.articles().stream().anyMatch(hit -> hit.matchedKey().equals("слать")));
            assertFalse(engine.store.lookup("береза", engine.lemmas("береза")).articles().isEmpty());

            String fixture = "headingsTestDict1_x5.lsd";
            try (InputStream input = instrumentation.getContext().getAssets().open(fixture)) {
                assertTrue(engine.importInput(input, fixture, fixture).entries() > 0);
            }
            try (InputStream input = instrumentation.getContext().getAssets().open(fixture)) {
                assertTrue(engine.importInput(input, fixture, fixture).existing());
            }
        } finally {
            engine.store.close();
        }
    }

    @Test public void importedDslAndDictzipAreSearchableAfterReopen() throws Exception {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        var context = instrumentation.getTargetContext();
        String plain = "#NAME \"RuVi test DSL\"\nчитать\n\tđọc văn bản thử nghiệm\n";
        String fixture = "ruvi-dictzip.dsl.dz";

        RuviEngine importer = new RuviEngine(context);
        try {
            assertEquals(1, importer.importInput(
                    new ByteArrayInputStream(plain.getBytes(StandardCharsets.UTF_8)), "test.dsl", "test.dsl").entries());
            try (InputStream archive = instrumentation.getContext().getAssets().open(fixture)) {
                assertEquals(2, importer.importInput(archive, fixture, fixture).entries());
            }
        } finally {
            importer.store.close();
        }

        RuviEngine reader = new RuviEngine(context);
        try {
            var results = reader.store.lookup("читаю", reader.lemmas("читаю")).articles();
            assertTrue(results.stream().anyMatch(hit -> hit.dictionary().equals("RuVi test DSL")
                    && hit.matchedKey().equals("читать") && hit.body().equals("đọc văn bản thử nghiệm")));
            assertTrue(results.stream().anyMatch(hit -> hit.dictionary().equals("RuVi test DZ")
                    && hit.matchedKey().equals("читать") && hit.body().equals("đọc mục từ nén")));
            var nextChunk = reader.store.lookup("прочитал", reader.lemmas("прочитал")).articles();
            assertTrue(nextChunk.stream().anyMatch(hit -> hit.dictionary().equals("RuVi test DZ")
                    && hit.matchedKey().equals("прочитать") && hit.body().equals("đọc xong qua ranh giới khối")));
        } finally {
            reader.store.close();
        }
    }

    @Test public void exactMatchDoesNotHideSpellingFallbackForLemma() throws Exception {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        RuviEngine engine = new RuviEngine(context);
        String dsl = "#NAME \"RuVi test yo\"\nелки\n\tnhững cây vân sam\nелка\n\tcây vân sam\n";
        try (InputStream input = new ByteArrayInputStream(dsl.getBytes(StandardCharsets.UTF_8))) {
            assertEquals(2, engine.importInput(input, "test-yo.dsl", "test-yo.dsl").entries());
            assertTrue(engine.lemmas("елки").contains("ёлка"));
            var hits = engine.store.lookup("елки", engine.lemmas("елки")).articles();
            List<String> bodies = hits.stream().filter(hit -> hit.dictionary().equals("RuVi test yo"))
                    .map(DictionaryStore.Hit::body).collect(Collectors.toList());
            assertEquals(Arrays.asList("những cây vân sam", "cây vân sam"), bodies);
        } finally {
            engine.store.close();
        }
    }

    @Test public void indexesOptionalPrivateFixtureWhenStaged() throws Exception {
        var arguments = InstrumentationRegistry.getArguments();
        String file = arguments.getString("privateLsd");
        org.junit.Assume.assumeTrue(file != null);
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        RuviEngine engine = new RuviEngine(context);
        try (InputStream input = new FileInputStream(new File(context.getFilesDir(), file))) {
            var imported = engine.importInput(input, file, file);
            assertTrue(imported.entries() > 1000);
            String expectedEntries = arguments.getString("privateLsdEntries");
            if (expectedEntries != null) assertEquals(Integer.parseInt(expectedEntries), imported.entries());
            String query = arguments.getString("privateLsdQuery");
            if (query != null) {
                String lemma = arguments.getString("privateLsdLemma", query);
                String meaning = arguments.getString("privateLsdMeaning", "");
                var hits = engine.store.lookup(query, engine.lemmas(query)).articles();
                assertTrue("Expected lookup from private dictionary", hits.stream().anyMatch(hit ->
                        hit.dictionary().equals(imported.name()) && hit.matchedKey().equals(lemma)
                                && hit.body().contains(meaning)));
            }
            android.util.Log.i("RuViQA", "Imported private fixture entries=" + imported.entries());
        } finally {
            engine.store.close();
        }
    }
}
