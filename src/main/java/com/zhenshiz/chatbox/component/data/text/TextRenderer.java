package com.zhenshiz.chatbox.component.data.text;

import com.zhenshiz.chatbox.component.AbstractComponent.AlignX;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import static com.zhenshiz.chatbox.component.data.text.TextLayout.BASELINE;
import static com.zhenshiz.chatbox.component.data.text.TextLayout.RUBY_HEIGHT;

public final class TextRenderer {
    /** 对话文本的排版基准宽度，局部字号在此基础上叠加。 */
    private static final float TEXT_REFERENCE_WIDTH = 640F;
    private static final float RUBY_SCALE = 0.7f;

    private TextRenderer() {}

    /** 按窗口宽度缩放文本，并抵消原版界面缩放对字形大小的影响。 */
    public static float textScale() {
        var window = ChatBoxUtil.minecraft.getWindow();
        double guiScale = window.getGuiScale();
        if (window.getWidth() <= 0 || guiScale <= 0) return 1F;
        return (float) (window.getWidth() / (guiScale * TEXT_REFERENCE_WIDTH));
    }

    public static TextLayout layout(Font font, TextParser.Body body, float width, boolean wrap) {
        var splitter = font.getSplitter();
        return new TextLayout(body, (code, style) -> splitter.stringWidth(FormattedCharSequence.codepoint(code, style)),
                font.lineHeight, width, wrap);
    }

    /** 整句排版后再裁出已经打出的部分，避免后续大字出现时行高、居中位置发生跳动。 */
    public static void draw(GuiGraphics graphics, TextLayout layout, int visible, int x, int y, int width,
                            AlignX align, int color, float globalScale) {
        var font = ChatBoxUtil.minecraft.font;
        var pose = graphics.pose();
        float lineY = y;
        for (var line : layout.lines()) {
            if (line.start() >= visible) break;
            float remaining = width - line.width() * globalScale;
            float lineX = x + switch (align) {
                case CENTER -> remaining / 2;
                case RIGHT -> remaining;
                default -> 0;
            };
            pose.pushPose();
            pose.translate(lineX, lineY, 0);
            pose.scale(globalScale, globalScale, 1);
            for (var annotation : line.annotations()) {
                var part = annotation.part();
                if (part.index() + part.chars() > visible) continue;
                String ruby = ChatBoxUtil.parseText(part.ruby(), false);
                float scale = annotation.scale();
                pose.pushPose();
                // 保持原有间距，缩放中心位于被标注区域最高文字的上方一个字体单位。
                pose.translate(annotation.center(), line.baseline() - (BASELINE + 1) * scale, 0);
                pose.scale(RUBY_SCALE * scale, RUBY_SCALE * scale, 1);
                graphics.drawString(font, ruby, -font.getSplitter().stringWidth(ruby) / 2f, -RUBY_HEIGHT, color, false);
                pose.popPose();
            }
            for (var segment : line.segments()) {
                if (segment.start() >= visible) break;
                // 完整片段可复用原版组件缓存的视觉顺序，仅打字机末尾的片段需要临时截取。
                var formatted = segment.text();
                if (visible < segment.end()) {
                    String text = formatted.getString();
                    int end = text.offsetByCodePoints(0, visible - segment.start());
                    formatted = Component.literal(text.substring(0, end)).setStyle(formatted.getStyle());
                }
                float scale = segment.scale();
                pose.pushPose();
                pose.translate(segment.x(), line.baseline() - BASELINE * scale, 0);
                pose.scale(scale, scale, 1);
                graphics.drawString(font, formatted.getVisualOrderText(), 0, 0, color, false);
                ChatBoxUtil.chatBoxScreen.addRenderedText(pose.last().pose(), formatted);
                pose.popPose();
            }
            pose.popPose();
            lineY += line.height() * globalScale;
        }
    }
}
