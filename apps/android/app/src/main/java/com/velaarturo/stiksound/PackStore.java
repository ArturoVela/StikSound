package com.velaarturo.stiksound;

import android.content.Context;
import android.util.AtomicFile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

final class PackStore {
    static final int MIN_STICKERS = 3;
    static final int MAX_STICKERS = 30;
    static final String TRAY = "tray.png";

    enum Kind {
        STATIC("normales", "StikSound Vela · Normales", false),
        ANIMATED("animados", "StikSound Vela · Animados", true);

        final String id;
        final String title;
        final boolean animated;

        Kind(String id, String title, boolean animated) {
            this.id = id;
            this.title = title;
            this.animated = animated;
        }

        static Kind fromId(String id) {
            return Arrays.stream(values()).filter(kind -> kind.id.equals(id)).findFirst().orElse(null);
        }
    }

    static final class Pack {
        final String version;
        final List<String> files;

        Pack(String version, List<String> files) {
            this.version = version;
            this.files = files;
        }
    }

    private PackStore() {}

    private static File directory(Context context, Kind kind) {
        return new File(new File(context.getFilesDir(), "sticker-packs"), kind.id);
    }

    private static AtomicFile manifest(Context context, Kind kind) {
        return new AtomicFile(new File(directory(context, kind), "pack.json"));
    }

    static synchronized Pack read(Context context, Kind kind) throws IOException {
        try {
            JSONObject data = new JSONObject(new String(manifest(context, kind).readFully(), StandardCharsets.UTF_8));
            JSONArray files = data.getJSONArray("files");
            List<String> result = new ArrayList<>(files.length());
            for (int index = 0; index < files.length(); index++) result.add(files.getString(index));
            return new Pack(data.getString("version"), result);
        } catch (FileNotFoundException missing) {
            return new Pack("0", new ArrayList<>());
        } catch (JSONException invalid) {
            throw new IOException("No se pudo leer el paquete guardado.", invalid);
        }
    }

    static synchronized void add(Context context, Kind kind, byte[] sticker) throws IOException {
        Pack pack = read(context, kind);
        if (pack.files.size() >= MAX_STICKERS) throw new IOException("El paquete ya tiene 30 stickers.");
        File dir = directory(context, kind);
        if (!dir.mkdirs() && !dir.isDirectory()) throw new IOException("No se pudo guardar el sticker.");

        String name = UUID.randomUUID() + ".webp";
        File file = new File(dir, name);
        try {
            try (FileOutputStream output = new FileOutputStream(file)) {
                output.write(sticker);
            }
            pack.files.add(name);
            save(context, kind, pack.files);
        } catch (IOException error) {
            file.delete();
            throw error;
        }
    }

    static synchronized void remove(Context context, Kind kind, String name) throws IOException {
        Pack pack = read(context, kind);
        if (!pack.files.remove(name)) return;
        save(context, kind, pack.files);
        new File(directory(context, kind), name).delete();
    }

    static synchronized File sticker(Context context, Kind kind, String name) throws IOException {
        if (!read(context, kind).files.contains(name)) throw new FileNotFoundException(name);
        return new File(directory(context, kind), name);
    }

    private static void save(Context context, Kind kind, List<String> files) throws IOException {
        final JSONObject data = new JSONObject();
        try {
            data.put("version", UUID.randomUUID().toString());
            data.put("files", new JSONArray(files));
        } catch (JSONException invalid) {
            throw new IOException("No se pudo guardar el paquete.", invalid);
        }
        AtomicFile store = manifest(context, kind);
        FileOutputStream output = store.startWrite();
        try {
            output.write(data.toString().getBytes(StandardCharsets.UTF_8));
            store.finishWrite(output);
        } catch (IOException error) {
            store.failWrite(output);
            throw error;
        }
    }
}
