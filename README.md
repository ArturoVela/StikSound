# StikSound Vela

Un editor web para preparar stickers con sonido y una app Android para añadir paquetes de stickers normales y animados a WhatsApp. Adaptado por Arturo Vela a partir de [SilverFeit/StikSound](https://github.com/SilverFeit/StikSound).

[Usar el editor web](https://sound.wpp.velaarturo.com/) · [Descargar APK en Releases](https://github.com/ArturoVela/StikSound/releases) · [Otros proyectos de Arturo Vela](https://velaarturo.com/es/proyectos)

## Android

1. Descarga el APK firmado desde **Releases** e instálalo en un dispositivo con Android 9 o posterior.
2. Abre **Normales** para añadir imágenes PNG, JPG o WebP, o **Animados** para convertir GIF y MP4 o importar un WebP animado compatible.
3. Agrega al menos tres stickers al paquete y pulsa **Añadir a WhatsApp**. Confirma en WhatsApp y abre su bandeja de stickers en un chat.

Cada paquete admite entre 3 y 30 stickers de un mismo tipo. La app ajusta el contenido a un lienzo de 512 × 512 y comprueba el tamaño antes de guardar. Puedes previsualizar o quitar stickers desde sus miniaturas. El editor **con audio** se abre desde Android como herramienta web.

La integración pública de WhatsApp admite paquetes de imágenes WebP estáticas y animadas. La conversión de un MP4 en sticker con sonido depende de la función que WhatsApp habilite en tu cuenta. En WhatsApp estable puedes compartir el MP4 como video. [Contrato oficial de stickers para Android](https://github.com/WhatsApp/stickers/tree/main/Android)

## Editor web

1. Elige una imagen, GIF o video corto y carga un archivo de audio de tu dispositivo.
2. Elige el límite de 5 o 10 segundos, previsualiza el fragmento y pulsa **Crear video MP4**.
3. Guarda el MP4 o usa **Compartir**. Tus archivos se procesan en el navegador.

El botón de idioma muestra la bandera y el idioma activo. Puedes elegir entre nueve idiomas y la página recuerda tu elección. El pie enlaza a [PDF](https://pdf.velaarturo.com/), [Textos](https://textos.velaarturo.com/) y [Explora San Martín](https://explora.velaarturo.com/).

## Desarrollo

Con Node.js 22 y pnpm:

```bash
corepack enable
pnpm install --frozen-lockfile
pnpm typecheck
pnpm test
pnpm --filter @stiksound/web dev
```

- [Construir y probar Android](apps/android/README.md)
- [Publicar la web con Cloudflare Workers](docs/despliegue-cloudflare.md)
- [Especificaciones y arquitectura originales](docs/README.md)

## Créditos y licencias

Adaptación y despliegue por **Arturo Vela**. Proyecto original de **SilverFeit**, con licencias [MIT](LICENSE-MIT) y [Apache-2.0](LICENSE-APACHE).
