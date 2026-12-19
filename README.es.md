# TraceDock

[English](README.md) · [日本語](README.ja.md) · [简体中文](README.zh-CN.md) · [한국어](README.ko.md) · **Español**

Una barra flotante para cambiar de app en Android. Desliza el dedo por la barra y suelta para abrir la app que está bajo tu dedo.
Se hizo para repartidores que saltan entre varias apps todo el día, pero sirve para cualquier trabajo que necesite cambiar rápido.

## Solo tres gestos

La barra solo hace lo que se puede explicar con tres gestos:

- **Deslizar y soltar** — la app bajo tu dedo se ilumina y se abre al soltar. Suelta fuera de la barra para cancelar. La app elegida se muestra en grande sobre la barra.
- **Mantener pulsado para agarrar** — una vibración corta indica que la agarraste. Muévela y suelta; se queda ahí.
- **Soltar en “Editar”** — mientras la sujetas, aparece un círculo **Editar** a su lado. Suelta el dedo ahí para entrar en edición. Si sueltas normal, solo se mueve.

Todo lo demás está en los mosaicos de Ajustes rápidos o en Ajustes.

## Qué hace

- **Carrusel cuando no caben.** Si los botones quedarían muy pequeños, toda la barra se desplaza de lado. La app del centro queda elegida; suelta para abrirla.
- **Sensación al desplazar** (Ajustes → Sensación al tocar → Sensación al desplazar), para cuando la barra se desplaza: cómo llega al centro al soltar — **Clásico**, **Sereno**, **Suave** o **Vivo** (por defecto Vivo; Clásico es el movimiento de 2.2.12 y anteriores); un **multiplicador del deslizamiento** (×1.0, ×1.4, ×1.8, ×2.2; por defecto ×1.0) sobre la sensibilidad; **Llevar al centro la app tocada** (activado por defecto: al tocar, la app va primero al centro; desactivado, se abre al momento); y **Dar la vuelta en los extremos** (desactivado por defecto).
- **Largo y curva.** La barra crece con el número de apps hasta la mitad del ancho de pantalla. En edición, tira de los círculos de los extremos: de lado cambia el largo, arriba o abajo la curva en arco. Baja el extremo izquierdo para el arco del pulgar derecho, el derecho para el izquierdo; útil en una esquina.
- **Edición.** Los iconos tiemblan; toca **+** para elegir apps en una cuadrícula grande (pasa sola al siguiente hueco libre, así añades varias seguidas), arrastra para ordenar, suelta un icono en la papelera para quitarlo y toca **Listo** en la bandeja.
- **Ajustes de posición.** Guarda hasta tres posiciones de la barra (posición, dirección, longitud y curva) y cambia entre ellas con un toque en la pantalla de inicio de la app; mantén pulsado un hueco para sobrescribirlo o vaciarlo
- **Interruptores del teléfono.** Linterna (se enciende y apaga al momento), **Inicio** (va a la pantalla de inicio) y paneles de Wi-Fi, Internet y Volumen, sin permisos extra. El **brillo de la pantalla** pasa por Auto → 30% → 60% → 100% → Auto cada vez que deslizas hasta él y sueltas; necesita el permiso «Modificar ajustes del sistema», que TraceDock pide (con una explicación) solo la primera vez que lo usas.
- **Mosaicos de Ajustes rápidos.** Iniciar/detener la barra y cambiar el modo lluvia/guantes desde el panel.
- **Ajustes en tres grupos:** Aspecto de la barra, Sensación al tocar y Seguridad y app (bloqueo al conducir, idioma, actualizaciones, si algo falla, acerca de).
- **Restablecer la configuración** (Ajustes → Seguridad y app → Si algo falla). Se conservan tus apps, su orden, los ajustes de posición y el idioma
- **Modo lluvia / guantes.** Zonas más amplias, mantiene la selección si el dedo se desvía, ignora toques muy cortos.
- **Bloqueo al conducir (opcional).** Con el reconocimiento de actividad de Android, la barra se atenúa y deja pasar los toques cuando se detecta que vas en coche o bici. Puede tardar de decenas de segundos a minutos o no activarse: úsalo como ayuda.
- **Compartir ajustes por QR.** Muestra un QR de tus apps, orden, posición y forma; un compañero lo lee con la app de cámara o desde una captura. TraceDock no tiene permiso de cámara.
- **Hasta 10 apps.**
- **Configuración paso a paso**: primero el idioma y luego un ajuste por pantalla, con el camino de cada fabricante (p. ej. ColorOS: Ajustes → Batería → Uso de batería de apps → TraceDock → Gestión del consumo → Permitir actividad en segundo plano).
- **Idiomas:** inglés, japonés, chino simplificado, coreano y español. Puedes elegir uno distinto del idioma del teléfono.

