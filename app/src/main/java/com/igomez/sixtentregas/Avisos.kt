package com.igomez.sixtentregas

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Cuántas fotos de cada contrato hay para subir y cuántas ya subieron, y la notificación
 * "Subiendo fotos · Contrato 53123 · ABB1234 · 3 de 10 (30%)".
 */
object Progreso {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("progreso_subidas", Context.MODE_PRIVATE)

    /** Una foto más en la cola de ese contrato */
    @Synchronized fun sumar(ctx: Context, contrato: String, mat: String) {
        val p = sp(ctx)
        p.edit().putInt("t_$contrato", p.getInt("t_$contrato", 0) + 1).putString("m_$contrato", mat).commit()
        Avisos.mostrar(ctx, contrato)
    }

    /** Una foto apartada vuelve a la cola (Reintentar) */
    @Synchronized fun reintento(ctx: Context, contrato: String, mat: String) {
        val p = sp(ctx)
        val f = p.getInt("f_$contrato", 0)
        if (f > 0) p.edit().putInt("f_$contrato", f - 1).commit()
        else p.edit().putInt("t_$contrato", p.getInt("t_$contrato", 0) + 1).putString("m_$contrato", mat).commit()
        Avisos.mostrar(ctx, contrato)
    }

    @Synchronized fun subio(ctx: Context, contrato: String) = mover(ctx, contrato, "s_")
    @Synchronized fun fallo(ctx: Context, contrato: String) = mover(ctx, contrato, "f_")

    private fun mover(ctx: Context, contrato: String, k: String) {
        val p = sp(ctx)
        if (p.getInt("t_$contrato", 0) == 0) return
        p.edit().putInt("$k$contrato", p.getInt("$k$contrato", 0) + 1).commit()
        Avisos.mostrar(ctx, contrato)
    }

    data class Estado(val total: Int, val subidas: Int, val fallidas: Int, val mat: String) {
        val terminado get() = total > 0 && subidas + fallidas >= total
        val pct get() = if (total == 0) 0 else subidas * 100 / total
    }

    fun estado(ctx: Context, contrato: String): Estado {
        val p = sp(ctx)
        return Estado(p.getInt("t_$contrato", 0), p.getInt("s_$contrato", 0), p.getInt("f_$contrato", 0), p.getString("m_$contrato", "") ?: "")
    }

    fun limpiar(ctx: Context, contrato: String) {
        sp(ctx).edit().remove("t_$contrato").remove("s_$contrato").remove("f_$contrato").remove("m_$contrato").commit()
    }
}

object Avisos {
    private const val CANAL = "subidas"

    fun puede(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun canal(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CANAL) == null) {
            nm.createNotificationChannel(NotificationChannel(CANAL, "Subida de fotos", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Cuánto falta para que suban las fotos de cada contrato"
                setShowBadge(false)
            })
        }
    }

    fun idDe(contrato: String) = 4000 + (contrato.filter { it.isDigit() }.takeLast(7).toIntOrNull() ?: contrato.hashCode() and 0xFFFF)

    /** Arma la notificación del contrato según cuántas subieron */
    fun armar(ctx: Context, contrato: String): android.app.Notification {
        canal(ctx)
        val e = Progreso.estado(ctx, contrato)
        val abrir = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val auto = if (e.mat.isNotBlank()) " · ${e.mat}" else ""
        val b = NotificationCompat.Builder(ctx, CANAL)
            .setContentIntent(abrir)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        return if (e.terminado) {
            b.setSmallIcon(android.R.drawable.stat_sys_upload_done)
                .setContentTitle(if (e.fallidas == 0) "Fotos subidas · Contrato $contrato" else "Contrato $contrato: faltan fotos")
                .setContentText(if (e.fallidas == 0) "${e.mat} · ${e.subidas} de ${e.total} (100%)".trimStart(' ', '·')
                                else "${e.mat} · subieron ${e.subidas} de ${e.total}. Abrí la app y tocá Reintentar.".trimStart(' ', '·'))
                .setOngoing(false).setAutoCancel(true)
                .apply { if (e.fallidas == 0) setTimeoutAfter(10 * 60_000L) }
                .build()
        } else {
            b.setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle("Subiendo fotos · Contrato $contrato$auto")
                .setContentText("${e.subidas} de ${e.total} (${e.pct}%)")
                .setProgress(e.total, e.subidas, false)
                .setOngoing(true)
                .build()
        }
    }

    /** Muestra o actualiza la notificación del contrato (si el celular dejó mostrar notificaciones) */
    fun mostrar(ctx: Context, contrato: String) {
        val e = Progreso.estado(ctx, contrato)
        if (e.total == 0) return
        if (puede(ctx)) runCatching { NotificationManagerCompat.from(ctx).notify(idDe(contrato), armar(ctx, contrato)) }
        if (e.terminado) Progreso.limpiar(ctx, contrato)
    }

    // ---------- versión nueva ----------
    private const val CANAL_VERSION = "version"
    private const val ID_VERSION = 3999
    const val EXTRA_ACTUALIZAR = "actualizar"

    /** "Hay una versión nueva de Sixt Entregas" con lo que trae. Una sola vez por versión. */
    fun versionNueva(ctx: Context, version: String, novedades: List<Novedad>) {
        val sp = ctx.getSharedPreferences("avisos", Context.MODE_PRIVATE)
        if (sp.getString("version_avisada", null) == version) return
        if (!puede(ctx)) return
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CANAL_VERSION) == null)
                nm.createNotificationChannel(NotificationChannel(CANAL_VERSION, "Versión nueva de la app", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val cambios = novedades.flatMap { it.cambios }
        val texto = if (cambios.isEmpty()) "Tocá para ver qué trae y actualizar." else cambios.joinToString("\n") { "• $it" }
        val abrir = PendingIntent.getActivity(ctx, 1,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_ACTUALIZAR, true).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CANAL_VERSION)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Hay una versión nueva: $version")
            .setContentText(cambios.firstOrNull() ?: "Tocá para ver qué trae y actualizar.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(ID_VERSION, n) }
        sp.edit().putString("version_avisada", version).apply()
    }

    fun sacarVersion(ctx: Context) = runCatching { NotificationManagerCompat.from(ctx).cancel(ID_VERSION) }
}

/** Cada 3 horas se fija si hay versión nueva, aunque la app no se abra */
class VersionWorker(ctx: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        val api = ServerApi { force -> Tokens.get(applicationContext, force) ?: throw SinPermiso() }
        runCatching {
            val v = api.version() ?: return androidx.work.ListenableWorker.Result.success()
            if (Actualizador.esMasNueva(v.version, BuildConfig.VERSION_NAME))
                Avisos.versionNueva(applicationContext, v.version, Actualizador.novedades(v.version, BuildConfig.VERSION_NAME))
        }
        return androidx.work.ListenableWorker.Result.success()
    }

    companion object {
        fun programar(ctx: Context) {
            val req = androidx.work.PeriodicWorkRequestBuilder<VersionWorker>(3, java.util.concurrent.TimeUnit.HOURS)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            androidx.work.WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("version", androidx.work.ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
