package com.zhenshiz.chatbox.client.texture;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

/** 按毫秒推进 GIF 动画。保留索引色局部帧，只为当前画面分配完整的 ARGB 画布。 */
final class GifAnimation {
    record Frame(int x, int y, String disposal, long endTime) { }

    private final Frame[] frames;
    private final BufferedImage[] images;
    // 后台线程先写入图片，再发布可用下标。渲染线程只读取已经解码完的部分。
    private volatile int lastDecoded;
    private volatile boolean closed;
    private final long duration;
    private final int repeats;
    private final int background;
    private final BufferedImage canvas;
    private final int[] pixels;
    private int[] previous;
    private int current = -1;

    GifAnimation(int width, int height, Frame[] frames, BufferedImage first, int repeats, int background) {
        this.frames = frames;
        this.images = new BufferedImage[frames.length];
        this.images[0] = first;
        this.duration = frames[frames.length - 1].endTime;
        this.repeats = repeats;
        this.background = background;
        this.canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        this.pixels = ((DataBufferInt) canvas.getRaster().getDataBuffer()).getData();
    }

    void setFrame(int index, BufferedImage image) {
        images[index] = image;
        lastDecoded = index;
    }

    boolean isClosed() { return closed; }
    int width() { return canvas.getWidth(); }
    int height() { return canvas.getHeight(); }
    int[] pixels() { return pixels; }
    void close() { closed = true; }

    /** 按时间定位目标帧。跳过的帧仍可能影响后续画面，但不需要逐帧上传。 */
    boolean advance(long elapsed) {
        long time = repeats > 0 && elapsed / duration > repeats ? duration - 1 : elapsed % duration;
        int target = Math.max(0, current);
        if (current > 0 && time < frames[current - 1].endTime) target = 0;
        int available = lastDecoded;
        while (target < available && time >= frames[target].endTime) target++;
        if (target == current) return false;

        Graphics2D graphics = canvas.createGraphics();
        try {
            if (current < 0 || target < current) {
                // 新一轮从初始画布开始，避免最后一帧残留在首帧的透明区域。
                Arrays.fill(pixels, images[0].getColorModel().hasAlpha() ? 0 : background);
                current = -1;
            }
            while (current < target) {
                if (current >= 0) dispose(graphics, frames[current], images[current]);
                Frame frame = frames[++current];
                BufferedImage image = images[current];
                if ("restoreToPrevious".equals(frame.disposal)) {
                    // 只备份这一帧会覆盖的矩形，避免小范围动画反复复制整张画布。
                    int size = image.getWidth() * image.getHeight();
                    if (previous == null || previous.length < size) previous = new int[size];
                    canvas.getRaster().getDataElements(frame.x, frame.y, image.getWidth(), image.getHeight(), previous);
                }
                graphics.drawImage(image, frame.x, frame.y, null);
            }
        } finally {
            graphics.dispose();
        }
        return true;
    }

    // 处置方式描述的是这一帧显示结束后，下一帧绘制前要做的操作。
    private void dispose(Graphics2D graphics, Frame frame, BufferedImage image) {
        switch (frame.disposal) {
            case "restoreToBackgroundColor" -> {
                int color = image.getColorModel().hasAlpha() ? 0 : background;
                graphics.setBackground(new Color(color, true));
                graphics.clearRect(frame.x, frame.y, image.getWidth(), image.getHeight());
            }
            case "restoreToPrevious" -> canvas.getRaster().setDataElements(
                    frame.x, frame.y, image.getWidth(), image.getHeight(), previous);
        }
    }
}
