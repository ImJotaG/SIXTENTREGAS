# Sixt Entregas (Android)

App para los celulares de los auxiliares: muestra los contratos que salieron hoy de la oficina,
el auxiliar toca la matrícula del auto que entrega, confirma y saca las fotos.
Cada foto se sube sola a la carpeta del contrato (`50600`) en la unidad compartida, aunque se corte la señal o se cierre la app.
Con la tecnología de IGOMEZ.

## Cómo se usa (auxiliar)

1. Abre la app (Google ya quedó logueado).
2. Ve la lista "Entregas de hoy" de su oficina. Puede buscar por matrícula.
3. Toca el auto y aparece "¿Es este auto?" con matrícula, modelo y contrato. Toca **Sí, sacar fotos**.
   Si nadie eligió su nombre en los últimos 15 minutos, aparece **¿Quién sos?**: toca su nombre y pone su PIN.
4. Saca todas las fotos. Arriba ve cuántas sacó y cuántas faltan subir. Toca **Terminar**.
5. Si el auto no aparece (contrato de otro día), menú > **Buscar por número de contrato**.

Las fotos quedan como `50600_ABB1234_JPEREZ_01.jpg` (contrato, matrícula, auxiliar, número) en la carpeta `50600` (si no existe se crea).
Sin señal la app muestra la última lista de hoy; las fotos esperan en el celular y se suben solas cuando vuelve la señal.
Cuando terminaron de subir, el servidor anota el historial y pone la nota "FOTOS DRIVE ..." en CarFlow.

Los auxiliares (nombre, oficina, PIN) se cargan en la web: `SIXTAPPS/FOTOS/admin.php`.
Si alguna no se puede subir después de muchos intentos, la lista muestra "X fotos no se pudieron subir" con **Reintentar**.

## Configurar un celular (una vez)

1. Ingresar con la cuenta de Google de la empresa.
2. Poner la **clave de configuración** (FOTOS_PIN del servidor).
3. Elegir la unidad compartida / carpeta donde van las carpetas de los contratos.
4. Elegir la oficina del celular.

Para cambiar carpeta u oficina: menú > **Configurar (con clave)**.

### Modo app (que no se pueda salir)

Menú > **Usar como pantalla de inicio** > elegir **Sixt Entregas** (y "Siempre" si lo pregunta).
Desde ahí, al prender el celular o tocar el botón de inicio aparece la app.
Para salir: menú > **Salir del modo app (con clave)** > poner la clave de configuración > elegir otra pantalla de inicio.

## Servidor (SIXTAPPS/FOTOS)

La app nunca entra a CarFlow: le pide los contratos a `SIXTAPPS/FOTOS/api.php`, que lee CarFlow con un usuario
de CarFlow solo para esta app (solo consulta). El servidor controla con Google que el celular use una cuenta de la empresa.
En `FOTOS/config.php` completar: `FOTOS_CF_USUARIO`, `FOTOS_CF_CLAVE`, `FOTOS_PIN` y el dominio en `FOTOS_DOMINIOS`.

## Google Cloud (mismo proyecto que Sixt Fotos)

En **Google Auth Platform > Clientes** crear un cliente **Android** nuevo:
- Nombre de paquete: `com.igomez.sixtentregas`
- SHA-1: el mismo de Sixt Fotos (se firma con la misma clave).

El cliente **Aplicación web** (WEB_CLIENT_ID) es el mismo que ya usa Sixt Fotos.

## Compilar (GitHub Actions)

1. Repositorio privado nuevo (por ejemplo `SIXTENTREGAS`) con el contenido de esta carpeta.
2. Secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `WEB_CLIENT_ID` (los mismos de Sixt Fotos).
3. Cada push a `main` compila; el APK queda en **Releases** como `SixtEntregas-vX.Y.Z-release.apk`.

La dirección del servidor está en `gradle.properties` (`SERVER_URL`).

## Versiones

En `app/build.gradle.kts`: `appVersionCode` (+1 en cada entrega) y `appVersionName`. Cada cambio va en `CHANGELOG.md`.

### Novedades (lo que ven los auxiliares)

En cada versión agregar arriba en `NOVEDADES.md` una sección `## X.Y.Z` con las mejoras en frases simples.
Cuando el panel publica esa versión y el auxiliar toca **Actualizar**, la app lee `NOVEDADES.md` de este
repositorio (rama `main`) y muestra el aviso con las mejoras antes de bajar el APK.
También se copian a la descripción del Release. El repositorio tiene que seguir siendo público para que la app lo lea.
