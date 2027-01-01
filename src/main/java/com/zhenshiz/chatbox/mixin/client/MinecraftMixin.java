package com.zhenshiz.chatbox.mixin.client;

//? fabric {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
//?} else {
/*import com.zhenshiz.chatbox.client.ChatBoxClient;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
*///?}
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

    //? fabric {
    // Fabric 的 Use 回调在交互前触发，无法报告最终结果，也不覆盖空手点空气。
    @Inject(method = "startUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/InteractionHand;values()[Lnet/minecraft/world/InteractionHand;"))
    private void chatbox$beginUse(CallbackInfo ci) {
        ChatBoxRender.beginUse();
    }

    // interactAt、interact、useItemOn、useItem 返回 FAIL 后仍可能继续尝试。
    @WrapOperation(method = "startUseItem", require = 4, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/InteractionResult;consumesAction()Z"))
    private boolean chatbox$checkInteraction(InteractionResult result, Operation<Boolean> original) {
        if (result != InteractionResult.PASS) ChatBoxRender.cancelClick();
        return original.call(result);
    }
    //?} else {
    /*// Forge 的按键事件负责开始检查。只观察四次可能的交互结果，不改变原版行为。
    @ModifyVariable(method = "startUseItem", ordinal = 0, require = 4, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/InteractionResult;consumesAction()Z"))
    private InteractionResult chatbox$checkInteraction(InteractionResult result) {
        if (result != InteractionResult.PASS) ChatBoxRender.cancelClick();
        return result;
    }
    *///?}

    // 提前返回的使用不会通过检查，只有双手均未处理的点按才能确认。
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

    //? fabric {
    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;pop()V", shift = At.Shift.AFTER, ordinal = 4))
    private void renderFramePost(boolean renderLevel, CallbackInfo ci) {
        com.zhenshiz.chatbox.editor.EditorBridgeClient.renderFrame();
    }//?}

    //? forge {
    /*@Inject(method = "setScreen", at = @At(value = "HEAD"), cancellable = true)
    private void setScreen(Screen screen, CallbackInfo ci) {
        if (screen == null) return;
        // 懒得添加依赖，用这种方式阻止吧
        if (screen.getClass().getName().equals("org.confluence.terraentity.client.gui.container.DialogScreen")
                || screen.getClass().getName().equals("org.confluence.terraentity.client.gui.container.AnglerDialogScreen")) {
            if (ChatBoxClient.conf.isStopTerraDialog) ci.cancel();
        }
    }
    *///?}
}
