package git.artdeell.mojo.utils;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Reads display information (name, loaders, icon) from a mod jar. */
public final class ModInfoReader {
    private static final int ICON_MAX_SIZE = 96;

    public static final class ModInfo {
        @Nullable public String name;
        @NonNull public final List<String> loaders = new ArrayList<>();
        @Nullable public Bitmap icon;
    }

    private ModInfoReader() {}

    @NonNull
    public static ModInfo read(@NonNull File jarFile) {
        ModInfo info = new ModInfo();
        try (ZipFile zip = new ZipFile(jarFile)) {
            ZipEntry fabric = zip.getEntry("fabric.mod.json");
            if (fabric != null) {
                info.loaders.add("Fabric");
                readFabric(zip, fabric, info);
            }
            if (zip.getEntry("quilt.mod.json") != null) info.loaders.add("Quilt");
            if (zip.getEntry("META-INF/neoforge.mods.toml") != null) info.loaders.add("NeoForge");
            if (zip.getEntry("META-INF/mods.toml") != null) info.loaders.add("Forge");
            if (zip.getEntry("mcmod.info") != null && info.loaders.isEmpty()) info.loaders.add("Forge");
        } catch (Exception ignored) {
            // A broken jar still shows up in the list under its file name
        }
        return info;
    }

    private static void readFabric(ZipFile zip, ZipEntry entry, ModInfo info) throws Exception {
        JSONObject json = new JSONObject(readString(zip.getInputStream(entry)));
        String name = json.optString("name", null);
        if (name != null && !name.isEmpty()) info.name = name;
        String iconPath = null;
        Object iconField = json.opt("icon");
        if (iconField instanceof String) {
            iconPath = (String) iconField;
        } else if (iconField instanceof JSONObject) {
            JSONObject sizes = (JSONObject) iconField;
            int best = -1;
            java.util.Iterator<String> keys = sizes.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                try {
                    int size = Integer.parseInt(key);
                    if (size > best) {
                        best = size;
                        iconPath = sizes.optString(key, null);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (iconPath == null) return;
        ZipEntry iconEntry = zip.getEntry(iconPath);
        if (iconEntry == null) return;
        info.icon = decodeScaled(zip.getInputStream(iconEntry));
    }

    private static String readString(InputStream stream) throws Exception {
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            return out.toString("UTF-8");
        }
    }

    @Nullable
    private static Bitmap decodeScaled(InputStream stream) throws Exception {
        byte[] data;
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            data = out.toByteArray();
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight);
        return BitmapFactory.decodeByteArray(data, 0, data.length, options);
    }

    /** Pick a power-of-two sample size that keeps the longest side near the icon size. */
    public static int sampleSize(int width, int height) {
        int sample = 1;
        int longest = Math.max(width, height);
        while (longest / (sample * 2) >= ICON_MAX_SIZE) sample *= 2;
        return sample;
    }
}
