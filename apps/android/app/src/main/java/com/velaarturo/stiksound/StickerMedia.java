package com.velaarturo.stiksound;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Movie;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.drawable.AnimatedImageDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

final class StickerMedia {
    static final int SIDE = 512;
    static final int STATIC_BYTES = 100 * 1024;
    static final int ANIMATED_BYTES = 500 * 1024;
    private static final int SOURCE_BYTES = 25 * 1024 * 1024;
    private static final int MAX_ANIMATION_MS = 10_000;

    private StickerMedia() {}

    static byte[] convert(Context context, Uri uri, PackStore.Kind kind) throws IOException {
        File source = File.createTempFile("sticker-", ".media", context.getCacheDir());
        try {
            try (InputStream input = context.getContentResolver().openInputStream(uri);
                 FileOutputStream output = new FileOutputStream(source)) {
                if (input == null) throw new IOException("El archivo no está disponible.");
                byte[] buffer = new byte[16 * 1024];
                int total = 0;
                for (int size; (size = input.read(buffer)) != -1;) {
                    total += size;
                    if (total > SOURCE_BYTES) throw new IOException("El archivo supera 25 MB.");
                    output.write(buffer, 0, size);
                }
            }
            if (!kind.animated) return staticSticker(source);

            byte[] header = new byte[12];
            try (FileInputStream input = new FileInputStream(source)) {
                if (input.read(header) < header.length) throw new IOException("El archivo está vacío o incompleto.");
            }
            if (isWebp(header)) {
                if (source.length() > ANIMATED_BYTES) throw invalidAnimation();
                byte[] bytes = Files.readAllBytes(source.toPath());
                verifyAnimation(bytes);
                if (!(ImageDecoder.decodeDrawable(ImageDecoder.createSource(source)) instanceof AnimatedImageDrawable)) {
                    throw invalidAnimation();
                }
                return bytes;
            }
            if (tagAt(header, 0, "GIF8")) return gifSticker(source);
            if (tagAt(header, 4, "ftyp")) return videoSticker(source);
            throw new IOException("Elige un GIF animado, un WebP animado compatible o un video MP4.");
        } finally {
            source.delete();
        }
    }

    private static byte[] staticSticker(File source) throws IOException {
        Bitmap original = ImageDecoder.decodeBitmap(ImageDecoder.createSource(source), (decoder, info, input) -> {
            int width = info.getSize().getWidth();
            int height = info.getSize().getHeight();
            float scale = Math.min(1f, (float) SIDE / Math.max(width, height));
            decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
        try {
            for (int contentSize : new int[] {512, 440, 352, 256}) {
                Bitmap square = makeSquare(original, contentSize);
                try {
                    for (int quality : new int[] {88, 72, 54, 36, 20}) {
                        byte[] bytes = compress(square, quality);
                        if (bytes.length <= STATIC_BYTES) return bytes;
                    }
                } finally {
                    square.recycle();
                }
            }
            throw new IOException("La imagen supera 100 KB tras comprimirla.");
        } finally {
            original.recycle();
        }
    }

    private static byte[] gifSticker(File source) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(source.getPath(), bounds);
        checkDimensions(bounds.outWidth, bounds.outHeight);

        Movie movie = Movie.decodeFile(source.getPath());
        if (movie == null || movie.duration() < 16) throw new IOException("El GIF debe contener animación.");
        return animate(Math.min(movie.duration(), MAX_ANIMATION_MS), (time, size) -> {
            Bitmap frame = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(frame);
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
            float scale = (float) size / Math.max(movie.width(), movie.height());
            canvas.translate((SIDE - movie.width() * scale) / 2f, (SIDE - movie.height() * scale) / 2f);
            canvas.scale(scale, scale);
            movie.setTime(time);
            movie.draw(canvas, 0, 0);
            return frame;
        });
    }

    private static byte[] videoSticker(File source) throws IOException {
        MediaMetadataRetriever video = new MediaMetadataRetriever();
        try {
            video.setDataSource(source.getPath());
            int width = Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int height = Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            long duration = Long.parseLong(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            checkDimensions(width, height);
            if (duration < 16) throw new IOException("El video es demasiado corto.");
            return animate((int) Math.min(duration, MAX_ANIMATION_MS), (time, size) -> {
                Bitmap frame = video.getScaledFrameAtTime(time * 1000L, MediaMetadataRetriever.OPTION_CLOSEST, size, size);
                if (frame == null) throw new IOException("No se pudo leer un fotograma del video.");
                try {
                    return makeSquare(frame, size);
                } finally {
                    frame.recycle();
                }
            });
        } catch (IllegalArgumentException invalid) {
            throw new IOException("El video MP4 no se pudo abrir en este dispositivo.", invalid);
        } finally {
            video.release();
        }
    }

    private static void checkDimensions(int width, int height) throws IOException {
        if (width <= 0 || height <= 0 || (long) width * height > 16_000_000L) {
            throw new IOException("El GIF o video es demasiado grande o no se puede leer.");
        }
    }

    private static Bitmap makeSquare(Bitmap bitmap, int contentSize) {
        Bitmap square = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888);
        float scale = (float) contentSize / Math.max(bitmap.getWidth(), bitmap.getHeight());
        float width = bitmap.getWidth() * scale;
        float height = bitmap.getHeight() * scale;
        float left = (SIDE - width) / 2f;
        float top = (SIDE - height) / 2f;
        new Canvas(square).drawBitmap(bitmap, null,
            new RectF(left, top, left + width, top + height), new Paint(Paint.FILTER_BITMAP_FLAG));
        return square;
    }

    private static byte[] compress(Bitmap bitmap, int quality) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        Bitmap.CompressFormat format = Build.VERSION.SDK_INT >= 30
            ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
        if (!bitmap.compress(format, quality, result)) throw new IOException("Android no pudo codificar el sticker.");
        return result.toByteArray();
    }

