package io.github.ruvi.dictionary;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class Headwords {
    private static final Pattern RUSSIAN_STRESS = Pattern.compile("(?<=[а-яё])\\u0301");
    private static final Pattern SPACE = Pattern.compile("[\\p{Z}\\s]+");
    private static final int MAX_VARIANTS = 64;

    static String key(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        normalized = RUSSIAN_STRESS.matcher(normalized).replaceAll("");
        return SPACE.matcher(normalized.replace('\u2011', '-').replace('\u2010', '-')).replaceAll(" ").trim();
    }

    static String fold(String value) {
        return value.replace('ё', 'е');
    }

    static String display(String value) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\' && i + 1 < value.length()) {
                text.append(value.charAt(++i));
            } else if (ch != '{' && ch != '}') {
                text.append(ch);
            }
        }
        return text.toString().trim();
    }

    static Set<String> keys(String value) {
        Set<String> keys = new LinkedHashSet<>();
        for (String variant : expand(value, 0)) {
            String normalized = key(variant);
            if (!normalized.isEmpty()) keys.add(normalized);
        }
        return keys;
    }

    private static List<String> expand(String value, int depth) {
        List<String> variants = new ArrayList<>();
        variants.add("");
        if (depth > 8) return variants;
        StringBuilder literal = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\' && i + 1 < value.length()) {
                literal.append(value.charAt(++i));
                continue;
            }
            int end = ch == '{' || ch == '(' ? matchingEnd(value, i, ch) : -1;
            if (end < 0) {
                literal.append(ch);
                continue;
            }
            if (ch == '(') {
                List<String> alternatives = expand(value.substring(i + 1, end), depth + 1);
                List<String> combined = new ArrayList<>();
                for (String base : variants) combined.add(base + literal);
                for (String base : variants) {
                    for (String suffix : alternatives) {
                        if (combined.size() == MAX_VARIANTS) break;
                        combined.add(base + literal + suffix);
                    }
                }
                variants = combined;
                literal.setLength(0);
            }
            i = end;
        }
        String tail = literal.toString();
        variants.replaceAll(base -> base + tail);
        return variants;
    }

    private static int matchingEnd(String text, int start, char opening) {
        char closing = opening == '(' ? ')' : '}';
        int depth = 1;
        for (int i = start + 1; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\\') i++;
            else if (ch == opening) depth++;
            else if (ch == closing && --depth == 0) return i;
        }
        return -1;
    }
}
