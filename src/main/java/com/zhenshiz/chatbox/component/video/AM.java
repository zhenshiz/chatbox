package com.zhenshiz.chatbox.component.video;

import cc.sighs.apricitymedia.api.MediaPlayer;
import cc.sighs.apricitymedia.api.PlaybackOptions;
import cc.sighs.apricitymedia.api.PlaybackState;
import cc.sighs.apricitymedia.api.source.PlatformMediaResolvers;
import cc.sighs.apricitymedia.minecraft.api.MinecraftMedia;
import cc.sighs.apricitymedia.minecraft.api.MinecraftPlayerInternalAccess;
import cc.sighs.apricitymedia.minecraft.playback.MediaSession;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Quaternionf;

import java.net.URI;
import java.time.Duration;
import java.util.Date;

public class AM extends Video {
    private MediaPlayer player;
    private MediaSession session;
    private final long createTime;
    private boolean muted;

    AM(URI uri) {
        super(uri);
        var completion = PlatformMediaResolvers.resolve(uri);
        completion.thenAccept(optional -> optional.ifPresent(source -> {
            var stage = MinecraftMedia.players().createAsync(source, PlaybackOptions.builder().autoplay(true).build());
            stage.thenAccept(mediaPlayer -> player = mediaPlayer);
        }));
        createTime = System.currentTimeMillis();
    }

    @Override
    public boolean shouldRemove() {return (success || System.currentTimeMillis() - createTime >= 5_000) && !started;}

    @Override
    public long time() {return player.snapshot().position().isPresent() ? player.snapshot().position().get().toMillis() : 0;}

    @Override
    public long duration() {return player.snapshot().duration().isPresent() ? player.snapshot().duration().get().toMillis() : 0;}

    @Override
    public boolean paused() {return state() == PlaybackState.PAUSED;}

    @Override
    public void pause(boolean pause) {
        if (pause) player.pause(); else player.play();
    }

    @Override
    public void volume(int volume) {player.setVolume(volume / 100d);}

    @Override
    public boolean muted() {return muted;}

    @Override
    public void mute(boolean mute) {
        this.muted = mute;
        player.setMuted(mute);
    }

    @Override
    public void seek(long time) {player.seek(Duration.ofMillis(time));}

    public boolean isAboutToEnd() {return time() > 500 && time() >= duration() - 100;}

    private PlaybackState state() {return player.snapshot().state();}

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float pPartialTick) {
        renderInner(mouseX, mouseY);
        if (!started) {
            if (player != null) {
                session = MinecraftPlayerInternalAccess.requireOwner(player, MediaSession.class);
                player.setLooping(loop);
                volume(realVolume());
                started = true;
            }
            return;
        }

        if (!success && state() == PlaybackState.PLAYING) success = true;
        if (isAboutToEnd() && !loop && !removeOnEnd) pause(true);
        if (state() == PlaybackState.ERROR || state() == PlaybackState.ENDED || state() == PlaybackState.CLOSED) {
            stop();
            return;
        }

        actualX = realX();
        actualY = realY();
        actualWidth = realWidth();
        actualHeight = realHeight();

        // RENDER VIDEO
        var poseStack = guiGraphics.pose();
        poseStack.pushPose();
        float centerX = actualX + actualWidth / 2;
        float centerY = actualY + actualHeight / 2;
        poseStack.rotateAround(new Quaternionf().fromAxisAngleDeg(0, 0, 1, angle), centerX, centerY, 0);
        poseStack.last().pose().scaleAround(scale, centerX, centerY, 0);
        session.drawCompositedFrame(poseStack, actualX, actualY, actualWidth, actualHeight);
        poseStack.popPose();

        if (paused()) renderIconAtCenter(guiGraphics, PAUSED, (int) (actualWidth / 2 - 18), (int) (actualHeight / 2 - 18), 36);

        renderStep10(guiGraphics, pPartialTick);
        renderStep30(guiGraphics, pPartialTick);

        // DEBUG RENDERING
        if (chatBoxScreen.isDebug()) {
            draw(guiGraphics, String.format("State: %s", state()), -12);
            draw(guiGraphics, String.format("Time: %s (%s) / %s (%s)", FORMAT.format(new Date(time())), time(), FORMAT.format(new Date(duration())), duration()), 0);
        }
    }

    @Override
    void stop() {
        close(false);
    }

    @Override
    public void close(boolean force) {
        if (started) {
            // 视频正常播放结束，触发ON_END事件
            if (!force) fireEvent("ON_END");
            started = false;
            if (player != null) player.closeAsync();
        }
    }
}
