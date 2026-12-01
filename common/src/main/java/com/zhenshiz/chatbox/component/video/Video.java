package com.zhenshiz.chatbox.component.video;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import com.zhenshiz.chatbox.ChatBox;
import com.zhenshiz.chatbox.client.screen.ChatBoxScreen;
import com.zhenshiz.chatbox.component.AbstractComponent;
import com.zhenshiz.chatbox.data.ChatBoxDialogues;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zhenshiz.chatbox.utils.chatbox.RenderUtil;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

import java.net.URI;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.TimeZone;

public abstract class Video extends AbstractComponent<Video> {
    public static final boolean v3, am, usable;
    static final DateFormat FORMAT = new SimpleDateFormat("HH:mm:ss");
    static {
        v3 = ChatBox.PLATFORM.getModVersion("watermedia").startsWith("3.");
        am = ChatBox.PLATFORM.isModLoaded("apricitymedia");
        usable = v3 || am;
        FORMAT.setTimeZone(TimeZone.getTimeZone("GMT-00:00"));
    }

    float actualX, actualY, actualWidth, actualHeight;
    // STATUS
    float fadeStep30 = 0;
    float fadeStep10 = 0;
    boolean started;
    static float volume = 100;
    // 是否成功播放，只要视频进入PLAYING状态，就为true，如果出现异常导致视频播放失败，就会在关闭视频时重新开始
    boolean success = false;
    int retry = 0;

    // CONTROL
    public boolean loop;
    public boolean canControl;
    public boolean canSkip;
    public boolean removeOnEnd = true;
    public boolean removeOnNext = true;

    // TOOLS
    static final Minecraft minecraft = Minecraft.getInstance();
    static ChatBoxScreen chatBoxScreen = ChatBoxUtil.chatBoxScreen;

    // VIDEO INFO
    final URI uri;
    int videoTexture = -1;

    static final Identifier PAUSED = ChatBox.id("textures/video/paused.png");
    static final Identifier STEP30 = ChatBox.id("textures/video/step30.png");
    static final Identifier STEP10 = ChatBox.id("textures/video/step10.png");

    Video(URI uri) {this.uri = uri;}

    public static Video ofVideo(URI uri, ChatBoxDialogues.Dialogues.Video video) {
        Video t = am ? new AM(uri) : v3 ? new V3(uri) : null;
        if (t == null) return null;
        t.of(video).setId("video");
        //minecraft.getSoundManager().pause();
        t.canControl = video.canControl;
        t.canSkip = video.canSkip;
        t.loop = video.loop;
        t.removeOnEnd = video.removeOnEnd;
        t.removeOnNext = video.removeOnNext;
        ChatBox.LOGGER.info("Playing video ({}blocked) {} with volume: {}", t.canControl ? "not " : "", uri, realVolume());
        return t;
    }

    public boolean isPlaying() {return started;}

    public abstract boolean shouldRemove();

    /**视频当前时间，单位毫秒*/
    public abstract long time();

    /**视频总时长，单位毫秒*/
    public abstract long duration();

    /**用于控制视频循环和结束暂停*/
    public boolean isAboutToEnd() {return time() > 500 && time() >= duration() - 500;}

    public abstract boolean paused();

    public abstract void pause(boolean pause);

    public abstract void volume(int volume);

    public abstract boolean muted();

    public abstract void mute(boolean mute);

    public abstract void seek(long time);

    static int realVolume() {return (int) (minecraft.options.getSoundSourceVolume(SoundSource.MASTER) * volume);}

    void draw(GuiGraphicsExtractor guiGraphics, String text, int centerOffset) {
        guiGraphics.text(minecraft.font, text, 5 + (int) actualX, centerOffset + (int) (actualHeight / 2 + actualY), -1);
    }

    void renderIconAtCenter(GuiGraphicsExtractor graphics, Identifier texture, int xOffset, int yOffset, int size) {
        if (!chatBoxScreen.isDebug()) return;
        float videoCX = actualX + actualWidth / 2;
        float videoCY = actualY + actualHeight / 2;
        float x = videoCX + (xOffset - size / 2f) * scale;
        float y = videoCY + (yOffset - size / 2f) * scale;
        drawTexture(graphics, texture, x, y, size, size);
    }

    void renderStep30(GuiGraphicsExtractor guiGraphics, float pPartialTicks) {
        if (fadeStep30 == 0) return;
        renderIconAtCenter(guiGraphics, STEP30, 100, 0, 64);
        fadeStep30 = Math.max(fadeStep30 - (pPartialTicks / 8), 0.0f);
    }

