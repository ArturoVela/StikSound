# StikSound Vela para Android

App nativa con dos paquetes locales independientes. **Normales** convierte imágenes en WebP estático. **Animados** convierte GIF o MP4 e importa WebP animado compatible. Todo el procesamiento ocurre en el teléfono.

## Compilar y comprobar

Con JDK 17, Android SDK 36 y el emulador o un dispositivo listo para pruebas, desde la raíz del repositorio:

```bash
apps/android/gradlew -p apps/android :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r apps/android/app/build/outputs/apk/debug/app-debug.apk
adb install -r apps/android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w com.velaarturo.stiksound.test/com.velaarturo.stiksound.StickerContractSmoke
```

La prueba convierte PNG, GIF y MP4, reimporta WebP animado y comprueba las dimensiones, los límites de tamaño, el icono de bandeja, el proveedor de contenido y el Intent que recibe WhatsApp.

## Publicar

Usa `apps/android/gradlew -p apps/android :app:assembleRelease` para generar el APK sin firmar. Ejecuta `zipalign` antes de firmarlo con `apksigner`. Las actualizaciones deben conservar el identificador `com.velaarturo.stiksound` y la misma clave privada de firma. Los APK firmados y sus sumas SHA-256 se publican en [GitHub Releases](https://github.com/ArturoVela/StikSound/releases).

## Compatibilidad

- Android 9 o posterior.
- WhatsApp o WhatsApp Business deben estar instalados para importar un paquete. La confirmación la realiza WhatsApp.
- El botón **Editor con audio · MP4** abre la web. La creación de stickers con sonido depende de la función disponible para la cuenta en WhatsApp.

[Contrato de WhatsApp](https://github.com/WhatsApp/stickers/tree/main/Android) · [Formato WebP animado](https://developers.google.com/speed/webp/docs/riff_container)
