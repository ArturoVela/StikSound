package com.velaarturo.stiksound;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final int PICK = 10;
    private static final int WHATSAPP = 20;
    private static final int BG = Color.rgb(8, 11, 18);
    private static final int PANEL = Color.rgb(18, 23, 34);
    private static final int BORDER = Color.rgb(43, 50, 64);
    private static final int TEXT = Color.rgb(247, 249, 252);
    private static final int MUTED = Color.rgb(173, 182, 198);
    private static final int GREEN = Color.rgb(37, 211, 102);

    private final ExecutorService converter = Executors.newSingleThreadExecutor();
    private PackStore.Kind kind = PackStore.Kind.STATIC;
    private boolean busy;
    private Button normals;
    private Button animated;
    private Button add;
    private Button whatsapp;
    private TextView progress;
    private TextView summary;
    private GridLayout previews;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null && state.getBoolean("animated")) kind = PackStore.Kind.ANIMATED;

        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((view, systemInsets) -> {
                Insets safe = systemInsets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return systemInsets;
            });
        }

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(16), dp(20), dp(24));
        scroll.addView(column, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(12), dp(8), dp(12), dp(8));
        header.setBackground(surface(PANEL, BORDER));
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.stiksound);
        header.addView(mark, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView wordmark = text("StikSound Vela", 16, TEXT, true);
        LinearLayout.LayoutParams wordmarkSize = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        wordmarkSize.setMarginStart(dp(8));
        header.addView(wordmark, wordmarkSize);
        append(column, header, 0);

        append(column, text("Crea stickers para WhatsApp", 31, TEXT, true), 22);
        append(column, text("Convierte tus archivos en un paquete de stickers normales o animados. Todo se procesa en tu teléfono.", 16, MUTED, false), 8);

        LinearLayout tabs = new LinearLayout(this);
        normals = button("Normales");
        animated = button("Animados");
        LinearLayout.LayoutParams normalSize = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        normalSize.setMarginEnd(dp(8));
        tabs.addView(normals, normalSize);
        tabs.addView(animated, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        normals.setOnClickListener(view -> switchTo(PackStore.Kind.STATIC));
        animated.setOnClickListener(view -> switchTo(PackStore.Kind.ANIMATED));
        append(column, tabs, 18);

        summary = text("", 15, MUTED, false);
        append(column, summary, 12);

        previews = new GridLayout(this);
        append(column, previews, 8);

        add = button("");
        add.setOnClickListener(view -> pickFiles());
        append(column, add, 10);

        whatsapp = button("Añadir a WhatsApp");
        whatsapp.setOnClickListener(view -> addToWhatsApp());
        append(column, whatsapp, 10);

        progress = text("", 14, MUTED, false);
        progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        progress.setVisibility(View.GONE);
        append(column, progress, 10);

        Button audio = button("Editor con audio · MP4");
        audio.setOnClickListener(view -> openAudioEditor());
        append(column, audio, 22);
        append(column, text("StikSound Vela · Arturo Vela", 13, MUTED, false), 16);
        setContentView(scroll);
        refresh();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("animated", kind.animated);
        super.onSaveInstanceState(state);
    }

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        refresh();
    }

    @Override protected void onDestroy() {
        converter.shutdown();
        super.onDestroy();
    }

    private void switchTo(PackStore.Kind next) {
        kind = next;
        showStatus(null);
        refresh();
    }

    private void pickFiles() {
        if (busy) return;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType(kind.animated ? "*/*" : "image/*");
        if (kind.animated) {
            picker.putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"image/gif", "image/webp", "video/mp4"});
        }
        picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(picker, PICK);
        } catch (ActivityNotFoundException error) {
            showStatus("El selector de archivos no está disponible.");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == WHATSAPP) {
            String rejection = data == null ? null : data.getStringExtra("validation_error");
            if (rejection != null && !rejection.trim().isEmpty()) {
                showStatus("WhatsApp devolvió este error: " + rejection);
            } else if (result == RESULT_OK) {
                showStatus("Paquete añadido. Búscalo en la bandeja de stickers de WhatsApp.");
            }
            return;
        }
        if (request != PICK || result != RESULT_OK || data == null || busy) return;
        Set<Uri> files = new LinkedHashSet<>();
        if (data.getData() != null) files.add(data.getData());
        ClipData batch = data.getClipData();
        if (batch != null) {
            for (int i = 0; i < batch.getItemCount(); i++) {
                Uri uri = batch.getItemAt(i).getUri();
                if (uri != null) files.add(uri);
            }
        }
        if (files.isEmpty()) return;
        importStickers(files);
    }

    private void importStickers(Set<Uri> files) {
        PackStore.Kind destination = kind;
        busy = true;
        showStatus("Preparando stickers…");
        refresh();

        converter.execute(() -> {
            int saved = 0;
            String lastError = null;
            for (Uri uri : files) {
                try {
                    if (PackStore.read(this, destination).files.size() >= PackStore.MAX_STICKERS) {
                        lastError = "El paquete alcanzó 30 stickers.";
                        break;
                    }
                    byte[] sticker = StickerMedia.convert(this, uri, destination);
                    PackStore.add(this, destination, sticker);
                    saved++;
                } catch (IOException error) {
                    lastError = error instanceof android.graphics.ImageDecoder.DecodeException
                        ? "La imagen no se pudo leer. Prueba con un PNG, JPG o WebP."
                        : error.getLocalizedMessage();
                } catch (RuntimeException invalid) {
                    lastError = "El archivo no se pudo convertir en este dispositivo.";
                }
            }
            String message = saved == 0 ? "" : saved == 1 ? "1 sticker añadido." : saved + " stickers añadidos.";
            if (lastError != null) message = message.isEmpty() ? lastError : message + " " + lastError;
            String status = message;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                busy = false;
                showStatus(status);
                refresh();
            });
        });
    }

    static Intent whatsappIntent(Context context, PackStore.Kind kind) {
        return new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
            .putExtra("sticker_pack_id", kind.id)
            .putExtra("sticker_pack_authority", StickerProvider.authority(context))
            .putExtra("sticker_pack_name", kind.title);
    }

    private void addToWhatsApp() {
        try {
            if (PackStore.read(this, kind).files.size() < PackStore.MIN_STICKERS) return;
            Intent intent = whatsappIntent(this, kind);
            Intent personal = new Intent(intent).setPackage("com.whatsapp");
            Intent business = new Intent(intent).setPackage("com.whatsapp.w4b");
            if (personal.resolveActivity(getPackageManager()) != null && business.resolveActivity(getPackageManager()) != null) {
                new AlertDialog.Builder(this)
                    .setTitle("Añadir paquete a")
                    .setItems(new String[] {"WhatsApp", "WhatsApp Business"}, (dialog, choice) ->
                        launchWhatsApp(choice == 0 ? personal : business))
                    .show();
            } else if (personal.resolveActivity(getPackageManager()) != null) {
                launchWhatsApp(personal);
            } else {
                launchWhatsApp(business);
            }
        } catch (IOException error) {
            showStatus("No se pudo abrir el paquete. Vuelve a intentarlo.");
        }
    }

    private void launchWhatsApp(Intent intent) {
        try {
            startActivityForResult(intent, WHATSAPP);
        } catch (ActivityNotFoundException error) {
            showStatus("Instala o actualiza WhatsApp en este dispositivo para añadir el paquete.");
        }
    }

    private void openAudioEditor() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://sound.wpp.velaarturo.com/")));
        } catch (ActivityNotFoundException error) {
            showStatus("Abre sound.wpp.velaarturo.com en el navegador para crear un video con audio.");
        }
    }

    private void refresh() {
        styleButton(normals, !kind.animated, !busy);
        styleButton(animated, kind.animated, !busy);
        normals.setSelected(!kind.animated);
        animated.setSelected(kind.animated);
        add.setText(kind.animated ? "Agregar GIF, WebP o MP4" : "Agregar imágenes");
        previews.removeAllViews();
        int count = 0;
        try {
            PackStore.Pack pack = PackStore.read(this, kind);
            count = pack.files.size();
            int columns = getResources().getConfiguration().screenWidthDp >= 540 ? 6 : 4;
            previews.setColumnCount(columns);
            for (int index = 0; index < count; index++) addThumbnail(pack.files.get(index), index, columns);
        } catch (IOException error) {
            showStatus("No se pudo leer el paquete guardado.");
        }
        int missing = PackStore.MIN_STICKERS - count;
        String format = kind.animated ? "GIF, WebP animado o MP4" : "Imágenes PNG, JPG o WebP";
        String hint = missing > 0 ? " · Faltan " + missing + " para añadir el paquete" : " · Listo para WhatsApp";
        summary.setText(format + "\n" + count + " de 30 stickers" + hint);
        styleButton(add, false, !busy && count < PackStore.MAX_STICKERS);
        styleButton(whatsapp, true, !busy && count >= PackStore.MIN_STICKERS);
    }

    private void addThumbnail(String name, int index, int columns) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 4;
        Bitmap thumbnail = BitmapFactory.decodeFile(PackStore.sticker(this, kind, name).getPath(), options);
        ImageView image = new ImageView(this);
        image.setImageBitmap(thumbnail);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setPadding(dp(4), dp(4), dp(4), dp(4));
        image.setBackground(surface(PANEL, BORDER));
        image.setContentDescription("Sticker " + (index + 1) + ". Toca para ver opciones.");
        image.setOnClickListener(view -> showSticker(name, index));

        GridLayout.LayoutParams size = new GridLayout.LayoutParams(
            GridLayout.spec(index / columns), GridLayout.spec(index % columns, 1f));
        size.width = 0;
        size.height = dp(64);
        size.setMargins(dp(3), dp(3), dp(3), dp(3));
        previews.addView(image, size);
    }

    private void showSticker(String name, int index) {
        if (busy) return;
        PackStore.Kind selected = kind;
        ImageView image = new ImageView(this);
        image.setAdjustViewBounds(true);
        image.setMaxHeight(dp(280));
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        try {
            android.graphics.drawable.Drawable sticker = android.graphics.ImageDecoder.decodeDrawable(
                android.graphics.ImageDecoder.createSource(PackStore.sticker(this, selected, name)));
            image.setImageDrawable(sticker);
            if (sticker instanceof android.graphics.drawable.AnimatedImageDrawable) {
                ((android.graphics.drawable.AnimatedImageDrawable) sticker).start();
            }
        } catch (IOException error) {
            showStatus("No se pudo cargar la vista previa.");
            return;
        }

        new AlertDialog.Builder(this)
            .setTitle("Sticker " + (index + 1))
            .setView(image)
            .setNegativeButton("Quitar", (dialog, choice) -> {
                try {
                    PackStore.remove(this, selected, name);
                    showStatus("Sticker quitado del paquete.");
                    refresh();
                } catch (IOException error) {
                    showStatus("No se pudo quitar el sticker.");
                }
            })
            .setPositiveButton("Cerrar", null)
            .show();
    }

    private void showStatus(String message) {
        progress.setText(message);
        progress.setVisibility(message == null || message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private TextView text(String content, float size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(content);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private Button button(String label) {
        Button view = new Button(this);
        view.setText(label);
        view.setAllCaps(false);
        view.setMinHeight(dp(48));
        view.setPadding(dp(12), dp(10), dp(12), dp(10));
        styleButton(view, false, true);
        return view;
    }

    private void styleButton(Button button, boolean primary, boolean enabled) {
        button.setEnabled(enabled);
        button.setTextColor(primary && enabled ? BG : enabled ? TEXT : MUTED);
        button.setBackground(surface(primary && enabled ? GREEN : PANEL, primary && enabled ? GREEN : BORDER));
    }

    private GradientDrawable surface(int fill, int stroke) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setStroke(dp(1), stroke);
        background.setCornerRadius(dp(6));
        return background;
    }

    private void append(LinearLayout container, View child, int gap) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        position.topMargin = dp(gap);
        container.addView(child, position);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
