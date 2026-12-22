package com.igomez.sixtentregas

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Mandarle las fotos de la entrega al cliente por WhatsApp.
 * Las fotos quedan en el celular hasta el día siguiente (después de subir a Drive se mueven a "enviadas/<contrato>").
 */
object Compartir {
    const val WA = "com.whatsapp"
    const val WA_BUSINESS = "com.whatsapp.w4b"
    private const val HORAS = 36L

    fun dirEnviadas(ctx: Context, contrato: String) = File(File(ctx.filesDir, "enviadas"), contrato).apply { mkdirs() }

    /** Ya subió: se guarda para poder mandarla por WhatsApp (si no se puede mover, se borra como antes) */
    fun guardarSubida(ctx: Context, f: File, contrato: String) {
        if (Subidas.esTaller(f.name)) { f.delete(); return }   // las de ingreso a taller no se mandan al cliente
        if (!f.renameTo(File(dirEnviadas(ctx, contrato), f.name))) f.delete()
    }

    /** Borra las de hace más de un día y medio */
    fun limpiar(ctx: Context) {
        val limite = System.currentTimeMillis() - HORAS * 3600_000L
        File(ctx.filesDir, "enviadas").listFiles()?.forEach { d ->
            d.listFiles()?.filter { it.lastModified() < limite }?.forEach { it.delete() }
            if (d.listFiles().isNullOrEmpty()) d.delete()
        }
    }

    /** Todas las fotos de ese contrato que están en el celular: subidas, en la cola o apartadas */
    fun fotos(ctx: Context, contrato: String): List<File> {
        val pre = "${contrato}_"
        val subidas = File(File(ctx.filesDir, "enviadas"), contrato).listFiles()?.toList() ?: emptyList()
        val cola = File(ctx.filesDir, "cola").listFiles()?.filter { it.name.startsWith(pre) } ?: emptyList()
        val fallidas = Subidas.dirFallidas(ctx).listFiles()?.filter { it.name.startsWith(pre) } ?: emptyList()
        return (subidas + cola + fallidas).filter { it.name.endsWith(".jpg") && !Subidas.esTaller(it.name) }.sortedBy { it.name }
    }

    fun hayFotos(ctx: Context, contrato: String) = fotos(ctx, contrato).isNotEmpty()

    /** WhatsApp instalados: Business primero (es el que más se usa) */
    fun instalados(ctx: Context): List<String> = listOf(WA_BUSINESS, WA).filter {
        runCatching { ctx.packageManager.getPackageInfo(it, 0); true }.getOrDefault(false)
    }

    /**
     * Número para WhatsApp (solo dígitos, con código de país):
     * +55 11 9..., 0054..., 59899..., 099123456 / 99123456 (Uruguay sin código)
     */
    fun numero(raw: String): String? {
        val t = raw.trim()
        val d = t.filter { it.isDigit() }
        return when {
            t.startsWith("+") -> d
            d.startsWith("00") -> d.drop(2)
            d.startsWith("598") && d.length >= 11 -> d
            d.startsWith("09") && d.length == 9 -> "598" + d.drop(1)
            d.startsWith("9") && d.length == 8 -> "598$d"
            d.length >= 10 -> d
            else -> null
        }?.takeIf { it.length in 8..15 }
    }

    /**
     * Abre WhatsApp con las fotos. Con número: en el chat del cliente (si ese WhatsApp lo permite).
     * Sin número: WhatsApp pide elegir el chat. Devuelve false si no hay WhatsApp.
     */
    fun mandar(ctx: Context, paquete: String, fotos: List<File>, numero: String?, texto: String?): Boolean {
        val aut = "${ctx.packageName}.archivos"
        val uris = ArrayList<Uri>(fotos.map { FileProvider.getUriForFile(ctx, aut, it) })
        val i = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/jpeg"
            setPackage(paquete)
            if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, uris[0]) else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            if (texto != null) putExtra(Intent.EXTRA_TEXT, texto)   // sin texto con varias fotos: WhatsApp se lo pondría a cada una
            if (numero != null) putExtra("jid", "$numero@s.whatsapp.net")   // abre directo el chat de ese número
            clipData = ClipData.newRawUri("fotos", uris[0]).also { c -> uris.drop(1).forEach { c.addItem(ClipData.Item(it)) } }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try { ctx.startActivity(i); true } catch (e: Exception) { false }
    }

    fun copiar(ctx: Context, texto: String) = runCatching {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Teléfono", texto))
    }
}