## Privacidad

- TraceDock **no recopila ningún dato.** Su única conexión es la **búsqueda de actualizaciones**: lee la lista pública de versiones de este repositorio en GitHub (`api.github.com`) y, cuando tocas Instalar, descarga el APK desde GitHub. No se envía nada sobre ti: ni nombre del dispositivo, ni uso, ni lista de apps, ni cuentas o tokens. Como con cualquier web, GitHub ve tu dirección IP.
- La comprobación se hace al abrir la app, como mucho cada 12 horas. Desactívala en Ajustes → Seguridad y app → Actualizaciones y TraceDock dejará de comprobar automáticamente (solo se conecta cuando tocas “Buscar ahora”, o “Instalar” en una versión nueva ya encontrada). Sin conexión no pasa nada y la app funciona igual.
- La app solo permite HTTPS y solo direcciones de GitHub; se comprueba automáticamente en cada compilación de versión.
- Solo abre apps. No lee la pantalla ni el contenido de otras apps.
- Lee la lista de apps instaladas solo para mostrar el selector.
- El QR de ajustes contiene tu lista de apps (sin nombres ni contactos). Elige a quién se lo enseñas.
- **Informar de un problema** (Ajustes → Seguridad y app → Si algo falla) solo prepara un texto: lo que escribes y, cada uno se puede quitar, el modelo del dispositivo, la versión de Android y la de TraceDock, más un registro de deslizamiento si lo adjuntas. La app no envía nada; el texto sale del teléfono solo cuando lo copias, lo compartes o abres una incidencia en GitHub. Los informes se reciben en las [Issues](../../issues) de este repositorio.
- El bloqueo al conducir usa el permiso de “Actividad física” solo si lo activas. La detección ocurre en los servicios de Google Play (software de Google en tu teléfono, bajo las condiciones de Google); TraceDock solo recibe “empezó / terminó de moverse en coche o bici” y no guarda nada.

## Permisos y por qué

