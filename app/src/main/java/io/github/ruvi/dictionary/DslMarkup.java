package io.github.ruvi.dictionary;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.LeadingMarginSpan;
import android.text.style.StyleSpan;
import android.text.style.SubscriptSpan;
import android.text.style.SuperscriptSpan;
import android.text.style.UnderlineSpan;
import android.view.View;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.function.Consumer;

final class DslMarkup {
    private static final int LINK = 0xff08796c;
    private static final int MUTED = 0xff486458;

    private record Tag(String name, int start, String parameter) { }

    static CharSequence render(String source, String heading, int indent, Consumer<String> lookup) {
        SpannableStringBuilder content = new SpannableStringBuilder();
        Deque<Tag> tags = new ArrayDeque<>();
        for (int i = 0; i < source.length(); i++) {
            char ch = source.charAt(i);
            if (ch == '\\' && i + 1 < source.length()) {
                content.append(source.charAt(++i));
                continue;
            }
            if (ch == '<' && source.startsWith("<<", i)) {
                int end = source.indexOf(">>", i + 2);
                if (end > i) {
                    String target = source.substring(i + 2, end).replace("~", heading);
                    int start = content.length();
                    content.append(target);
                    apply(content, new Tag("ref", start, target), indent, lookup);
                    i = end + 1;
                    continue;
                }
            }
            if (ch == '[') {
                int end = source.indexOf(']', i + 1);
                if (end > i && end - i < 160) {
                    String raw = source.substring(i + 1, end);
                    String name = raw.split("\\s", 2)[0].toLowerCase(Locale.ROOT);
                    if (name.equals("s")) {
                        int endMedia = source.indexOf("[/s]", end + 1);
                        if (endMedia >= 0) {
                            i = endMedia + 3;
                            continue;
                        }
                    }
                    if (name.startsWith("/")) {
                        String closeName = name.substring(1);
                        var iterator = tags.iterator();
                        while (iterator.hasNext()) {
                            Tag candidate = iterator.next();
                            if (closeName.equals(candidate.name) || closeName.equals("m") && candidate.name.matches("m[0-9]")) {
                                apply(content, candidate, indent, lookup);
                                iterator.remove();
                                break;
                            }
                        }
                    } else if (name.equals("br")) {
                        content.append('\n');
                    } else if (!name.isEmpty() && tags.size() < 64) {
                        tags.push(new Tag(name, content.length(), raw.substring(name.length()).trim()));
                    }
                    if (name.matches("/?[a-z][a-z0-9]*")) {
                        i = end;
                        continue;
                    }
                }
            }
            if (ch == '~') content.append(heading);
            else content.append(ch);
        }
        while (!tags.isEmpty()) apply(content, tags.pop(), indent, lookup);
        return content;
    }

    private static void apply(SpannableStringBuilder text, Tag tag, int indent, Consumer<String> lookup) {
        int end = text.length();
        if (tag.start >= end) return;
        Object style = switch (tag.name) {
            case "b" -> new StyleSpan(Typeface.BOLD);
            case "i", "p", "ex" -> new StyleSpan(Typeface.ITALIC);
            case "u" -> new UnderlineSpan();
            case "sup" -> new SuperscriptSpan();
            case "sub" -> new SubscriptSpan();
            case "c", "trn" -> new ForegroundColorSpan(MUTED);
            case "m2", "m3", "m4", "m5" -> new LeadingMarginSpan.Standard(indent * (tag.name.charAt(1) - '1'));
            case "ref" -> {
                String target = tag.parameter.isEmpty() || tag.parameter.contains("=")
                        ? text.subSequence(tag.start, end).toString() : tag.parameter;
                yield new ClickableSpan() {
                    @Override public void onClick(View view) { lookup.accept(target); }
                    @Override public void updateDrawState(TextPaint paint) {
                        paint.setColor(LINK);
                        paint.setUnderlineText(true);
                    }
                };
            }
            default -> null;
        };
        if (style != null) text.setSpan(style, tag.start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
}
