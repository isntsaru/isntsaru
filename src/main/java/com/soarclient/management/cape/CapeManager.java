package com.soarclient.management.cape;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.Closeable;
import java.io.IOException;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CapeManager implements Closeable {
    private static CapeManager instance;

    private final Map<String, Identifier> loadedCapes = Collections.synchronizedMap(new HashMap<>());
    private final Map<Identifier, NativeImageBackedTexture> loadedCapeTextures = Collections.synchronizedMap(new HashMap<>());

    private String selectedCapeId = null;

    private final String namespace = "soar-capes";
    private final ExecutorService executorService = Executors.newCachedThreadPool();

    public CapeManager() {
        instance = this;
    }

    public static CapeManager getInstance() {
        return instance;
    }

    public void selectCape(String capeId) {
        this.selectedCapeId = capeId;
    }

    public String getSelectedCapeId() {
        return selectedCapeId;
    }

    public Identifier getSelectedCapeTexture() {
        if (selectedCapeId == null) {
            return null;
        }
        return getLoadedCape(selectedCapeId);
    }

    public void clearSelectedCape() {
        this.selectedCapeId = null;
    }

    public void loadCape(String id, byte[] textureData) {
        if (id == null || textureData == null) {
            return;
        }

        executorService.submit(() -> {
            NativeImageBackedTexture nativeImage = createNativeTexture(id, textureData);
            if (nativeImage == null) {
                return;
            }

            MinecraftClient client = MinecraftClient.getInstance();
            client.execute(() -> {
                Identifier identifier = Identifier.of("soar", namespace + "/" + id);
                NativeImageBackedTexture previousTexture = loadedCapeTextures.put(identifier, nativeImage);
                if (previousTexture != null) {
                    previousTexture.close();
                    client.getTextureManager().destroyTexture(identifier);
                }

                loadedCapes.put(id, identifier);
                client.getTextureManager().registerTexture(identifier, nativeImage);
            });
        });
    }

    public void unloadCape(String id) {
        if (id == null) {
            return;
        }

        if (id.equals(selectedCapeId)) {
            selectedCapeId = null;
        }

        Identifier cape = loadedCapes.remove(id);
        if (cape != null) {
            NativeImageBackedTexture texture = loadedCapeTextures.remove(cape);
            if (texture != null) {
                texture.close();
            }
            MinecraftClient.getInstance().getTextureManager().destroyTexture(cape);
        }
    }

    public Identifier getLoadedCape(String id) {
        return id != null ? loadedCapes.get(id) : null;
    }

    public Set<String> getLoadedCapeIds() {
        return new HashSet<>(loadedCapes.keySet());
    }

    private static NativeImageBackedTexture createNativeTexture(String id, byte[] bytes) {
        if (bytes == null) {
            return null;
        }

        try {
            return new NativeImageBackedTexture(() -> "soar-cape-" + id, NativeImage.read(bytes));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void close() {
        selectedCapeId = null;
        new HashMap<>(loadedCapes).keySet().forEach(this::unloadCape);
        executorService.shutdown();
    }
}