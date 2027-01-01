package com.zhenshiz.chatbox.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.zhenshiz.chatbox.ChatBox;
import com.zhenshiz.chatbox.component.ChatOption;
import com.zhenshiz.chatbox.network.SimplePayload;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zhenshiz.chatbox.utils.chatbox.RenderUtil;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import static com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil.chatBoxScreen;

@EventBusSubscriber(modid = ChatBox.MOD_ID, value = Dist.CLIENT)
public class ChatBoxRender {
    //上次同步对话目标实体时间
    public static long lastSyncTime = 0;
    //是否渲染对话框渲染层
    public static boolean shouldRender = false;
    //当前选择的选项序号
    public static int selectIndex = 0;
    private final static Minecraft minecraft = Minecraft.getInstance();
    private static final RenderLayerInput<ClickTarget> input = new RenderLayerInput<>();

    private record ClickTarget(boolean allOver, ChatOption option) {}
    //释放chatbox用到的大尺寸纹理的计时器
    public static int tickReleaseLargeTexture = -1;

    @SubscribeEvent
    public static void ChatBoxRenderEvent(RenderGuiEvent.Pre event) {
        if (isRenderChatBox()) {
            GuiGraphics guiGraphics = event.getGuiGraphics();
            float partialTick = event.getPartialTick().getGameTimeDeltaTicks();
            chatBoxScreen.renderInner(guiGraphics, 0, 0, partialTick, false);
        }
    }

    @SubscribeEvent
    public static void ChatBoxRenderTick(ClientTickEvent.Post event) {
        // 客户端每5 tick请求同步对话目标实体
        if (!com.zhenshiz.chatbox.editor.EditorPreview.isActive() && minecraft.level != null && ChatBoxUtil.open && minecraft.level.getGameTime() - lastSyncTime >= 5) {
            SimplePayload.simplePayloadC2S(SimplePayload.REQUEST_SYNC);
        }
        if (acceptsInput()) confirmClick();
        else input.reset();
        if (isRenderChatBox()) chatBoxScreen.tick();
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

    @SubscribeEvent
    public static void ChatBoxRenderKeyInput(InputEvent.Key event) {
        if (!acceptsInput() || !chatBoxScreen.keyPromptRender.visible) return;
        int key = event.getKey();
        boolean control = Minecraft.ON_OSX
                ? key == GLFW.GLFW_KEY_LEFT_SUPER || key == GLFW.GLFW_KEY_RIGHT_SUPER
                : key == GLFW.GLFW_KEY_LEFT_CONTROL || key == GLFW.GLFW_KEY_RIGHT_CONTROL;
        input.key(key, event.getAction(), control && canFastForward(), Util.getMillis(), ChatBoxRender::keyDown);
        if (event.getAction() == GLFW.GLFW_PRESS && key == GLFW.GLFW_KEY_F6) {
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

    @SubscribeEvent
    public static void ChatBoxRenderMouseInput(InputEvent.MouseButton.Post event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_RIGHT || !acceptsInput()) return;
        if (event.getAction() == GLFW.GLFW_PRESS && minecraft.options.keyUse.matchesMouse(event.getButton())) {
            input.press(clickTarget(), Util.getMillis());
        } else if (event.getAction() == GLFW.GLFW_RELEASE) {
            input.release(Util.getMillis());
        }
    }

    /** 按可见顺序选择，确保高亮、滚轮和右键确认指向同一个选项。 */
    public static @Nullable ChatOption selectOption(int index) {
        var options = chatBoxScreen.chatOptions;
        int count = chatBoxScreen.getRenderOptionCount();
        selectIndex = count == 0 ? 0 : Math.floorMod(index, count);
        ChatOption selected = null;
        for (ChatOption option : options) {
            boolean active = option.renderIndex == selectIndex;
            option.setIsSelect(active);
            if (active) selected = option;
        }
        return selected;
    }

    private static ClickTarget clickTarget() {
        boolean allOver = chatBoxScreen.dialogBox.isAllOver;
        if (allOver && chatBoxScreen.getRenderOptionCount() > 0) {
            ChatOption option = selectOption(selectIndex);
            return option == null ? null : new ClickTarget(true, option);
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

    // 部分 NeoForge 交互事件被取消时仍会返回 PASS。
    private static <E extends PlayerInteractEvent & ICancellableEvent> void checkCanceled(E event) {
        if (event.isCanceled() && event.getEntity() == minecraft.player) input.cancelClick();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onBlockUse(PlayerInteractEvent.RightClickBlock event) { checkCanceled(event); }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onItemUse(PlayerInteractEvent.RightClickItem event) { checkCanceled(event); }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onEntityUse(PlayerInteractEvent.EntityInteract event) { checkCanceled(event); }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onEntityUseAt(PlayerInteractEvent.EntityInteractSpecific event) { checkCanceled(event); }

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        input.reset();
    }

    @SubscribeEvent
    public static void ChatBoxRenderKeyInput(InputEvent.MouseScrollingEvent event) {
        if (!acceptsInput()) return;
        int direction = (int) Math.signum(event.getScrollDeltaY());
        if (selectOption(selectIndex - direction) != null) {
            event.setCanceled(true);
        }
    }

    public static boolean isRenderChatBox() {return !ChatBoxUtil.isScreen && shouldRender;}
}