| Permiso | Por qué |
|---|---|
| Mostrar sobre otras apps (`SYSTEM_ALERT_WINDOW`) | Para mostrar la barra encima de otras apps |
| Servicio en primer plano (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`) | Para mantener la barra en pantalla |
| Notificaciones (`POST_NOTIFICATIONS`) | Para la notificación fija (Detener, Desbloquear ahora) |
| Vibración (`VIBRATE`) | Aviso al cambiar de selección y al agarrar la barra |
| Inicio al arrancar (`RECEIVE_BOOT_COMPLETED`) | Para recuperar la barra tras reiniciar o actualizar, si estaba activa |
| Solicitud de optimización de batería (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | Para pedirte excluir la app y que no se cierre la barra |
| Lista de apps (`QUERY_ALL_PACKAGES`, `com.android.permission.GET_INSTALLED_APPS`) | Para mostrar las apps que puedes poner en la barra. El segundo solo existe en algunos teléfonos |
| Actividad física — solo si activas el bloqueo al conducir (`ACTIVITY_RECOGNITION`; en Android 8–9 `com.google.android.gms.permission.ACTIVITY_RECOGNITION`) | Solo para el bloqueo opcional al conducir; se pide al activarlo |
| Internet (`INTERNET`) | Solo para buscar actualizaciones (leer las versiones de GitHub y descargar el nuevo APK) |
| Instalar apps (`REQUEST_INSTALL_PACKAGES`) | Para pasar la actualización descargada al instalador de Android. Android te pide permiso la primera vez |
| Modificar ajustes del sistema (`WRITE_SETTINGS`) — solo si usas el interruptor de brillo | Solo para cambiar el brillo (y activar o desactivar el brillo automático) desde el interruptor. Android pide permitirlo en los ajustes la primera vez que lo usas |

## Instalación

> **Guía paso a paso:** entrega [docs/ai-setup.md](docs/ai-setup.md) (en inglés; [日本語](docs/ai-setup.ja.md)) a un asistente de IA y te guiará en la instalación según tu teléfono (primero pregunta el modelo y la versión de Android, y explica el motivo de cada permiso). También hay [capturas de las pantallas de permisos](docs/ai-setup.md#screenshots). También cubre el uso diario (qué cambia cada ajuste y solución de problemas), así que la IA podrá responder tus dudas más adelante.

> **Archivo para tu IA (un solo archivo, sin cuenta de GitHub):** [English](docs/download/tracedock-ai-guide.md?raw=true) · [日本語](docs/download/tracedock-ai-guide.ja.md?raw=true) — guárdalo y dáselo a un asistente de IA, o envíalo tal cual por mensaje directo.

- Requiere Android 8.0 o posterior.
- Descarga el APK de la página **Releases** de este repositorio y ábrelo en el teléfono. Android pedirá permitir instalaciones desde ese navegador o app de archivos.
- Cada versión indica el SHA-256 del APK para comprobar el archivo.
- **La fuente oficial es la página Releases de este repositorio** (https://github.com/otoritan-dev/tracedock/releases). Si alguien te envió el APK (por ejemplo por mensaje directo), instálalo solo después de comprobar que su SHA-256 coincide con las notas de la versión.
  - Windows (PowerShell): `Get-FileHash .\tracedock-v2.2.32.apk -Algorithm SHA256`
  - macOS / Linux: `shasum -a 256 tracedock-v2.2.32.apk`
  - Solo con el teléfono: abre la página Releases en el navegador del teléfono y descarga desde ahí.
- Los APK de las versiones los compila y firma GitHub Actions a partir de una etiqueta. SHA-256 del certificado de firma:
  `3D:08:B6:31:5F:66:C8:6D:23:D6:0A:CB:57:D1:C5:58:E9:1E:6B:A8:E9:C6:11:1A:D2:04:5C:46:68:CC:0C:06`
- Si al actualizar aparece “App no instalada” o “conflicto con un paquete existente”, puede que el APK no sea oficial (firmado con otra clave). **No desinstales para reintentar**: primero comprueba de dónde viene.
- Sin garantía. Usa el teléfono solo donde sea seguro. TraceDock no tiene relación con ninguna empresa de reparto.

## Actualizaciones

- Cuando se publica una versión nueva aquí, TraceDock muestra un aviso arriba en su pantalla principal. Toca **Instalar** para descargarla de GitHub e instalarla encima de la actual. Tus apps y ajustes se conservan.
- También puedes comprobarlo a mano: Ajustes → Seguridad y app → Actualizaciones → Buscar ahora.
- Antes de pasar el archivo a Android, TraceDock comprueba que el nombre del paquete, la versión y la clave de firma coinciden con la app instalada. Android rechaza por sí mismo una actualización firmada con otra clave.
- Siempre puedes actualizar a mano: descarga el nuevo APK de Releases e instálalo encima del anterior (no desinstales antes: se borran tus apps y ajustes).

## Configuración

> Capturas de las pantallas siguientes y qué hacer si la barra se detiene: [docs/ai-setup.md](docs/ai-setup.md#screenshots) (en inglés).

Al abrir la app por primera vez, un asistente te guía:

0. **Idioma** — se aplica al instante.
1. **Mostrar sobre otras apps** — elige TraceDock y activa el interruptor. Si está gris: *Información de la app → ︙ (arriba a la derecha) → 2.ª opción “Permitir ajustes restringidos”* y vuelve.
2. **Optimización de batería** — elige “Permitir”.
3. **Seguir activa en segundo plano** — solo en teléfonos que lo necesitan (ColorOS, MIUI, Huawei, vivo, Samsung). El asistente muestra el camino de tu fabricante. La app no puede leer este ajuste: confírmalo tú.
4. **Desactivar “Gestionar app si no se usa”** (Android 11 y posterior) — si no, el teléfono puede quitarle permisos con el tiempo.
5. **Notificaciones** (Android 13 y posterior).
6. **Los tres gestos**, incluido cómo entrar en edición.

Lo pendiente se puede retomar cuando quieras desde **Continuar configuración** en la pantalla principal.

## Limitaciones conocidas

- La app no puede saber si el inicio automático o la actividad en segundo plano están permitidos.
- Los caminos de fabricantes distintos de ColorOS no se han comprobado en teléfonos reales.
- Con la barra curvada, el hueco vacío dentro de su rectángulo no deja pasar los toques a la app de abajo.
- Las apps clonadas (apps duales) no aparecen.

## Compilación

```sh
./gradlew assembleDebug
```

Se necesitan JDK 17 y el Android SDK (compileSdk 35).
Bibliotecas: [ZXing core](https://github.com/zxing/zxing) 3.5.3 (Apache License 2.0, desde Maven Central) y Google Play services Location 21.3.0 (Android Software Development Kit License). Ver [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

## Licencia

[MIT](LICENSE) © otoritan
