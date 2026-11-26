import React from "react";
import { createRoot } from "react-dom/client";
import { detectLocale, type ExportArtifact, type LocaleCode } from "@stiksound/core";
import { WebMediaEngine } from "@stiksound/media-web";
import {
  StikSoundMinimalApp,
  type ShareOutcome,
  type ShellBridge,
  type UiLabels
} from "@stiksound/ui";
import "../../../packages/ui/src/styles.css";
import "./mobile.css";

/**
 * StikSound web / PWA shell, aimed at iPhone Safari ("Add to Home Screen").
 *
 * Differences from the Chrome extension shell:
 * - No MyInstants links: a plain web page cannot read myinstants.com (no CORS headers),
 *   and routing it through a proxy would break the "nothing leaves your device" promise.
 * - Output goes through the system share sheet (WhatsApp, Save Video, Save to Files)
 *   because iOS has no way to put a video file on the clipboard from a web page.
 * - No transparent WebM: Safari cannot encode VP9 with alpha.
 */

const isTouch = window.matchMedia?.("(pointer: coarse)").matches ?? false;

function toFile(artifact: ExportArtifact): File {
  return new File([artifact.bytes.slice().buffer], artifact.fileName, { type: artifact.mimeType });
}

function canShareFile(file: File): boolean {
  try {
    return typeof navigator.share === "function" && navigator.canShare?.({ files: [file] }) === true;
  } catch {
    return false;
  }
}

function downloadFile(file: File): void {
  const url = URL.createObjectURL(file);
  const a = document.createElement("a");
  a.href = url;
  a.download = file.name;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 30_000);
}

async function shareFile(file: File): Promise<ShareOutcome | "unsupported"> {
  if (!canShareFile(file)) return "unsupported";
  try {
    await navigator.share({ files: [file] });
    return "shared";
  } catch (err) {
    const name = (err as DOMException | undefined)?.name;
    if (name === "AbortError") return "cancelled";
    // Safari only allows share() right after a tap. Encoding takes a few seconds,
    // so the first attempt can expire; the UI then asks for one more tap.
    if (name === "NotAllowedError") return "needs-tap";
    throw err;
  }
}

/** On phones, saving goes through the share sheet when it can (Save Video / Save to Files). */
async function saveFile(file: File): Promise<void | false> {
  if (isTouch) {
    const outcome = await shareFile(file);
    if (outcome === "cancelled") return false;
    if (outcome === "shared") return;
  }
  downloadFile(file);
}

const shell: ShellBridge = {
  async shareArtifact(artifact) {
    const file = toFile(artifact);
    const outcome = await shareFile(file);
    if (outcome === "unsupported") {
      downloadFile(file);
      return "shared";
    }
    return outcome;
  },
  async saveArtifact(artifact) {
    return saveFile(toFile(artifact));
  },
  async saveProjectZip(zipBytes, suggestedName) {
    await saveFile(new File([zipBytes.slice().buffer], suggestedName, { type: "application/zip" }));
  }
};

const webWorkflow = {
  es: {
    intro: "Combina un sticker y un audio en un video cuadrado para WhatsApp. Tus archivos se procesan en tu dispositivo.",
    audio: "2. Agrega un audio",
    replaceAudio: "Cambiar audio",
    create: "3. Crear video MP4",
    rendering: "Preparando video…",
    ready: "Tu video está listo",
    help: "Cómo usarlo en WhatsApp",
    compatibility: "La opción de crear un sticker con sonido desde un video depende de tu cuenta en WhatsApp Beta para Android.",
    gallery: "Guarda el MP4 en la galería de tu teléfono.",
    createSticker: "En un chat de WhatsApp, abre Stickers, toca Crear (+) y elige el video de la galería.",
    videoFallback: "En WhatsApp normal, toca Compartir y elige WhatsApp. Si no aparece, guarda el MP4 y adjúntalo en el chat como video.",
    forkCredit: "Fork de",
    authorCredit: " · Adaptado por Arturo Vela"
  },
  en: {
    intro: "Combine a sticker and audio into a square video for WhatsApp. Your files are processed on your device.",
    audio: "2. Add audio",
    replaceAudio: "Replace audio",
    create: "3. Create MP4 video",
    rendering: "Creating video…",
    ready: "Your video is ready",
    help: "How to use it in WhatsApp",
    compatibility: "Creating a sound sticker from a video depends on your WhatsApp Beta account on Android.",
    gallery: "Save the MP4 to your phone’s gallery.",
    createSticker: "In a WhatsApp chat, open Stickers, tap Create (+), and select the video from your gallery.",
    videoFallback: "With regular WhatsApp, tap Share and choose WhatsApp. If it doesn’t appear, save the MP4 and attach it to a chat as a video.",
    forkCredit: "Fork of",
    authorCredit: " · Adapted by Arturo Vela"
  }
};

