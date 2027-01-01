package com.zhenshiz.chatbox.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.zhenshiz.chatbox.client.ChatBoxRender;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftMixin {

    @Inject(method = "setWindowActive", at = @At("HEAD"))
    private void chatbox$onFocus(boolean focused, CallbackInfo ci) {
        if (!focused) ChatBoxRender.resetInput();
    }

    // 进入双手循环才算实际尝试使用，挖掘中、双手忙碌等情况不会进入。
    @Inject(method = "startUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/InteractionHand;values()[Lnet/minecraft/world/InteractionHand;"))
    private void chatbox$beginUse(CallbackInfo ci) {
        ChatBoxRender.beginUse();
    }

    // 观察 interactAt、interact、useItemOn、useItem 各自的结果。FAIL 也可能继续尝试下一步。
    @WrapOperation(method = "startUseItem", require = 4, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/InteractionResult;consumesAction()Z"))
    private boolean chatbox$checkInteraction(InteractionResult result, Operation<Boolean> original) {
        if (result != InteractionResult.PASS) ChatBoxRender.cancelClick();
        return original.call(result);
    }

    // 只接受完整走完双手循环的尝试，包括空手点击空气。取消事件和交互成功都会提前返回。
    @Inject(method = "startUseItem", at = @At("TAIL"))
    private void chatbox$finishUse(CallbackInfo ci) {
        ChatBoxRender.finishUse();
    }

    @Inject(method = "pauseGame", at = @At(value = "HEAD"), cancellable = true)
    private void pauseGame(CallbackInfo ci) {
        if (ChatBoxRender.isRenderChatBox() && ChatBoxUtil.chatBoxScreen.isEsc) {
            ChatBoxUtil.closeDialogBox();
            ci.cancel();
        }
    }
}
