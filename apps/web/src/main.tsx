import React, { useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import {
  LOCALE_NATIVE_NAMES,
  SUPPORTED_LOCALES,
  detectLocale,
  type ExportArtifact,
  type LocaleCode
} from "@stiksound/core";
import { WebMediaEngine } from "@stiksound/media-web";
import {
  StikSoundMinimalApp,
  type ShareOutcome,
  type ShellBridge,
  type UiLabels
} from "@stiksound/ui";
import "../../../packages/ui/src/styles.css";
import "./mobile.css";
import { webCopy } from "./workflow-labels";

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
          stickerDropHint: "Imagen, GIF o video corto de tu galería.",
          hoverCropHint: "Arrastra para encuadrar"
        }
      : { stickerDropHint: "Abre, arrastra o pega una imagen, GIF o video corto." })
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
          stickerDropHint: "Image, GIF or short video from your gallery.",
          hoverCropHint: "Drag to frame"
        }
      : { stickerDropHint: "Open, drop or paste an image, GIF or short video." })
  },
  pt: {
    exportTooltip: "Criar o vídeo e compartilhar",
    exportDisabledMissingAudio: "Adicione um áudio (MP3, M4A, WAV)",
    audioPickBtn: "Escolher áudio",
    copyAgainBtn: "Compartilhar",
    downloadTooltip: "Salvar",
    downloadBtnLabel: "Salvar MP4",
    downloadChooseFormat: "Escolha o que salvar:",
    downloadFmtMp4: "Vídeo MP4 (5s / 10s)",
    exportSuccessVideo:
      "Pronto (Arquivos → Downloads). Hoje, enviar o MP4 como figurinha com som só funciona diretamente no Android com WhatsApp Beta (não no PC, Web nem iPhone).",
    aboutRights:
      "Versão web. Tudo é processado no seu aparelho; nada é enviado à internet. Para usar um som do MyInstants, baixe o arquivo primeiro e escolha-o pelo botão de áudio. O vídeo dura no máximo 5 ou 10 segundos (10 por padrão).",
    ...(isTouch
      ? {
          stickerDropHint: "Foto, GIF ou vídeo curto de Fotos ou Arquivos",
          hoverCropHint: "Arraste para enquadrar"
        }
      : { stickerDropHint: "Arraste ou clique: PNG, GIF, WebP, JPG ou vídeo curto (MP4, MOV)" })
  },
  fr: {
    exportTooltip: "Créer la vidéo et la partager",
    exportDisabledMissingAudio: "Ajoutez un audio (MP3, M4A, WAV)",
    audioPickBtn: "Choisir un son",
    copyAgainBtn: "Partager",
    downloadTooltip: "Enregistrer",
    downloadBtnLabel: "Enregistrer MP4",
    downloadChooseFormat: "Choisissez quoi enregistrer :",
    downloadFmtMp4: "Vidéo MP4 (5s / 10s)",
    exportSuccessVideo: "Terminé. Si vous n'avez pas choisi d'emplacement, vérifiez Fichiers → Téléchargements.",
    aboutRights:
      "Version web. Tout est traité sur votre appareil ; rien n'est envoyé en ligne. Pour utiliser un son MyInstants, téléchargez-le d'abord puis sélectionnez-le avec le bouton audio. Durée max : 5 ou 10 s (10 par défaut).",
    ...(isTouch
      ? {
          stickerDropHint: "Photo, GIF ou courte vidéo depuis Photos ou Fichiers",
          hoverCropHint: "Glissez pour cadrer"
        }
      : { stickerDropHint: "Déposez ou cliquez : PNG, GIF, WebP, JPG ou courte vidéo (MP4, MOV)" })
  },
  de: {
    exportTooltip: "Video erstellen und teilen",
    exportDisabledMissingAudio: "Ton hinzufügen (MP3, M4A, WAV)",
    audioPickBtn: "Ton wählen",
    copyAgainBtn: "Teilen",
    downloadTooltip: "Speichern",
    downloadBtnLabel: "Speichern MP4",
    downloadChooseFormat: "Speicherformat wählen:",
    downloadFmtMp4: "MP4-Video (5s / 10s)",
    exportSuccessVideo: "Fertig. Falls kein Ort gewählt wurde, schau unter Dateien → Downloads nach.",
    aboutRights:
      "Web-Version. Alles läuft lokal auf deinem Gerät; nichts wird hochgeladen. Für MyInstants-Sounds lade die MP3-Datei zuerst herunter und wähle sie über den Audio-Button. Maximale Videolänge: 5 oder 10 Sekunden (Standard: 10).",
    ...(isTouch
      ? {
          stickerDropHint: "Foto, GIF oder kurzes Video aus Fotos oder Dateien",
          hoverCropHint: "Zum Zuschneiden ziehen"
        }
      : { stickerDropHint: "Ablegen oder klicken: PNG, GIF, WebP, JPG oder kurzes Video (MP4, MOV)" })
  },
  it: {
    exportTooltip: "Crea il video e condividilo",
    exportDisabledMissingAudio: "Aggiungi un audio (MP3, M4A, WAV)",
    audioPickBtn: "Scegli audio",
    copyAgainBtn: "Condividi",
    downloadTooltip: "Salva",
    downloadBtnLabel: "Salva MP4",
    downloadChooseFormat: "Scegli cosa salvare:",
    downloadFmtMp4: "Video MP4 (5s / 10s)",
    exportSuccessVideo: "Fatto. Se non hai scelto una cartella, guarda in File → Download.",
    aboutRights:
      "Versione web. Tutto viene elaborato sul dispositivo; nulla viene caricato online. Per usare un audio di MyInstants, scaricalo prima e selezionalo dal pulsante audio. Durata massima: 5 o 10 secondi (10 predefinito).",
    ...(isTouch
      ? {
          stickerDropHint: "Foto, GIF o breve video da Foto o File",
          hoverCropHint: "Trascina per inquadrare"
        }
      : { stickerDropHint: "Trascina o clicca: PNG, GIF, WebP, JPG o breve video (MP4, MOV)" })
  },
  ru: {
    exportTooltip: "Создать видео и поделиться",
    exportDisabledMissingAudio: "Добавьте аудио (MP3, M4A, WAV)",
    audioPickBtn: "Выбрать звук",
    copyAgainBtn: "Поделиться",
    downloadTooltip: "Сохранить",
    downloadBtnLabel: "Сохранить MP4",
    downloadChooseFormat: "Выберите, что сохранить:",
    downloadFmtMp4: "Видео MP4 (5 с / 10 с)",
    exportSuccessVideo: "Готово. Если место не выбрано, проверьте Файлы → Загрузки.",
    aboutRights:
      "Веб-версия. Всё обрабатывается на вашем устройстве; ничего не загружается в сеть. Чтобы использовать звук с MyInstants, сначала скачайте его и выберите кнопкой аудио. Максимум 5 или 10 с (по умолчанию 10).",
    ...(isTouch
      ? {
          stickerDropHint: "Фото, GIF или короткое видео из Фото или Файлов",
          hoverCropHint: "Потяните для кадрирования"
        }
      : { stickerDropHint: "Перетащите или нажмите: PNG, GIF, WebP, JPG или короткое видео (MP4, MOV)" })
  },
  zh: {
    exportTooltip: "生成视频并分享",
    exportDisabledMissingAudio: "请添加音频（MP3、M4A、WAV）",
    audioPickBtn: "选择音频",
    copyAgainBtn: "分享",
    downloadTooltip: "保存",
    downloadBtnLabel: "保存 MP4",
    downloadChooseFormat: "选择保存内容：",
    downloadFmtMp4: "MP4 视频（5 秒 / 10 秒）",
    exportSuccessVideo: "完成。若未选择保存位置，请在“文件 → 下载”中查看。",
    aboutRights:
      "网页版。所有处理均在本地设备完成，不会上传任何数据。如需使用 MyInstants 音效，请先在浏览器中下载后，再通过音频按钮选择。最长 5 秒或 10 秒（默认 10 秒）。",
    ...(isTouch
      ? {
          stickerDropHint: "从“照片”或“文件”选择图片、GIF 或短视频",
          hoverCropHint: "拖动以调整构图"
        }
      : { stickerDropHint: "拖入或点击：PNG、GIF、WebP、JPG 或短视频 (MP4, MOV)" })
  },
  ar: {
    exportTooltip: "إنشاء الفيديو ومشاركته",
    exportDisabledMissingAudio: "أضف ملفًا صوتيًا (MP3, M4A, WAV)",
    audioPickBtn: "اختر صوتًا",
    copyAgainBtn: "مشاركة",
    downloadTooltip: "حفظ",
    downloadBtnLabel: "حفظ MP4",
    downloadChooseFormat: "اختر ما تريد حفظه:",
    downloadFmtMp4: "فيديو MP4 (5 أو 10 ثوانٍ)",
    exportSuccessVideo: "تم. إذا لم تختر مكانًا للحفظ، فابحث في الملفات ← التنزيلات.",
    aboutRights:
      "نسخة الويب. تتم المعالجة بالكامل على جهازك ولا يُرفع شيء إلى الإنترنت. لاستخدام صوت من MyInstants، نزّله أولاً ثم اختره عبر زر الصوت. المدة القصوى 5 أو 10 ثوانٍ (10 افتراضيًا).",
    ...(isTouch
      ? {
          stickerDropHint: "صورة أو GIF أو فيديو قصير من الصور أو الملفات",
          hoverCropHint: "اسحب لضبط الإطار"
        }
      : { stickerDropHint: "أسقط أو انقر: PNG أو GIF أو WebP أو JPG أو فيديو قصير (MP4, MOV)" })
  }
};