    void renderStep10(GuiGraphicsExtractor guiGraphics, float pPartialTicks) {
        if (fadeStep10 == 0) return;
        renderIconAtCenter(guiGraphics, STEP10, -100, 0, 64);
        fadeStep10 = Math.max(fadeStep10 - (pPartialTicks / 8), 0.0f);
    }

    void drawTexture(GuiGraphicsExtractor guiGraphics, Identifier texture, float x, float y, float width, float height) {
        RenderUtil.renderImage(guiGraphics, texture, x, y, width, height, scale, opacity, brightness, angle);
    }

    public void keyPressed(int pKeyCode, int pScanCode, int pModifiers) {
        // Up arrow key (Volume)
        if (pKeyCode == 265) {
            if (volume <= 95) volume += 5; else volume = 100;
            int newVolume = realVolume();
            ChatBox.LOGGER.info("Volume UP to: {}", newVolume);
            volume(newVolume);
        }

        // Down arrow key (Volume)
        if (pKeyCode == 264) {
            if (volume >= 5) volume -= 5; else volume = 0;
            int newVolume = realVolume();
            ChatBox.LOGGER.info("Volume DOWN to: {}", newVolume);
            volume(newVolume);
        }

        // M to mute
        if (pKeyCode == 77) mute(!muted());

        // If control blocked can't modify the video time
        if (!canControl) return;

        // Right arrow key (Forwards)
        if (pKeyCode == 262) {
            // 如果设置循环且超出时长就跳到开头
            long time = loop && time() + 30000 > duration() ? 0 : time() + 30000;
            seek(time);
            fadeStep30 = 1;
        }

        // Left arrow key (Backwards)
        if (pKeyCode == 263) {
            seek(time() - 10000);
            fadeStep10 = 1;
        }

        // Space (Pause / Play)
        if (pKeyCode == 32) pause(!paused());
    }

    abstract void stop();

    public abstract void close(boolean force);

    static final Int2ObjectOpenHashMap<Identifier> TEXTURES = new Int2ObjectOpenHashMap<>();

    static Identifier getTextureId(int texture, int width, int height) {
        if (texture <= 0) return null;
        var manager = minecraft.getTextureManager();
        var textureId = TEXTURES.computeIfAbsent(texture, i -> {
            var id = ChatBox.id("video_texture_" + i);
            manager.register(id, new VideoFrameTexture());
            return id;
        });
        return manager.getTexture(textureId) instanceof VideoFrameTexture frame && frame.update(texture, width, height) ?
                textureId : null;
    }

    static final class VideoGlTexture extends GlTexture {
        private boolean disposed;

        VideoGlTexture(int glId, int width, int height) {
            super(GpuTexture.USAGE_TEXTURE_BINDING, "chatbox_video_texture", TextureFormat.RGBA8, width, height, 1, 1, glId);
        }

        @Override
        public void close() {disposed = true;}

        @Override
        public boolean isClosed() {return disposed;}
    }

    static final class VideoFrameTexture extends AbstractTexture {
        private int wrappedGlId = -1;
        private int wrappedWidth = -1;
        private int wrappedHeight = -1;

        boolean update(int glId, int width, int height) {
            if (texture != null && glId == wrappedGlId && width == wrappedWidth && height == wrappedHeight) {
                return true;
            }
            disposeGpu();
            try {
                var wrapped = new VideoGlTexture(glId, width, height);
                this.texture = wrapped;
                this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
                this.textureView = RenderSystem.getDevice().createTextureView(wrapped);
                wrappedGlId = glId;
                wrappedWidth = width;
                wrappedHeight = height;
                return true;
            } catch (Throwable t) {
                ChatBox.LOGGER.error("Failed to wrap video GL texture {}: {}", glId, t.toString());
                disposeGpu();
                return false;
            }
        }

        private void disposeGpu() {
            if (textureView != null) {
                try { textureView.close(); } catch (Throwable ignored) {}
                textureView = null;
            }
            if (texture != null) {
                try { texture.close(); } catch (Throwable ignored) {}
                texture = null;
            }
            sampler = null;
            wrappedGlId = -1;
            wrappedWidth = -1;
            wrappedHeight = -1;
        }

        @Override
        public void close() {disposeGpu();}
    }
}
