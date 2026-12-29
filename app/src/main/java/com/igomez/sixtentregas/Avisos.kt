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

    private fun etiqueta(c: String) = if (Subidas.esTraslado(c)) "Traslado" else "Contrato $c"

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
                .setContentTitle(if (e.fallidas == 0) "Fotos subidas · ${etiqueta(contrato)}" else "${etiqueta(contrato)}: faltan fotos")
                .setContentText(if (e.fallidas == 0) "${e.mat} · ${e.subidas} de ${e.total} (100%)".trimStart(' ', '·')
                                else "${e.mat} · subieron ${e.subidas} de ${e.total}. Abrí la app y tocá Reintentar.".trimStart(' ', '·'))
                .setOngoing(false).setAutoCancel(true)
                .apply { if (e.fallidas == 0) setTimeoutAfter(10 * 60_000L) }
                .build()
        } else {
            b.setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle("Subiendo fotos · ${etiqueta(contrato)}$auto")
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


/**
 * Cada 30 minutos le pregunta al servidor:
 *  - qué contratos de la oficina ya salieron y no tienen fotos -> "Contrato 53123 · ABC1234 sin fotos"
 *  - si hay mensajes nuevos escritos en el panel (avisos.php) -> se muestran una sola vez
 */
class RecordatorioWorker(ctx: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        val ctx = applicationContext
        val prefs = Prefs(ctx)
        val ofi = prefs.oficina ?: return androidx.work.ListenableWorker.Result.success()
        if (!Avisos.puede(ctx)) return androidx.work.ListenableWorker.Result.success()
        val api = ServerApi { force -> Tokens.get(ctx, force) ?: throw SinPermiso() }
        val r = runCatching { api.avisos(ofi) }.getOrElse { return androidx.work.ListenableWorker.Result.success() }
        Recordatorios.mensajes(ctx, r.mensajes)
        Recordatorios.sinFotos(ctx, r, prefs.conCarpeta?.split(",")?.toSet() ?: emptySet())
        Recordatorios.traslados(ctx, r.traslados, prefs.trasladosHechos?.split(",")?.toSet() ?: emptySet())
        return androidx.work.ListenableWorker.Result.success()
    }

    companion object {
        fun programar(ctx: Context) {
            val req = androidx.work.PeriodicWorkRequestBuilder<RecordatorioWorker>(30, java.util.concurrent.TimeUnit.MINUTES)
                .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                .build()
            androidx.work.WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("recordatorio", androidx.work.ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

object Recordatorios {
    private const val CANAL_FALTAN = "sin_fotos"
    private const val CANAL_MSJ = "mensajes"
    private const val ID_RESUMEN = 3990

    private fun sp(ctx: Context) = ctx.getSharedPreferences("recordatorios", Context.MODE_PRIVATE)

    private fun canales(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CANAL_FALTAN) == null)
            nm.createNotificationChannel(NotificationChannel(CANAL_FALTAN, "Contratos sin fotos", NotificationManager.IMPORTANCE_DEFAULT))
        if (nm.getNotificationChannel(CANAL_MSJ) == null)
            nm.createNotificationChannel(NotificationChannel(CANAL_MSJ, "Mensajes de la oficina", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun abrir(ctx: Context, req: Int) = PendingIntent.getActivity(ctx, req, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Mensajes del panel: cada uno una sola vez */
    fun mensajes(ctx: Context, lista: List<Mensaje>) {
        if (lista.isEmpty()) return
        canales(ctx)
        val vistos = (sp(ctx).getString("vistos", "") ?: "").split(",").filter { it.isNotBlank() }.toMutableList()
        for (m in lista) {
            if (m.id in vistos) continue
            val n = NotificationCompat.Builder(ctx, CANAL_MSJ)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Mensaje de la oficina")
                .setContentText(m.texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(m.texto + if (m.por.isNotBlank()) "\n— ${m.por}" else ""))
                .setContentIntent(abrir(ctx, 2)).setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(ctx).notify(5000 + (m.id.hashCode() and 0xFFFF), n) }
            vistos += m.id
        }
        sp(ctx).edit().putString("vistos", vistos.takeLast(60).joinToString(",")).apply()
    }

    private const val CANAL_TRAS = "traslados"
    private const val ID_TRAS = 3991

    /**
     * Traslados sin fotos (salida o llegada): una notificación fija (no se puede deslizar) que vuelve a sonar
     * cada vez que se revisa (cada 30 minutos) hasta que se suban. Se va sola cuando el servidor ya tiene las fotos.
     */
    fun traslados(ctx: Context, lista: List<Traslado>, hechos: Set<String>) {
        val nm = NotificationManagerCompat.from(ctx)
        val faltan = lista.filter { "${it.id}|${if (it.lado == "salida") "S" else "L"}" !in hechos && !Subidas.quedan(ctx, it.id) }
        if (faltan.isEmpty()) { nm.cancel(ID_TRAS); return }
        if (Build.VERSION.SDK_INT >= 26) {
            val m = ctx.getSystemService(NotificationManager::class.java)
            if (m.getNotificationChannel(CANAL_TRAS) == null)
                m.createNotificationChannel(NotificationChannel(CANAL_TRAS, "Traslados sin fotos", NotificationManager.IMPORTANCE_HIGH))
        }
        val lineas = faltan.map { "${it.mat}: fotos de ${if (it.lado == "salida") "salida (va a ${it.entraNombre})" else "llegada (viene de ${it.saleNombre})"}" }
        val titulo = if (faltan.size == 1) "Traslado ${faltan[0].mat} sin fotos" else "${faltan.size} traslados sin fotos"
        val n = NotificationCompat.Builder(ctx, CANAL_TRAS)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(titulo)
            .setContentText(lineas.first() + if (faltan.size > 1) " y ${faltan.size - 1} más" else "")
            .setStyle(NotificationCompat.InboxStyle().also { st -> lineas.take(7).forEach { st.addLine(it) }; st.setSummaryText("Hay que subirlas sí o sí") })
            .setContentIntent(abrir(ctx, 6))
            .setOngoing(true).setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(ID_TRAS, n) }
    }

    /** Contratos sin fotos: uno por notificación (o un resumen si son muchos), repitiendo cada tanto */
    fun sinFotos(ctx: Context, r: AvisosServidor, sacadas: Set<String>) {
        val nm = NotificationManagerCompat.from(ctx)
        val p = sp(ctx)
        val activos = (p.getString("activos", "") ?: "").split(",").filter { it.isNotBlank() }.toSet()
        // los que ya se fotografiaron en este celular (o se están subiendo) no se avisan
        val faltan = r.faltan.filter { it.contrato !in sacadas && !Subidas.quedan(ctx, it.contrato) }
        val ids = faltan.map { it.contrato }.toSet()
        // los que ya tienen fotos: se saca la notificación
        (activos - ids).forEach { nm.cancel(Avisos.idDe(it) + 100000) }
        if (faltan.size <= 3) nm.cancel(ID_RESUMEN)
        val hora = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())
        val enHorario = hora >= r.desde && hora < r.hasta
        val ahora = System.currentTimeMillis()
        val cada = r.repetirMin.coerceAtLeast(30) * 60_000L
        val editor = p.edit().putString("activos", ids.joinToString(","))
        if (enHorario && faltan.isNotEmpty()) {
            canales(ctx)
            val toca = faltan.filter { ahora - p.getLong("u_${it.contrato}", 0L) >= cada }
            if (toca.isNotEmpty()) {
                if (faltan.size > 3) {
                    val n = NotificationCompat.Builder(ctx, CANAL_FALTAN)
                        .setSmallIcon(android.R.drawable.ic_menu_camera)
                        .setContentTitle("${faltan.size} contratos sin fotos")
                        .setContentText("No te olvides de sacarles las fotos.")
                        .setStyle(NotificationCompat.InboxStyle().also { st -> faltan.take(7).forEach { st.addLine("${it.contrato} · ${it.mat} · salió ${it.hora}") }; if (faltan.size > 7) st.setSummaryText("y ${faltan.size - 7} más") })
                        .setContentIntent(abrir(ctx, 3)).setAutoCancel(true)
                        .build()
                    activos.forEach { nm.cancel(Avisos.idDe(it) + 100000) }
                    runCatching { nm.notify(ID_RESUMEN, n) }
                } else {
                    for (c in toca) {
                        val n = NotificationCompat.Builder(ctx, CANAL_FALTAN)
                            .setSmallIcon(android.R.drawable.ic_menu_camera)
                            .setContentTitle("Contrato ${c.contrato} · ${c.mat} sin fotos")
                            .setContentText("Salió a las ${c.hora}${if (c.ofi.isNotBlank()) " de ${c.ofi}" else ""}. No te olvides de sacarle las fotos.")
                            .setStyle(NotificationCompat.BigTextStyle().bigText("${c.modelo.ifBlank { "" }}${if (c.modelo.isNotBlank()) "\n" else ""}Salió a las ${c.hora}${if (c.ofi.isNotBlank()) " de ${c.ofi}" else ""}. No te olvides de sacarle las fotos."))
                            .setContentIntent(abrir(ctx, 4)).setAutoCancel(true)
                            .build()
                        runCatching { nm.notify(Avisos.idDe(c.contrato) + 100000, n) }
                    }
                }
                toca.forEach { editor.putLong("u_${it.contrato}", ahora) }
            }
        }
        editor.apply()
    }
}
