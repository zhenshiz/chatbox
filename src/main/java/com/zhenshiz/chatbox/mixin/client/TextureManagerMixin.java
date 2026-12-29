package com.zhenshiz.chatbox.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zhenshiz.chatbox.client.texture.GifTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;

@Mixin(TextureManager.class)
public class TextureManagerMixin {
    @Shadow @Final private Map<ResourceLocation, AbstractTexture> byPath;

    // 只替换缓存未命中时创建的默认纹理，保留原版注册流程和其他模组主动注册的纹理。
    @WrapOperation(
            method = {
                    "getTexture(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/texture/AbstractTexture;",
                    "_bind"
            },
            at = @At(value = "NEW", target = "net/minecraft/client/renderer/texture/SimpleTexture"),
            require = 2
    )
    private SimpleTexture chatbox$createTexture(ResourceLocation path, Operation<SimpleTexture> original) {
        return path.getPath().endsWith(".gif") ? new GifTexture(path) : original.call(path);
    }
}
