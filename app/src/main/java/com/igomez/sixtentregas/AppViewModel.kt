package com.igomez.sixtentregas

import android.app.Activity
import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.launch
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest

sealed interface Screen {
    data object Login : Screen
    data object Pin : Screen                 // clave para configurar el celular
    data object PickFolder : Screen          // carpeta de Drive (unidad compartida)
    data object PickOficina : Screen         // oficina fija del celular
    data object Lista : Screen               // contratos que salieron hoy
    data object Manual : Screen              // número de contrato a mano (si no aparece en la lista)
    data object Taller : Screen              // ingreso a taller: matrícula (solo CarONE, en prueba)
    data class Camara(val c: Contrato) : Screen
    data object Credits : Screen
    data object Pruebas : Screen             // modo pruebas: solo para ignacio.gomez
    data object Definitiva : Screen          // devolución definitiva: el mail a la empresa
    data object Traslados : Screen           // traslados entre oficinas: fotos de salida y de llegada
}

class UserError(message: String) : Exception(message)

/** Minutos que queda elegido el auxiliar sin volver a pedir el PIN */
const val AUX_MINUTOS = 15

/** Estado de las subidas de un contrato */
data class Avance(val pendientes: Int, val subidas: Int)

/** Número del contrato de mentira del modo pruebas */
const val PRUEBA = "PRUEBA"

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val ctx get() = getApplication<Application>()
    val prefs = Prefs(app)
    private val drive = DriveApi { force -> token(force) }
    private val server = ServerApi { force -> token(force) }

    // ---------- estado general ----------
    var screen by mutableStateOf<Screen>(Screen.Login); private set
    private var creditsBack: Screen = Screen.Login
    var busy by mutableStateOf(false); private set
    var message by mutableStateOf<String?>(null)

    // ---------- permiso de Drive ----------
    var consentIntent by mutableStateOf<PendingIntent?>(null); private set
    private var consentWaiter: CompletableDeferred<String?>? = null
    private val consentLock = Mutex()

    // ---------- configuración ----------
    private var configDesbloqueada = false
    var drives by mutableStateOf<List<DriveItem>>(emptyList()); private set
    var pickerStack by mutableStateOf<List<DriveItem>>(emptyList()); private set
    var pickerChildren by mutableStateOf<List<DriveItem>>(emptyList()); private set
    var oficinas by mutableStateOf<List<Oficina>>(emptyList()); private set

    // ---------- lista ----------
    var contratos by mutableStateOf<List<Contrato>>(emptyList()); private set
    var cargandoLista by mutableStateOf(false); private set
    var errorLista by mutableStateOf<String?>(null); private set
    var actualizadoA by mutableStateOf<String?>(null); private set
    var filtro by mutableStateOf("")
    var conCarpeta by mutableStateOf<Set<String>>(emptySet()); private set   // contratos que ya tienen carpeta en Drive
    var verSubidos by mutableStateOf(false)
    private var autoRefresh: Job? = null

    // traslados (declarado antes del init: abrirLista() los usa al arrancar)
    var traslados by mutableStateOf<Traslados?>(null); private set
    var cargandoTraslados by mutableStateOf(false); private set
    var errorTraslados by mutableStateOf<String?>(null); private set
    var avisoTraslados by mutableStateOf(false)          // cartel "Hay traslados sin fotos"
    var trasladoManual by mutableStateOf(false)          // diálogo "El traslado no aparece"
    private var trasladosA = 0L
    private var avisoTrasladosA = 0L

    // ---------- sin señal ----------
    var conectado by mutableStateOf(true); private set
    var listaVieja by mutableStateOf<String?>(null); private set   // hora de la lista guardada que se está mostrando sin señal
    private val red = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val redCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { viewModelScope.launch { conectado = true; if (screen == Screen.Lista && listaVieja != null) refrescar(true) } }
        override fun onLost(network: Network) { viewModelScope.launch { conectado = hayRed() } }
    }

    // ---------- auxiliares ----------
    var auxiliares by mutableStateOf<List<Auxiliar>>(emptyList()); private set
    var pedirAuxPara by mutableStateOf<Contrato?>(null); private set   // contrato que espera "¿Quién sos?"
    private var pedirDeNuevo = false   // se bloqueó con la cámara abierta
    private var auxCambio by mutableStateOf(0)   // para que la pantalla se entere cuando se borra el auxiliar
    val auxActual: Auxiliar? get() { auxCambio; return auxiliares.firstOrNull { it.id == prefs.auxId } }

    /** Se apagó la pantalla (bloqueo): la próxima vez se vuelve a pedir "¿Quién sos?" */
    fun pantallaApagada() {
        prefs.auxDesde = 0L
        // en la cámara se mantiene el nombre para las fotos que ya se sacaron; al terminar se pide de nuevo
        if (screen !is Screen.Camara) prefs.auxId = null else pedirDeNuevo = true
        pedirAuxPara = null
        auxCambio++
    }

    // ---------- fotos ----------
    val avance = mutableStateMapOf<String, Avance>()          // por contrato
    var pendientesTotal by mutableStateOf(0); private set
    var fallidas by mutableStateOf(0); private set
    var fotosSesion by mutableStateOf(0); private set          // fotos sacadas en la cámara abierta
    private val observer = Observer<List<WorkInfo>> { infos -> calcularAvance(infos) }
    private val infos = WorkManager.getInstance(app).getWorkInfosByTagLiveData(Subidas.TAG)

    init {
        infos.observeForever(observer)
        conectado = hayRed()
        runCatching { red.registerDefaultNetworkCallback(redCallback) }
        auxiliares = leerAuxiliares(prefs.auxiliaresGuardados)
        conCarpeta = prefs.conCarpeta?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
        if (prefs.email != null) despuesDelLogin()
    }

    // =============== SESIÓN ===============

    fun signIn(activity: Activity) = viewModelScope.launch {
        busy = true
        try {
            val user = AuthManager.signIn(activity)
            prefs.email = user.email
            prefs.name = user.name
            Tokens.set(null)
            token(false)   // pide el permiso de Drive en el primer ingreso
            despuesDelLogin()
        } catch (_: GetCredentialCancellationException) {
        } catch (_: NoCredentialException) {
            message = "No hay cuentas de Google en este teléfono"
        } catch (e: Exception) {
            prefs.email = null
            message = errorText(e)
        } finally {
            busy = false
        }
    }

    fun signOut() = viewModelScope.launch {
        AuthManager.signOut(ctx)
        Tokens.get(ctx)?.let { AuthManager.clearToken(ctx, it) }
        Tokens.set(null)
        prefs.email = null
        prefs.name = null
        configDesbloqueada = false
        screen = Screen.Login
    }

    private fun despuesDelLogin() {
        if (prefs.configurado) abrirLista() else screen = Screen.Pin
    }

    /** Token de Drive: si Google pide permiso, muestra la pantalla de Google y espera */
    private suspend fun token(force: Boolean): String {
        Tokens.get(ctx, force)?.let { return it }
        return consentLock.withLock {
            Tokens.get(ctx)?.let { return@withLock it }
            val email = prefs.email ?: throw UserError("Sesión cerrada")
            val result = AuthManager.authorize(ctx, email)
            val t = if (result.hasResolution()) {
                val waiter = CompletableDeferred<String?>()
                consentWaiter = waiter
                withContext(Dispatchers.Main) { consentIntent = result.pendingIntent }
                waiter.await()
            } else result.accessToken
            val tok = t ?: throw UserError("No se otorgó permiso a Google Drive")
            Tokens.set(tok)
            tok
        }
    }

    fun onConsentResult(resultCode: Int, data: Intent?) {
        consentIntent = null
        val t = if (resultCode == Activity.RESULT_OK) AuthManager.tokenFromIntent(ctx, data) else null
        consentWaiter?.complete(t)
        consentWaiter = null
    }

    // =============== CONFIGURACIÓN (con clave) ===============

    fun abrirConfiguracion() {
        detenerAuto()
        if (configDesbloqueada) openPicker() else screen = Screen.Pin
    }

    fun probarPin(pin: String) = load {
        if (!server.pin(pin)) throw UserError("Clave incorrecta")
        prefs.pinHash = hashPin("config", pin)
        configDesbloqueada = true
        openPicker()
    }

    fun cancelarConfiguracion() {
        if (prefs.configurado) abrirLista()
    }

    fun openPicker() {
        pickerStack = emptyList()
        pickerChildren = emptyList()
        screen = Screen.PickFolder
        load { drives = drive.listSharedDrives() }
    }

    fun pickerOpen(item: DriveItem) {
        val stack = pickerStack + item
        load {
            pickerChildren = drive.listFolders(stack.first().id, item.id)
            pickerStack = stack
        }
    }

    fun pickerBack() {
        when {
            busy -> Unit
            pickerStack.isEmpty() -> cancelarConfiguracion()
            pickerStack.size == 1 -> { pickerStack = emptyList(); pickerChildren = emptyList() }
            else -> {
                val stack = pickerStack.dropLast(1)
                load {
                    pickerChildren = drive.listFolders(stack.first().id, stack.last().id)
                    pickerStack = stack
                }
            }
        }
    }

    fun pickerConfirm() {
        val s = pickerStack
        if (s.isEmpty()) return
        prefs.driveId = s.first().id
        prefs.folderId = s.last().id
        prefs.folderPath = s.joinToString(" / ") { it.name }
        screen = Screen.PickOficina
        load { oficinas = server.oficinas() }
    }

    /** Oficinas del celular: una o varias (ej. Punta del Este y Aeropuerto Punta del Este con el mismo celular) */
    fun elegirOficinas(os: List<Oficina>) {
        if (os.isEmpty()) return
        prefs.oficina = os.joinToString(",") { it.sigla }
        prefs.oficinaNombre = os.joinToString(" + ") { it.nombre }
        configDesbloqueada = false
        contratos = emptyList()
        abrirLista()
    }

    // =============== LISTA DE CONTRATOS ===============

    fun abrirLista() {
        screen = Screen.Lista
        filtro = ""
        refrescar()
        cargarTraslados(forzar = true)
        fallidas = Subidas.cantidadFallidas(ctx)
        detenerAuto()
        autoRefresh = viewModelScope.launch {
            while (isActive) {
                delay(60_000)
                if (screen == Screen.Lista) refrescar(silencioso = true)
                if (screen == Screen.Lista || screen == Screen.Traslados) cargarTraslados()
            }
        }
    }

    private fun detenerAuto() { autoRefresh?.cancel(); autoRefresh = null }

    // =============== TRASLADOS ENTRE OFICINAS ===============
    // Solo "Cambio de Locación". La oficina de donde sale saca fotos de SALIDA y la que lo recibe, de LLEGADA.
    // Drive: Sixt Fotos > TRASLADOS > "TRASLADO ABK4324 DARIO LONG 29-12-2026" > SALIDA / LLEGADA. Las fotos son obligatorias:
    // mientras falten, la app lo muestra arriba de la lista, vuelve a avisar cada 15 minutos y queda una notificación fija.
    private val hechos: MutableSet<String> get() = prefs.trasladosHechos?.split(",")?.filter { it.isNotBlank() }?.toMutableSet() ?: mutableSetOf()

    fun cargarTraslados(forzar: Boolean = false) {
        val ofi = prefs.oficina ?: return
        if (cargandoTraslados || (!forzar && System.currentTimeMillis() - trasladosA < 170_000)) return
        cargandoTraslados = true
        viewModelScope.launch {
            try {
                traslados = server.traslados(ofi); errorTraslados = null; trasladosA = System.currentTimeMillis()
                // lo que el servidor ya tiene no hace falta recordarlo en el celular
                val h = hechos.filter { k -> traslados!!.let { t -> (t.salen + t.llegan).any { "${it.id}|S" == k && it.fotosSalida == 0 || "${it.id}|L" == k && it.fotosLlegada == 0 } } }
                prefs.trasladosHechos = h.joinToString(",")
                Recordatorios.traslados(ctx, trasladosFaltan(), emptySet())
                if (trasladosFaltan().isNotEmpty() && screen == Screen.Lista && System.currentTimeMillis() - avisoTrasladosA > 15 * 60_000L) {
                    avisoTraslados = true; avisoTrasladosA = System.currentTimeMillis()
                }
            } catch (e: Exception) { errorTraslados = errorText(e) }
            finally { cargandoTraslados = false }
        }
    }

    fun fotosSalidaHechas(t: Traslado) = t.fotosSalida > 0 || "${t.id}|S" in hechos
    fun fotosLlegadaHechas(t: Traslado) = t.fotosLlegada > 0 || "${t.id}|L" in hechos

    /** Traslados de este celular a los que les faltan fotos que ya hay que sacar (con lado = salida | llegada) */
    fun trasladosFaltan(): List<Traslado> {
        val t = traslados ?: return emptyList()
        val h = hechos
        return t.salen.filter { it.reclamarSalida && "${it.id}|S" !in h }.map { it.copy(lado = "salida") } +
               t.llegan.filter { it.reclamarLlegada && "${it.id}|L" !in h }.map { it.copy(lado = "llegada") }
    }

    fun abrirTraslados() { detenerAuto(); avisoTraslados = false; screen = Screen.Traslados; cargarTraslados(forzar = true)
        autoRefresh = viewModelScope.launch { while (isActive) { delay(60_000); if (screen == Screen.Traslados) cargarTraslados() } } }

    /** lado: "S" salida, "L" llegada */
    fun fotosTraslado(t: Traslado, lado: String) {
        prefs.guardarCarpetaTraslado(t.id, t.carpeta)
        val ofi = if (lado == "S") t.sale else t.entra
        abrirCamara(Contrato(t.id, t.mat, t.modelo, if (lado == "S") "Traslado a ${t.entraNombre}" else "Traslado desde ${t.saleNombre}",
            "", ofi, traslado = lado))
    }

    /** El traslado no aparece (todavía no está en CarFlow): matrícula y a qué oficina va. Antes se pide quién es (va en el nombre de la carpeta). */
    fun crearTrasladoManual(mat: String, entra: String, sale: String) {
        if (!Regex("[A-Z]{3}\\d{4}").matches(mat)) { message = "La matrícula es 3 letras y 4 números"; return }
        if (entra.isBlank() || entra == sale) { message = "Elegí a qué oficina va el auto"; return }
        val vigente = auxActual != null && System.currentTimeMillis() - prefs.auxDesde < AUX_MINUTOS * 60_000L
        if (!vigente && auxiliares.isNotEmpty()) { pedirAuxPara = Contrato("", mat, "", "Traslado nuevo", "", sale, traslado = "NUEVO|$entra|$sale"); return }
        trasladoManual = false
        load {
            val t = server.trasladoManual(mat, sale, entra, prefs.auxId ?: "")
            cargarTraslados(forzar = true)
            fotosTraslado(t, "S")
        }
    }

    private fun terminarTraslado(c: Contrato) {
        val n = fotosSesion
        if (n == 0) { message = "No sacaste fotos: las del traslado son obligatorias"; abrirTraslados(); return }
        Subidas.encolarNota(ctx, c.contrato, c.mat, prefs.auxId ?: "", n, c.ofi.ifBlank { prefs.oficina?.substringBefore(',') ?: "" },
            tipo = if (c.traslado == "S") "traslado_salida" else "traslado_llegada")
        prefs.trasladosHechos = (hechos + "${c.contrato}|${c.traslado}").joinToString(",")
        message = "$n foto${if (n == 1) "" else "s"} de ${if (c.traslado == "S") "salida" else "llegada"} de ${c.mat}: se suben solas"
        prefs.auxDesde = System.currentTimeMillis()
        if (pedirDeNuevo) { pedirDeNuevo = false; prefs.auxId = null; prefs.auxDesde = 0L; auxCambio++ }
        Recordatorios.traslados(ctx, trasladosFaltan(), emptySet())
        abrirTraslados()
    }

    // =============== ENCARGADOS DE OFICINA ===============
    // Si la cuenta de este celular es encargada (se marca en el panel), ve cuántos contratos de su oficina quedaron sin fotos y quién los sacó.
    var encargado by mutableStateOf<List<OfiEncargado>?>(null); private set
    var verEncargado by mutableStateOf(false)
    private var encargadoA = 0L
    private var encargadoCargando = false

    fun cargarEncargado(forzar: Boolean = false) {
        if (encargadoCargando || (!forzar && System.currentTimeMillis() - encargadoA < 5 * 60_000)) return
        encargadoCargando = true
        viewModelScope.launch {
            try { encargado = server.encargado(); encargadoA = System.currentTimeMillis() }
            catch (_: Exception) { /* sin señal o servidor lento: queda lo último */ }
            encargadoCargando = false
        }
    }

    fun refrescar(silencioso: Boolean = false) {
        cargarEncargado(forzar = !silencioso)
        val ofi = prefs.oficina ?: return
        if (cargandoLista) return
        viewModelScope.launch {
            cargandoLista = true
            try {
                contratos = server.contratosHoy(ofi)
                errorLista = null
                listaVieja = null
                actualizadoA = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())
                guardarLista(contratos, actualizadoA!!)
                cargarAuxiliares(ofi)
                revisarCarpetas()
                refrescarFotosLocales()
                buscarVersion()
            } catch (e: Exception) {
                // sin señal: se usa la última lista de hoy que se guardó
                val (vieja, hora) = leerLista()
                if (vieja != null && (contratos.isEmpty() || listaVieja != null || !silencioso)) {
                    if (contratos.isEmpty()) contratos = vieja
                    refrescarFotosLocales()
                    listaVieja = hora
                    errorLista = null
                } else if (!silencioso || contratos.isEmpty()) errorLista = errorText(e)
            } finally {
                cargandoLista = false
            }
        }
    }

    /** Se fija en Drive qué contratos ya tienen carpeta (ya les sacaron fotos) */
    private fun revisarCarpetas() = viewModelScope.launch {
        val driveId = prefs.driveId ?: return@launch
        val raiz = prefs.folderId ?: return@launch
        runCatching { drive.foldersExisting(driveId, raiz, contratos.map { it.contrato }) }
            .onSuccess { conCarpeta = it; prefs.conCarpeta = it.joinToString(",") }
    }

    /** Sin carpeta en Drive (o con fotos subiéndose desde este celular); los demás solo si se pide verlos */
    fun contratosFiltrados(): List<Contrato> {
        val q = filtro.uppercase().filter { it.isLetterOrDigit() }
        // sin repetidos: un contrato repetido hacía cerrar la app (la lista no admite dos filas con el mismo contrato)
        val todos = contratos.distinctBy { it.contrato }
        val base = if (q.isEmpty()) todos else todos.filter { it.mat.contains(q) || it.contrato.contains(q) }
        // buscando una matrícula se muestra igual aunque ya tenga fotos
        if (verSubidos || q.isNotEmpty()) return base
        return base.filter { it.contrato !in conCarpeta || (avance[it.contrato]?.pendientes ?: 0) > 0 }
    }

    fun cantidadSubidos(): Int = contratos.distinctBy { it.contrato }.count { it.contrato in conCarpeta && (avance[it.contrato]?.pendientes ?: 0) == 0 }

    fun abrirManual() { detenerAuto(); screen = Screen.Manual }

    // =============== INGRESO A TALLER (solo CarONE, en prueba) ===============
    // El auxiliar pone la matrícula; mientras confirma y saca fotos, el servidor busca el contrato abierto en CarFlow.
    // Las fotos van a la carpeta del contrato > "Ingreso a service 18-12-2026". No toca CarFlow.

    sealed interface BusquedaTaller {
        data object Buscando : BusquedaTaller
        data class Encontrado(val c: Contrato, val otros: Int) : BusquedaTaller
        data class NoEncontrado(val motivo: String) : BusquedaTaller
    }

    val habilitadoTaller: Boolean get() = prefs.oficina?.split(',')?.contains("ONE") == true
    /** "taller" = Ingreso a taller (solo CarONE) · "devolucion" = fotos de cómo volvió el auto · "definitiva" = devolución definitiva (+ mail a la empresa) */
    var tallerModo by mutableStateOf("taller"); private set
    val esDevolucion get() = tallerModo == "devolucion"
    val esDefinitiva get() = tallerModo == "definitiva"
    private val marcaModo get() = when (tallerModo) { "devolucion" -> Subidas.MARCA_DEVOL; "definitiva" -> Subidas.MARCA_DEFIN; else -> Subidas.MARCA_TALLER }
    private val textoModo get() = when (tallerModo) { "devolucion" -> "devolución"; "definitiva" -> "devolución definitiva"; else -> "ingreso a taller" }
    /** Cómo busca el servidor en CarFlow (la definitiva busca igual que la devolución) y con qué tipo queda en el historial */
    private val tipoServidor get() = if (tallerModo == "taller") "taller" else "devolucion"
    var tallerMat by mutableStateOf(""); private set
    var tallerBusqueda by mutableStateOf<BusquedaTaller?>(null); private set
    var tallerPedirNumero by mutableStateOf(false); private set   // no apareció el contrato: se pide a mano al terminar
    var tallerTerminando by mutableStateOf(false); private set    // tocó Terminar mientras se seguía buscando
    private var tallerJob: Job? = null
    private var tallerEspera = 0      // fotos sacadas antes de saber el contrato

    fun abrirDevolucion() { abrirTaller("devolucion") }
    fun abrirDefinitiva() { abrirTaller("definitiva") }
    fun abrirTaller(modo: String = "taller") {
        tallerModo = modo
        detenerAuto()
        tallerMat = ""; tallerBusqueda = null; tallerPedirNumero = false; tallerTerminando = false
        screen = Screen.Taller
    }

    /** Cada vez que cambia la matrícula: completa (3 letras + 4 números) arranca la búsqueda en CarFlow */
    fun matriculaTaller(m: String) {
        if (m == tallerMat) return
        tallerMat = m
        tallerJob?.cancel()
        if (!Regex("[A-Z]{3}\\d{4}").matches(m)) { tallerBusqueda = null; return }
        tallerBusqueda = BusquedaTaller.Buscando
        tallerJob = viewModelScope.launch {
            val r = try {
                val l = withTimeout(120_000) { server.buscarMatricula(m, tipoServidor) }
                if (l.isEmpty()) BusquedaTaller.NoEncontrado("No hay contrato abierto de $m en CarFlow")
                else BusquedaTaller.Encontrado(l[0], l.size - 1)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { BusquedaTaller.NoEncontrado("No se pudo buscar en CarFlow: ${errorText(e)}") }
            if (tallerMat != m) return@launch
            tallerBusqueda = r
            contratoTallerListo()
        }
    }

    /** Confirmó la matrícula: a la cámara (aunque CarFlow siga buscando) */
    fun confirmarTaller() {
        if (!Regex("[A-Z]{3}\\d{4}").matches(tallerMat)) { message = "La matrícula es 3 letras y 4 números"; return }
        tallerEspera = 0
        Subidas.borrarEspera(ctx, tallerMat)
        if (esDefinitiva) Definitiva.empezar(ctx, tallerMat)
        val e = tallerBusqueda as? BusquedaTaller.Encontrado
        val sub = Subidas.nombreSubcarpeta(marca = marcaModo)
        abrirCamara(e?.c?.copy(taller = sub) ?: Contrato("", tallerMat, "", "", "", taller = sub))
    }

    /** Contrato que se muestra en la cámara (el de ingreso a taller puede llegar después de abrirla) */
    fun contratoCamara(c: Contrato): Contrato =
        if (c.taller.isNotEmpty() && c.contrato.isEmpty()) (tallerBusqueda as? BusquedaTaller.Encontrado)?.c?.copy(taller = c.taller) ?: c else c

    private fun contratoTaller(): String? = (tallerBusqueda as? BusquedaTaller.Encontrado)?.c?.contrato

    /** Llegó el contrato: se suben las fotos que esperaban; si ya había tocado Terminar, se termina */
    private fun contratoTallerListo() {
        val nro = contratoTaller()
        val cam = (screen as? Screen.Camara)?.c?.takeIf { it.taller.isNotEmpty() } ?: return
        if (nro != null && tallerEspera > 0) viewModelScope.launch {
            Subidas.soltarEspera(ctx, tallerMat, nro, auxActual?.codigo ?: "", 0, marcaModo)
            tallerEspera = 0
        }
        if (tallerTerminando) {
            tallerTerminando = false
            if (nro != null) terminarFotos(cam) else tallerPedirNumero = true
        }
    }

    /** No apareció el contrato: lo escribe el auxiliar (5 números) */
    fun numeroTaller(numero: String) {
        if (!Regex("\\d{5}").matches(numero)) { message = "El contrato tiene 5 números"; return }
        tallerPedirNumero = false
        tallerBusqueda = BusquedaTaller.Encontrado(Contrato(numero, tallerMat, "", "", ""), 0)
        tallerTerminando = true
        contratoTallerListo()
    }

    fun cancelarNumeroTaller() { tallerPedirNumero = false }

    private fun fotoTaller(c: Contrato, foto: Uri, n: Int) = viewModelScope.launch {
        try {
            if (esDefinitiva) Definitiva.guardarCopia(ctx, foto, tallerMat, n)   // antes: la cola borra la original
            val nro = contratoTaller()
            if (nro != null) Subidas.agregar(ctx, foto, nro, tallerMat, n, auxActual?.codigo ?: "", marca = marcaModo)
            else { Subidas.agregarEspera(ctx, foto, tallerMat, n); tallerEspera++
                   // pudo llegar el contrato mientras se guardaba
                   if (contratoTaller() != null) contratoTallerListo() }
        } catch (e: Exception) {
            fotosSesion -= 1
            message = "No se pudo guardar la foto. Sacala de nuevo."
        }
    }

    private fun terminarTaller(c: Contrato) {
        val n = fotosSesion
        if (n == 0) { Subidas.borrarEspera(ctx, tallerMat); abrirLista(); return }
        val nro = contratoTaller()
        if (nro == null) {
            if (tallerBusqueda is BusquedaTaller.Buscando) { tallerTerminando = true; message = "Buscando el contrato en CarFlow…" }
            else tallerPedirNumero = true
            return
        }
        viewModelScope.launch {
            if (tallerEspera > 0) { Subidas.soltarEspera(ctx, tallerMat, nro, auxActual?.codigo ?: "", 0, marcaModo); tallerEspera = 0 }
            Subidas.encolarNota(ctx, nro, tallerMat, prefs.auxId ?: "", n, prefs.oficina?.substringBefore(',') ?: "", tipo = tipoServidor)
        }
        message = "$n foto${if (n == 1) "" else "s"} de $textoModo ($tallerMat, contrato $nro): se suben solas"
        prefs.auxDesde = System.currentTimeMillis()
        val auxDef = prefs.auxId ?: ""
        if (pedirDeNuevo) { pedirDeNuevo = false; prefs.auxId = null; prefs.auxDesde = 0L; auxCambio++ }
        if (esDefinitiva) {
            val e = (tallerBusqueda as? BusquedaTaller.Encontrado)?.c
            abrirMailDefinitiva(DefDatos(nro, tallerMat, e?.cliente.orEmpty(), e?.modelo.orEmpty(), auxDef))
            return
        }
        abrirLista()
    }

    // =============== DEVOLUCIÓN DEFINITIVA: MAIL A LA EMPRESA ===============
    // La empresa sale de la planilla de mails (la lee el servidor); el auxiliar confirma a quién va y lo manda.
    // Copia siempre a administracion@ y multas@. El mail sale del servidor apenas hay señal.

    data class DefDatos(val contrato: String, val mat: String, val cliente: String, val modelo: String, val aux: String, val prueba: Boolean = false)
    var defDatos by mutableStateOf<DefDatos?>(null); private set
    var defEmpresas by mutableStateOf<Empresas?>(null); private set
    var defCargando by mutableStateOf(false); private set
    var defError by mutableStateOf<String?>(null); private set
    var defElegida by mutableStateOf<Empresa?>(null); private set
    var defNombreLibre by mutableStateOf("")          // si la empresa no está en la planilla
    val defPara = androidx.compose.runtime.mutableStateListOf<String>()
    var defComentario by mutableStateOf("")
    var defFotos by mutableStateOf(0); private set

    private fun abrirMailDefinitiva(d: DefDatos) {
        defDatos = d; defElegida = null; defNombreLibre = d.cliente; defPara.clear(); defComentario = ""
        defFotos = Definitiva.fotos(ctx, d.mat).size
        screen = Screen.Definitiva
        cargarEmpresas()
    }

    fun cargarEmpresas() {
        val d = defDatos ?: return
        defCargando = true; defError = null
        viewModelScope.launch {
            try {
                val e = server.empresas(d.cliente)
                defEmpresas = e
                // si el parecido es claro, queda elegida (el auxiliar la puede cambiar)
                if (defElegida == null && e.segura) e.lista.firstOrNull { it.id == e.sugeridas.firstOrNull() }?.let { elegirEmpresa(it) }
            } catch (ex: Exception) { defError = "No se pudo leer la planilla de mails: ${errorText(ex)}" }
            defCargando = false
        }
    }

    fun elegirEmpresa(e: Empresa?) {
        defElegida = e
        defPara.clear()
        if (e != null) { defPara.addAll(e.mails); defNombreLibre = e.corto }
    }

    fun sacarMail(m: String) { defPara.remove(m) }
    fun agregarMail(raw: String): Boolean {
        val m = raw.trim().lowercase()
        if (!Regex("[a-z0-9._%+\\-]+@[a-z0-9\\-]+(\\.[a-z0-9\\-]+)+").matches(m)) { message = "Ese mail no está bien escrito"; return false }
        if (m !in defPara) defPara.add(m)
        return true
    }

    fun enviarDefinitiva() {
        val d = defDatos ?: return
        val empresa = defElegida?.corto ?: defNombreLibre.trim()
        if (empresa.isEmpty()) { message = "Elegí la empresa"; return }
        if (defPara.isEmpty()) { message = "Falta a quién mandarlo"; return }
        val j = JSONObject().put("clave", "${d.mat}_${System.currentTimeMillis()}").put("contrato", d.contrato).put("mat", d.mat)
            .put("ofi", prefs.oficina?.substringBefore(',') ?: "").put("aux", d.aux).put("empresa", defElegida?.id ?: "")
            .put("empresa_txt", empresa).put("para", defPara.joinToString(",")).put("comentario", defComentario.trim())
            .put("prueba", if (d.prueba) "1" else "")
        Definitiva.encolar(ctx, d.mat, j)
        message = if (d.prueba) "Mail de prueba: te llega a ${prefs.email}"
                  else if (conectado) "El mail a $empresa sale en un momento" else "Sin señal: el mail a $empresa sale solo cuando vuelva"
        defDatos = null
        if (d.prueba) { screen = Screen.Pruebas; return }
        abrirLista()
    }

    /** Salir sin mandar el mail (las fotos ya están en Drive) */
    fun descartarDefinitiva() {
        defDatos?.let { if (!it.prueba) Definitiva.borrar(ctx, it.mat) }
        val prueba = defDatos?.prueba == true
        defDatos = null
        if (prueba) screen = Screen.Pruebas else abrirLista()
    }

    /** Modo pruebas: el mismo mail con las fotos de prueba, pero solo al mail de este celular */
    fun probarDefinitiva(cliente: String) {
        viewModelScope.launch {
            val fs = Compartir.fotos(ctx, PRUEBA).take(4)
            Definitiva.borrar(ctx, "TEST001")
            withContext(Dispatchers.IO) { fs.forEachIndexed { i, f -> Definitiva.guardarCopia(ctx, Uri.fromFile(f), "TEST001", i + 1) } }
            abrirMailDefinitiva(DefDatos(PRUEBA, "TEST001", cliente.ifBlank { "SECURITAS URUGUAY SA" }, "Auto de prueba", prefs.auxId ?: "", prueba = true))
        }
    }

    fun contratoManual(numero: String) {
        if (!Regex("\\d{5}").matches(numero)) { message = "El contrato tiene 5 números"; return }
        val c = contratos.firstOrNull { it.contrato == numero } ?: Contrato(numero, "", "", "", "")
        abrirCamara(c)
    }

    // =============== ACTUALIZACIÓN DE LA APP (publicada en el panel) ===============

    var versionNueva by mutableStateOf<VersionNueva?>(null); private set
    var bajandoVersion by mutableStateOf<Int?>(null); private set   // avance 0..100 mientras baja
    private var versionMirada = 0L

    // novedades de la versión nueva: se muestran en un aviso al tocar Actualizar
    var novedadesAviso by mutableStateOf<List<Novedad>?>(null); private set
    var buscandoNovedades by mutableStateOf(false); private set
    private var novedadesDe: String? = null
    private var novedadesCache: List<Novedad> = emptyList()

    /** Como mucho cada 30 minutos, al actualizar la lista */
    private fun buscarVersion() {
        if (System.currentTimeMillis() - versionMirada < 30 * 60_000L) return
        versionMirada = System.currentTimeMillis()
        viewModelScope.launch {
            runCatching { server.version() }.onSuccess { v ->
                versionNueva = v?.takeIf { Actualizador.esMasNueva(it.version, BuildConfig.VERSION_NAME) }
                versionNueva?.let { nv -> Avisos.versionNueva(ctx, nv.version, Actualizador.novedades(nv.version, BuildConfig.VERSION_NAME)) }
                if (versionNueva != null && abrirAvisoAlCargar) { abrirAvisoAlCargar = false; actualizarApp() }
            }
        }
    }

    /** Tocaron la notificación "Hay una versión nueva": se abre el aviso con las novedades */
    private var abrirAvisoAlCargar = false
    fun desdeNotificacionVersion() {
        Avisos.sacarVersion(ctx)
        if (versionNueva != null) actualizarApp()
        else { abrirAvisoAlCargar = true; versionMirada = 0L; buscarVersion() }
    }

    // ---------- mandar las fotos al cliente por WhatsApp ----------
    var whatsappDe by mutableStateOf<String?>(null); private set           // contrato que se está preparando
    var elegirWhatsappPara by mutableStateOf<Contrato?>(null); private set  // tiene los dos WhatsApp: cuál usar
    var fotosLocales by mutableStateOf<Set<String>>(emptySet()); private set

    /** Contratos que tienen fotos en el celular (para mostrar el botón de WhatsApp) */
    fun refrescarFotosLocales() {
        viewModelScope.launch(Dispatchers.IO) {
            Compartir.limpiar(ctx)
            Definitiva.limpiar(ctx)
            val s = contratos.map { it.contrato }.filter { Compartir.hayFotos(ctx, it) }.toSet()
            withContext(Dispatchers.Main) { fotosLocales = s }
        }
    }

    fun mandarWhatsapp(c: Contrato, paquete: String? = null) {
        if (whatsappDe != null) return
        val hay = Compartir.instalados(ctx)
        if (hay.isEmpty()) { message = "Este celular no tiene WhatsApp"; return }
        val pkg = paquete ?: prefs.whatsapp?.takeIf { it in hay } ?: if (hay.size == 1) hay[0] else { elegirWhatsappPara = c; return }
        elegirWhatsappPara = null
        if (paquete != null) prefs.whatsapp = paquete
        val fotos = Compartir.fotos(ctx, c.contrato)
        if (fotos.isEmpty()) { message = "Las fotos de este contrato ya no están en el celular"; return }
        whatsappDe = c.contrato
        viewModelScope.launch {
            val tel = if (c.contrato == PRUEBA) prefs.pruebaTel.orEmpty()
                      else runCatching { withTimeout(60_000) { server.telefono(c.contrato) } }.getOrDefault("")
            val num = Compartir.numero(tel)
            val texto = "Fotos de la entrega del vehículo ${c.mat} (contrato ${c.contrato}). Sixt Uruguay."
            // WhatsApp le pone el texto a CADA foto: con varias fotos se mandan solas y el texto queda copiado para pegarlo una vez
            val varias = fotos.size > 1
            if (varias) Compartir.copiar(ctx, texto) else if (num != null) Compartir.copiar(ctx, "+$num")
            val ok = Compartir.mandar(ctx, pkg, fotos, num, if (varias) null else texto)
            whatsappDe = null
            message = when {
                !ok -> "No se pudo abrir WhatsApp"
                num == null -> "El contrato no tiene teléfono: elegí el chat del cliente en WhatsApp" + if (varias) ". El texto quedó copiado para pegarlo." else ""
                varias -> "El texto quedó copiado: después de mandar las fotos, mantené apretado y pegalo"
                else -> null
            }
        }
    }

    fun cancelarElegirWhatsapp() { elegirWhatsappPara = null }

    // al terminar de sacar las fotos se ofrece mandarlas
    var ofrecerWhatsapp by mutableStateOf<Contrato?>(null)

    /** Botón Actualizar: primero muestra las novedades (si hay), después baja e instala */
    fun actualizarApp() {
        val v = versionNueva ?: return
        if (bajandoVersion != null || buscandoNovedades) return
        if (novedadesDe == v.version) {
            if (novedadesCache.isNotEmpty()) novedadesAviso = novedadesCache else bajarActualizacion()
            return
        }
        viewModelScope.launch {
            buscandoNovedades = true
            val lista = Actualizador.novedades(v.version, BuildConfig.VERSION_NAME)
            buscandoNovedades = false
            novedadesDe = v.version
            novedadesCache = lista
            if (lista.isNotEmpty()) novedadesAviso = lista else bajarActualizacion()
        }
    }

    /** "Actualizar ahora" en el aviso de novedades */
    fun confirmarActualizacion() {
        novedadesAviso = null
        bajarActualizacion()
    }

    /** "Más tarde" */
    fun cerrarNovedades() {
        novedadesAviso = null
    }

    private fun bajarActualizacion() {
        val v = versionNueva ?: return
        if (bajandoVersion != null) return
        if (!Actualizador.puedeInstalar(ctx)) {
            message = "Activá \"Permitir de esta fuente\" y volvé a tocar Actualizar"
            Actualizador.pedirPermiso(ctx)
            return
        }
        viewModelScope.launch {
            bajandoVersion = 0
            try {
                val apk = Actualizador.bajar(ctx, v) { p -> viewModelScope.launch { bajandoVersion = p } }
                Actualizador.instalar(ctx, apk)
            } catch (e: Exception) {
                message = (e as? UserError)?.message ?: "No se pudo bajar la versión nueva. Probá de nuevo."
            } finally {
                bajandoVersion = null
            }
        }
    }

    // =============== CÁMARA Y SUBIDA ===============

    /** Antes de la cámara: si nadie eligió su nombre hace poco, se pregunta "¿Quién sos?" */
    fun abrirCamara(c: Contrato) {
        val vigente = auxActual != null && System.currentTimeMillis() - prefs.auxDesde < AUX_MINUTOS * 60_000L
        if (!vigente && auxiliares.isNotEmpty()) { pedirAuxPara = c; return }
        if (auxiliares.isEmpty()) message = "No hay auxiliares cargados para esta oficina: las fotos quedan sin nombre"
        irACamara(c)
    }

    private var numeroInicial = 0   // para seguir la numeración si ya se sacaron fotos de ese contrato en este celular

    private fun irACamara(c: Contrato) {
        detenerAuto()
        fotosSesion = 0
        numeroInicial = avance[c.contrato]?.let { it.subidas + it.pendientes } ?: 0
        prefs.auxDesde = System.currentTimeMillis()
        screen = Screen.Camara(c)
    }

    fun cancelarAux() { pedirAuxPara = null }

    /** PIN del auxiliar: se controla en el celular (funciona sin señal) */
    fun elegirAux(a: Auxiliar, pin: String): Boolean {
        if (hashPin(a.id, pin) != a.hash) return false
        prefs.auxId = a.id
        val c = pedirAuxPara
        pedirAuxPara = null
        if (c != null && c.traslado.startsWith("NUEVO|")) {   // traslado escrito a mano: ya se sabe quién es, se crea y se abre la cámara
            prefs.auxDesde = System.currentTimeMillis()
            val p = c.traslado.split("|")
            crearTrasladoManual(c.mat, p.getOrElse(1) { "" }, p.getOrElse(2) { "" })
            return true
        }
        if (c != null) irACamara(c)
        return true
    }

    /** Clave para salir del modo app: con la guardada (anda sin señal) o preguntando al servidor */
    suspend fun claveSalida(pin: String): Boolean {
        prefs.pinHash?.let { if (hashPin("config", pin) == it) return true }
        return runCatching { server.pin(pin) }.getOrDefault(false).also { if (it) prefs.pinHash = hashPin("config", pin) }
    }

    /** Otro auxiliar va a usar el celular */
    fun cambiarAux() { prefs.auxId = null; prefs.auxDesde = 0L; auxCambio++; message = "Listo: al tocar un auto se pide el nombre" }

    private fun hashPin(id: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest("$id:$pin".toByteArray()).joinToString("") { "%02x".format(it) }

    private fun cargarAuxiliares(ofi: String) = viewModelScope.launch {
        runCatching { server.auxiliares(ofi) }.onSuccess { l ->
            auxiliares = l
            prefs.auxiliaresGuardados = JSONArray().apply {
                l.forEach { put(JSONObject().put("id", it.id).put("nombre", it.nombre).put("codigo", it.codigo).put("hash", it.hash)) }
            }.toString()
        }
    }

    private fun leerAuxiliares(json: String?): List<Auxiliar> = runCatching {
        val a = JSONArray(json ?: return emptyList())
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Auxiliar(o.getString("id"), o.getString("nombre"), o.optString("codigo"), o.getString("hash")) } }
    }.getOrDefault(emptyList())

    private fun guardarLista(l: List<Contrato>, hora: String) {
        val arr = JSONArray()
        l.forEach { arr.put(JSONObject().put("c", it.contrato).put("m", it.mat).put("mo", it.modelo).put("cl", it.cliente).put("h", it.hora).put("o", it.ofi)) }
        prefs.listaGuardada = JSONObject().put("dia", hoy()).put("hora", hora).put("ofi", prefs.oficina).put("filas", arr).toString()
    }

    private fun leerLista(): Pair<List<Contrato>?, String?> = runCatching {
        val j = JSONObject(prefs.listaGuardada ?: return null to null)
        if (j.optString("dia") != hoy() || j.optString("ofi") != prefs.oficina) return null to null
        val a = j.getJSONArray("filas")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Contrato(it.getString("c"), it.optString("m"), it.optString("mo"), it.optString("cl"), it.optString("h"), it.optString("o")) } } to j.optString("hora")
    }.getOrDefault(null to null)

    private fun hoy() = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date())

    private fun hayRed(): Boolean = runCatching {
        red.getNetworkCapabilities(red.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(true)

    /** Foto sacada: se achica y entra a la cola de subida */
    fun nuevaFoto(c: Contrato, foto: Uri) {
        fotosSesion += 1
        val n = fotosSesion
        if (c.taller.isNotEmpty()) { fotoTaller(c, foto, n); return }
        viewModelScope.launch {
            try {
                Subidas.agregar(ctx, foto, c.contrato, c.mat, numeroInicial + n, auxActual?.codigo ?: "", marca = marcaTraslado(c))
            } catch (e: Exception) {
                fotosSesion -= 1
                message = "No se pudo guardar la foto. Sacala de nuevo."
            }
        }
    }

    private fun marcaTraslado(c: Contrato): String? = when (c.traslado) { "S" -> Subidas.MARCA_TSAL; "L" -> Subidas.MARCA_TLLE; else -> null }

    /** Fotos elegidas de la galería: de a una (para no llenar la memoria), con el mismo nombre y cola que las de la cámara */
    var cargandoGaleria by mutableStateOf(0); private set
    fun fotosGaleria(c: Contrato, uris: List<Uri>) {
        cargandoGaleria += uris.size
        viewModelScope.launch {
            var mal = 0
            for (u in uris) {
                fotosSesion += 1
                val n = fotosSesion
                try {
                    if (c.taller.isNotEmpty()) {
                        if (esDefinitiva) Definitiva.guardarCopia(ctx, u, tallerMat, n)
                        val nro = contratoTaller()
                        if (nro != null) Subidas.agregar(ctx, u, nro, tallerMat, n, auxActual?.codigo ?: "", marca = marcaModo)
                        else { Subidas.agregarEspera(ctx, u, tallerMat, n); tallerEspera++ }
                    } else Subidas.agregar(ctx, u, c.contrato, c.mat, numeroInicial + n, auxActual?.codigo ?: "", marca = marcaTraslado(c))
                } catch (e: Exception) { fotosSesion -= 1; mal++ }
                cargandoGaleria -= 1
            }
            if (c.taller.isNotEmpty() && contratoTaller() != null && tallerEspera > 0) contratoTallerListo()
            val ok = uris.size - mal
            message = when {
                mal == 0 -> "$ok foto${if (ok == 1) "" else "s"} de la galería en la cola"
                ok == 0 -> "No se pudieron leer las fotos de la galería"
                else -> "$ok fotos en la cola; $mal no se pudieron leer"
            }
        }
    }

    // =============== MODO PRUEBAS (solo ignacio.gomez@sixt.com.uy) ===============
    // Contrato de mentira "PRUEBA": las fotos van a la carpeta PRUEBA de Drive, no se avisa al servidor ni a CarFlow,
    // y el WhatsApp va al teléfono que se ponga acá. También deja probar avisos y lecturas de CarFlow (solo leer).
    val esBeta: Boolean get() = prefs.email.orEmpty().lowercase().substringBefore('@') == "ignacio.gomez"
    val contratoPrueba get() = Contrato(PRUEBA, "TEST001", "Auto de prueba", "PRUEBA", "", prefs.oficina?.substringBefore(',') ?: "")
    var pruebaResultado by mutableStateOf<String?>(null); private set
    var pruebaCargando by mutableStateOf(false); private set
    var fotosPrueba by mutableStateOf(0); private set
    fun abrirPruebas() { if (!esBeta) return; detenerAuto(); pruebaResultado = null; refrescarPrueba(); screen = Screen.Pruebas }
    fun refrescarPrueba() { viewModelScope.launch(Dispatchers.IO) { val n = Compartir.fotos(ctx, PRUEBA).size; withContext(Dispatchers.Main) { fotosPrueba = n } } }
    fun fotosDePrueba() { abrirCamara(contratoPrueba) }
    fun guardarTelPrueba(t: String) { prefs.pruebaTel = t }
    fun whatsappPrueba() { mandarWhatsapp(contratoPrueba) }
    fun borrarFotosPrueba() { Compartir.dirEnviadas(ctx, PRUEBA).deleteRecursively(); refrescarPrueba(); message = "Fotos de prueba borradas del celular" }
    private fun probar(titulo: String, bloque: suspend () -> String) {
        if (pruebaCargando) return
        pruebaCargando = true; pruebaResultado = "$titulo…"
        viewModelScope.launch {
            pruebaResultado = try { "$titulo\n" + withTimeout(120_000) { bloque() } } catch (e: Exception) { "$titulo\nError: ${errorText(e)}" }
            pruebaCargando = false
        }
    }
    fun probarTelefono(contrato: String) = probar("Teléfono del contrato $contrato") {
        val t = server.telefono(contrato)
        "En CarFlow: ${t.ifBlank { "(vacío)" }}\nPara WhatsApp: ${Compartir.numero(t)?.let { "+$it" } ?: "no sirve"}"
    }
    fun probarMatricula(mat: String, tipo: String) = probar("Buscar $mat (${if (tipo == "devolucion") "devolución" else "taller"})") {
        val l = server.buscarMatricula(mat, tipo)
        if (l.isEmpty()) "No encontró contratos" else l.joinToString("\n") { "Contrato ${it.contrato} · ${it.modelo} · ${it.cliente} · ${it.ofi}" }
    }
    fun probarAvisoVersion() { Avisos.versionNueva(ctx, BuildConfig.VERSION_NAME + "-prueba" + System.currentTimeMillis() % 100000, listOf(Novedad(BuildConfig.VERSION_NAME, listOf("Esto es un aviso de prueba.")))); pruebaResultado = "Aviso de versión mandado (mirá las notificaciones)" }
    fun probarMensaje() { Recordatorios.mensajes(ctx, listOf(Mensaje("prueba-" + System.currentTimeMillis(), "Mensaje de prueba desde el modo pruebas.", "IGOMEZ"))); pruebaResultado = "Mensaje de prueba mandado (mirá las notificaciones)" }
    fun estadoPrueba(): String {
        val cola = File(ctx.filesDir, "cola").listFiles()?.size ?: 0
        val fall = Subidas.dirFallidas(ctx).listFiles()?.size ?: 0
        return "Versión ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nCuenta: ${prefs.email}\nOficina: ${prefs.oficina}\nFotos en la cola: $cola · apartadas: $fall\nWhatsApp: ${Compartir.instalados(ctx).joinToString().ifBlank { "no instalado" }} · elegido: ${prefs.whatsapp ?: "-"}"
    }

    fun terminarFotos(c: Contrato) {
        if (c.taller.isNotEmpty()) { terminarTaller(c); return }
        if (c.traslado == "S" || c.traslado == "L") { terminarTraslado(c); return }
        if (c.contrato == PRUEBA) {   // modo pruebas: sin aviso al servidor ni a CarFlow
            val n = fotosSesion
            if (n > 0) { message = "$n foto${if (n == 1) "" else "s"} de prueba: van a la carpeta PRUEBA de Drive"; ofrecerWhatsapp = c }
            screen = Screen.Pruebas; refrescarPrueba(); return
        }
        val n = fotosSesion
        if (n > 0) {
            message = if (conectado) "$n foto${if (n == 1) "" else "s"} del contrato ${c.contrato}: se siguen subiendo solas"
                      else "Sin señal: las $n fotos se suben solas cuando vuelva"
            // corre cuando terminan de subir todas: historial + nota en CarFlow
            Subidas.encolarNota(ctx, c.contrato, c.mat, prefs.auxId ?: "", n, c.ofi.ifBlank { prefs.oficina?.substringBefore(',') ?: "" })
            conCarpeta = conCarpeta + c.contrato
            fotosLocales = fotosLocales + c.contrato
            if (Compartir.instalados(ctx).isNotEmpty()) ofrecerWhatsapp = c   // "¿Le mandás las fotos al cliente?"
            prefs.auxDesde = System.currentTimeMillis()
        }
        if (pedirDeNuevo) { pedirDeNuevo = false; prefs.auxId = null; prefs.auxDesde = 0L; auxCambio++ }
        abrirLista()
    }

    fun reintentarFallidas() {
        val n = Subidas.reintentarFallidas(ctx)
        fallidas = 0
        if (n > 0) message = "$n foto${if (n == 1) "" else "s"} otra vez en la cola"
    }

    private fun calcularAvance(lista: List<WorkInfo>) {
        val porContrato = HashMap<String, Avance>()
        var pend = 0
        for (w in lista) {
            val c = w.tags.firstOrNull { it.startsWith("c_") }?.removePrefix("c_") ?: continue
            val a = porContrato[c] ?: Avance(0, 0)
            porContrato[c] = when {
                w.state == WorkInfo.State.SUCCEEDED -> a.copy(subidas = a.subidas + 1)
                w.state.isFinished -> a
                else -> { pend++; a.copy(pendientes = a.pendientes + 1) }
            }
        }
        avance.clear(); avance.putAll(porContrato)
        pendientesTotal = pend
        fallidas = Subidas.cantidadFallidas(ctx)
    }

    // =============== NAVEGACIÓN ===============

    fun openCredits() { creditsBack = screen; detenerAuto(); screen = Screen.Credits }
    fun closeCredits() { if (creditsBack == Screen.Lista) abrirLista() else if (creditsBack == Screen.Traslados) abrirTraslados() else screen = creditsBack }

    // =============== ÚTILES ===============

    private fun load(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true
            try { block() } catch (e: Exception) { message = errorText(e) } finally { busy = false }
        }
    }

    private fun errorText(e: Throwable): String = when (e) {
        is UserError -> e.message ?: "Error"
        is ServerError -> e.message ?: "Error del servidor"
        is IOException -> "Sin conexión. Revisá internet y volvé a intentar."
        is DriveException -> when (e.code) {
            403 -> "Drive: sin permiso (${e.message})"
            404 -> "La carpeta no existe o no hay acceso."
            else -> "Drive: ${e.message}"
        }
        else -> e.message ?: "Error inesperado"
    }

    override fun onCleared() {
        infos.removeObserver(observer)
        runCatching { red.unregisterNetworkCallback(redCallback) }
        consentWaiter?.complete(null)
    }
}
