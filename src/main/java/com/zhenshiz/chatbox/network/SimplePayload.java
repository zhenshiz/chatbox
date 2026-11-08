package com.zhenshiz.chatbox.network;

import com.zhenshiz.chatbox.ChatBox;
import com.zhenshiz.chatbox.component.data.ComponentEvent;
import com.zhenshiz.chatbox.data.ChatBoxDialogues;
import com.zhenshiz.chatbox.data.ChatBoxDialoguesLoader;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxCommandUtil;
import com.zhenshiz.chatbox.utils.chatbox.ChatBoxUtil;
import com.zhenshiz.chatbox.utils.common.StrUtil;
import com.zhenshiz.chatbox.utils.mvel.MVELUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
//? >= 1.21 {
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;
//?}

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static com.zhenshiz.chatbox.utils.chatbox.ChatBoxCommandUtil.*;

//? >= 1.21 {
public record SimplePayload(String name, String value) implements CustomPacketPayload {
    public static final Type<SimplePayload> TYPE = new Type<>(ChatBox.id("simple_payload"));
    public static final StreamCodec<FriendlyByteBuf, SimplePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, SimplePayload::name,
            ByteBufCodecs.STRING_UTF8, SimplePayload::value,
            SimplePayload::new
    );

    public static void execute(SimplePayload payload, ClientPlayNetworking.Context context) {
        if (handlersS2C.containsKey(payload.name)) {
            // 正常的服务端对话优先于临时编辑器会话。
            com.zhenshiz.chatbox.editor.EditorPreview.stop();
            handlersS2C.get(payload.name).accept(payload.value);
        }
    }

    public static void execute(SimplePayload payload, ServerPlayNetworking.Context context) {
        if (!com.zhenshiz.chatbox.editor.EditorDebugServer.permitsAction(context.player())) return;
        if (handlersC2S.containsKey(payload.name))
            handlersC2S.get(payload.name).accept(context.player(), payload.value);
    }

    @Override
    public @NotNull CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }//?} else {