const LOCALE_KEY = "stiksound-web-language";
const LOCALE_FLAGS: Record<LocaleCode, string> = {
  es: "🇵🇪",
  en: "🇺🇸",
  pt: "🇧🇷",
  fr: "🇫🇷",
  de: "🇩🇪",
  it: "🇮🇹",
  ru: "🇷🇺",
  zh: "🇨🇳",
  ar: "🇸🇦"
};
const PROJECTS = [
  { name: "PDF", url: "https://pdf.velaarturo.com/" },
  { name: "Textos", url: "https://textos.velaarturo.com/" },
  { name: "Explora San Martín", url: "https://explora.velaarturo.com/" }
];
const engine = new WebMediaEngine();
const platform = { transparentVideo: false, myInstantsUrl: false, videoStickers: true };

function WebApp() {
  const [locale, setLocale] = useState(() => {
    try {
      return detectLocale(localStorage.getItem(LOCALE_KEY) ?? navigator.language);
    } catch {
      return detectLocale(navigator.language);
    }
  });
  const copy = webCopy[locale];
  const direction = locale === "ar" ? "rtl" : "ltr";

  useEffect(() => {
    document.documentElement.lang = locale;
    document.documentElement.dir = direction;
  }, [locale, direction]);

  return (
    <div className="stik-site" dir={direction} lang={locale}>
      <header className="stik-site-header">
        <a className="stik-site-brand" href="#editor">
          <img src={import.meta.env.BASE_URL + "icons/favicon-32.png"} width="32" height="32" alt="" />
          StikSound Vela
        </a>
        <label className="stik-language">
          <span className="stik-language-flag" aria-hidden="true">{LOCALE_FLAGS[locale]}</span>
          <span aria-hidden="true">{LOCALE_NATIVE_NAMES[locale]}</span>
          <select
            aria-label={copy.language}
            data-testid="language-select"
            value={locale}
            onChange={(event) => {
              const nextLocale = detectLocale(event.currentTarget.value);
              setLocale(nextLocale);
              try {
                localStorage.setItem(LOCALE_KEY, nextLocale);
              } catch {
                // Language can still change for this page when storage is unavailable.
              }
            }}
          >
            {SUPPORTED_LOCALES.map((code) => (
              <option key={code} value={code} lang={code} dir={code === "ar" ? "rtl" : "ltr"}>
                {LOCALE_NATIVE_NAMES[code]}
              </option>
            ))}
          </select>
        </label>
      </header>

      <main id="editor" className="stik-site-layout">
        <div className="stik-site-intro">
          <h1>{copy.headline}</h1>
          <p>{copy.intro}</p>
          <a className="stik-android-link" href="https://github.com/ArturoVela/StikSound/releases/latest">
            {copy.android}
          </a>
        </div>
        <StikSoundMinimalApp
          engine={engine}
          shell={shell}
          locale={locale}
          platform={platform}
          labelOverrides={webLabels}
          webWorkflow={webCopy}
        />
      </main>

      <footer className="stik-site-footer">
        <div className="stik-footer-content">
          <div className="stik-footer-grid">
            <div className="stik-footer-brand">
              <a href="https://velaarturo.com/">Arturo Vela <span>· Perú</span></a>
              <a href="mailto:dev@velaarturo.com">dev@velaarturo.com</a>
            </div>
            <nav className="stik-footer-links" aria-label={copy.projects}>
              <h2>{copy.projects}</h2>
              {PROJECTS.map(({ name, url }) => <a key={url} href={url}>{name}</a>)}
              <a className="stik-footer-more" href={locale === "es" ? "https://velaarturo.com/es/proyectos" : "https://velaarturo.com/en/projects"}>
                {copy.allProjects}
              </a>
            </nav>
            <nav className="stik-footer-links" aria-label={copy.connect}>
              <h2>{copy.connect}</h2>
              <a href="https://github.com/ArturoVela/StikSound">GitHub</a>
              <a href="https://velaarturo.com/es/contacto">{copy.contact}</a>
            </nav>
          </div>
          <p className="stik-footer-credit" data-testid="copyright-footer">
            {copy.forkCredit} <a href="https://github.com/SilverFeit/StikSound">SilverFeit</a> · {copy.authorCredit}
          </p>
        </div>
      </footer>
    </div>
  );
}

createRoot(document.getElementById("root")!).render(
  <React.StrictMode>
    <WebApp />
  </React.StrictMode>
);

if ("serviceWorker" in navigator && import.meta.env.PROD && window.isSecureContext) {
  window.addEventListener("load", () => {
    navigator.serviceWorker.register("./sw.js").catch(() => undefined);
  });
}
