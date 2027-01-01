package com.zhenshiz.chatbox.utils.chatbox;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.zhenshiz.chatbox.ChatBox;
import com.zhenshiz.chatbox.client.ChatBoxRender;
import com.zhenshiz.chatbox.client.screen.ChatBoxScreen;
import com.zhenshiz.chatbox.client.screen.HistoricalDialogueScreen;
import com.zhenshiz.chatbox.component.DialogBox;
import com.zhenshiz.chatbox.component.KeyPromptRender;
import com.zhenshiz.chatbox.component.Portrait;
import com.zhenshiz.chatbox.component.data.Keyframe;
import com.zhenshiz.chatbox.component.video.Video;
import com.zhenshiz.chatbox.data.ChatBoxDialogues;
import com.zhenshiz.chatbox.data.ChatBoxDialoguesLoader;
import com.zhenshiz.chatbox.data.ChatBoxTheme;
import com.zhenshiz.chatbox.editor.EditorPreview;
import com.zhenshiz.chatbox.event.neoforge.SkipChatEvent;
import com.zhenshiz.chatbox.mixin.EntityAccessor;
import com.zhenshiz.chatbox.network.SimplePayload;
import com.zhenshiz.chatbox.utils.common.CollUtil;
import com.zhenshiz.chatbox.utils.mvel.MVELUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChatBoxUtil {
    public static final Minecraft minecraft = Minecraft.getInstance();
    public static final Gson GSON = ChatBoxDialoguesLoader.GSON;
    //所有的对话框主题
    public static final Map<ResourceLocation, ChatBoxTheme> themeMap = new HashMap<>();
    //所有的对话信息
    public static final Map<ResourceLocation, ChatBoxDialogues> dialoguesMap = new HashMap<>();
    //所有的自定义动画，并不与某个主题绑定，而是全局通用
    public static final Map<String, List<Keyframe>> animationMap = new HashMap<>();
    //玩家的对话框主题
    public static ChatBoxTheme chatBoxTheme;
    //玩家的对话框信息
    public static ChatBoxScreen chatBoxScreen = new ChatBoxScreen();
    //玩家的历史对话记录
    public static HistoricalDialogueScreen historicalDialogue = new HistoricalDialogueScreen();
    //当前使用的对话框主题
    public static String themeResourceLocation = null;
    //文本路径
    public static ResourceLocation dialoguesResourceLocation;
    //文本分组
    public static String group;
    //文本序号
    public static Integer index;
    //客户端玩家是否打开了对话框
    public static boolean open;
    //对话目标实体列表
    public static List<Entity> chatTargets = new ArrayList<>();
    //对话框主题分支
    public static boolean isScreen = true;
    //保留打开对话框之前客户端的hideGui参数，关闭后恢复
    private static boolean wasHideGui;

    public static void setChatTargets(Map<Integer, CompoundTag> tags) {
        var level = minecraft.level;
        if (level == null) return;
        ChatBoxRender.lastSyncTime = level.getGameTime();
        chatTargets.clear();
        tags.forEach((id, tag) -> {
            Entity entity = level.getEntity(id);
            if (entity != null) {
                // 读取标签和额外数据应该够了，有需要再加（不能直接entity.load(tag)）
                entity.getTags().clear();
                if (tag.contains("Tags", 9)) {
                    ListTag listTag4 = tag.getList("Tags", 8);
                    int i = Math.min(listTag4.size(), 1024);
                    for (int j = 0; j < i; ++j) {
                        entity.getTags().add(listTag4.getString(j));
                    }
                }
                ((EntityAccessor) entity).readAdditionalData(tag);
                chatTargets.add(entity);
            }
        });
    }

    public static void setDialoguesInfo(ResourceLocation resourceLocation, String group, Integer index) {
        if (resourceLocation != null && group != null && index != null) {
            dialoguesResourceLocation = resourceLocation;
            ChatBoxUtil.group = group;
            ChatBoxUtil.index = index;
        }
    }

    private static List<Portrait<?>> bakePortrait(ResourceLocation newRl, String newGroup, Integer newIndex) {
        List<Portrait<?>> portraits = chatBoxScreen.portraits;
        List<ChatBoxDialogues.Dialogues> dialogues = dialoguesMap.get(newRl).dialogues.get(newGroup);
        // 如果恰好是下一句对话，直接设置
        if (newRl.equals(dialoguesResourceLocation) && newGroup.equals(group) && index != null && newIndex == index + 1) {
            return dialogues.get(newIndex).setPortraitDialogues(portraits);
        }
        // 否则，从当前对话开始，往前找到第一个需要清除旧立绘的对话，记录下索引。（新索引等于旧索引也如此）
        int startIndex = 0;
        for (int i = newIndex; i >= 0; i--) {
            var dialog = dialogues.get(i);
            if (dialog.clearOldPortrait) {
                startIndex = i;
                break;
            }
        }
        // 从记录索引开始，重新设置所有对话的立绘。
        for (int i = startIndex; i <= newIndex; i++) {
            var dialog = dialogues.get(i);
            dialog.setPortraitDialogues(portraits);
        }
        return portraits;
    }

    private static JsonObject videoJson;
    public static void playVideo(String json) {
        if (minecraft.player == null) return;
        if (!Video.usable) {
            minecraft.player.displayClientMessage(
                    Component.literal("Failed to play video because Watermedia or ApricityMedia is not loaded!"), false);
            return;
        }
        try {
            videoJson = GSON.fromJson(json, JsonObject.class);
            var title = videoJson.get("title");
            skipDialogues(ChatBox.parseId("test:play_video"), "start");
            chatBoxScreen.dialogBox.setName(title);
        } catch (Exception e) {
            ChatBox.LOGGER.error("Failed to play video: {}", e.getMessage());
        }
    }

    public static void skipDialogues(ResourceLocation dialoguesResourceLocation, String group, int index) {
        if (minecraft.player == null) return;

        ChatBoxDialogues chatBoxDialogues = dialoguesMap.get(dialoguesResourceLocation);
        if (chatBoxDialogues == null) return;

        if (!open) {
            wasHideGui = minecraft.options.hideGui;
            if (chatBoxDialogues.hideGui) minecraft.options.hideGui = true;
        }
        if (chatBoxDialogues.isScreen != null) isScreen = chatBoxDialogues.isScreen;
        String theme = chatBoxDialogues.theme;
        //如果是同一个主题就不切换了
        if (theme != null && !theme.equals(themeResourceLocation)) toggleTheme(theme);
        List<ChatBoxDialogues.Dialogues> dialogues = chatBoxDialogues.dialogues.get(group);
        if (CollUtil.isEmpty(dialogues)) {
            ChatBox.LOGGER.warn("group \"{}\" not found or is empty!", group);
            return;
        }

        if (index >= 0 && index < dialogues.size()) {
            if (!EditorPreview.isActive()) {
                NeoForge.EVENT_BUS.post(new SkipChatEvent(minecraft.player, dialoguesResourceLocation, group, index, chatTargets));
                SimplePayload.simplePayloadC2S(SimplePayload.SKIP_CHAT_C2S, dialoguesResourceLocation, group, index);
            }

            ChatBoxDialogues.Dialogues dialog = dialogues.get(index);
            ChatBoxDialogues.Dialogues.DialogBox dialogBox = dialog.dialogBox;
            Video video = null;
            var rawVideo = dialog.video;
            if (rawVideo != null) {
                if (videoJson != null) {
                    try {
                        var rawVideoJson = GSON.toJsonTree(rawVideo).getAsJsonObject();
                        for (var entry : videoJson.entrySet()) rawVideoJson.add(entry.getKey(), entry.getValue());
                        rawVideo = GSON.fromJson(rawVideoJson, ChatBoxDialogues.Dialogues.Video.class);
                    } finally {
                        videoJson = null;
                    }
                }
                video = rawVideo.setVideo();
            }
            var box = chatBoxScreen.dialogBox;
            chatBoxScreen.setDialogBox(box.setNameAndText(dialogBox.name, dialogBox.text))
                    .setVideo(video)
                    .setPortrait(bakePortrait(dialoguesResourceLocation, group, index))
                    .setChatOptions(dialog.setChatOptionDialogues())
                    .setBackgroundImage(dialog.backgroundImage)
                    .setEsc(chatBoxDialogues.isEsc)
                    .setPause(chatBoxDialogues.isPause)
                    .setHistoricalSkip(chatBoxDialogues.isHistoricalSkip)
                    .setAnimationFPS(chatBoxDialogues.animationFPS)
                    .setAutoPlayTick(chatBoxDialogues.autoPlayTick).setStayTick(dialog.stayTick)
                    .playVoice(dialog.sound).playBgm(dialog.bgm)
                    .setEvents(dialog.renderEvents);

            //添加历史聊天记录
            historicalDialogue.addHistoricalInfo(dialoguesResourceLocation, group, index, box.name, box.text);

            // 翻页时允许连续快进，但上一句按下的右键不能确认新台词或选项。
            if (isScreen || !open) ChatBoxRender.resetInput();
            else ChatBoxRender.cancelClick();
            open = true;
            if (isScreen) {
                if (!EditorPreview.isActive() || minecraft.screen != chatBoxScreen) minecraft.setScreen(chatBoxScreen);
            } else {
                // 防止进入两种模式的叠加态
                if (minecraft.screen instanceof ChatBoxScreen) minecraft.setScreen(null);
                ChatBoxRender.shouldRender = true;
            }
            // 确认对话框加载完成后再设置客户端对话框信息
            setDialoguesInfo(dialoguesResourceLocation, group, index);
            com.zhenshiz.chatbox.editor.EditorDebug.position();
        } else closeDialogBox();
    }

    public static void skipDialogues(ResourceLocation dialoguesResourceLocation, String dialogBlock) {
        skipDialogues(dialoguesResourceLocation, dialogBlock, 0);
    }

    public static void closeDialogBox() {
        if (EditorPreview.isActive()) {
            EditorPreview.stop();
            return;
        }
        ChatBoxRender.resetInput();
        if (isScreen) minecraft.setScreen(null); else ChatBoxRender.shouldRender = false;
        open = false;
        minecraft.options.hideGui = wasHideGui;
        chatBoxScreen.setDebug(false);
        chatBoxScreen.autoPlay = false;
        chatBoxScreen.fastForward = false;
        chatBoxScreen.hideDialogBox = false;
        var video = chatBoxScreen.video;
        if (video != null) video.removeOnNext = true; // 不这样做的话，搞不好视频就会一直播放
        chatBoxScreen.setVideo(null).playBgm(""); // 移除视频，停止bgm
        SoundUtil.stopSound(chatBoxScreen.voice);
        historicalDialogue.historicalDialogue.clearHistory();
        if (dialoguesResourceLocation == null || group == null || minecraft.player == null) return;
        NeoForge.EVENT_BUS.post(new SkipChatEvent(minecraft.player, dialoguesResourceLocation, group, -1, chatTargets));
        SimplePayload.simplePayloadC2S(SimplePayload.SKIP_CHAT_C2S, dialoguesResourceLocation, group, "-1");
        com.zhenshiz.chatbox.editor.EditorDebug.stop();
    }

    //切换对话框主题
    public static void toggleTheme(String location) {
        chatBoxTheme = themeMap.get(ChatBox.parseId(location));
        if (chatBoxTheme == null) {
            ChatBox.LOGGER.error("theme \"{}\" not found!", location);
            return;
        }
        chatBoxScreen.setDialogBox(chatBoxTheme.dialogBox.setDialogBoxTheme(new DialogBox()))
                .setFunctionalButtons(ChatBoxTheme.setButtonTheme(chatBoxTheme.functionalButton))
                .setKeyPromptRender(chatBoxTheme.keyPrompt.setKeyPromptTheme(new KeyPromptRender()));
        themeResourceLocation = location;
    }

    public static void setTheme(Map<ResourceLocation, String> map) {
        map.forEach((resourceLocation, str) -> {
            try {
                ChatBoxTheme chatBoxTheme = GSON.fromJson(str, ChatBoxTheme.class).setDefaultValue();
                themeMap.put(resourceLocation, chatBoxTheme);
                animationMap.putAll(chatBoxTheme.customAnimation);
            } catch (JsonSyntaxException e) {
                ChatBox.LOGGER.error("Error parsing theme for {}: {}", resourceLocation, e.getMessage());
            }
        });
    }

    public static void setDialogues(Map<ResourceLocation, String> map) {
        map.forEach((resourceLocation, str) -> {
            try {
                ChatBoxDialogues chatBoxDialogues = GSON.fromJson(str, ChatBoxDialogues.class);
                dialoguesMap.put(resourceLocation, chatBoxDialogues);
            } catch (JsonSyntaxException e) {
                ChatBox.LOGGER.error("Error parsing dialogues for {}: {}", resourceLocation, e.getMessage());
            }
        });
    }

    //解析文本
    public static String parseText(String input, boolean isLineBreak) {
        // @s 替换成当前玩家id
        if (getPlayer() != null) input = input.replaceAll("(?<!@)@s", getPlayer().getDisplayName().getString());

        if (!EditorPreview.isActive()) input = MVELUtil.parseTargetPlaceholders(getPlayer(), input);

        if (!isLineBreak) input = input.replace("\n", "");
        // 将@@ 替换为 @
        return input.replace("@@", "@");
    }

    public static Player getPlayer() {return minecraft.player;}

    public static Level getLevel() {return minecraft.level;}
}
