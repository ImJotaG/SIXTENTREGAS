package com.igomez.sixtentregas

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.ForegroundInfo
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Cola de fotos: cada foto se achica, se guarda en el teléfono y se sube sola en segundo plano,
 * varias a la vez (antes era de a una y tardaba mucho con señal floja).
 * Si no hay señal o se cierra la app, queda esperando y sigue cuando puede (WorkManager).
 */
object Subidas {
    const val COLA = "subidas"
    const val TAG = "foto"
    fun tagContrato(c: String) = "c_$c"

    private fun dir(ctx: Context) = File(ctx.filesDir, "cola").apply { mkdirs() }
    fun dirFallidas(ctx: Context) = File(ctx.filesDir, "fallidas").apply { mkdirs() }

    private val limpio = { t: String, def: String -> t.filter { it.isLetterOrDigit() }.uppercase().ifEmpty { def } }

    // ---------- INGRESO A TALLER ----------
    /** Las fotos de ingreso a taller llevan _TALLER_ en el nombre y van a una subcarpeta dentro de la del contrato */
    const val MARCA_TALLER = "_TALLER_"
    const val MARCA_DEVOL = "_DEVOL_"     // devolución: fotos de cómo volvió el auto
    const val MARCA_DEFIN = "_DEFIN_"     // devolución definitiva: además se manda el mail a la empresa
    const val MARCA_TSAL = "_TSAL_"       // traslado: fotos de salida (Sixt Fotos > TRASLADOS > TRASLADO ... > SALIDA)
    const val MARCA_TLLE = "_TLLE_"       // traslado: fotos de llegada (... > LLEGADA)
    private val PREFIJOS = mapOf(MARCA_TALLER to "Ingreso a service ", MARCA_DEVOL to "Devolución ", MARCA_DEFIN to "Devolución definitiva ",
                                 MARCA_TSAL to "SALIDA", MARCA_TLLE to "LLEGADA")
    /** Traslado: el "contrato" es T + número de CarFlow o M... (escrito a mano) */
    fun esTraslado(contrato: String) = Regex("(T\\d{4,9}|M\\d{10,16})").matches(contrato)
    /** Fotos que no son de entrega (ingreso a taller o devolución): van a una subcarpeta y no cuentan como fotos de entrega */
    fun esTaller(nombre: String) = PREFIJOS.keys.any { nombre.contains(it) }
    fun marcaDe(nombre: String) = PREFIJOS.keys.firstOrNull { nombre.contains(it) }
    fun nombreSubcarpeta(fecha: Long = System.currentTimeMillis(), marca: String = MARCA_TALLER) =
        if (marca == MARCA_TSAL || marca == MARCA_TLLE) PREFIJOS[marca]!!
        else (PREFIJOS[marca] ?: "Ingreso a service ") + SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date(fecha))

    /** Fotos sacadas antes de saber el contrato (CarFlow todavía buscando): esperan acá, no se suben */
    private fun dirEspera(ctx: Context) = File(ctx.filesDir, "espera").apply { mkdirs() }

    suspend fun agregarEspera(ctx: Context, foto: Uri, mat: String, numero: Int) = withContext(Dispatchers.IO) {
        val bytes = ImageUtil.compress(ctx, foto)
        File(dirEspera(ctx), "${limpio(mat, "SINMAT")}_%02d.jpg".format(numero)).writeBytes(bytes)
        if (foto.scheme == "file") foto.path?.let { File(it).delete() }
    }

    /** Ya se sabe el contrato: las fotos que esperaban pasan a la cola con su nombre y se suben */
    suspend fun soltarEspera(ctx: Context, mat: String, contrato: String, auxCodigo: String, base: Int, marca: String = MARCA_TALLER): Int = withContext(Dispatchers.IO) {
        val m = limpio(mat, "SINMAT")
        val fs = dirEspera(ctx).listFiles()?.filter { it.name.startsWith("${m}_") }?.sortedBy { it.name } ?: emptyList()
        fs.forEach { f ->
            val n = f.name.substringAfterLast("_").substringBefore(".").toIntOrNull() ?: 0
            val destino = File(dir(ctx), "${contrato}_${m}_${limpio(auxCodigo, "AUX")}${marca}%02d.jpg".format(base + n))
            if (f.renameTo(destino)) { Progreso.sumar(ctx, contrato, m); encolar(ctx, destino, contrato) }
        }
        fs.size
    }

    fun borrarEspera(ctx: Context, mat: String) {
        val m = limpio(mat, "SINMAT")
        dirEspera(ctx).listFiles()?.filter { it.name.startsWith("${m}_") }?.forEach { it.delete() }
    }

    /** Achica la foto de la cámara, la deja en la cola y la manda a subir. Devuelve el nombre que va a tener en Drive. */
    suspend fun agregar(ctx: Context, foto: Uri, contrato: String, mat: String, numero: Int, auxCodigo: String, marca: String? = null): String = withContext(Dispatchers.IO) {
        val bytes = ImageUtil.compress(ctx, foto)
        // 53123_ABB1234_IGOMEZ_01.jpg: contrato, matrícula, quién la sacó y número de foto (ingreso a taller: ..._IGOMEZ_TALLER_01.jpg)
        val nombre = "${contrato}_${limpio(mat, "SINMAT")}_${limpio(auxCodigo, "AUX")}${marca ?: "_"}%02d.jpg".format(numero)
        val f = File(dir(ctx), nombre)
        f.writeBytes(bytes)
        if (foto.scheme == "file") foto.path?.let { File(it).delete() }   // la original de la cámara ya no hace falta (las de la galería no se tocan)
        Progreso.sumar(ctx, contrato, limpio(mat, ""))
        encolar(ctx, f, contrato)
        nombre
    }

    private fun encolar(ctx: Context, f: File, contrato: String) {
        val req = OneTimeWorkRequestBuilder<SubirFotoWorker>()
            .setInputData(workDataOf("archivo" to f.absolutePath, "contrato" to contrato))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 15, TimeUnit.SECONDS)   // si falla, reintenta pronto (antes esperaba cada vez el doble)
            .addTag(TAG).addTag(tagContrato(contrato))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)   // arranca enseguida aunque la app esté cerrada
            .build()
        // cada foto es un trabajo aparte: Android sube varias a la vez
        WorkManager.getInstance(ctx).enqueue(req)
    }

    /**
     * Al terminar: avisa al servidor (historial + nota "FOTOS DRIVE" en CarFlow)
     * cuando ya no quedan fotos de ese contrato en la cola.
     */
    fun encolarNota(ctx: Context, contrato: String, mat: String, aux: String, cantidad: Int, ofi: String, tipo: String = "") {
        val stamp = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date())
        val sp = ctx.getSharedPreferences("notas_pendientes", Context.MODE_PRIVATE)
        // si ya había una tanda de este contrato esperando, se suman las fotos
        val antes = sp.getString(contrato, null)?.let { runCatching { org.json.JSONObject(it).optInt("cantidad") }.getOrNull() } ?: 0
        val d = org.json.JSONObject().put("mat", mat).put("aux", aux).put("cantidad", cantidad + antes).put("ofi", ofi).put("sacadas", stamp).put("tipo", tipo)
        sp.edit().putString(contrato, d.toString()).commit()
        lanzarNota(ctx, contrato)
    }

    /** Manda la nota de ese contrato ya (si quedan fotos en la cola, espera; la última foto que sube la vuelve a lanzar) */
    fun lanzarNota(ctx: Context, contrato: String) {
        val raw = ctx.getSharedPreferences("notas_pendientes", Context.MODE_PRIVATE).getString(contrato, null) ?: return
        val d = org.json.JSONObject(raw)
        val req = OneTimeWorkRequestBuilder<NotaWorker>()
            .setInputData(workDataOf("contrato" to contrato, "mat" to d.optString("mat"), "aux" to d.optString("aux"),
                "cantidad" to d.optInt("cantidad"), "ofi" to d.optString("ofi"), "sacadas" to d.optString("sacadas"), "tipo" to d.optString("tipo"), "pendiente" to true))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
            .addTag("nota")
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("nota_$contrato", ExistingWorkPolicy.REPLACE, req)
    }

    fun notaMandada(ctx: Context, contrato: String) =
        ctx.getSharedPreferences("notas_pendientes", Context.MODE_PRIVATE).edit().remove(contrato).apply()

    /** Vuelve a poner en la cola las fotos que no se pudieron subir */
    fun reintentarFallidas(ctx: Context): Int {
        val fs = dirFallidas(ctx).listFiles()?.filter { it.name.endsWith(".jpg") } ?: return 0
        fs.forEach { f ->
            val destino = File(dir(ctx), f.name)
            if (f.renameTo(destino)) {
                val c = f.name.substringBefore("_")
                Progreso.reintento(ctx, c, f.name.split("_").getOrNull(1) ?: "")
                encolar(ctx, destino, c)
            }
        }
        return fs.size
    }

    /** ¿Quedan fotos de ese contrato sin subir? */
    fun quedan(ctx: Context, contrato: String): Boolean = dir(ctx).listFiles()?.any { it.name.startsWith("${contrato}_") } == true

    fun cantidadFallidas(ctx: Context): Int = dirFallidas(ctx).listFiles()?.count { it.name.endsWith(".jpg") } ?: 0

    /** Cuántas fotos se suben a la vez: con más, en señal floja se pisan y tardan más */
    val cupo = Semaphore(3)

    /** Una carpeta por contrato: se busca o crea de a una (dos fotos a la vez no crean dos carpetas) */
    private val carpetaLock = Mutex()
    suspend fun carpeta(ctx: Context, drive: DriveApi, contrato: String, forzar: Boolean = false): String = carpetaLock.withLock {
        carpetaSinLock(ctx, drive, contrato, forzar)
    }

    private suspend fun carpetaSinLock(ctx: Context, drive: DriveApi, contrato: String, forzar: Boolean): String {
        val p = Prefs(ctx)
        if (!forzar) p.carpetaContrato(contrato)?.let { return it }
        val driveId = p.driveId ?: throw IOException("Falta configurar la carpeta de Drive")
        val raiz = p.folderId ?: throw IOException("Falta configurar la carpeta de Drive")
        val id = if (esTraslado(contrato)) {
            // traslados: Sixt Fotos > TRASLADOS > "TRASLADO ABK4324 DARIO LONG 29-12-2026"
            val nombre = p.carpetaTraslado(contrato) ?: "TRASLADO $contrato"
            val tras = (if (!forzar) p.carpetaContrato("TRASLADOS") else null) ?: drive.findOrCreate(driveId, raiz, "TRASLADOS").id.also { p.guardarCarpetaContrato("TRASLADOS", it) }
            drive.findOrCreate(driveId, tras, nombre).id
        } else drive.findOrCreate(driveId, raiz, contrato).id
        p.guardarCarpetaContrato(contrato, id)
        return id
    }

    /** Ingreso a taller: carpeta del contrato > "Ingreso a service 18-12-2026" */
    suspend fun subcarpeta(ctx: Context, drive: DriveApi, contrato: String, nombre: String, forzar: Boolean = false): String = carpetaLock.withLock {
        val p = Prefs(ctx)
        val clave = "$contrato/$nombre"
        if (!forzar) p.carpetaContrato(clave)?.let { return it }
        val driveId = p.driveId ?: throw IOException("Falta configurar la carpeta de Drive")
        val padre = carpetaSinLock(ctx, drive, contrato, forzar)
        val id = (drive.findFolder(driveId, padre, nombre) ?: drive.createFolder(nombre, padre)).id
        p.guardarCarpetaContrato(clave, id)
        id
    }
}

class SubirFotoWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val f = File(inputData.getString("archivo") ?: return Result.success())
        val contrato = inputData.getString("contrato") ?: return Result.success()
        if (!f.exists()) return Result.success()   // ya se subió o se borró

        val drive = DriveApi { force -> Tokens.get(applicationContext, force) ?: throw SinPermiso() }
        return try {
            // ingreso a taller: subcarpeta con la fecha en que se sacó la foto
            val sub = Subidas.marcaDe(f.name)?.let { Subidas.nombreSubcarpeta(f.lastModified(), it) }
            suspend fun destino(forzar: Boolean) = if (sub != null) Subidas.subcarpeta(applicationContext, drive, contrato, sub, forzar)
                                                   else Subidas.carpeta(applicationContext, drive, contrato, forzar)
            var carpeta = destino(false)
            Subidas.cupo.withPermit {
                if (!f.exists()) return Result.success()
                try {
                    drive.uploadJpeg(carpeta, f.name, f.readBytes())
                } catch (e: DriveException) {
                    if (e.code != 404) throw e
                    // la carpeta guardada ya no existe (la borraron): se busca o crea de nuevo
                    carpeta = destino(true)
                    drive.uploadJpeg(carpeta, f.name, f.readBytes())
                }
            }
            Compartir.guardarSubida(applicationContext, f, contrato)   // queda hasta mañana para mandarla por WhatsApp
            Progreso.subio(applicationContext, contrato)
            // era la última foto del contrato: la nota (historial + CarFlow) sale ahora, sin esperar
            if (!Subidas.quedan(applicationContext, contrato)) Subidas.lanzarNota(applicationContext, contrato)
            Result.success()
        } catch (e: SinPermiso) {
            Result.retry()
        } catch (e: IOException) {
            seguirOApartar(f)
        } catch (e: DriveException) {
            // 429 / 5xx: Drive está ocupado; 401: token vencido (se renueva solo); el resto: se reintenta unas veces
            seguirOApartar(f)
        } catch (e: Exception) {
            seguirOApartar(f)
        }
    }

    /** Reintenta; después de muchos intentos aparta la foto (para no trabar la fila) y la app ofrece reintentarla */
    private fun seguirOApartar(f: File): Result {
        if (runAttemptCount < 12) return Result.retry()
        f.renameTo(File(Subidas.dirFallidas(applicationContext), f.name))
        val c = f.name.substringBefore("_")
        Progreso.fallo(applicationContext, c)
        if (!Subidas.quedan(applicationContext, c)) Subidas.lanzarNota(applicationContext, c)
        return Result.success()
    }

    /** En Android viejos el trabajo "urgente" corre como servicio y necesita mostrar la notificación */
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val c = inputData.getString("contrato") ?: ""
        val n = Avisos.armar(applicationContext, c)
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(Avisos.idDe(c), n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
               else ForegroundInfo(Avisos.idDe(c), n)
    }
}

