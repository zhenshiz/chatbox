package com.zhenshiz.chatbox.component.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.zhenshiz.chatbox.ChatBox;
import com.zhenshiz.chatbox.client.ChatBoxClient;
import com.zhenshiz.chatbox.component.AbstractComponent;
import com.zhenshiz.chatbox.component.data.text.TextLayout;
import com.zhenshiz.chatbox.component.data.text.TextParser;
import com.zhenshiz.chatbox.component.data.text.TextRenderer;
import com.zhenshiz.chatbox.data.ChatBoxDialoguesLoader;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zhenshiz.chatbox.utils.chatbox.RenderUtil;
import com.zhenshiz.chatbox.utils.common.BeanUtil;
//? >= 1.21
import com.zhenshiz.chatbox.utils.mvel.MVELUtil;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

@Accessors(chain = true)
public class ChatBoxText {
    public static final Runnable NO_OP = () -> {};
    public static final JsonElement EMPTY = new JsonPrimitive("");
    public static final ChatBoxText EMPTY_TEXT = new ChatBoxText(EMPTY, false);

    final JsonElement original;
    public record RubyPart(int index, int chars, String ruby) {}

    private final Component source;
    private Language language;
    private String translation;
    private TextParser parser;
    private TextParser.Body laidOutBody;
    private TextLayout layout;
    private Font layoutFont;
    private float layoutWidth;

    // 打字机效果相关属性
    public static final String TYPEWRITER = "typewriter";
    public static final String CHAR_PER_SECOND = "charPerSecond";
    @Setter public boolean typewriter;
    boolean allOver;
    int lastRenderTick;
    @Setter public double charPerTick = ChatBoxClient.conf.charPerSecond / 20d;
    public double charIndex;
    @Setter public Runnable onEnd = NO_OP;

    private ChatBoxText(JsonElement original, boolean typewriter) {
        this.original = original.deepCopy();
        setTypewriter(typewriter);
        if (this.original instanceof JsonObject object) {
            if (object.has(TYPEWRITER)) setTypewriter(getAndRemove(object, TYPEWRITER).getAsBoolean());
            if (object.has(CHAR_PER_SECOND)) setCharPerTick(getAndRemove(object, CHAR_PER_SECOND).getAsDouble() / 20d);
        }
        // 保留原始组件树，让 visit 展开翻译参数时也能保留参数自身的样式和事件。
        source = this.original.isJsonPrimitive() ? Component.empty() :
                BeanUtil.getValueOrDefault(Component.Serializer.fromJson(this.original/*? >= 1.21 {*/, MVELUtil.getRegistry()/*?}*/), Component.empty());
    }

    public static ChatBoxText of(JsonElement original) {return of(original, false);}
    public static ChatBoxText of(JsonElement original, boolean typewriter) {
        if (original == null || original.isJsonNull() || original.equals(EMPTY)) return EMPTY_TEXT;
        if (original.isJsonPrimitive()) {
            var s = RenderUtil.translated(original.getAsString());
            if (s.startsWith("{") && s.endsWith("}")) try { return of(s, typewriter); } catch (Exception ignored) {}
        }
        return new ChatBoxText(original, typewriter);
    }

    public static ChatBoxText of(String text) {return of(text, false);}
    public static ChatBoxText of(String text, boolean typewriter) {
        if (text == null || text.isBlank()) return EMPTY_TEXT;
        return of(ChatBoxDialoguesLoader.GSON.fromJson(text, JsonElement.class), typewriter);
    }

    private TextParser.Body resolve() {
        // 语言包重载和编辑器翻译草稿变更时，旧模板中的文字和字体度量都可能失效。
        String translated = original.isJsonPrimitive() ? RenderUtil.translated(original.getAsString()) : null;
        if (parser == null || language != Language.getInstance() || !Objects.equals(translation, translated)) {
            language = Language.getInstance();
            translation = translated;
            parser = new TextParser(translated == null ? source : Component.literal(translated),
                    ChatBox.isModLoaded("textanimator"));
        }
        return parser.resolve(text -> ChatBoxUtil.parseText(text, true));
    }

    public void setAllOver(boolean allOver) {
        this.allOver = allOver;
        if (allOver) onEnd.run();
        else charIndex = 0;
    }

    public boolean isEmpty() {
        return this == EMPTY_TEXT || resolve().glyphs().isEmpty();
    }

