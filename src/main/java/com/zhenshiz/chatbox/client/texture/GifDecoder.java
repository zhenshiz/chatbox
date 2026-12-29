package com.zhenshiz.chatbox.client.texture;

import com.zhenshiz.chatbox.client.texture.GifAnimation.Frame;
import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** 读取 GIF 元数据和索引色局部帧。解码器在最后一帧读完或任务取消后释放。 */
public final class GifDecoder implements AutoCloseable {
    // 限制资源包中压缩率很高的图片，分配像素内存前同时检查画布和各帧。
    private static final int MAX_BYTES = 32 * 1024 * 1024;
    private static final int MAX_SIZE = 4096;
    private static final int MAX_FRAMES = 4096;
    private static final long MAX_FRAME_PIXELS = 128L * 1024 * 1024;

    private record Header(int width, int height, Frame[] frames, int repeats, int background) { }

    private final MemoryCacheImageInputStream stream;
    private final ImageReader reader;

    private GifDecoder(byte[] bytes) throws IOException {
        if (bytes.length > MAX_BYTES) throw new IOException("GIF 文件超过 32 MiB");
        var readers = ImageIO.getImageReadersByFormatName("gif");
        if (!readers.hasNext()) throw new IOException("未找到 GIF 解码器");
        reader = readers.next();
        stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes));
        reader.setInput(stream);
    }

    /** 编辑器上传预览时检查所有帧的尺寸和首帧内容，不创建播放画布。 */
    public static void validate(byte[] bytes) throws IOException {
        try (var decoder = new GifDecoder(bytes)) {
            decoder.readHeader();
            decoder.reader.read(0);
        } catch (RuntimeException e) {
            throw new IOException("GIF 数据无效", e);
        }
    }

    static GifAnimation read(InputStream input, Executor executor, Consumer<Exception> onError) throws IOException {
        // 复制压缩数据，确保后台任务不占用资源包文件，重载时可以立即关闭旧资源包。
        var decoder = new GifDecoder(input.readNBytes(MAX_BYTES + 1));
        boolean handedOff = false;
        try {
            Header header = decoder.readHeader();
            var first = decoder.reader.read(0);
            var animation = new GifAnimation(header.width, header.height, header.frames, first, header.repeats, header.background);
            if (header.frames.length > 1) {
                executor.execute(() -> decoder.readRemaining(animation, header.frames.length, onError));
                handedOff = true;
            }
            return animation;
        } catch (RuntimeException e) {
            // 损坏的调色板、帧描述等也可能让 ImageIO 抛出运行时异常，交给原版显示缺失纹理。
            throw new IOException("GIF 数据无效", e);
        } finally {
            // 只有成功提交的任务才接管解码器。单帧、首帧损坏或提交失败时由当前线程关闭。
            if (!handedOff) decoder.close();
        }
    }

    private void readRemaining(GifAnimation animation, int count, Consumer<Exception> onError) {
        try (this) {
            for (int i = 1; i < count && !animation.isClosed(); i++) {
                animation.setFrame(i, reader.read(i));
            }
        } catch (IOException | RuntimeException e) {
            if (!animation.isClosed()) onError.accept(e);
        }
    }

    @Override
    public void close() throws IOException {
        reader.dispose();
        stream.close();
    }

    private Header readHeader() throws IOException {
        if (!reader.getOriginatingProvider().canDecodeInput(stream)) throw new IOException("无法识别 GIF 文件");
        var metadata = tree(reader.getStreamMetadata());
        var screen = child(metadata, "LogicalScreenDescriptor");
        int width = number(screen, "logicalScreenWidth");
        int height = number(screen, "logicalScreenHeight");
        if (width < 1 || height < 1 || width > MAX_SIZE || height > MAX_SIZE) {
            throw new IOException("GIF 画布尺寸无效或超过 " + MAX_SIZE + " 像素");
        }
        int count = reader.getNumImages(true);
        if (count < 1 || count > MAX_FRAMES) throw new IOException("GIF 帧数无效或超过 " + MAX_FRAMES);

        Frame[] frames = new Frame[count];
        long endTime = 0;
        long totalPixels = 0;
        int repeats = 0;
        for (int i = 0; i < count; i++) {
            var frame = tree(reader.getImageMetadata(i));
            var descriptor = child(frame, "ImageDescriptor");
            int x = number(descriptor, "imageLeftPosition");
            int y = number(descriptor, "imageTopPosition");
            int w = number(descriptor, "imageWidth");
            int h = number(descriptor, "imageHeight");
            if (w < 1 || h < 1 || x + w > width || y + h > height) throw new IOException("GIF 帧超出画布");
            totalPixels += (long) w * h;
            if (totalPixels > MAX_FRAME_PIXELS) throw new IOException("GIF 解码后的总像素数过大");

            var control = child(frame, "GraphicControlExtension");
            // GIF 延时的单位是百分之一秒，未指定延时的帧按 100 毫秒播放。
            int delay = number(control, "delayTime");
            endTime += delay == 0 ? 100 : delay * 10L;
            if (i == 0) repeats = repeatCount(frame);
            frames[i] = new Frame(x, y, control.getAttribute("disposalMethod"), endTime);
        }
        return new Header(width, height, frames, repeats, backgroundColor(metadata));
    }

    private static IIOMetadataNode tree(IIOMetadata metadata) {
        return (IIOMetadataNode) metadata.getAsTree(metadata.getNativeMetadataFormatName());
    }

    private static IIOMetadataNode child(IIOMetadataNode node, String name) {
        return (IIOMetadataNode) node.getElementsByTagName(name).item(0);
    }

    private static int number(IIOMetadataNode node, String name) {
        return Integer.parseInt(node.getAttribute(name));
    }

    private static int backgroundColor(IIOMetadataNode stream) {
        var table = child(stream, "GlobalColorTable");
        if (table == null) return 0;
        var entry = (IIOMetadataNode) table.item(number(table, "backgroundColorIndex"));
        if (entry == null) return 0;
        return new Color(number(entry, "red"), number(entry, "green"), number(entry, "blue")).getRGB();
    }

    private static int repeatCount(IIOMetadataNode metadata) {
        NodeList extensions = metadata.getElementsByTagName("ApplicationExtension");
        for (int i = 0; i < extensions.getLength(); i++) {
            var extension = (IIOMetadataNode) extensions.item(i);
            String id = extension.getAttribute("applicationID");
            if (("NETSCAPE".equals(id) || "ANIMEXTS".equals(id)) && extension.getUserObject() instanceof byte[] data
                    && data.length >= 3 && data[0] == 1) {
                return Byte.toUnsignedInt(data[1]) | Byte.toUnsignedInt(data[2]) << 8;
            }
        }
        // 未指定次数时按游戏纹理的习惯循环播放。
        return 0;
    }
}
