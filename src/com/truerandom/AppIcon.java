package com.truerandom;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates crisp multi-resolution application icons for both the Swing window
 * and the Windows .ico file used by jpackage.
 */
public final class AppIcon {
    private AppIcon() {}

    public static List<Image> createWindowIcons() {
        int[] sizes = {16, 24, 32, 48, 64, 128};
        List<Image> images = new ArrayList<>(sizes.length);
        for (int s : sizes) {
            images.add(renderIcon(s));
        }
        return images;
    }

    public static BufferedImage renderIcon(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        float pad = size * 0.06f;
        float box = size - 2 * pad;
        float arc = size * 0.24f;

        // Deep slate-to-indigo background rounded square
        GradientPaint bgGrad = new GradientPaint(
                0, 0, new Color(18, 28, 48),
                size, size, new Color(15, 62, 68)
        );
        g.setPaint(bgGrad);
        g.fill(new RoundRectangle2D.Float(pad, pad, box, box, arc, arc));

        // Emerald border accent
        g.setColor(new Color(52, 211, 153, 210));
        g.setStroke(new BasicStroke(Math.max(1.2f, size * 0.045f)));
        g.draw(new RoundRectangle2D.Float(pad, pad, box, box, arc, arc));

        // Inner tilted-style die pips (5-pip pattern in crisp emerald/mint)
        float dotR = Math.max(1.4f, size * 0.095f);
        float c1 = size * 0.30f;
        float c2 = size * 0.50f;
        float c3 = size * 0.70f;

        g.setColor(new Color(226, 252, 242));
        fillDot(g, c1, c1, dotR);
        fillDot(g, c3, c1, dotR);
        fillDot(g, c1, c3, dotR);
        fillDot(g, c3, c3, dotR);

        // Center glowing emerald pip
        g.setColor(new Color(52, 211, 153));
        fillDot(g, c2, c2, dotR * 1.18f);

        g.dispose();
        return img;
    }

    private static void fillDot(Graphics2D g, float cx, float cy, float r) {
        g.fill(new java.awt.geom.Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
    }

    /**
     * Writes a Windows .ico container embedding PNG frames at 16, 32, 48, and 256 px.
     */
    public static void writeWindowsIco(Path outPath) throws IOException {
        int[] sizes = {16, 32, 48, 256};
        List<byte[]> pngFrames = new ArrayList<>(sizes.length);
        for (int size : sizes) {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(renderIcon(size), "png", baos);
            pngFrames.add(baos.toByteArray());
        }

        int headerSize = 6 + 16 * sizes.length;
        int totalSize = headerSize;
        for (byte[] png : pngFrames) {
            totalSize += png.length;
        }

        ByteBuffer buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN);
        // ICONDIR
        buf.putShort((short) 0); // reserved
        buf.putShort((short) 1); // type 1 = ICO
        buf.putShort((short) sizes.length);

        int offset = headerSize;
        for (int i = 0; i < sizes.length; i++) {
            int s = sizes[i];
            byte[] png = pngFrames.get(i);
            buf.put((byte) (s >= 256 ? 0 : s)); // width (0 means 256)
            buf.put((byte) (s >= 256 ? 0 : s)); // height
            buf.put((byte) 0); // palette colors
            buf.put((byte) 0); // reserved
            buf.putShort((short) 1); // color planes
            buf.putShort((short) 32); // bits per pixel
            buf.putInt(png.length);
            buf.putInt(offset);
            offset += png.length;
        }

        for (byte[] png : pngFrames) {
            buf.put(png);
        }

        Files.createDirectories(outPath.getParent());
        Files.write(outPath, buf.array());
    }

    public static void main(String[] args) throws IOException {
        if (args.length < 1) {
            throw new IllegalArgumentException("Usage: AppIcon <output.ico>");
        }
        writeWindowsIco(Path.of(args[0]));
        System.out.println("Generated icon: " + args[0]);
    }
}
