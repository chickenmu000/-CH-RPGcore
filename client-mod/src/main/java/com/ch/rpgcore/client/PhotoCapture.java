package com.ch.rpgcore.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * 포토존 촬영: UI 숨기고 앞에서 보는 시점으로 바꿔 스크린샷 → 128x128 로 줄여 서버로 (4조각)
 * 원본은 screenshots 폴더에 그대로 남아요.
 */
public final class PhotoCapture {

    private PhotoCapture() {}

    private static int token = -1, step;
    private static long shotAt;
    private static boolean prevHide;
    private static CameraType prevCam;
    private static volatile byte[] result;

    static void start(String[] p) {
        if (p.length < 2 || token != -1) return;
        token = Integer.parseInt(p[1]);
        step = 0;
        result = null;
    }

    static void tick(Minecraft mc) {
        if (result != null) {
            byte[] rgb = result;
            result = null;
            int tk = token;
            token = -1;
            if (ClientPlayNetworking.canSend(PhotoPayload.TYPE)) {
                int part = 32 * 128 * 3;
                for (int i = 0; i < 4; i++) {
                    byte[] b = new byte[5 + part];
                    b[0] = (byte) (tk >>> 24);
                    b[1] = (byte) (tk >>> 16);
                    b[2] = (byte) (tk >>> 8);
                    b[3] = (byte) tk;
                    b[4] = (byte) i;
                    System.arraycopy(rgb, i * part, b, 5, part);
                    ClientPlayNetworking.send(new PhotoPayload(b));
                }
            }
            return;
        }
        if (token == -1 || mc.player == null) return;
        step++;
        if (step == 1) {
            prevHide = mc.options.hideGui;
            prevCam = mc.options.getCameraType();
            if (mc.screen != null) mc.setScreen(null);
            mc.options.hideGui = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        } else if (step == 5) {
            shotAt = System.currentTimeMillis() - 1000;
            Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(), msg -> { });
        } else if (step == 7) {
            mc.options.hideGui = prevHide;
            if (prevCam != null) mc.options.setCameraType(prevCam);
        } else if (step > 7 && step % 5 == 0) {
            File f = newest(new File(mc.gameDirectory, "screenshots"));
            if (f != null) {
                step = -100000;
                Thread t = new Thread(() -> {
                    try {
                        Thread.sleep(300);
                        result = shrink(ImageIO.read(f));
                    } catch (Throwable e) {
                        token = -1;
                    }
                }, "chworld-photo");
                t.setDaemon(true);
                t.start();
            } else if (step > 200) token = -1;
        }
    }

    private static File newest(File dir) {
        File[] fs = dir.listFiles((d, n) -> n.endsWith(".png"));
        if (fs == null) return null;
        File best = null;
        for (File f : fs) if (f.lastModified() >= shotAt && (best == null || f.lastModified() > best.lastModified())) best = f;
        return best;
    }

    private static byte[] shrink(BufferedImage src) {
        int s = Math.min(src.getWidth(), src.getHeight());
        int x0 = (src.getWidth() - s) / 2, y0 = (src.getHeight() - s) / 2;
        BufferedImage out = new BufferedImage(128, 128, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, 128, 128, x0, y0, x0 + s, y0 + s, null);
        g.dispose();
        byte[] rgb = new byte[128 * 128 * 3];
        for (int y = 0; y < 128; y++)
            for (int x = 0; x < 128; x++) {
                int c = out.getRGB(x, y), i = (y * 128 + x) * 3;
                rgb[i] = (byte) (c >> 16);
                rgb[i + 1] = (byte) (c >> 8);
                rgb[i + 2] = (byte) c;
            }
        return rgb;
    }
}
