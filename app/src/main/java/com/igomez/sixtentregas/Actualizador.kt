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

/** Mejoras de una versión, sacadas de NOVEDADES.md del repositorio */
data class Novedad(val version: String, val cambios: List<String>)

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

    /**
     * Novedades que trae la versión publicada (las de todas las versiones entre la instalada y la publicada).
     * Salen de NOVEDADES.md del repositorio, que se actualiza junto con cada versión.
     * Si no hay internet o no hay texto, devuelve vacío y se actualiza como siempre.
     */
    suspend fun novedades(publicada: String, actual: String): List<Novedad> = withContext(Dispatchers.IO) {
        runCatching {
            val rapido = http.newBuilder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).build()
            val texto = rapido.newCall(Request.Builder().url(NOVEDADES_URL).build()).execute().use { r ->
                if (!r.isSuccessful) return@runCatching emptyList<Novedad>()
                r.body?.string().orEmpty()
            }
            leerNovedades(texto).filter { esMasNueva(it.version, actual) && !esMasNueva(it.version, publicada) }
        }.getOrDefault(emptyList())
    }

    /** "## 1.7.0" abre una versión; cada "- texto" es una mejora */
    fun leerNovedades(texto: String): List<Novedad> {
        val lista = mutableListOf<Novedad>()
        var version: String? = null
        var cambios = mutableListOf<String>()
        fun cerrar() { version?.let { v -> if (cambios.isNotEmpty()) lista += Novedad(v, cambios) } }
        texto.lineSequence().map { it.trim() }.forEach { l ->
            when {
                l.startsWith("## ") -> {
                    cerrar()
                    version = l.removePrefix("## ").trim().split(' ').first()
                    cambios = mutableListOf()
                }
                version != null && (l.startsWith("- ") || l.startsWith("* ")) ->
                    cambios.add(l.drop(2).replace("**", "").trim())
            }
        }
        cerrar()
        return lista
    }

    private const val NOVEDADES_URL = "https://raw.githubusercontent.com/ImJotaG/SIXTENTREGAS/main/NOVEDADES.md"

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
