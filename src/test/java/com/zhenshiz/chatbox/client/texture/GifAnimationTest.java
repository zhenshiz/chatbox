package com.zhenshiz.chatbox.client.texture;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class GifAnimationTest {
    private static final int RED = 0xffff0000, GREEN = 0xff00ff00, BLUE = 0xff0000ff, YELLOW = 0xffffff00;

    // 3×2 透明画布。首帧红点常驻，接下来依次是恢复上一帧的绿点、清空背景的蓝点和第二行的绿点。
    private static final String ANIMATION = "R0lGODlhAwACAIEAAP//AP8AAAD/AAAA/yH/C05FVFNDQVBFMi4wAwEAAAAh+QQFCgAAACwA"
            + "AAAAAwACAAAIBwADABg4MCAAIfkEDRQAAAAsAQAAAAEAAQAACAQABQQEACH5BAkFAAAALAIAAAABAAEAAAgEAAcEBAAh"
            + "+QQFDwAAACwAAAAAAQACAAAIBQABCAgIADs=";

    private static GifAnimation read(String base64) throws IOException {
        return read(Base64.getDecoder().decode(base64));
    }

    private static GifAnimation read(byte[] data) throws IOException {
        return GifDecoder.read(new ByteArrayInputStream(data), Runnable::run, error -> fail(error));
    }

    @Test
    void displaysFirstFrameUntilDecodedAndCancelsAfterRelease() throws IOException {
        // 手动驱动队列，避免依赖后台线程的调度时机。
        var queue = new ArrayDeque<Runnable>();
        byte[] data = Base64.getDecoder().decode(ANIMATION);
        var gif = GifDecoder.read(new ByteArrayInputStream(data), queue::add, error -> fail(error));
        gif.advance(0);
        assertFalse(gif.advance(300));
        assertArrayEquals(new int[]{RED, 0, 0, 0, 0, 0}, gif.pixels());
        queue.remove().run();
        assertTrue(gif.advance(300));
        assertArrayEquals(new int[]{RED, 0, BLUE, 0, 0, 0}, gif.pixels());

        var released = GifDecoder.read(new ByteArrayInputStream(data), queue::add, error -> fail(error));
        released.advance(0);
        released.close();
        queue.remove().run();
        assertFalse(released.advance(300));
    }

    @Test
    void compositesPartialFramesAndHonorsDelays() throws IOException {
        var gif = read(ANIMATION);
        assertEquals(3, gif.width());
        assertEquals(2, gif.height());
        assertTrue(gif.advance(0));
        assertArrayEquals(new int[]{RED, 0, 0, 0, 0, 0}, gif.pixels());
        assertFalse(gif.advance(99));
        assertTrue(gif.advance(100));
        assertArrayEquals(new int[]{RED, GREEN, 0, 0, 0, 0}, gif.pixels());
        assertFalse(gif.advance(299));
        assertTrue(gif.advance(300));
        assertArrayEquals(new int[]{RED, 0, BLUE, 0, 0, 0}, gif.pixels());
        assertTrue(gif.advance(350));
        assertArrayEquals(new int[]{RED, 0, 0, GREEN, 0, 0}, gif.pixels());
        assertTrue(gif.advance(500));
        assertArrayEquals(new int[]{RED, 0, 0, 0, 0, 0}, gif.pixels());
    }

    @Test
    void catchesUpAfterSkippingFramesAndStopsAtFiniteRepeatCount() throws IOException {
        var gif = read(ANIMATION);
        assertTrue(gif.advance(50_325));
        assertArrayEquals(new int[]{RED, 0, BLUE, 0, 0, 0}, gif.pixels());
        assertFalse(gif.advance(51_325));
        // NETSCAPE 扩展的重复次数改为 1，即首次播放后再播一遍。
        byte[] bytes = Base64.getDecoder().decode(ANIMATION);
        bytes[41] = 1;
        gif = read(bytes);
        gif.advance(500);
        assertArrayEquals(new int[]{RED, 0, 0, 0, 0, 0}, gif.pixels());
        gif.advance(1000);
        assertArrayEquals(new int[]{RED, 0, 0, GREEN, 0, 0}, gif.pixels());
        assertFalse(gif.advance(5000));
    }

    @Test
    void usesGlobalBackgroundForOpaqueFramesAndDefaultsZeroDelay() throws IOException {
        var gif = read("R0lGODlhAwABAIEAAP//AP8AAAD/AAAA/yH5BAgAAAAALAEAAAABAAEAAAgEAAcEBAAh+QQEAQAAACwCAAAAAQABAAAIBAADBAQAOw==");
        gif.advance(0);
        assertArrayEquals(new int[]{YELLOW, BLUE, YELLOW}, gif.pixels());
        assertFalse(gif.advance(99));
        assertTrue(gif.advance(100));
        assertArrayEquals(new int[]{YELLOW, YELLOW, RED}, gif.pixels());
    }

    @Test
    void uploadsSingleFrameOnlyOnce() throws IOException {
        var gif = read("R0lGODlhAQABAIEAAP//AP8AAAD/AAAA/ywAAAAAAQABAAAIBAAHBAQAOw==");
        assertTrue(gif.advance(0));
        assertArrayEquals(new int[]{BLUE}, gif.pixels());
        assertFalse(gif.advance(10000));
    }

    @Test
    void keepsTheFirstFrameWhenALaterFrameIsCorrupt() throws IOException {
        byte[] data = Base64.getDecoder().decode(ANIMATION);
        // 保留有效的帧描述，只破坏第二帧的 LZW 初始码长。
        data[90] = 16;
        var errors = new ArrayDeque<Exception>();
        var gif = GifDecoder.read(new ByteArrayInputStream(data), Runnable::run, errors::add);
        assertEquals(1, errors.size());
        assertTrue(gif.advance(0));
        assertFalse(gif.advance(350));
        assertArrayEquals(new int[]{RED, 0, 0, 0, 0, 0}, gif.pixels());
    }

    @Test
    void rejectsInvalidDataBeforeAllocatingTheCanvas() {
        assertThrows(IOException.class, () -> read(new byte[16]));
        byte[] bytes = Base64.getDecoder().decode(ANIMATION);
        bytes[7] = 0x7f;
        assertThrows(IOException.class, () -> read(bytes));
        bytes[7] = 0;
        bytes[6] = 1;
        assertThrows(IOException.class, () -> read(bytes));
        assertThrows(IOException.class, () -> GifDecoder.validate(bytes));
    }
}
