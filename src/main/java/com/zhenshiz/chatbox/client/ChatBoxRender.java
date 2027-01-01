package com.zhenshiz.chatbox.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.zhenshiz.chatbox.ChatBox;
import com.zhenshiz.chatbox.component.ChatOption;
import com.zhenshiz.chatbox.network.SimplePayload;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxCommandUtil;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zhenshiz.chatbox.utils.chatbox.RenderUtil;
import net.minecraft.Util;
//? >= 1.21
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import static com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil.chatBoxScreen;
import static com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil.minecraft;

@SuppressWarnings("unused")
public class ChatBoxRender {
    //上次同步对话目标实体时间
    public static long lastSyncTime = 0;
    //是否渲染对话框渲染层
    public static boolean shouldRender = false;
    //当前选择的选项序号
    public static int selectIndex = 0;
    //释放chatbox用到的大尺寸纹理的计时器
    private static int tickReleaseLargeTexture = -1;
    private static final RenderLayerInput<ClickTarget> input = new RenderLayerInput<>();

    private record ClickTarget(boolean allOver, @Nullable ChatOption option) {}

    //? >= 1.21 {
    public static void onHudRender(GuiGraphics guiGraphics, DeltaTracker deltaTracker) {
        float partialTick = deltaTracker.getGameTimeDeltaTicks();
        //?} else {
    /*public static void onHudRender(GuiGraphics guiGraphics, float partialTick) {
        *///?}
        if (isRenderChatBox()) {
            chatBoxScreen.renderInner(guiGraphics, 0, 0, partialTick, false);
        }
    }

    public static void onEndTick(Minecraft minecraft) {
        // 客户端每5 tick请求同步对话目标实体
        if (!com.zhenshiz.chatbox.editor.EditorPreview.isActive() && minecraft.level != null && ChatBoxUtil.open && minecraft.level.getGameTime() - lastSyncTime >= 5) {
            ChatBoxCommandUtil.simplePayloadC2S(SimplePayload.REQUEST_SYNC);
        }
        if (acceptsInput()) confirmClick();
        else input.reset();
        if (isRenderChatBox()) {
            chatBoxScreen.tick();
            if (minecraft.player == null) ChatBoxUtil.closeDialogBox();
        }
        if (ChatBoxUtil.open) tickReleaseLargeTexture = 0;
        else if (tickReleaseLargeTexture > -1 && ++tickReleaseLargeTexture >= 20 * 10) {
            tickReleaseLargeTexture = -1;
            for (var id : RenderUtil.largeSizeTextures) {
                ChatBox.LOGGER.debug("Releasing large texture: {}", id);
                minecraft.getTextureManager().release(id);
            }
            RenderUtil.largeSizeTextures.clear();
        }
    }

    public static void onKey(int key, int scancode, int action, int modifiers) {
        if (!acceptsInput() || !chatBoxScreen.keyPromptRender.visible) return;
        boolean control = Minecraft.ON_OSX
                ? key == GLFW.GLFW_KEY_LEFT_SUPER || key == GLFW.GLFW_KEY_RIGHT_SUPER
                : key == GLFW.GLFW_KEY_LEFT_CONTROL || key == GLFW.GLFW_KEY_RIGHT_CONTROL;
        input.key(key, action, control && canFastForward(), Util.getMillis(), ChatBoxRender::keyDown);
        if (action == GLFW.GLFW_PRESS && key == GLFW.GLFW_KEY_F6) {
            chatBoxScreen.autoPlay = !chatBoxScreen.autoPlay;
        }
    }

    private static boolean keyDown(int key) {
        return InputConstants.isKeyDown(minecraft.getWindow().getWindow(), key);
    }

    private static boolean acceptsInput() {
        return isRenderChatBox() && minecraft.player != null && minecraft.screen == null
                && minecraft.getOverlay() == null && minecraft.isWindowActive() && !chatBoxScreen.blockInput;
    }

    private static boolean canFastForward() {
        return chatBoxScreen.fastForwardButton() != null && chatBoxScreen.shouldGotoNext();
    }

    public static boolean shouldFastForward() {
        if (!input.holdingControl()) return false;
        if (!acceptsInput() || !chatBoxScreen.keyPromptRender.visible || !canFastForward()) {
            input.stopFastForward();
            return false;
        }
        return input.fastForward(Util.getMillis(), ChatBoxRender::keyDown);
    }

    public static void mousePost(int button, int action, int modifiers) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_RIGHT || !acceptsInput()) return;
        if (action == GLFW.GLFW_PRESS && minecraft.options.keyUse.matchesMouse(button)) {
            input.press(clickTarget(), Util.getMillis());
        } else if (action == GLFW.GLFW_RELEASE) {
            input.release(Util.getMillis());
        }
    }

    /** 按当前可见顺序选择，不能依赖上一帧的 renderIndex。 */
    public static @Nullable ChatOption selectOption(int index) {
        int count = chatBoxScreen.getRenderOptionCount();
        selectIndex = count == 0 ? 0 : Math.floorMod(index, count);
        ChatOption selected = null;
        for (ChatOption option : chatBoxScreen.chatOptions) {
            boolean active = option.renderIndex == selectIndex;
            option.setIsSelect(active);
            if (active) selected = option;
        }
        return selected;
    }

    private static @Nullable ClickTarget clickTarget() {
        boolean allOver = chatBoxScreen.dialogBox.isAllOver;
        if (allOver) {
            ChatOption option = selectOption(selectIndex);
            if (option != null) return new ClickTarget(true, option);
        }
        return chatBoxScreen.keyPromptRender.visible ? new ClickTarget(allOver, null) : null;
    }

    private static void confirmClick() {
        ClickTarget target = input.pollClick(Util.getMillis());
        // 打字结束、选项出现或换选项后，都需要重新点按。
        if (target == null || !target.equals(clickTarget())) return;
        if (target.option == null) chatBoxScreen.dialogBoxClick();
        else if (target.option.click() && isRenderChatBox()) selectOption(0);
    }

    public static void beginUse() { input.beginUse(); }
    public static void finishUse() { input.finishUse(); }
    public static void cancelClick() { input.cancelClick(); }
    public static void resetInput() { input.reset(); }

    public static boolean onMouseScroll(double scrollDeltaX, double scrollDeltaY, boolean leftDown, boolean middleDown, boolean rightDown, double mouseX, double mouseY) {
        if (!acceptsInput() || scrollDeltaY == 0) return false;
        return selectOption(selectIndex - (int) Math.signum(scrollDeltaY)) != null;
    }

    public static boolean isRenderChatBox() {return !ChatBoxUtil.isScreen && shouldRender;}
}