    private interface Frames {
        Bitmap render(int time, int size) throws IOException;
    }

    private static byte[] animate(int duration, Frames frames) throws IOException {
        // Lower the frame rate and the artwork size only if the pack limit requires it.
        for (int[] preset : new int[][] {{512, 72, 80}, {448, 60, 100}, {352, 44, 125}, {256, 30, 165}}) {
            byte[] result = encodeAnimation(duration, frames, preset[0], preset[1], preset[2]);
            if (result != null) return result;
        }
        throw new IOException("La animación supera 500 KB. Prueba con un clip más corto o una imagen más simple.");
    }

    private static byte[] encodeAnimation(int duration, Frames frames, int size, int quality, int interval) throws IOException {
        int count = Math.max(2, (duration + interval - 1) / interval);
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        boolean alpha = false;
        for (int index = 0; index < count; index++) {
            int start = duration * index / count;
            int end = duration * (index + 1) / count;
            Bitmap frame = frames.render(start, size);
            byte[] encoded;
            try {
                encoded = compress(frame, quality);
            } finally {
                frame.recycle();
            }
            byte[] encodedChunks = frameChunks(encoded);
            alpha |= tagAt(encodedChunks, 0, "ALPH");
            if (chunks.size() + encodedChunks.length + 68 > ANIMATED_BYTES) return null;

            ByteArrayOutputStream frameBody = new ByteArrayOutputStream();
            littleEndian(frameBody, 0, 3); // x
            littleEndian(frameBody, 0, 3); // y
            littleEndian(frameBody, SIDE - 1, 3);
            littleEndian(frameBody, SIDE - 1, 3);
            littleEndian(frameBody, end - start, 3);
            frameBody.write(2); // Each full frame replaces the previous frame.
            frameBody.write(encodedChunks);
            writeChunk(chunks, "ANMF", frameBody.toByteArray());
        }

        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        writeTag(payload, "WEBP");
        ByteArrayOutputStream header = new ByteArrayOutputStream();
        header.write(alpha ? 0x12 : 0x02);
        littleEndian(header, 0, 3);
        littleEndian(header, SIDE - 1, 3);
        littleEndian(header, SIDE - 1, 3);
        writeChunk(payload, "VP8X", header.toByteArray());
        writeChunk(payload, "ANIM", new byte[6]); // Transparent canvas, loop indefinitely.
        payload.write(chunks.toByteArray());
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        writeTag(result, "RIFF");
        littleEndian(result, payload.size(), 4);
        payload.writeTo(result);
        byte[] bytes = result.toByteArray();
        verifyAnimation(bytes);
        return bytes;
    }

