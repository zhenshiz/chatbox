package com.zhenshiz.chatbox.client.texture;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.zhenshiz.chatbox.ChatBox;
import net.minecraft.Util;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.Tickable;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_BGRA;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL12.GL_UNSIGNED_INT_8_8_8_8_REV;

/** 复用原版纹理的注册、重载和释放流程，整段动画只使用一个 OpenGL 纹理。 */
public final class GifTexture extends SimpleTexture implements Tickable {
    // GIF 只要超过这个时间没有被绑定，就释放解码帧和 GPU 纹理。
    // TextureManager 中仍保留 GifTexture 对象，下一次使用时会自动重新加载。
    private static final long IDLE_RELEASE_MILLIS = 30_000L;
    private GifAnimation animation;
    private ResourceManager resourceManager;
    private boolean clamp;
    private boolean initialized;
    private boolean closed;
    private volatile long lastUsed = Util.getMillis();
    private long startTime;

    public GifTexture(ResourceLocation location) {
        super(location);
    }

    @Override
    public void load(ResourceManager manager) throws IOException {
        if (animation != null) animation.close();
        animation = null;
        resourceManager = manager;
        closed = false;
        var resource = manager.getResourceOrThrow(location);
        initialized = false;
        blur = false;
        clamp = false;
        try {
            var metadata = resource.metadata().getSection(TextureMetadataSection.SERIALIZER).orElse(null);
            if (metadata != null) {
                blur = metadata.isBlur();
                clamp = metadata.isClamp();
            }
        } catch (IOException | RuntimeException e) {
            ChatBox.LOGGER.warn("无法读取 GIF 纹理元数据：{}", location, e);
        }
        try (var input = resource.open()) {
            animation = GifDecoder.read(input, Util.backgroundExecutor(),
                    error -> ChatBox.LOGGER.warn("GIF 后续帧解码失败：{}", location, error));
        }
    }

    @Override
    public int getId() {
        if (animation == null && !closed && resourceManager != null) {
            try {
                // 空闲释放后首次再次使用时，在当前渲染线程恢复首帧。
                load(resourceManager);
            } catch (IOException | RuntimeException e) {
                ChatBox.LOGGER.warn("重新加载 GIF 纹理失败：{}", location, e);
                return MissingTextureAtlasSprite.getTexture().getId();
            }
        }
        // 首次加载失败时原版会缓存缺失纹理，但本次 getTexture 仍会返回刚创建的对象。
        if (animation == null) return MissingTextureAtlasSprite.getTexture().getId();
        lastUsed = Util.getMillis();
        if (id == NOT_ASSIGNED) initialized = false;
        int texture = super.getId();
        // setShaderTexture 和 bind 都通过 getId 取纹理。按需推进，暂停界面也能播放，
        // 同时避免每个游戏刻更新已不再绘制的 GIF。
        long now = Util.getMillis();
        if (!initialized) startTime = now;
        if (animation.advance(now - startTime) || !initialized) upload(texture);
        return texture;
    }

    private void upload(int texture) {
        int previous = GlStateManager._getInteger(GL_TEXTURE_BINDING_2D);
        int rowLength = GlStateManager._getInteger(GL_UNPACK_ROW_LENGTH);
        int skipPixels = GlStateManager._getInteger(GL_UNPACK_SKIP_PIXELS);
        int skipRows = GlStateManager._getInteger(GL_UNPACK_SKIP_ROWS);
        int alignment = GlStateManager._getInteger(GL_UNPACK_ALIGNMENT);
        try {
            if (!initialized) {
                TextureUtil.prepareImage(texture, animation.width(), animation.height());
                int filter = blur ? GL_LINEAR : GL_NEAREST;
                int wrap = clamp ? GL_CLAMP_TO_EDGE : GL_REPEAT;
                GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
                GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
                GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap);
                GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap);
                initialized = true;
            } else {
                GlStateManager._bindTexture(texture);
            }
            // 用 BGRA 反向打包直接读取 Java 的 0xAARRGGBB，避免逐像素交换红蓝通道。
            GlStateManager._pixelStore(GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL_UNPACK_ALIGNMENT, 4);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, animation.width(), animation.height(),
                    GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, animation.pixels());
        } finally {
            // getId 只应返回纹理编号，恢复调用方的像素布局和纹理绑定。
            GlStateManager._pixelStore(GL_UNPACK_ROW_LENGTH, rowLength);
            GlStateManager._pixelStore(GL_UNPACK_SKIP_PIXELS, skipPixels);
            GlStateManager._pixelStore(GL_UNPACK_SKIP_ROWS, skipRows);
            GlStateManager._pixelStore(GL_UNPACK_ALIGNMENT, alignment);
            GlStateManager._bindTexture(previous);
        }
    }

    @Override
    public void close() {
        closed = true;
        if (animation != null) animation.close();
        animation = null;
        resourceManager = null;
        releaseId();
    }

    @Override
    public void tick() {
        if (animation == null || Util.getMillis() - lastUsed < IDLE_RELEASE_MILLIS) return;
        animation.close();
        animation = null;
        initialized = false;
        releaseId();
        ChatBox.LOGGER.debug("释放空闲 GIF 纹理：{}", location);
    }
}
