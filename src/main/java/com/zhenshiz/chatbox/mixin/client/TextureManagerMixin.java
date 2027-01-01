package com.zhenshiz.chatbox.mixin.client;

//? fabric {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.texture.SimpleTexture;
//?}
//? forge {
/*import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
*///?}
import com.zhenshiz.chatbox.client.texture.GifTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TextureManager.class)
public class TextureManagerMixin {
    //? fabric {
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
    //?}
    //? forge {
    /*@Inject(method = "getTexture(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/texture/AbstractTexture;",
            at = @At("HEAD"))
    private void chatbox$beforeGetTexture(ResourceLocation path, CallbackInfoReturnable<AbstractTexture> cir) {
        chatbox$registerGif(path);
    }

    @Inject(method = "_bind", at = @At("HEAD"))
    private void chatbox$beforeBind(ResourceLocation path, CallbackInfo ci) {
        chatbox$registerGif(path);
    }

    @Unique
    private void chatbox$registerGif(ResourceLocation path) {
        if (!path.getPath().endsWith(".gif")) return;
        // 双参数重载只查询缓存。提前注册后，原版会直接取用已注册的纹理。
        TextureManager manager = (TextureManager) (Object) this;
        if (manager.getTexture(path, null) == null) manager.register(path, new GifTexture(path));
    }
    *///?}
}
