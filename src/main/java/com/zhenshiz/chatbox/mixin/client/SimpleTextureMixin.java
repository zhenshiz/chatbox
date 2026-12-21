package com.zhenshiz.chatbox.mixin.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.zhenshiz.chatbox.utils.chatbox.RenderUtil;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SimpleTexture.class)
public class SimpleTextureMixin {

    @Shadow @Final protected ResourceLocation location;

    @Inject(method = "doLoad", at = @At(value = "HEAD"))
    private void doLoad(NativeImage image, boolean blur, boolean clamp, CallbackInfo ci) {
        if (image.getWidth() < 512 || image.getHeight() < 512) RenderUtil.largeSizeTextures.remove(location);
    }
}
