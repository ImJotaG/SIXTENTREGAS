# Historial de versiones

## 1.20.2 (build 30) - 2026-12-30
- Traslados: 'lleva' ahora viene de las observaciones del traslado (_AFEOBS) y 'abrio' es _AFEFUNID (quién lo abrió). La carpeta de Drive usa quién lo lleva.

## 1.20.1 (build 29) - 2026-12-30
- Crash al abrir: el estado de traslados se declaraba después del init del ViewModel y abrirLista() lo usaba antes de inicializarse (NPE).

## 1.20.0 (build 28) - 2026-12-29
- Traslados (solo Cambio de Locación): pantalla Screen.Traslados con "Salen de tu oficina" / "Llegan a tu oficina" (?a=traslados).
  Fotos con marca _TSAL_ / _TLLE_ y "contrato" T<nro de traslado> o M<...> (escrito a mano, ?a=traslado_manual).
  Drive: carpeta raíz > TRASLADOS > nombre que da el servidor ("TRASLADO ABK4324 DARIO LONG 29-12-2026") > SALIDA / LLEGADA.
  La nota (tipo traslado_salida / traslado_llegada) manda también el nombre y el id de la carpeta; no toca CarFlow.
- Obligatorias: banner rojo que late arriba de la lista, cartel cada 15 min en la lista y notificación fija (canal "Traslados sin fotos")
  que el RecordatorioWorker actualiza cada 30 min con ?a=avisos (campo traslados).

## 1.19.1 (build 27) - 2026-12-26
- Crash al elegir ALG: la lista traía el mismo contrato dos veces y LazyColumn(key = contrato) no admite claves repetidas.
  contratosFiltrados() hace distinctBy(contrato); el servidor (?a=contratos) también saca repetidos.

## 1.19.0 (build 26) - 2026-12-25
- Lista: el menú de tres puntos pasa a un ModalNavigationDrawer (botón hamburguesa a la izquierda o deslizando), con secciones
  Fotos / Celular / Solo para vos y un ícono por opción (vectores nuevos: ic_menu, ic_devolucion, ic_wifi, ic_salir, ic_pruebas).
- Encargados: el servidor cuenta los últimos 7 días (comparte la caché del panel) y corta a ~50 s; readTimeout de 150 s
  (antes la app cortaba a los 90 s y se quedaba con el resultado anterior). El banner nombra las oficinas.

## 1.18.0 (build 25) - 2026-12-25
- Encargados de oficina (se cargan en el panel web, encargados.php, por mail de la cuenta): ?a=encargado al refrescar la lista
  (como mucho cada 5 minutos en el refresco automático). Banner rojo "Tu oficina tiene N contratos sin fotos" (verde si está al día);
  al tocarlo, EncargadoDialog con cada contrato (hoy y ayer), resumen y "Lo sacó: USUARIO" (Historia de CarFlow).

## 1.17.0 (build 24) - 2026-12-24
- Devolución definitiva (menú, por ahora solo con vm.esBeta): misma pantalla que Devolución (matrícula, búsqueda tipo=devolucion),
  fotos a Drive > carpeta del contrato > "Devolución definitiva dd-MM-yyyy" (marca _DEFIN_), nota tipo=devolucion (solo historial).
  - Cada foto guarda además una copia de 1280 px en filesDir/definitiva/<MAT> para el mail.
  - Al terminar: pantalla del mail. ?a=empresas&cliente= trae la planilla de mails (servidor) y las parecidas al cliente;
    si el parecido es claro queda elegida. Destinatarios editables, comentario opcional, copia fija administracion@ y multas@.
  - El mail lo arma y manda el servidor (POST a=definitiva multipart, máx. 20 fotos) con la cuenta de RentWork.
    DefinitivaWorker lo manda cuando hay señal, reintenta y avisa con una notificación si salió o no. clave evita mandarlo dos veces.
  - Modo pruebas: "Mail de devolución definitiva" con las fotos de prueba; el servidor lo manda solo al mail del celular.

## 1.16.0 (build 23) - 2026-12-22
- Modo pruebas (menú > Pruebas), solo si la cuenta del celular es ignacio.gomez@...:
  - Contrato de mentira PRUEBA (TEST001): cámara y galería de verdad, fotos a la carpeta PRUEBA de Drive, sin nota al servidor ni a CarFlow.
  - WhatsApp de prueba al teléfono que se escriba (muestra cómo queda normalizado).
  - Leer teléfono de un contrato y buscar matrícula (taller / devolución): solo lectura.
  - Probar notificaciones (versión nueva, mensaje de la oficina) y ver el estado del celular (cola, apartadas, WhatsApp).
  - `vm.esBeta` sirve para mostrar funciones nuevas primero solo en ese celular.
- Los diálogos de WhatsApp se muestran en cualquier pantalla.

## 1.15.1 (build 22) - 2026-12-22
- WhatsApp: con más de una foto no se manda EXTRA_TEXT (WhatsApp lo ponía como pie en cada foto). El texto se copia al portapapeles y se avisa para pegarlo. Con una sola foto, el texto va como pie como antes.