/*public record SimplePayload(String name, String value) implements CustomPacket {
    public ResourceLocation id() {return ID;}
    public static final ResourceLocation ID = ChatBox.id("simple_payload");

    public void write(FriendlyByteBuf buf) {encode(this, buf);}

    public static void encode(SimplePayload packet, FriendlyByteBuf buf) {
        buf.writeUtf(packet.name);
        buf.writeUtf(packet.value);
    }

    public static SimplePayload decode(FriendlyByteBuf buf) {
        return new SimplePayload(buf.readUtf(), buf.readUtf());
    }

    public static void handleOnClient(SimplePayload packet) {
        ChatBox.PLATFORM.runOnClient(() -> {
            if (handlersS2C.containsKey(packet.name)) {
                // 正常的服务端对话优先于临时编辑器会话。
                com.zhenshiz.chatbox.editor.EditorPreview.stop();
                handlersS2C.get(packet.name).accept(packet.value);
            }
        });
    }

    public static void handleOnServer(ServerPlayer player, SimplePayload packet) {
        if (!com.zhenshiz.chatbox.editor.EditorDebugServer.permitsAction(player)) return;
        if (handlersC2S.containsKey(packet.name))
            player.server.execute(() -> handlersC2S.get(packet.name).accept(player, packet.value));
    }*///?}

    private static final Map<String, Consumer<String>> handlersS2C = new HashMap<>();

    public static void addHandlerS2C(String name, Consumer<String> handler) {
        if (!handlersS2C.containsKey(name)) forceAddHandlerS2C(name, handler);
    }

    public static void forceAddHandlerS2C(String name, Consumer<String> handler) {
        handlersS2C.put(name, handler);
    }

    private static final Map<String, BiConsumer<ServerPlayer, String>> handlersC2S = new HashMap<>();

    public static void addHandlerC2S(String name, BiConsumer<ServerPlayer, String> handler) {
        if (!handlersC2S.containsKey(name)) forceAddHandlerC2S(name, handler);
    }

    public static void forceAddHandlerC2S(String name, BiConsumer<ServerPlayer, String> handler) {
        handlersC2S.put(name, handler);
    }

    public static final String REQUEST_SYNC         = "request_sync";
    public static final String SKIP_CHAT_C2S        = "skip_chat_c2s";
    public static final String TEST_CONDITION       = "test_condition";

    public static final String SKIP_CHAT_S2C        = "skip_chat_s2c";
    public static final String OPEN_DIALOG          = "open_dialog";
    public static final String SET_THEME            = "set_theme";
    public static final String NEXT_DIALOGUE        = "next_dialogue";
    public static final String AUTO_PLAY            = "auto_play";
    public static final String SET_IS_SCREEN        = "set_is_screen";
    public static final String SET_BLOCK_INPUT      = "set_block_input";
    public static final String SET_DIALOG_BOX       = "set_dialog_box";
    public static final String ADD_CHAT_OPTION      = "add_chat_option";
    public static final String SET_CHAT_OPTION      = "set_chat_option";
    public static final String CLEAR_CHAT_OPTION    = "clear_chat_option";
    public static final String MVEL_TEST            = "mvel_test";
    public static final String PLAY_VIDEO           = "play_video";

    static {
        addSimpleHandlerC2S(REQUEST_SYNC, (player, s) -> serverSyncEntityData(player));
        addSimpleHandlerC2S(SKIP_CHAT_C2S, (player, s) -> {
            String[] parsed = StrUtil.parse(s);
            if (parsed.length != 3) return;
            onPlayerSkipChat(player, ChatBox.parseId(parsed[0]), parsed[1], Integer.parseInt(parsed[2]));
        });
        addSimpleHandlerC2S(TEST_CONDITION, (player, s) -> {
            String[] parsed = StrUtil.parse(s);
            if (parsed.length == 1) {
                if (shouldExecute(player, parsed[0])) MVELUtil.eval(player, parsed[0], null);
                return;
            }
            if (parsed.length != 3) return;
            String condition = parsed[0];
            if (!shouldExecute(player, condition)) return;
            if (condition.startsWith("execute") && ComponentEvent.executeCommand(player.server, player, condition) == 1 ||
                    condition.startsWith("server:") && MVELUtil.eval(player, condition, null) instanceof Boolean b && b)
                simplePayloadS2C(player, TEST_CONDITION, parsed[1], parsed[2]);
        });

        addSimpleHandlerS2C(SKIP_CHAT_S2C, s -> {
            String[] parsed = StrUtil.parse(s);
            if (parsed.length != 3) return;
            clientSkipDialogues(ChatBox.parseId(parsed[0]), parsed[1], Integer.parseInt(parsed[2]));
        });
        addSimpleHandlerS2C(OPEN_DIALOG, s -> clientOpenChatBox());
        addSimpleHandlerS2C(SET_THEME, ChatBoxCommandUtil::clientToggleTheme);
        addSimpleHandlerS2C(NEXT_DIALOGUE, ChatBoxCommandUtil::clientNextDialogue);
        addSimpleHandlerS2C(AUTO_PLAY, s -> clientAutoPlay(Boolean.parseBoolean(s)));
        addSimpleHandlerS2C(SET_IS_SCREEN, s -> clientSetIsScreen(Boolean.parseBoolean(s)));
        addSimpleHandlerS2C(SET_BLOCK_INPUT, ChatBoxCommandUtil::setBlockInput);
        addSimpleHandlerS2C(SET_DIALOG_BOX, s -> {
            String[] parts = StrUtil.parse(s);
            if (parts.length != 2) return;
            clientSetDialogBox(parts[0], parts[1]);
        });
        addSimpleHandlerS2C(ADD_CHAT_OPTION, s -> {
            String[] parts = StrUtil.parse(s);
            if (parts.length != 5) return;
            clientAddChatOption(parts[0], parts[1], parts[2], parts[3], parts[4]);
        });
        addSimpleHandlerS2C(SET_CHAT_OPTION, s -> {
            String[] parts = StrUtil.parse(s);
            if (parts.length != 5) return;
            Boolean isLock = parts[3].equals("null") ? null : Boolean.parseBoolean(parts[3]);
            Boolean hidden = parts[4].equals("null") ? null : Boolean.parseBoolean(parts[4]);
            clientSetChatOption(Integer.parseInt(parts[0]), parts[1], parts[2], isLock, hidden);
        });
        addSimpleHandlerS2C(CLEAR_CHAT_OPTION, s -> clientClearChatOption());
        addSimpleHandlerS2C(MVEL_TEST, s -> MVELUtil.commandTest(ChatBoxUtil.getPlayer(), s));
        addSimpleHandlerS2C(TEST_CONDITION, s -> ChatBoxUtil.chatBoxScreen.executeEvent(s));
        // 写成方法引用会导致ChatBoxUtil类在服务端被加载，导致服务端报错，因此这里必须使用lambda表达式
        addHandlerS2C(PLAY_VIDEO, s -> ChatBoxUtil.playVideo(s));
    }

    private static void onPlayerSkipChat(ServerPlayer player, ResourceLocation rl, String group, int index) {
        if (index != -1) {
            playerDialogue.put(player.getUUID(), new DialogData(rl, group, index));
            var model = com.zhenshiz.chatbox.editor.EditorDebugServer.dialogue(player, rl);
            var frames = model == null ? null : model.dialogues.get(group);
            if (frames == null || index < 0 || index >= frames.size()) return;
            var dialog = frames.get(index);
            if (dialog.command != null) ComponentEvent.executeCommands(player, dialog.command);

            var options = dialog.options;
            if (options != null) for (var option : options) {
                String parsedText = null; String parsedTip = null;
                var text = ChatBoxDialogues.getString(option.text);
                if (text != null && !text.isEmpty()) {
                    parsedText = parsePlaceholders(player, text);
                    if (parsedText.equals(text)) parsedText = null;
                }
                var tip = option.tooltip;
                if (tip != null && !tip.isEmpty()) {
                    parsedTip = parsePlaceholders(player, tip);
                    if (parsedTip.equals(tip)) parsedTip = null;
                }
                if (parsedText != null || parsedTip != null)
                    serverSetChatOption(player, options.indexOf(option), parsedText, parsedTip, null, null);
            }

            var dialogBox = dialog.dialogBox;
            String parsedName = null; String parsedText = null;
            var name = ChatBoxDialogues.getString(dialogBox.name); var text = ChatBoxDialogues.getString(dialogBox.text);
            if (!name.isEmpty()) {
                parsedName = parsePlaceholders(player, name);
                if (parsedName.equals(name)) parsedName = null;
            }
            if (!text.isEmpty()) {
                parsedText = parsePlaceholders(player, text);
                if (parsedText.equals(text)) parsedText = null;
            }
            if (parsedName != null || parsedText != null) serverSetDialogBox(player, parsedName, parsedText);
        } else playerDialogue.remove(player.getUUID());
        ChatBox.PLATFORM.postSkipChatEvent(player, rl, group, index, serverGetChatTargets(player));
    }

    public record DialogData(ResourceLocation id, String group, int index) {}
    public static final Map<UUID, DialogData> playerDialogue = new HashMap<>();

    public static boolean shouldExecute(Player player, String value) {
        if (!playerDialogue.containsKey(player.getUUID())) return false;
        var id = playerDialogue.get(player.getUUID()).id;
        return ChatBoxDialoguesLoader.dialoguesMap.getOrDefault(id, "")
                .contains(value.replace("\"", "\\\"")); // json 文本是包含转义符本身的
    }
}