/** Avisa al servidor que terminaron de subir las fotos de un contrato */
class NotaWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val d = inputData
        val c = d.getString("contrato") ?: return Result.success()
        // ya la mandó otra (dos fotos terminaron juntas): no se repite
        if (d.getBoolean("pendiente", false) &&
            applicationContext.getSharedPreferences("notas_pendientes", Context.MODE_PRIVATE).getString(c, null) == null) return Result.success()
        // la nota va cuando subieron todas las fotos del contrato (se suben varias a la vez, sin orden fijo)
        if (Subidas.quedan(applicationContext, c)) return if (runAttemptCount < 80) Result.retry() else Result.success()
        val api = ServerApi { force -> Tokens.get(applicationContext, force) ?: throw SinPermiso() }
        return try {
            val tras = Subidas.esTraslado(c)
            val p = Prefs(applicationContext)
            api.nota(
                c, d.getString("mat") ?: "", d.getString("aux") ?: "",
                d.getInt("cantidad", 0), d.getString("ofi") ?: "", d.getString("sacadas") ?: "", d.getString("tipo") ?: "",
                carpeta = if (tras) p.carpetaTraslado(c).orEmpty() else "", drive = if (tras) p.carpetaContrato(c).orEmpty() else ""
            )
            Subidas.notaMandada(applicationContext, c)
            Result.success()
        } catch (e: ServerError) {
            Subidas.notaMandada(applicationContext, c)
            Result.success()   // el servidor contestó (error de datos): no tiene sentido reintentar
        } catch (e: Exception) {
            if (runAttemptCount < 15) Result.retry() else Result.success()
        }
    }
}