## 1.15.0 (build 21) - 2026-12-21
- Devolución: misma pantalla y lógica que Ingreso a taller (matrícula, búsqueda en segundo plano, fotos que esperan el contrato, número a mano si no aparece). Para todas las oficinas.
  - Busca contratos abiertos, a facturar y, si no hay, cerrados (el más nuevo) con ?a=buscar&tipo=devolucion.
  - Fotos <contrato>_<MAT>_<AUX>_DEVOL_NN.jpg en Drive > carpeta del contrato (o "RA ...") > "Devolución dd-MM-yyyy".
  - Nota con tipo=devolucion: solo historial (no toca CarFlow ni cuenta en el panel).

## 1.14.0 (build 20) - 2026-12-21
- Cámara: botón "Galería" (selector de fotos de Android, sin permisos; hasta 60 por vez). Cada foto se achica igual que las de la cámara (2560 px, 88%) y entra en la cola con el número siguiente. Funciona también en Ingreso a taller (si el contrato todavía se está buscando, esperan).
- Las fotos de la galería nunca se borran del celular (solo se borra la copia temporal de la cámara).
- El botón de gran angular sube un poco para no chocar con Galería.

## 1.13.1 (build 19) - 2026-12-18
- Ingreso a taller: matrícula en dos campos separados (letras con teclado sin sugerencias, números con teclado numérico). Antes el teclado de letras seguía componiendo y se comía los primeros números.
- "¿Quién sos?" ahora se muestra desde cualquier pantalla (estaba solo en la lista: en Ingreso a taller y en Contrato a mano, "Sacar fotos" quedaba esperando un diálogo invisible).

## 1.13.0 (build 18) - 2026-12-18
- Ingreso a taller (menú de los tres puntitos, solo si la oficina del celular incluye ONE):
  - Matrícula en 7 casillas: 3 letras (teclado de letras) + 4 números (teclado numérico).
  - Apenas está completa, el servidor busca el contrato abierto de esa matrícula (?a=buscar, solo lectura; estado abierto y si no, a facturar). Se puede confirmar y sacar fotos mientras busca: las fotos esperan en filesDir/espera y se suben cuando llega el contrato.
  - Si no hay contrato, al terminar pide el número a mano.
  - Fotos: <contrato>_<MAT>_<AUX>_TALLER_NN.jpg en Drive > carpeta del contrato > "Ingreso a service dd-MM-yyyy".
  - Nota al servidor con tipo=taller: solo historial (no toca CarFlow, no cuenta en el panel ni en avisos, no se ofrece por WhatsApp).

## 1.12.0 (build 17) - 2026-12-18
- Mandar las fotos al cliente por WhatsApp:
  - El servidor lee el teléfono del contrato (Ver Contrato > Conductores, ida y vuelta a Reserva; solo lectura, sale con Salir) con ?a=telefono (necesita carflow.php y api.php nuevos).
  - Número: +código tal cual, 00..., 598..., 09XXXXXXX / 9XXXXXXX uruguayos -> 598. Se copia al portapapeles.
  - Abre WhatsApp (o Business; si están los dos pregunta una vez y se acuerda) con las fotos adjuntas en el chat del número (extra "jid"). Sin número: WhatsApp pide elegir el chat.
  - Las fotos subidas quedan en el celular 36 horas (filesDir/enviadas/<contrato>) en vez de borrarse.
  - Botón verde en la fila del contrato y pregunta al terminar las fotos.

## 1.11.1 (build 16) - 2026-12-17
- La nota (historial del panel + "FOTOS DRIVE" en CarFlow) sale en cuanto sube la última foto del contrato.
  Desde la 1.9.0 la nota esperaba con reintentos cada 30 s, 60 s, 90 s... y podía tardar muchos minutos en aparecer.
  Ahora queda guardada en el teléfono y la lanza la última foto que sube (trabajo único por contrato, sin duplicados).

## 1.11.0 (build 15) - 2026-12-17
- RecordatorioWorker cada 30 minutos pide ?a=avisos al servidor (necesita api.php nuevo):
  - "Contrato N · MAT sin fotos" por cada contrato de la oficina que salió hace más de X minutos y no tiene fotos (ni historial de la app ni carpeta en Drive). Si son más de 3, un solo resumen. Repite cada Y minutos, solo en el horario configurado. No avisa los que se fotografiaron en este celular ni los que se están subiendo. Se borra sola cuando el contrato ya tiene fotos.
  - Mensajes escritos en el panel (avisos.php): cada uno se muestra una sola vez.
- Minutos, repetición y horario se configuran en el panel (Avisos).

## 1.10.0 (build 14) - 2026-12-17
- Notificación "Hay una versión nueva: X" con las novedades (de NOVEDADES.md), una sola vez por versión. Se busca al cargar la lista y cada 3 horas en segundo plano (VersionWorker).
- Al tocarla se abre la app con el aviso de novedades (Actualizar ahora / Más tarde).

