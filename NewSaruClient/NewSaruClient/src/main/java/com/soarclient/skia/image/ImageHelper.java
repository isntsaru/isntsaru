package com.soarclient.skia.image;

import com.soarclient.skia.context.SkiaContext;
import com.soarclient.skia.utils.SkiaUtils;
import com.soarclient.utils.ImageUtils;
import com.mojang.blaze3d.opengl.GlStateManager;
import io.github.humbleui.skija.*;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.DynamicTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class ImageHelper {

    private static class TextureInfo {
        private final int width;
        private final int height;
        private final SurfaceOrigin origin;

        private TextureInfo(int width, int height, SurfaceOrigin origin) {
            this.width = width;
            this.height = height;
            this.origin = origin;
        }
    }

    private final Map<String, Image> images = new HashMap<>();
    private final Map<Integer, Image> textures = new HashMap<>();
    private final Map<Integer, TextureInfo> textureInfos = new HashMap<>();

    public boolean load(int texture, float width, float height, SurfaceOrigin origin) {
        if (texture <= 0 || SkiaContext.getContext() == null) {
            return false;
        }

        int previousActiveTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int previousTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._bindTexture(texture);
        int textureWidth = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int textureHeight = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        GlStateManager._bindTexture(previousTexture);
        GlStateManager._activeTexture(previousActiveTexture);

        if (textureWidth <= 0 || textureHeight <= 0) {
            textureWidth = Math.max(1, (int) width);
            textureHeight = Math.max(1, (int) height);
        }

        TextureInfo info = textureInfos.get(texture);
        boolean needsRefresh = info == null
            || info.width != textureWidth
            || info.height != textureHeight
            || info.origin != origin;

        if (needsRefresh) {
            Image image = Image.adoptGLTextureFrom(
                SkiaContext.getContext(),
                texture,
                GL11.GL_TEXTURE_2D,
                textureWidth,
                textureHeight,
                GL11.GL_RGBA8,
                origin,
                ColorType.RGBA_8888
            );
            textures.put(texture, image);
            textureInfos.put(texture, new TextureInfo(textureWidth, textureHeight, origin));
        }

        return true;
    }

    public boolean load(Identifier identifier) {
        if (images.containsKey(identifier.getPath())) return true;

        var mc = MinecraftClient.getInstance();
        var texture = mc.getTextureManager().getTexture(identifier);

        if (texture instanceof NativeImageBackedTexture nbt) {
            var ni = nbt.getImage();
            if (ni != null) {
                images.put(identifier.getPath(), nativeImageToSkijaImage(ni));
                return true;
            }
        } else {
            try {
                var resource = mc.getResourceManager().getResource(identifier);
                if (resource.isPresent()) {
                    try (InputStream is = resource.get().getInputStream()) {
                        images.put(identifier.getPath(), Image.makeDeferredFromEncodedBytes(is.readAllBytes()));
                        return true;
                    }
                }
            } catch (Exception ignored) {}
        }
        return false;
    }

    public boolean load(String filePath) {
        if (!images.containsKey(filePath)) {
            Optional<byte[]> encodedBytes = SkiaUtils.convertToBytes(filePath);
            if (encodedBytes.isPresent()) {
                Image image = Image.makeDeferredFromEncodedBytes(encodedBytes.get());
                images.put(filePath, image);
                return true;
            } else {
                return false;
            }
        }
        return true;
    }

    public boolean load(File file) {

        if (!images.containsKey(file.getName())) {

            try {
                byte[] encoded = org.apache.commons.io.IOUtils.toByteArray(new FileInputStream(file));
                Image image = Image.makeDeferredFromEncodedBytes(encoded);
                images.put(file.getName(), image);
                return true;
            } catch (IOException e) {
                e.printStackTrace();
                return false;
            }
        }

        return true;
    }

    public Image get(String path) {

        if (images.containsKey(path)) {
            return images.get(path);
        }

        return null;
    }

    public Image get(int texture) {

        if (textures.containsKey(texture)) {
            return textures.get(texture);
        }

        return null;
    }

    public static Image nativeImageToSkijaImage(NativeImage nativeImage) {
        int[] pixels = nativeImage.copyPixelsAbgr();

        ByteBuffer byteBuffer = ByteBuffer.allocateDirect(pixels.length * 4);
        byteBuffer.order(ByteOrder.LITTLE_ENDIAN);
        byteBuffer.asIntBuffer().put(pixels);

        byte[] byteArray = new byte[byteBuffer.remaining()];
        byteBuffer.get(byteArray);

        ImageInfo info = new ImageInfo(
            nativeImage.getWidth(),
            nativeImage.getHeight(),
            ColorType.RGBA_8888,
            ColorAlphaType.PREMUL
        );

        return Image.makeRasterFromBytes(info, byteArray, nativeImage.getWidth() * 4L);
    }
}
