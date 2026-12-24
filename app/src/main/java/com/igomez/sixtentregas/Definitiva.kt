package com.igomez.sixtentregas

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Devolución definitiva: además de subir las fotos a Drive (subcarpeta "Devolución definitiva <fecha>"),
 * se guarda una copia chica de cada foto para el mail a la empresa. El mail lo manda el servidor
 * (cuenta de RentWork) apenas hay señal; si no hay, espera y sale solo.
 */
object Definitiva {
    private const val LADO = 1280      // fotos del mail: livianas (20 fotos ~ 3 MB)
    private const val CALIDAD = 78
    const val MAX_FOTOS = 20           // PHP acepta 20 archivos por pedido
    private const val DIAS = 3L

    private fun raiz(ctx: Context) = File(ctx.filesDir, "definitiva").apply { mkdirs() }
    fun dir(ctx: Context, mat: String) = File(raiz(ctx), mat.filter { it.isLetterOrDigit() }.uppercase().ifEmpty { "SINMAT" }).apply { mkdirs() }

    /** Copia chica de la foto para el mail (antes de que la cola la mueva o la borre) */
    suspend fun guardarCopia(ctx: Context, foto: Uri, mat: String, numero: Int) = withContext(Dispatchers.IO) {
        File(dir(ctx, mat), "%02d.jpg".format(numero)).writeBytes(ImageUtil.compress(ctx, foto, LADO, CALIDAD))
    }

    fun fotos(ctx: Context, mat: String): List<File> =
        dir(ctx, mat).listFiles()?.filter { it.name.endsWith(".jpg") }?.sortedBy { it.name } ?: emptyList()

    /** Si sacaron más de las que entran en un mail: se eligen repartidas (la primera y la última siempre) */
    fun paraMail(fotos: List<File>): List<File> {
        if (fotos.size <= MAX_FOTOS) return fotos
        return (0 until MAX_FOTOS).map { i -> fotos[(i * (fotos.size - 1).toDouble() / (MAX_FOTOS - 1)).toInt()] }.distinct()
    }

    fun borrar(ctx: Context, mat: String) { dir(ctx, mat).deleteRecursively() }

    /** Empezó otra devolución definitiva de la misma matrícula: se borra lo que no se mandó (salvo un mail esperando señal) */
    fun empezar(ctx: Context, mat: String) {
        val d = dir(ctx, mat)
        if (File(d, "mail.json").exists()) return
        d.listFiles()?.forEach { it.delete() }
    }

    fun limpiar(ctx: Context) {
        val limite = System.currentTimeMillis() - DIAS * 86_400_000L
        raiz(ctx).listFiles()?.forEach { d -> if (d.lastModified() < limite && !File(d, "mail.json").exists()) d.deleteRecursively() }
    }

    /** Deja el mail listo y lo manda en segundo plano (sale cuando hay señal) */
    fun encolar(ctx: Context, mat: String, datos: JSONObject) {
        val d = dir(ctx, mat)
        File(d, "mail.json").writeText(datos.toString())
        val req = OneTimeWorkRequestBuilder<DefinitivaWorker>()
            .setInputData(workDataOf("dir" to d.absolutePath))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 60, TimeUnit.SECONDS)
            .addTag("definitiva")
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("definitiva_${d.name}", ExistingWorkPolicy.REPLACE, req)
    }

    // ---------- aviso del resultado ----------
    private const val CANAL = "definitiva"

    fun avisar(ctx: Context, titulo: String, texto: String, id: Int) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CANAL) == null)
                nm.createNotificationChannel(NotificationChannel(CANAL, "Mails de devolución definitiva", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val abrir = PendingIntent.getActivity(ctx, 7, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CANAL)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(titulo).setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setContentIntent(abrir).setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}

/** Manda el mail de devolución definitiva (lo arma y lo envía el servidor). */
class DefinitivaWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val d = File(inputData.getString("dir") ?: return Result.success())
        val arch = File(d, "mail.json")
        if (!arch.exists()) return Result.success()
        val j = runCatching { JSONObject(arch.readText()) }.getOrNull() ?: return Result.success()
        val ctx = applicationContext
        val titulo = "Devolución definitiva ${j.optString("mat")}"
        val id = 6000 + (d.name.hashCode() and 0xFFFF)
        val campos = mutableMapOf<String, String>()
        j.keys().forEach { k -> campos[k] = j.optString(k) }
        val api = ServerApi { force -> Tokens.get(ctx, force) ?: throw SinPermiso() }
        return try {
            val r = api.definitiva(campos, Definitiva.paraMail(Definitiva.fotos(ctx, d.name)))
            if (r.optBoolean("ok")) {
                d.deleteRecursively()
                Definitiva.avisar(ctx, "Mail enviado", "$titulo: le llegó a ${j.optString("empresa_txt")}.", id)
                Result.success()
            } else if (r.optBoolean("reintentar") && runAttemptCount < 10) {
                Result.retry()
            } else {
                arch.delete()   // no se reintenta más: las fotos quedan hasta que se limpien
                Definitiva.avisar(ctx, "No salió el mail", "$titulo: ${r.optString("error", "error del servidor")}. Mandalo a mano.", id)
                Result.success()
            }
        } catch (e: ServerError) {
            arch.delete()
            Definitiva.avisar(ctx, "No salió el mail", "$titulo: ${e.message}. Mandalo a mano.", id)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 30) Result.retry()
            else { arch.delete(); Definitiva.avisar(ctx, "No salió el mail", "$titulo: no hubo forma de conectarse. Mandalo a mano.", id); Result.success() }
        }
    }
}
