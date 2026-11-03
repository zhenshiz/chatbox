package com.zhenshiz.chatbox.client;

//? fabric {
import com.zhenshiz.chatbox.Config;
import com.zhenshiz.chatbox.editor.EditorBridgeClient;
import com.zhenshiz.chatbox.editor.EditorFilePayload;
import com.zhenshiz.chatbox.event.fabric.InputEvent;
import com.zhenshiz.chatbox.network.SimplePayload;
import com.zhenshiz.chatbox.network.s2c.ChatBoxPayload;
import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.serializer.Toml4jConfigSerializer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

public class ChatBoxClient implements ClientModInitializer {
    public static Config conf;

    @Override
    public void onInitializeClient() {
        AutoConfig.register(Config.class, Toml4jConfigSerializer::new);
        conf = AutoConfig.getConfigHolder(Config.class).getConfig();
        registerReceiver();
        registerRenderEvents();
        registerEditorEvents();
    }

    private static void registerReceiver() {
        //? >= 1.21 {
        ClientPlayNetworking.registerGlobalReceiver(ChatBoxPayload.ChatBoxDataToClient.TYPE, ChatBoxPayload.ChatBoxDataToClient::execute);
        ClientPlayNetworking.registerGlobalReceiver(ChatBoxPayload.SyncEntityData.TYPE, ChatBoxPayload.SyncEntityData::execute);
        ClientPlayNetworking.registerGlobalReceiver(SimplePayload.TYPE, SimplePayload::execute);
        ClientPlayNetworking.registerGlobalReceiver(EditorFilePayload.TYPE, EditorFilePayload::execute);
        //?} else {
        /*ClientPlayNetworking.registerGlobalReceiver(ChatBoxPayload.ChatBoxDataToClient.ID, (client, h, buf, r) -> ChatBoxPayload.ChatBoxDataToClient.handleOnClient(ChatBoxPayload.ChatBoxDataToClient.decode(buf)));
        ClientPlayNetworking.registerGlobalReceiver(ChatBoxPayload.SyncEntityData.ID, (client, h, buf, r) -> ChatBoxPayload.SyncEntityData.handleOnClient(ChatBoxPayload.SyncEntityData.decode(buf)));
        ClientPlayNetworking.registerGlobalReceiver(SimplePayload.ID, (client, h, buf, r) -> SimplePayload.handleOnClient(SimplePayload.decode(buf)));
        ClientPlayNetworking.registerGlobalReceiver(EditorFilePayload.ID, (client, h, buf, r) -> EditorFilePayload.handleOnClient(EditorFilePayload.decode(buf)));
        *///?}
    }

    private void registerRenderEvents() {
        HudRenderCallback.EVENT.register(ChatBoxRender::onHudRender);
        ClientTickEvents.END_CLIENT_TICK.register(ChatBoxRender::onEndTick);
        InputEvent.KEY.register(ChatBoxRender::onKey);
        InputEvent.MouseButton.POST.register(ChatBoxRender::mousePost);
        InputEvent.MOUSE_SCROLLING.register(ChatBoxRender::onMouseScroll);
    }

    private void registerEditorEvents() {
        CommandRegistrationCallback.EVENT.register(((dispatcher, access, e) -> EditorBridgeClient.commands(dispatcher)));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> EditorBridgeClient.tick());
        ClientPlayConnectionEvents.DISCONNECT.register(((handler, client) -> EditorBridgeClient.logout()));
    }
//?}
//? forge {
/*import com.zhenshiz.chatbox.ChatBox;
import com.zhenshiz.chatbox.Config;
import com.zhenshiz.chatbox.editor.EditorBridgeClient;
import com.zhenshiz.chatbox.editor.EditorPreviewPack;
import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.serializer.Toml4jConfigSerializer;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ChatBox.MOD_ID, value = Dist.CLIENT)
public class ChatBoxClient {
    public static Config conf;

    public static void init() {
        AutoConfig.register(Config.class, Toml4jConfigSerializer::new);
        conf = AutoConfig.getConfigHolder(Config.class).getConfig();
    }

    @SubscribeEvent
    public static void ChatBoxRenderEvent(RenderGuiEvent.Pre event) {
        ChatBoxRender.onHudRender(event.getGuiGraphics(), event.getPartialTick());
    }

    @SubscribeEvent
    public static void ChatBoxRenderTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            ChatBoxRender.onEndTick(Minecraft.getInstance());
            EditorBridgeClient.tick();
        }
    }

    @SubscribeEvent
    public static void keyInput(InputEvent.Key event) {
        ChatBoxRender.onKey(event.getKey(), event.getScanCode(), event.getAction(), event.getModifiers());
    }

    @SubscribeEvent
    public static void mouseButton(InputEvent.MouseButton.Post event) {
        ChatBoxRender.mousePost(event.getButton(), event.getAction(), event.getModifiers());
    }

    @SubscribeEvent
    public static void mouseScroll(InputEvent.MouseScrollingEvent event) {
        if (ChatBoxRender.onMouseScroll(0, event.getScrollDelta(), event.isLeftDown(), event.isMiddleDown(), event.isRightDown(), event.getMouseX(), event.getMouseY())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent event) {
        EditorBridgeClient.commands(event.getDispatcher());
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        EditorBridgeClient.logout();
    }

    @SubscribeEvent
    public static void renderFrame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END) EditorBridgeClient.renderFrame();
    }

    @Mod.EventBusSubscriber(modid = ChatBox.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModEvent {
        @SubscribeEvent
        public static void addPack(AddPackFindersEvent event) {
            event.addRepositorySource(EditorPreviewPack::register);
        }
    }
*///?}
}