## 1.9.0 (build 13) - 2026-12-17
- Subida más rápida (había celulares que tardaban 40 minutos):
  - Cada foto es un trabajo aparte y suben hasta 3 a la vez (antes, una fila de a una, con espera entre cada una).
  - Fotos de 2560 px y JPEG 88% (~700 KB) en vez de 3264 px / 92% (~1,5 MB).
  - Una sola conexión con Google para toda la app (antes una nueva por foto).
  - Si una foto falla, reintenta a los 15 s, 30 s, 45 s... (antes el doble cada vez) y se le da 5 minutos para subir (antes 2).
- La nota del contrato (historial + "FOTOS DRIVE" en CarFlow) espera a que no queden fotos de ese contrato en la cola.

## 1.8.0 (build 12) - 2026-12-17
- Notificación de progreso por contrato ("Subiendo fotos · Contrato N · MAT · x de y (z%)"), y al final "Fotos subidas" o "faltan fotos" si alguna quedó apartada. La primera vez pide permiso de notificaciones (Android 13+).
- Las subidas son trabajo urgente de WorkManager (arrancan enseguida aunque la app esté cerrada); en Android viejos corre como servicio "sincronizar datos" con esa notificación.
- Carpeta del contrato: si no existe "53123" pero existe "RA 53123" / "RA53123" / "ra 53123", se sube ahí en vez de crear otra.
- Los contratos abiertos hoy con salida mañana aparecen en la lista (necesita el carflow.php nuevo del servidor).

## 1.7.0 (build 11) - 2026-12-11
- Al tocar Actualizar aparece el aviso "Novedades" con las mejoras de la versión nueva (Actualizar ahora / Más tarde).
  El texto sale de NOVEDADES.md del repositorio; si no hay internet o no hay texto, actualiza como antes.
- El workflow pone esas novedades en la descripción del Release.

## 1.6.1 (build 10) - 2026-12-07
- La app le dice al servidor qué versión tiene: el panel muestra la versión de cada celular y marca las desactualizadas.

## 1.6.0 (build 9) - 2026-12-07
- Un celular puede tener varias oficinas (ej. Punta del Este + Aeropuerto Punta del Este): la lista junta los contratos de todas y muestra la sigla de cada uno. Necesita el api.php nuevo del servidor.

## 1.5.0 (build 8) - 2026-12-07
- Actualización desde el panel: si en FOTOS/app.php hay publicada una versión más nueva, la lista muestra "Hay una versión nueva" con el botón Actualizar (baja el APK y abre el instalador de Android). La primera vez pide permitir instalar desde la app.

## 1.4.0 (build 7) - 2026-12-07
- Cada vez que se bloquea el celular se vuelve a pedir "¿Quién sos?" (si estaba en la cámara, se pide al terminar).
- Botón "Conectar WiFi" cuando no hay internet (en todas las pantallas) y "WiFi" en el menú: abre la ventanita de WiFi de Android, sirve en modo pantalla de inicio.

## 1.3.0 (build 6) - 2026-12-04
- Mejor calidad: foto a máxima resolución de la cámara, se sube hasta 3264 px al 92%.
- Nombre de las fotos: CONTRATO_MATRICULA_USUARIO_NN.jpg (ej. 53123_ABB1234_IGOMEZ_01.jpg).
- Cámara sin zoom (1x) y la vista muestra la foto entera; botón "Gran angular" si el celular tiene.
- Con el celular de costado la foto sale derecha.

## 1.2.0 (build 5) - 2026-12-03
- Modo app: Sixt Entregas puede ser la pantalla de inicio del celular (al prenderlo aparece la app, el botón de inicio vuelve a la app).
- Menú: "Usar como pantalla de inicio" y "Salir del modo app (con clave)", que pide la clave de configuración (anda sin señal).

## 1.1.1 (build 4) - 2026-12-03
- La lista muestra solo los contratos que todavía no tienen carpeta en Drive. "Ver también los que ya tienen fotos" abajo; buscando una matrícula aparecen todos.

## 1.1.0 (build 3) - 2026-12-03
- "¿Quién sos?": cada auxiliar elige su nombre y pone su PIN (queda elegido 15 minutos). Funciona sin señal.
- El nombre del auxiliar va en cada foto: 50600_20261203_142000_JPEREZ_01.jpg.
- Al terminar de subir todas las fotos de un contrato: historial en la web y nota "FOTOS DRIVE" en CarFlow (lo hace el servidor).
- Sin señal: se muestra la última lista de hoy y el aviso de fotos esperando para subir.

## 1.0.1 (build 2) - 2026-12-03
- Compilada con el ID de cliente web de Google (login con Google).

## 1.0.0 (build 1) - 2026-12-03
- Lista de contratos que salieron hoy de la oficina (leídos de CarFlow por SIXTAPPS/FOTOS).
- Tocar matrícula, confirmar y sacar fotos: cada foto se sube sola a la carpeta del contrato.
- Subida en segundo plano con cola: sigue sin señal o con la app cerrada; reintentar las que fallaron.
- Buscar por matrícula y por número de contrato.
- Configuración del celular (carpeta y oficina) protegida con clave.
