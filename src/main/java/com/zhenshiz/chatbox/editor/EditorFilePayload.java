package com.zhenshiz.chatbox.editor;

import com.zhenshiz.chatbox.ChatBox;
import net.minecraft.network.FriendlyByteBuf;
//? < 1.21 {
/*import com.zhenshiz.chatbox.network.CustomPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
*///?} else {
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;
//?}

/**
 * 通过玩家游戏连接传输编辑器文件请求或响应的一个受限分片。
 * @param requestId 客户端生成的请求 UUID
 * @param index 从 0 开始的分片索引
 * @param total 分片总数
 * @param json JSON 分片，最多 8000 个 UTF-16 代码单元
 */
//? >= 1.21 {
public record EditorFilePayload(String requestId, int index, int total, String json) implements CustomPacketPayload {
    public static final Type<EditorFilePayload> TYPE = new Type<>(ChatBox.id("editor_files"));
    public static final StreamCodec<FriendlyByteBuf, EditorFilePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), EditorFilePayload::requestId,
            ByteBufCodecs.VAR_INT, EditorFilePayload::index,
            ByteBufCodecs.VAR_INT, EditorFilePayload::total,
            ByteBufCodecs.stringUtf8(EditorFileChunks.CHUNK_SIZE * 3), EditorFilePayload::json,
            EditorFilePayload::new);

    public static void execute(EditorFilePayload payload, ClientPlayNetworking.Context context) {
        EditorFileClient.receive(payload);
    }

    public static void execute(EditorFilePayload payload, ServerPlayNetworking.Context context) {
        EditorFileServer.receive(context.player(), payload);
    }

    @Override public @NotNull Type<? extends CustomPacketPayload> type() { return TYPE; }
//?} else {
/*public record EditorFilePayload(String requestId, int index, int total, String json) implements CustomPacket {
    public ResourceLocation id() {return ID;}
    public static final ResourceLocation ID = ChatBox.id("editor_files");

    public void write(FriendlyByteBuf buf) {encode(this, buf);}

    public static void encode(EditorFilePayload packet, FriendlyByteBuf buf) {
        buf.writeUtf(packet.requestId, 64);
        buf.writeVarInt(packet.index);
        buf.writeVarInt(packet.total);
        buf.writeUtf(packet.json, EditorFileChunks.CHUNK_SIZE * 3);
    }

    public static EditorFilePayload decode(FriendlyByteBuf buf) {
        return new EditorFilePayload(buf.readUtf(64), buf.readVarInt(), buf.readVarInt(),
                buf.readUtf(EditorFileChunks.CHUNK_SIZE * 3));
    }

    public static void handleOnClient(EditorFilePayload packet) {
        EditorFileClient.receive(packet);
    }

    public static void handleOnServer(ServerPlayer player, EditorFilePayload packet) {
        EditorFileServer.receive(player, packet);
    }*///?}
}
