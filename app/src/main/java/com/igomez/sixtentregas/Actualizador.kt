package com.igomez.sixtentregas

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** Versión publicada en el panel (FOTOS/app.php) */
data class VersionNueva(val version: String, val url: String, val tam: Long)

/** Baja el APK publicado y abre el instalador de Android (misma firma: se instala encima, sin perder nada) */
object Actualizador {

    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).build()

    /** true si "1.5.0" es más nueva que "1.4.0" */
    fun esMasNueva(publicada: String, actual: String): Boolean {
        val a = publicada.split('.').map { it.toIntOrNull() ?: 0 }
        val b = actual.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Android 8+: la app necesita el permiso "Instalar apps desconocidas" (se da una sola vez) */
    fun puedeInstalar(ctx: Context) = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun pedirPermiso(ctx: Context) {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Baja el APK informando el avance (0..100) */
    suspend fun bajar(ctx: Context, v: VersionNueva, avance: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "actualizacion").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val destino = File(dir, "SixtEntregas-${v.version}.apk")
        http.newCall(Request.Builder().url(v.url).build()).execute().use { r ->
            if (!r.isSuccessful) throw UserError("No se pudo bajar la versión nueva (${r.code}).")
            val body = r.body ?: throw UserError("No se pudo bajar la versión nueva.")
            val total = body.contentLength().takeIf { it > 0 } ?: v.tam
            var leidos = 0L; var ultimo = -1
            body.byteStream().use { inp ->
                destino.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        out.write(buf, 0, n); leidos += n
                        if (total > 0) { val p = (leidos * 100 / total).toInt(); if (p != ultimo) { ultimo = p; avance(p) } }
                    }
                }
            }
            if (total > 0 && leidos < total) throw UserError("La descarga se cortó. Probá de nuevo.")
        }
        destino
    }

    /** Abre "¿Querés actualizar esta app?" de Android */
    fun instalar(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.archivos", apk)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }
}
