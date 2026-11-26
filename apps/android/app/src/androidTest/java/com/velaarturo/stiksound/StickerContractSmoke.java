package com.velaarturo.stiksound;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public final class StickerContractSmoke extends Instrumentation {
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            checkContract();
            result.putString("stream", "PASS: PNG, GIF, MP4, WebP, packs, proveedor e Intent de WhatsApp.\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("stream", "FAIL: " + error + "\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void checkContract() throws Exception {
        Context context = getTargetContext();
        File png = File.createTempFile("static-", ".png", context.getCacheDir());
        File gif = fixture("sample.gif");
        File video = fixture("sample.mp4");
        File webp = File.createTempFile("animated-", ".webp", context.getCacheDir());
        Bitmap bitmap = Bitmap.createBitmap(180, 100, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.BLUE);
        try (FileOutputStream output = new FileOutputStream(png)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
        }
        bitmap.recycle();

        byte[] still = StickerMedia.convert(context, Uri.fromFile(png), PackStore.Kind.STATIC);
        byte[] animation = StickerMedia.convert(context, Uri.fromFile(gif), PackStore.Kind.ANIMATED);
        byte[] clip = StickerMedia.convert(context, Uri.fromFile(video), PackStore.Kind.ANIMATED);
        Files.write(webp.toPath(), animation);
        byte[] reimport = StickerMedia.convert(context, Uri.fromFile(webp), PackStore.Kind.ANIMATED);
        checkImage(still, false);
        checkImage(animation, true);
        checkImage(clip, true);
        checkImage(reimport, true);
        checkPack(PackStore.Kind.STATIC, still, still, still);
        checkPack(PackStore.Kind.ANIMATED, animation, clip, reimport);
        for (File fixture : List.of(png, gif, video, webp)) fixture.delete();
    }

    private File fixture(String name) throws Exception {
        File file = File.createTempFile("source-", "." + name, getTargetContext().getCacheDir());
        try (InputStream input = getContext().getAssets().open(name)) {
            Files.copy(input, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return file;
    }

    private static void checkImage(byte[] data, boolean animated) throws Exception {
        Drawable decoded = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(data)));
        require(decoded.getIntrinsicWidth() == 512 && decoded.getIntrinsicHeight() == 512, "Dimensiones WebP");
        require((decoded instanceof AnimatedImageDrawable) == animated, "Tipo de sticker");
        require(data.length <= (animated ? StickerMedia.ANIMATED_BYTES : StickerMedia.STATIC_BYTES), "Límite de tamaño");
        if (animated) StickerMedia.verifyAnimation(data);
    }

    private void checkPack(PackStore.Kind kind, byte[]... stickers) throws Exception {
        Context context = getTargetContext();
        ContentResolver resolver = context.getContentResolver();
        Uri provider = Uri.parse("content://" + StickerProvider.authority(context));
        List<String> before = new ArrayList<>(PackStore.read(context, kind).files);
        String version = PackStore.read(context, kind).version;
        try {
            for (byte[] sticker : stickers) PackStore.add(context, kind, sticker);
            try (Cursor metadata = resolver.query(provider.buildUpon().appendPath("metadata").appendPath(kind.id).build(),
                    null, null, null, null)) {
                require(metadata != null && metadata.moveToFirst(), "Metadatos para WhatsApp");
                require(metadata.getInt(metadata.getColumnIndexOrThrow("animated_sticker_pack")) == (kind.animated ? 1 : 0),
                    "Bandera de animación");
                require(!version.equals(metadata.getString(metadata.getColumnIndexOrThrow("image_data_version"))),
                    "Actualización del paquete");
            }
            try (Cursor files = resolver.query(provider.buildUpon().appendPath("stickers").appendPath(kind.id).build(),
                    null, null, null, null)) {
                require(files != null && files.getCount() == before.size() + 3, "Listado del paquete");
                while (files.moveToNext()) {
                    String name = files.getString(files.getColumnIndexOrThrow("sticker_file_name"));
                    if (!before.contains(name)) {
                        try (AssetFileDescriptor asset = asset(provider, resolver, kind, name);
                             InputStream data = asset.createInputStream()) {
                            BitmapFactory.Options bounds = new BitmapFactory.Options();
                            bounds.inJustDecodeBounds = true;
                            BitmapFactory.decodeStream(data, null, bounds);
                            require(bounds.outWidth == 512 && bounds.outHeight == 512, "Contenido del sticker");
                        }
                    }
                }
            }
            try (AssetFileDescriptor tray = asset(provider, resolver, kind, PackStore.TRAY);
                 InputStream data = tray.createInputStream()) {
                Bitmap icon = BitmapFactory.decodeStream(data);
                require(icon != null && icon.getWidth() == 96 && icon.getHeight() == 96, "Icono de la bandeja");
                require(tray.getDeclaredLength() <= 50 * 1024, "Peso del icono");
                icon.recycle();
            }
            Intent launch = MainActivity.whatsappIntent(context, kind);
            require("com.whatsapp.intent.action.ENABLE_STICKER_PACK".equals(launch.getAction()), "Acción de WhatsApp");
            require(kind.id.equals(launch.getStringExtra("sticker_pack_id")), "Identificador del Intent");
            require(StickerProvider.authority(context).equals(launch.getStringExtra("sticker_pack_authority")), "Autoridad del Intent");
        } finally {
            for (String sticker : PackStore.read(context, kind).files) {
                if (!before.contains(sticker)) PackStore.remove(context, kind, sticker);
            }
        }
    }

    private static AssetFileDescriptor asset(Uri provider, ContentResolver resolver, PackStore.Kind kind, String name) throws Exception {
        return resolver.openAssetFileDescriptor(
            provider.buildUpon().appendPath("stickers_asset").appendPath(kind.id).appendPath(name).build(), "r");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
