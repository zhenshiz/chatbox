package com.zhenshiz.chatbox.component.data.text;

import com.zhenshiz.chatbox.component.data.ChatBoxText.RubyPart;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/** 只扫描原始模板中的标签，占位符返回的内容不会被再次解释成标签。 */
public final class TextParser {
    private static final Pattern TAG = Pattern.compile(
            "<ruby\\s+(\\d+)\\s+([^>]*)>|<scale\\s+(-?\\d+|-)\\s+([+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+))\\s*>");
    private record Run(int end, Style style) {}
    private sealed interface Token {}
    private record Literal(Run run, String text, boolean dynamic) implements Token {}
    private record Ruby(int count, String value) implements Token {}
    private record Scale(int count, float factor) implements Token {}
    private record ActiveScale(int end, float factor) {}

    /** 所有索引均按正文的 Unicode 码点计算。换行单独保存，允许多个空行共用一个索引。 */
    public record Glyph(int codePoint, Style style, float scale) {}
    public record Body(List<Glyph> glyphs, List<Integer> breaks, List<RubyPart> rubies) {
        /** 历史记录等使用原版字体的场景只需要带样式的正文。 */
        public MutableComponent component(boolean lineBreak) {
            var result = Component.empty();
            var text = new StringBuilder();
            Style style = Style.EMPTY;
            int next = 0;
            for (int i = 0; i <= glyphs.size(); i++) {
                while (lineBreak && next < breaks.size() && breaks.get(next) == i) {
                    text.append('\n');
                    next++;
                }
                if (i == glyphs.size()) break;
                var glyph = glyphs.get(i);
                if (!style.equals(glyph.style)) {
                    if (!text.isEmpty()) result.append(Component.literal(text.toString()).setStyle(style));
                    text.setLength(0);
                    style = glyph.style;
                }
                text.appendCodePoint(glyph.codePoint);
            }
            if (!text.isEmpty()) result.append(Component.literal(text.toString()).setStyle(style));
            return result;
        }
    }

    private final List<Token> tokens = new ArrayList<>();
    private final List<Literal> dynamic = new ArrayList<>();
    private List<String> previous = List.of();
    private Body cached;

    public TextParser(FormattedText source, boolean textAnimator) {
        var raw = new StringBuilder();
        var runs = new ArrayList<Run>();
        // visit 会展开翻译参数、兄弟和子节点，并传递继承后的样式。只拼接扫描用的字符串。
        source.visit((style, text) -> {
            if (textAnimator) text = text.replace("<typewriter>", "");
            if (!text.isEmpty()) {
                raw.append(text);
                runs.add(new Run(raw.length(), style));
            }
            return Optional.empty();
        }, Style.EMPTY);

        var matcher = TAG.matcher(raw);
        boolean found = matcher.find();
        int pos = 0;
        for (var run : runs) {
            while (pos < run.end) {
                if (found && pos == matcher.start()) {
                    if (matcher.group(1) != null) tokens.add(new Ruby(count(matcher.group(1)), matcher.group(2)));
                    else tokens.add(new Scale(count(matcher.group(3)), Math.clamp(Float.parseFloat(matcher.group(4)), 0.25f, 10f)));
                    // 标签可以跨越多个组件，所以 pos 可能直接跳过后面的若干片段。
                    pos = matcher.end();
                    found = matcher.find();
                } else {
                    int end = found ? Math.min(run.end, matcher.start()) : run.end;
                    String text = raw.substring(pos, end);
                    var literal = new Literal(run, text, text.contains("@") || text.contains("<"));
                    tokens.add(literal);
                    if (literal.dynamic) dynamic.add(literal);
                    pos = end;
                }
            }
        }
    }

    private static int count(String value) {
        if (value.equals("-")) return -1;
        // 超长的正整数等价于超出剩余正文，避免配置中的溢出导致整段对话加载失败。
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return value.startsWith("-") ? -1 : Integer.MAX_VALUE;
        }
    }

    /** 仅在占位符的结果发生变化时重建正文及其索引。 */
    public Body resolve(UnaryOperator<String> resolver) {
        List<String> values = dynamic.isEmpty() ? List.of() : dynamic.stream().map(t -> resolver.apply(t.text)).toList();
        if (cached != null && previous.equals(values)) return cached;

        var glyphs = new ArrayList<Glyph>();
        var breaks = new ArrayList<Integer>();
        var rubies = new ArrayList<RubyPart>();
        var scales = new ArrayDeque<ActiveScale>();
        int valueIndex = 0;
        Run current = null;
        Style style = Style.EMPTY;
        for (var token : tokens) {
            switch (token) {
                case Ruby(int count, String value) -> {
                    if (count > 0) rubies.add(new RubyPart(glyphs.size(), count, value));
                }
                case Scale(int count, float factor) -> {
                    if (count == 0) continue;
                    int end = count < 0 ? Integer.MAX_VALUE : (int) Math.min(Integer.MAX_VALUE, (long) glyphs.size() + count);
                    scales.push(new ActiveScale(end, factor));
                }
                case Literal literal -> {
                    if (current != literal.run) {
                        current = literal.run;
                        style = current.style;
                    }
                    String text = literal.dynamic ? values.get(valueIndex++) : literal.text;
                    for (int i = 0; i < text.length();) {
                        int code = text.codePointAt(i);
                        i += Character.charCount(code);
                        if (code == '§') {
                            // 同一原始片段内，标签前后的旧版格式码连续生效，§r 恢复组件样式。
                            if (i < text.length()) {
                                var format = ChatFormatting.getByCode(text.charAt(i++));
                                if (format != null) style = format == ChatFormatting.RESET ? current.style : style.applyLegacyFormat(format);
                            }
                        } else if (code == '\n') {
                            breaks.add(glyphs.size());
                        } else {
                            // 后写的标签优先；弹出它时，之前的范围也可能已经过期。
                            while (!scales.isEmpty() && scales.peek().end <= glyphs.size()) scales.pop();
                            glyphs.add(new Glyph(code, style, scales.isEmpty() ? 1f : scales.peek().factor));
                        }
                    }
                }
            }
        }
        rubies.removeIf(r -> r.chars() > glyphs.size() - r.index());
        previous = values;
        return cached = new Body(glyphs, breaks, rubies);
    }
}