const webLabels: Record<LocaleCode, Partial<UiLabels>> = {
  es: {
    exportTooltip: "Previsualizar el video MP4",
    exportDisabledMissingAudio: "Agrega un archivo de audio",
    audioPickBtn: "Elegir audio",
    copyAgainBtn: "Compartir",
    downloadTooltip: "Más formatos",
    downloadBtnLabel: "Guardar MP4",
    downloadChooseFormat: "Elige qué guardar:",
    downloadFmtMp4: "Video MP4 (5s / 10s)",
    exportSuccessVideo: "MP4 listo. Si lo descargaste, búscalo en Descargas.",
    aboutRights:
      "Versión web. Todo se procesa en tu teléfono; nada se sube a internet. Para usar un sonido de MyInstants, descárgalo primero desde Safari y luego elígelo con el botón de audio. El video dura como máximo 5 o 10 segundos, según el botón de la barra (por defecto, 10).",
    ...(isTouch
      ? {
          stickerDropTitle: "1. Elige tu sticker",
          stickerDropHint: "Imagen, GIF o video corto de tu galería.",
          hoverCropHint: "Arrastra para encuadrar"
        }
      : { stickerDropTitle: "1. Elige tu sticker", stickerDropHint: "Abre, arrastra o pega una imagen, GIF o video corto." })
  },
  en: {
    exportTooltip: "Preview the MP4 video",
    exportDisabledMissingAudio: "Add an audio file",
    audioPickBtn: "Choose audio",
    copyAgainBtn: "Share",
    downloadTooltip: "More formats",
    downloadBtnLabel: "Save MP4",
    downloadChooseFormat: "Choose what to save:",
    downloadFmtMp4: "MP4 video (5s / 10s)",
    exportSuccessVideo: "MP4 ready. If you downloaded it, look in Downloads.",
    aboutRights:
      "Web version. Everything runs on your phone; nothing is uploaded. To use a MyInstants sound, download it in Safari first, then pick it with the sound button. The video is at most 5 or 10 seconds, chosen with the bar button (10 by default).",
    ...(isTouch
      ? {
          stickerDropTitle: "1. Choose your sticker",
          stickerDropHint: "Image, GIF or short video from your gallery.",
          hoverCropHint: "Drag to frame"
        }
      : { stickerDropTitle: "1. Choose your sticker", stickerDropHint: "Open, drop or paste an image, GIF or short video." })
  },
  pt: {
    exportTooltip: "Criar o vídeo e compartilhar",
    exportDisabledMissingAudio: "Adicione um áudio (MP3, M4A, WAV)",
    audioPickBtn: "🎵 Escolher áudio (MP3, M4A, WAV)",
    copyAgainBtn: "Compartilhar",
    downloadTooltip: "Salvar",
    downloadBtnLabel: "Salvar",
    downloadChooseFormat: "Escolha o que salvar:",
    downloadFmtMp4: "Vídeo MP4 (5s / 10s)",
    exportSuccessVideo:
      "Pronto (Arquivos → Downloads). Hoje, enviar o MP4 como figurinha com som só funciona diretamente no Android com WhatsApp Beta (não no PC, Web nem iPhone).",
    aboutRights:
      "Versão web. Tudo é processado no seu aparelho; nada é enviado à internet. Para usar um som do MyInstants, baixe o arquivo primeiro e escolha-o pelo botão de áudio. O vídeo dura no máximo 5 ou 10 segundos (10 por padrão).",
    ...(isTouch
      ? {
          stickerDropTitle: "Toque para escolher seu sticker",
          stickerDropHint: "Foto, GIF ou vídeo curto de Fotos ou Arquivos",
          hoverCropHint: "Arraste para enquadrar"
        }
      : { stickerDropHint: "Arraste ou clique: PNG, GIF, WebP, JPG ou vídeo curto (MP4, MOV)" })
  },
  fr: {
    exportTooltip: "Créer la vidéo et la partager",
    exportDisabledMissingAudio: "Ajoutez un audio (MP3, M4A, WAV)",
    audioPickBtn: "🎵 Choisir un son (MP3, M4A, WAV)",
    copyAgainBtn: "Partager",
    downloadTooltip: "Enregistrer",
    downloadBtnLabel: "Enregistrer",
    downloadChooseFormat: "Choisissez quoi enregistrer :",
    downloadFmtMp4: "Vidéo MP4 (5s / 10s)",
    exportSuccessVideo: "Terminé. Si vous n'avez pas choisi d'emplacement, vérifiez Fichiers → Téléchargements.",
    aboutRights:
      "Version web. Tout est traité sur votre appareil ; rien n'est envoyé en ligne. Pour utiliser un son MyInstants, téléchargez-le d'abord puis sélectionnez-le avec le bouton audio. Durée max : 5 ou 10 s (10 par défaut).",
    ...(isTouch
      ? {
          stickerDropTitle: "Touchez pour choisir votre sticker",
          stickerDropHint: "Photo, GIF ou courte vidéo depuis Photos ou Fichiers",
          hoverCropHint: "Glissez pour cadrer"
        }
      : { stickerDropHint: "Déposez ou cliquez : PNG, GIF, WebP, JPG ou courte vidéo (MP4, MOV)" })
  },
  de: {
    exportTooltip: "Video erstellen und teilen",
    exportDisabledMissingAudio: "Ton hinzufügen (MP3, M4A, WAV)",
    audioPickBtn: "🎵 Ton wählen (MP3, M4A, WAV)",
    copyAgainBtn: "Teilen",
    downloadTooltip: "Speichern",
    downloadBtnLabel: "Speichern",
    downloadChooseFormat: "Speicherformat wählen:",
    downloadFmtMp4: "MP4-Video (5s / 10s)",
    exportSuccessVideo: "Fertig. Falls kein Ort gewählt wurde, schau unter Dateien → Downloads nach.",
    aboutRights:
      "Web-Version. Alles läuft lokal auf deinem Gerät; nichts wird hochgeladen. Für MyInstants-Sounds lade die MP3-Datei zuerst herunter und wähle sie über den Audio-Button. Maximale Videolänge: 5 oder 10 Sekunden (Standard: 10).",
    ...(isTouch
      ? {
          stickerDropTitle: "Tippe, um deinen Sticker zu wählen",
          stickerDropHint: "Foto, GIF oder kurzes Video aus Fotos oder Dateien",
          hoverCropHint: "Zum Zuschneiden ziehen"
        }
      : { stickerDropHint: "Ablegen oder klicken: PNG, GIF, WebP, JPG oder kurzes Video (MP4, MOV)" })
  },
  it: {
    exportTooltip: "Crea il video e condividilo",
    exportDisabledMissingAudio: "Aggiungi un audio (MP3, M4A, WAV)",
    audioPickBtn: "🎵 Scegli audio (MP3, M4A, WAV)",
    copyAgainBtn: "Condividi",
    downloadTooltip: "Salva",
    downloadBtnLabel: "Salva",
    downloadChooseFormat: "Scegli cosa salvare:",
    downloadFmtMp4: "Video MP4 (5s / 10s)",
    exportSuccessVideo: "Fatto. Se non hai scelto una cartella, guarda in File → Download.",
    aboutRights:
      "Versione web. Tutto viene elaborato sul dispositivo; nulla viene caricato online. Per usare un audio di MyInstants, scaricalo prima e selezionalo dal pulsante audio. Durata massima: 5 o 10 secondi (10 predefinito).",
    ...(isTouch
      ? {
          stickerDropTitle: "Tocca per scegliere lo sticker",
          stickerDropHint: "Foto, GIF o breve video da Foto o File",
          hoverCropHint: "Trascina per inquadrare"
        }
      : { stickerDropHint: "Trascina o clicca: PNG, GIF, WebP, JPG o breve video (MP4, MOV)" })
  },
  ru: {
    exportTooltip: "Создать видео и поделиться",
    exportDisabledMissingAudio: "Добавьте аудио (MP3, M4A, WAV)",
    audioPickBtn: "🎵 Выбрать звук (MP3, M4A, WAV)",
    copyAgainBtn: "Поделиться",
    downloadTooltip: "Сохранить",
    downloadBtnLabel: "Сохранить",
    downloadChooseFormat: "Выберите, что сохранить:",
    downloadFmtMp4: "Видео MP4 (5 с / 10 с)",
    exportSuccessVideo: "Готово. Если место не выбрано, проверьте Файлы → Загрузки.",
    aboutRights:
      "Веб-версия. Всё обрабатывается на вашем устройстве; ничего не загружается в сеть. Чтобы использовать звук с MyInstants, сначала скачайте его и выберите кнопкой аудио. Максимум 5 или 10 с (по умолчанию 10).",
    ...(isTouch
      ? {
          stickerDropTitle: "Нажмите, чтобы выбрать стикер",
          stickerDropHint: "Фото, GIF или короткое видео из Фото или Файлов",
          hoverCropHint: "Потяните для кадрирования"
        }
      : { stickerDropHint: "Перетащите или нажмите: PNG, GIF, WebP, JPG или короткое видео (MP4, MOV)" })
  },
  zh: {
    exportTooltip: "生成视频并分享",
    exportDisabledMissingAudio: "请添加音频（MP3、M4A、WAV）",
    audioPickBtn: "🎵 选择音频（MP3、M4A、WAV）",
    copyAgainBtn: "分享",
    downloadTooltip: "保存",
    downloadBtnLabel: "保存",
    downloadChooseFormat: "选择保存内容：",
    downloadFmtMp4: "MP4 视频（5 秒 / 10 秒）",
    exportSuccessVideo: "完成。若未选择保存位置，请在“文件 → 下载”中查看。",
    aboutRights:
      "网页版。所有处理均在本地设备完成，不会上传任何数据。如需使用 MyInstants 音效，请先在浏览器中下载后，再通过音频按钮选择。最长 5 秒或 10 秒（默认 10 秒）。",
    ...(isTouch
      ? {
          stickerDropTitle: "轻点以选择贴纸",
          stickerDropHint: "从“照片”或“文件”选择图片、GIF 或短视频",
          hoverCropHint: "拖动以调整构图"
        }
      : { stickerDropHint: "拖入或点击：PNG、GIF、WebP、JPG 或短视频 (MP4, MOV)" })
  },
  ar: {
    exportTooltip: "إنشاء الفيديو ومشاركته",
    exportDisabledMissingAudio: "أضف ملفًا صوتيًا (MP3, M4A, WAV)",
    audioPickBtn: "🎵 اختر صوتًا (MP3, M4A, WAV)",
    copyAgainBtn: "مشاركة",
    downloadTooltip: "حفظ",
    downloadBtnLabel: "حفظ",
    downloadChooseFormat: "اختر ما تريد حفظه:",
    downloadFmtMp4: "فيديو MP4 (5 أو 10 ثوانٍ)",
    exportSuccessVideo: "تم. إذا لم تختر مكانًا للحفظ، فابحث في الملفات ← التنزيلات.",
    aboutRights:
      "نسخة الويب. تتم المعالجة بالكامل على جهازك ولا يُرفع شيء إلى الإنترنت. لاستخدام صوت من MyInstants، نزّله أولاً ثم اختره عبر زر الصوت. المدة القصوى 5 أو 10 ثوانٍ (10 افتراضيًا).",
    ...(isTouch
      ? {
          stickerDropTitle: "اضغط لاختيار الملصق",
          stickerDropHint: "صورة أو GIF أو فيديو قصير من الصور أو الملفات",
          hoverCropHint: "اسحب لضبط الإطار"
        }
      : { stickerDropHint: "أسقط أو انقر: PNG أو GIF أو WebP أو JPG أو فيديو قصير (MP4, MOV)" })
  }
};

const locale: LocaleCode = detectLocale(navigator.language);

createRoot(document.getElementById("root")!).render(
  <React.StrictMode>
    <StikSoundMinimalApp
      engine={new WebMediaEngine()}
      providers={[]}
      shell={shell}
      initialLocale={locale}
      platform={{ transparentVideo: false, myInstantsUrl: false, videoStickers: true }}
      labelOverrides={webLabels}
      webWorkflow={webWorkflow}
    />
  </React.StrictMode>
);

if ("serviceWorker" in navigator && import.meta.env.PROD && window.isSecureContext) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("./sw.js").catch(() => undefined);
  });
}