    public MutableComponent getComponent(boolean lineBreak) {
        return this == EMPTY_TEXT ? Component.empty() : resolve().component(lineBreak);
    }

    public void drawText(GuiGraphics guiGraphics, int startX, int startY, int lineWidth,
                         AbstractComponent.AlignX alignX, int color, boolean lineBreak) {
        if (this == EMPTY_TEXT) return;
        var body = resolve();
        int visible = body.glyphs().size();
        if (!allOver) {
            if (typewriter) {
                incrementCharIndex();
                // 保留原来的首字立即显示以及负数跳过打字机的约定。
                if (charIndex >= 0 && charIndex < visible - 1) visible = (int) charIndex + 1;
                else setAllOver(true);
            } else setAllOver(true);
        }
        if (visible == 0) return;
        float textScale = TextRenderer.textScale();
        var font = ChatBoxUtil.minecraft.font;
        float width = lineBreak ? lineWidth / textScale : Float.POSITIVE_INFINITY;
        if (laidOutBody != body || font != layoutFont || layoutWidth != width) {
            layout = TextRenderer.layout(font, body, width, lineBreak);
            laidOutBody = body;
            layoutFont = font;
            layoutWidth = width;
        }
        TextRenderer.draw(guiGraphics, layout, visible, startX, startY, lineWidth, alignX, color, textScale);
    }

    private void incrementCharIndex() {
        int tick = ChatBoxUtil.chatBoxScreen.tick;
        if (tick <= lastRenderTick) return;
        lastRenderTick = tick;
        charIndex += charPerTick;
    }

    public static void drawStringAlign(GuiGraphics guiGraphics, FormattedText text, int startX, int startY,
                                       int lineWidth, AbstractComponent.AlignX alignX, int color,
                                       RubyPart... rubyParts) {
        var body = new TextParser(text, ChatBox.isModLoaded("textanimator"))
                .resolve(s -> ChatBoxUtil.parseText(s, false));
        if (rubyParts.length > 0) body = new TextParser.Body(body.glyphs(), body.breaks(), Arrays.asList(rubyParts));
        var line = TextRenderer.layout(ChatBoxUtil.minecraft.font, body, lineWidth, false);
        TextRenderer.draw(guiGraphics, line, body.glyphs().size(), startX, startY, lineWidth, alignX, color, 1);
    }

    /** 历史记录按可见字符截取，保留各层继承后的样式，避免拆开补充字符。 */
    public static MutableComponent subComponent(MutableComponent component, int endIndex, Runnable onEnd) {
        if (endIndex < 0 || getRealLength(component.getString()) <= (long) endIndex + 1) {
            onEnd.run();
            return component;
        }
        var result = Component.empty();
        int[] remaining = {endIndex + 1};
        component.visit((style, text) -> {
            var prefix = visiblePrefix(text, remaining[0]);
            if (prefix.end > 0) result.append(Component.literal(text.substring(0, prefix.end)).setStyle(style));
            remaining[0] -= prefix.length;
            return remaining[0] <= 0 ? FormattedText.STOP_ITERATION : Optional.empty();
        }, Style.EMPTY);
        return result;
    }

    /** end 是原字符串的 UTF-16 下标，length 是正文的可见码点数。 */
    private record Prefix(int end, int length) {}

    private static Prefix visiblePrefix(String text, int limit) {
        int current = 0;
        for (int i = 0; i < text.length();) {
            int code = text.codePointAt(i);
            if (code == '§') {
                i += Math.min(2, text.length() - i);
                continue;
            }
            if (code == '<') {
                int closing = text.indexOf('>', i + 1);
                int another = text.indexOf('<', i + 1);
                if (closing != -1 && (another == -1 || another > closing)) {
                    i = closing + 1;
                    continue;
                }
            }
            if (code != '\n') {
                if (current == limit) return new Prefix(i, current);
                current++;
            }
            i += Character.charCount(code);
        }
        return new Prefix(text.length(), current);
    }

    public static int getRealLength(String text) {
        return text == null ? 0 : visiblePrefix(text, text.length()).length;
    }

    public static JsonElement getAndRemove(JsonObject object, String key) {
        return BeanUtil.getValueOrDefault(object.remove(key), EMPTY);
    }

    @Override
    public String toString() {return "ChatBoxText{" + original + '}';}

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof ChatBoxText that)) return false;
        return Objects.equals(original, that.original);
    }

    @Override
    public int hashCode() {return Objects.hashCode(original);}
}
