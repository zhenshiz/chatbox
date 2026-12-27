package com.zhenshiz.chatbox.client;

import com.zhenshiz.chatbox.ChatBox;
import com.zhenshiz.chatbox.component.ChatOption;
import com.zhenshiz.chatbox.network.SimplePayload;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxCommandUtil;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zhenshiz.chatbox.utils.chatbox.RenderUtil;
//? >= 1.21
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import static com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil.chatBoxScreen;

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
        // System.out.println("key: " + key + " scancode: " + scancode + " action: " + action + " mod: " + modifiers);
        if (isRenderChatBox() && chatBoxScreen.keyPromptRender.visible && !chatBoxScreen.blockInput) {
            if (action == 1 && key == GLFW.GLFW_KEY_F6) {
                //自动播放
                chatBoxScreen.autoPlay = !chatBoxScreen.autoPlay;
            }
        }
    }

    public static void mousePost(int button, int action, int modifiers) {
        if (isRenderChatBox() && !chatBoxScreen.blockInput) {
            if (action == 1 && button == 1) {
                if (chatBoxScreen.getRenderOptionCount() > 0 && chatBoxScreen.dialogBox.isAllOver) {
                    for (ChatOption option : chatBoxScreen.chatOptions) {
                        if (option.renderIndex == selectIndex && option.click()) {
                            selectIndex = 0;
                            return;
                        }
                    }
                }
                if (chatBoxScreen.keyPromptRender.visible) chatBoxScreen.dialogBoxClick();
            }
        }
    }

    public static boolean onMouseScroll(double scrollDeltaX, double scrollDeltaY, boolean leftDown, boolean middleDown, boolean rightDown, double mouseX, double mouseY) {
        if (chatBoxScreen.blockInput) return false;
        int optionCount = chatBoxScreen.getRenderOptionCount();
        if (isRenderChatBox() && optionCount > 0) {
            if (scrollDeltaY > 0) { //向上
                selectIndex = (selectIndex - 1 + optionCount) % optionCount;
            } else if (scrollDeltaY < 0) { //向下
                selectIndex = (selectIndex + 1) % optionCount;
            }
            for (var option : chatBoxScreen.chatOptions) {
                option.setIsSelect(selectIndex == option.renderIndex);
            }
            return true;
        }
        return false;
    }

    public static boolean isRenderChatBox() {return !ChatBoxUtil.isScreen && shouldRender;}
}
