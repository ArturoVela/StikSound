package com.velaarturo.stiksound;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;
import java.util.Objects;

public final class StickerProvider extends ContentProvider {
    private static final String[] PACK_COLUMNS = {
        "sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
        "android_play_store_link", "ios_app_store_link", "sticker_pack_publisher_email",
        "sticker_pack_publisher_website", "sticker_pack_privacy_policy_website",
        "sticker_pack_license_agreement_website", "image_data_version", "whatsapp_will_not_cache_stickers",
        "animated_sticker_pack"
    };
    private static final String[] STICKER_COLUMNS = {
        "sticker_file_name", "sticker_emoji", "sticker_accessibility_text"
    };

    static String authority(Context context) {
        return context.getPackageName() + ".stickers";
    }

    @Override public boolean onCreate() {
        return true;
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        Context context = Objects.requireNonNull(getContext());
        List<String> path = uri.getPathSegments();
        try {
            if (!path.isEmpty() && path.get(0).equals("metadata") && path.size() <= 2) {
                MatrixCursor cursor = new MatrixCursor(PACK_COLUMNS);
                for (PackStore.Kind kind : PackStore.Kind.values()) {
                    if (path.size() == 2 && !kind.id.equals(path.get(1))) continue;
                    PackStore.Pack pack = PackStore.read(context, kind);
                    cursor.addRow(new Object[] {
                        kind.id, kind.title, "Arturo Vela", PackStore.TRAY, "", "", "dev@velaarturo.com",
                        "https://sound.wpp.velaarturo.com/", "", "https://github.com/ArturoVela/StikSound",
                        pack.version, 0, kind.animated ? 1 : 0
                    });
                }
                return cursor;
            }
            if (path.size() == 2 && path.get(0).equals("stickers")) {
                MatrixCursor cursor = new MatrixCursor(STICKER_COLUMNS);
                PackStore.Kind kind = PackStore.Kind.fromId(path.get(1));
                if (kind != null) {
                    int index = 1;
                    for (String name : PackStore.read(context, kind).files) {
                        cursor.addRow(new Object[] {name, "🙂", "Sticker " + index++});
                    }
                }
                return cursor;
            }
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        throw new IllegalArgumentException("Ruta de stickers desconocida");
    }

    @Override public AssetFileDescriptor openAssetFile(Uri uri, String mode) throws FileNotFoundException {
        List<String> path = uri.getPathSegments();
        if (!"r".equals(mode) || path.size() != 3 || !path.get(0).equals("stickers_asset")) {
            throw new FileNotFoundException("Recurso de stickers inválido");
        }
        PackStore.Kind kind = PackStore.Kind.fromId(path.get(1));
        if (kind == null) throw new FileNotFoundException("Paquete inválido");

        Context context = Objects.requireNonNull(getContext());
        String name = path.get(2);
        if (PackStore.TRAY.equals(name)) return context.getResources().openRawResourceFd(R.drawable.stiksound);
        try {
            ParcelFileDescriptor file = ParcelFileDescriptor.open(
                PackStore.sticker(context, kind, name), ParcelFileDescriptor.MODE_READ_ONLY);
            return new AssetFileDescriptor(file, 0, AssetFileDescriptor.UNKNOWN_LENGTH);
        } catch (IOException error) {
            throw new FileNotFoundException("Sticker no disponible");
        }
    }

    @Override public String getType(Uri uri) {
        List<String> path = uri.getPathSegments();
        if (!path.isEmpty() && path.get(0).equals("metadata") && path.size() <= 2) {
            return "vnd.android.cursor." + (path.size() == 1 ? "dir" : "item") + "/vnd." + uri.getAuthority() + ".metadata";
        }
        if (path.size() == 2 && path.get(0).equals("stickers")) {
            return "vnd.android.cursor.dir/vnd." + uri.getAuthority() + ".stickers";
        }
        if (path.size() == 3 && path.get(0).equals("stickers_asset")) {
            return PackStore.TRAY.equals(path.get(2)) ? "image/png" : "image/webp";
        }
        throw new IllegalArgumentException("Ruta de stickers desconocida");
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
