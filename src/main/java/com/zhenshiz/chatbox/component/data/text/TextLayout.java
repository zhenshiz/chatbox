package com.zhenshiz.chatbox.component.data.text;

import com.zhenshiz.chatbox.component.data.ChatBoxText.RubyPart;
import com.zhenshiz.chatbox.component.data.text.TextParser.Body;
import com.zhenshiz.chatbox.component.data.text.TextParser.Glyph;
import net.minecraft.client.StringSplitter;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 在原始字体坐标中排版，窗口缩放只在计算可用宽度和最终绘制时应用。 */
public final class TextLayout {
    // 原版字体基线距行顶 7 个单位，基线以下保留剩余的行高。
    public static final float BASELINE = 7;
    public static final float RUBY_HEIGHT = 6;
    public record Segment(int start, int end, float x, float scale, Component text) {}
    public record Annotation(RubyPart part, float center, float scale) {}
    public record Line(int start, int end, float width, float baseline, float height,
                       List<Segment> segments, List<Annotation> annotations) {}

    private final List<Glyph> glyphs;
    private final List<RubyPart> rubies;
    private final float[] positions;
    private final float maxWidth;
    private final int lineHeight;
    private final List<Line> lines = new ArrayList<>();
    private final int[] groupEnds;
    private int nextRuby;

    public TextLayout(Body body, StringSplitter.WidthProvider measure, int lineHeight, float maxWidth, boolean wrap) {
        this.glyphs = body.glyphs();
        this.rubies = body.rubies();
        this.maxWidth = wrap ? Math.max(1, maxWidth) : Float.POSITIVE_INFINITY;
        this.lineHeight = lineHeight;
        positions = new float[glyphs.size() + 1];
        groupEnds = new int[glyphs.size()];
        for (int i = 0; i < glyphs.size(); i++) {
            Glyph glyph = glyphs.get(i);
            positions[i + 1] = positions[i] + measure.getWidth(glyph.codePoint(), glyph.style()) * glyph.scale();
        }
        // 能完整放进一行的注音范围尽量整体换行；过长时允许拆分，注音只显示在首段。
        for (var part : rubies) {
            int start = part.index();
            if (start < 0 || part.chars() <= 0 || part.chars() > glyphs.size() - start) continue;
            int end = start + part.chars();
            if (width(start, end) <= this.maxWidth) groupEnds[start] = Math.max(groupEnds[start], end);
        }

        int start = 0;
        if (wrap) {
            for (int end : body.breaks()) {
                paragraph(start, end);
                start = end;
            }
        }
        paragraph(start, glyphs.size());
    }

    public List<Line> lines() { return lines; }

    public float width(int start, int end) { return positions[end] - positions[start]; }

    private void paragraph(int start, int end) {
        if (start == end) {
            addLine(start, end);
            return;
        }
        while (start < end) {
            int cursor = start;
            int space = -1;
            while (cursor < end) {
                int next = Math.max(cursor + 1, Math.min(groupEnds[cursor], end));
                if (groupEnds[cursor] == 0 && glyphs.get(cursor).codePoint() == ' ') space = cursor;
                // 即使单个字形比整行更宽，也必须消耗该字形，避免死循环。
                if (cursor > start && width(start, next) > maxWidth) break;
                cursor = next;
            }
            if (cursor < end && space > start) {
                addLine(start, space);
                start = space + 1;
            } else {
                addLine(start, cursor);
                start = cursor;
            }
        }
    }

    private void addLine(int start, int end) {
        var segments = new ArrayList<Segment>();
        float largest = start == end ? 1 : 0;
        for (int i = start; i < end;) {
            int from = i;
            var first = glyphs.get(i);
            var text = new StringBuilder();
            do {
                text.appendCodePoint(glyphs.get(i++).codePoint());
            } while (i < end && first.scale() == glyphs.get(i).scale() && first.style().equals(glyphs.get(i).style()));
            segments.add(new Segment(from, i, width(start, from), first.scale(),
                    Component.literal(text.toString()).setStyle(first.style())));
            largest = Math.max(largest, first.scale());
        }

        float baseline = BASELINE * largest;
        var annotations = new ArrayList<Annotation>();
        while (nextRuby < rubies.size() && rubies.get(nextRuby).index() < end) {
            RubyPart part = rubies.get(nextRuby++);
            int from = part.index();
            if (from < start || part.chars() <= 0 || part.chars() > glyphs.size() - from) continue;
            int to = Math.min(from + part.chars(), end);
            float scale = 0;
            for (int i = from; i < to; i++) scale = Math.max(scale, glyphs.get(i).scale());
            float center = width(start, from) + width(from, to) / 2f;
            annotations.add(new Annotation(part, center, scale));
            baseline = Math.max(baseline, (BASELINE + RUBY_HEIGHT) * scale);
        }
        float height = baseline + (lineHeight - BASELINE) * largest;
        lines.add(new Line(start, end, width(start, end), baseline, height, segments, annotations));
    }
}
