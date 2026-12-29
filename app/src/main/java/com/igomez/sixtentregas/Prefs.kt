package com.igomez.sixtentregas

import android.content.Context
import org.json.JSONObject

/** Datos guardados en el teléfono: sesión, carpeta de Drive y oficina del celular. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("sixtentregas", Context.MODE_PRIVATE)

    private fun str(key: String) = sp.getString(key, null)
    private fun put(key: String, value: String?) = sp.edit().putString(key, value).apply()

    var email: String?
        get() = str("email"); set(v) = put("email", v)
    var name: String?
        get() = str("name"); set(v) = put("name", v)

    // carpeta raíz donde se crean las carpetas de los contratos (unidad compartida)
    var driveId: String?
        get() = str("driveId"); set(v) = put("driveId", v)
    var folderId: String?
        get() = str("folderId"); set(v) = put("folderId", v)
    var folderPath: String?
        get() = str("folderPath"); set(v) = put("folderPath", v)

    // oficina fija de este celular
    var oficina: String?
        get() = str("oficina"); set(v) = put("oficina", v)
    var oficinaNombre: String?
        get() = str("oficinaNombre"); set(v) = put("oficinaNombre", v)

    // última lista de contratos y auxiliares (para usar sin señal)
    var listaGuardada: String?
        get() = str("lista"); set(v) = put("lista", v)
    // WhatsApp elegido para mandar las fotos (si el celular tiene los dos)
    // modo pruebas (solo ignacio.gomez): teléfono al que van los WhatsApp de prueba
    var pruebaTel: String?
        get() = str("prueba_tel"); set(v) = put("prueba_tel", v)

    var whatsapp: String?
        get() = str("whatsapp"); set(v) = put("whatsapp", v)

    var conCarpeta: String?
        get() = str("conCarpeta"); set(v) = put("conCarpeta", v)
    var auxiliaresGuardados: String?
        get() = str("auxiliares"); set(v) = put("auxiliares", v)

    // auxiliar que está usando el celular (se pide de nuevo pasado un rato)
    var auxId: String?
        get() = str("auxId"); set(v) = put("auxId", v)
    var auxDesde: Long
        get() = sp.getLong("auxDesde", 0L); set(v) = sp.edit().putLong("auxDesde", v).apply()

    // hash de la clave de configuración (para salir del modo app sin señal)
    var pinHash: String?
        get() = str("pinHash"); set(v) = put("pinHash", v)

    val configurado: Boolean get() = folderId != null && driveId != null && oficina != null

    /** Traslados: nombre de la carpeta de Drive de cada uno ("TRASLADO ABK4324 DARIO LONG 29-12-2026"), lo da el servidor */
    @Synchronized
    fun carpetaTraslado(id: String): String? = runCatching { JSONObject(str("tras_nombres") ?: "{}").optString(id).ifEmpty { null } }.getOrNull()

    @Synchronized
    fun guardarCarpetaTraslado(id: String, nombre: String) {
        val j = runCatching { JSONObject(str("tras_nombres") ?: "{}") }.getOrDefault(JSONObject())
        j.put(id, nombre)
        while (j.length() > 200) j.remove(j.keys().next())
        put("tras_nombres", j.toString())
    }

    /** Traslados que ya se fotografiaron en este celular ("T123|S"): no se reclaman mientras el servidor se entera */
    var trasladosHechos: String?
        get() = str("tras_hechos"); set(v) = put("tras_hechos", v)

    /** Id de la carpeta de Drive de cada contrato (para no buscarla en cada foto) */
    @Synchronized
    fun carpetaContrato(contrato: String): String? =
        runCatching { JSONObject(str("carpetas") ?: "{}").optString("${folderId}_$contrato").ifEmpty { null } }.getOrNull()

    @Synchronized
    fun guardarCarpetaContrato(contrato: String, id: String?) {
        val j = runCatching { JSONObject(str("carpetas") ?: "{}") }.getOrDefault(JSONObject())
        val k = "${folderId}_$contrato"
        if (id == null) j.remove(k) else j.put(k, id)
        // que no crezca para siempre
        while (j.length() > 400) j.remove(j.keys().next())
        put("carpetas", j.toString())
    }
}
