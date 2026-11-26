# Despliegue de StikSound Vela

- Repositorio público de [ArturoVela/StikSound](https://github.com/ArturoVela/StikSound), fork de [SilverFeit/StikSound](https://github.com/SilverFeit/StikSound) adaptado por Arturo Vela.
- Producción en [sound.wpp.velaarturo.com](https://sound.wpp.velaarturo.com/) mediante el Worker `stiksound-wpp` de Cloudflare.
- El Worker sirve los archivos estáticos de `apps/web/dist`. La edición y la exportación ocurren en el navegador.

## Publicar una versión

Desde la raíz del repositorio, con Node.js 22, pnpm y acceso a la cuenta de Cloudflare que administra `velaarturo.com`:

```bash
corepack enable
pnpm install --frozen-lockfile
pnpm typecheck
pnpm test
pnpm deploy:web
```

Wrangler usa `wrangler.jsonc` para publicar en el Worker y asignar el dominio personalizado. Si aún no hay sesión de Cloudflare en la terminal, inicia sesión con `pnpm dlx wrangler@4.168.0 login`. También puedes compilar con `pnpm --filter @stiksound/web build` y cargar la carpeta `apps/web/dist` en el Worker desde el panel de Cloudflare.

## Verificar producción

1. Abre [sound.wpp.velaarturo.com](https://sound.wpp.velaarturo.com/) y confirma que aparece «Adaptado por Arturo Vela».
2. Carga una imagen y un audio, crea un MP4 y abre el archivo descargado para comprobar que tiene imagen y sonido.
3. Envía el MP4 desde el menú **Compartir** o adjúntalo en WhatsApp como video. La creación de un sticker con sonido desde la galería depende de la función que WhatsApp habilite en la cuenta.