    private static byte[] frameChunks(byte[] webp) throws IOException {
        if (!isWebp(webp)) throw new IOException("El codificador devolvió una imagen inválida.");
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        boolean hasImage = false;
        for (int start = 12; start + 8 <= webp.length;) {
            int next = chunkEnd(webp, start);
            boolean image = tagAt(webp, start, "VP8 ") || tagAt(webp, start, "VP8L");
            if (image || tagAt(webp, start, "ALPH")) result.write(webp, start, next - start);
            hasImage |= image;
            start = next;
        }
        if (!hasImage) throw new IOException("El codificador devolvió un fotograma vacío.");
        return result.toByteArray();
    }

    static void verifyAnimation(byte[] bytes) throws IOException {
        if (!isWebp(bytes) || bytes.length > ANIMATED_BYTES || readInteger(bytes, 4, 4) != bytes.length - 8) {
            throw invalidAnimation();
        }
        boolean header = false;
        boolean animation = false;
        int frames = 0;
        long duration = 0;
        int start = 12;
        while (start + 8 <= bytes.length) {
            int next = chunkEnd(bytes, start);
            int length = readInteger(bytes, start + 4, 4);
            int data = start + 8;
            if (tagAt(bytes, start, "VP8X") && length == 10) {
                header = (bytes[data] & 2) != 0
                    && readInteger(bytes, data + 4, 3) == SIDE - 1
                    && readInteger(bytes, data + 7, 3) == SIDE - 1;
            }
            if (tagAt(bytes, start, "ANIM") && length == 6) animation = true;
            if (tagAt(bytes, start, "ANMF") && length >= 16) {
                int time = readInteger(bytes, data + 12, 3);
                if (time < 8) throw invalidAnimation();
                duration += time;
                frames++;
            }
            start = next;
        }
        if (start != bytes.length || !header || !animation || frames < 2 || duration > MAX_ANIMATION_MS) {
            throw invalidAnimation();
        }
    }

    private static IOException invalidAnimation() {
        return new IOException("El WebP animado debe ser de 512 × 512, hasta 10 segundos y 500 KB. Puedes convertir un GIF o MP4.");
    }

    private static boolean isWebp(byte[] bytes) {
        return tagAt(bytes, 0, "RIFF") && tagAt(bytes, 8, "WEBP");
    }

    private static boolean tagAt(byte[] bytes, int offset, String tag) {
        if (offset + tag.length() > bytes.length) return false;
        for (int index = 0; index < tag.length(); index++) {
            if (bytes[offset + index] != tag.charAt(index)) return false;
        }
        return true;
    }

    private static int readInteger(byte[] bytes, int offset, int width) {
        int value = 0;
        for (int index = 0; index < width; index++) value |= (bytes[offset + index] & 0xff) << (8 * index);
        return value;
    }

    private static int chunkEnd(byte[] bytes, int start) throws IOException {
        int length = readInteger(bytes, start + 4, 4);
        long end = start + 8L + length + (length & 1);
        if (length < 0 || end > bytes.length) throw invalidAnimation();
        return (int) end;
    }

    private static void writeTag(ByteArrayOutputStream bytes, String tag) {
        byte[] ascii = tag.getBytes(StandardCharsets.US_ASCII);
        bytes.write(ascii, 0, ascii.length);
    }

    private static void littleEndian(ByteArrayOutputStream bytes, int value, int count) {
        for (int index = 0; index < count; index++) bytes.write(value >>> (8 * index));
    }

    private static void writeChunk(ByteArrayOutputStream target, String tag, byte[] payload) throws IOException {
        writeTag(target, tag);
        littleEndian(target, payload.length, 4);
        target.write(payload);
        if ((payload.length & 1) != 0) target.write(0);
    }
}
