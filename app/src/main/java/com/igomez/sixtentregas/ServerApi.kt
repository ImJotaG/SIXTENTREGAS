package com.igomez.sixtentregas

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class Oficina(val sigla: String, val nombre: String)
/** taller: nombre de la subcarpeta si son fotos de "Ingreso a taller" (vacío = fotos de entrega) */
data class Contrato(val contrato: String, val mat: String, val modelo: String, val cliente: String, val hora: String, val ofi: String = "", val taller: String = "",
                    val traslado: String = "")   // traslado: "S" fotos de salida, "L" fotos de llegada (contrato = T123456 o M... si se escribió a mano)

/** Traslado entre oficinas (Cambio de Locación). estado: transito | cerrado | manual */
data class Traslado(val id: String, val mat: String, val modelo: String, val sale: String, val entra: String, val saleNombre: String, val entraNombre: String,
                    val lleva: String, val salida: String, val entrada: String, val estado: String, val carpeta: String,
                    val fotosSalida: Int, val fotosLlegada: Int, val reclamarSalida: Boolean, val reclamarLlegada: Boolean, val lado: String = "",
                    val abrio: String = "") {   // lleva: lo que escribieron en observaciones ("Lleva Rodrigo"); abrio: quién lo abrió en CarFlow
    /** "29/12 17:26" */
    fun hora(f: String) = if (f.length >= 16) "${f.substring(8, 10)}/${f.substring(5, 7)} ${f.substring(11, 16)}" else f
}
data class Traslados(val salen: List<Traslado>, val llegan: List<Traslado>, val oficinas: List<Oficina>)
data class Auxiliar(val id: String, val nombre: String, val codigo: String, val hash: String)

class ServerError(message: String) : Exception(message)

/** Devolución definitiva: una empresa de la planilla de mails */
data class Empresa(val id: String, val nombre: String, val corto: String, val mails: List<String>, val nota: String, val noGrato: Boolean)
/** Encargados de oficina: contratos de su oficina sin fotos y quién los sacó */
data class Faltante(val contrato: String, val mat: String, val modelo: String, val cliente: String, val salida: String, val quien: String?)
data class OfiEncargado(val ofi: String, val nombre: String, val faltan: List<Faltante>)

data class Empresas(val lista: List<Empresa>, val sugeridas: List<String>, val segura: Boolean, val fijos: List<String>, val fecha: String?)

/** Para las notificaciones: contratos que salieron sin fotos y mensajes del panel */
data class Mensaje(val id: String, val texto: String, val por: String)
data class AvisosServidor(val faltan: List<Contrato>, val mensajes: List<Mensaje>, val repetirMin: Int, val desde: String, val hasta: String,
                          val traslados: List<Traslado> = emptyList())

/** Servidor de SIXTAPPS: lee los contratos de CarFlow (la app nunca entra a CarFlow). */
class ServerApi(private val token: suspend (force: Boolean) -> String) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(150, TimeUnit.SECONDS)   // encargados: el servidor puede tardar hasta ~1 minuto leyendo CarFlow
        .build()

    suspend fun oficinas(): List<Oficina> {
        val j = get("inicio")
        val arr = j.optJSONArray("oficinas") ?: return emptyList()
        return (0 until arr.length()).map { arr.getJSONObject(it).let { o -> Oficina(o.getString("sigla"), o.getString("nombre")) } }
    }

    suspend fun contratosHoy(ofi: String): List<Contrato> {
        val j = get("contratos", "ofi" to ofi)
        val arr = j.optJSONArray("filas") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            arr.getJSONObject(i).let {
                Contrato(it.getString("contrato"), it.optString("mat"), it.optString("modelo"), it.optString("cliente"), it.optString("hora"), it.optString("ofi"))
            }
        }
    }

    suspend fun pin(pin: String): Boolean = post("pin", "pin" to pin).optBoolean("ok")

    suspend fun auxiliares(ofi: String): List<Auxiliar> {
        val arr = get("auxiliares", "ofi" to ofi).optJSONArray("auxiliares") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            arr.getJSONObject(i).let { Auxiliar(it.getString("id"), it.getString("nombre"), it.optString("codigo"), it.getString("hash")) }
        }
    }

    /** Ya subieron las fotos de un contrato: queda en el historial y el servidor pone la nota en CarFlow */
    suspend fun nota(contrato: String, mat: String, aux: String, cantidad: Int, ofi: String, sacadas: String, tipo: String = "",
                     carpeta: String = "", drive: String = "") {
        post("nota", "contrato" to contrato, "mat" to mat, "aux" to aux, "cantidad" to cantidad.toString(), "ofi" to ofi, "sacadas" to sacadas, "tipo" to tipo,
            "carpeta" to carpeta, "drive" to drive)
    }

    /** Traslados que salen de la oficina del celular y los que llegan */
    suspend fun traslados(ofi: String): Traslados {
        val j = get("traslados", "ofi" to ofi)
        val o = j.optJSONArray("oficinas")
        return Traslados(lista(j.optJSONArray("salen")), lista(j.optJSONArray("llegan")),
            (0 until (o?.length() ?: 0)).map { i -> o!!.getJSONObject(i).let { Oficina(it.getString("sigla"), it.optString("nombre")) } })
    }

    /** Traslado que todavía no está en CarFlow: lo escribe el auxiliar */
    suspend fun trasladoManual(mat: String, ofi: String, entra: String, aux: String): Traslado {
        val j = post("traslado_manual", "mat" to mat, "ofi" to ofi, "entra" to entra, "aux" to aux)
        return traslado(j.optJSONObject("traslado") ?: throw ServerError(j.optString("error").ifBlank { "No se pudo crear el traslado" }))
    }

    private fun lista(a: org.json.JSONArray?): List<Traslado> = (0 until (a?.length() ?: 0)).map { traslado(a!!.getJSONObject(it)) }

    private fun traslado(t: JSONObject) = Traslado(
        t.getString("id"), t.optString("mat"), t.optString("modelo"), t.optString("sale"), t.optString("entra"),
        t.optString("sale_nombre"), t.optString("entra_nombre"), t.optString("lleva"),
        t.optString("salida"), t.optString("entrada"), t.optString("estado"), t.optString("carpeta"),
        t.optInt("fotos_salida"), t.optInt("fotos_llegada"), t.optBoolean("reclamar_salida"), t.optBoolean("reclamar_llegada"), t.optString("lado"),
        t.optString("abrio").ifBlank { t.optString("usuario") })

    /** Ingreso a taller: contratos abiertos de esa matrícula (el más nuevo primero) */
    suspend fun buscarMatricula(mat: String, tipo: String = "taller"): List<Contrato> {
        val arr = get("buscar", "mat" to mat, "tipo" to tipo).optJSONArray("contratos") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            arr.getJSONObject(i).let { Contrato(it.getString("contrato"), it.optString("mat"), it.optString("modelo"), it.optString("cliente"), it.optString("salida"), it.optString("ofi")) }
        }
    }

    suspend fun avisos(ofi: String): AvisosServidor {
        val j = get("avisos", "ofi" to ofi)
        val f = j.optJSONArray("faltan")
        val m = j.optJSONArray("mensajes")
        return AvisosServidor(
            (0 until (f?.length() ?: 0)).map { i -> f!!.getJSONObject(i).let { Contrato(it.getString("contrato"), it.optString("mat"), it.optString("modelo"), "", it.optString("hora"), it.optString("ofi")) } },
            (0 until (m?.length() ?: 0)).map { i -> m!!.getJSONObject(i).let { Mensaje(it.getString("id"), it.optString("texto"), it.optString("por")) } },
            j.optInt("repetir", 120), j.optString("desde", "07:00"), j.optString("hasta", "22:00"), lista(j.optJSONArray("traslados")))
    }

    /** Teléfono del cliente del contrato (como está en CarFlow, puede venir vacío) */
    suspend fun telefono(contrato: String): String = get("telefono", "contrato" to contrato).optString("tel")

    /** Versión publicada en el panel (null si no hay ninguna) */
    suspend fun version(): VersionNueva? {
        val j = get("version")
        val v = j.optString("version").takeIf { it.isNotBlank() && it != "null" } ?: return null
        val url = j.optString("url").takeIf { it.startsWith("http") } ?: return null
        return VersionNueva(v, url, j.optLong("tam"))
    }

    /** Si esta cuenta es encargada de oficina: lo que falta subir en sus oficinas. null si no es encargada. */
    suspend fun encargado(): List<OfiEncargado>? {
        val j = get("encargado")
        if (!j.optBoolean("es")) return null
        val a = j.optJSONArray("oficinas") ?: return emptyList()
        return (0 until a.length()).map { i -> a.getJSONObject(i).let { o ->
            val f = o.optJSONArray("faltan")
            OfiEncargado(o.optString("ofi"), o.optString("nombre"), (0 until (f?.length() ?: 0)).map { k -> f!!.getJSONObject(k).let { x ->
                Faltante(x.optString("contrato"), x.optString("mat"), x.optString("modelo"), x.optString("cliente"), x.optString("salida"),
                    x.optString("quien").takeIf { it.isNotBlank() && it != "null" })
            } })
        } }
    }

    /** Devolución definitiva: empresas de la planilla y cuáles se parecen al cliente del contrato */
    suspend fun empresas(cliente: String): Empresas {
        val j = get("empresas", "cliente" to cliente)
        val a = j.optJSONArray("empresas")
        val lista = (0 until (a?.length() ?: 0)).map { i -> a!!.getJSONObject(i).let { e ->
            val m = e.optJSONArray("mails")
            Empresa(e.getString("id"), e.optString("nombre"), e.optString("corto").ifBlank { e.optString("nombre") },
                (0 until (m?.length() ?: 0)).map { m!!.getString(it) }, e.optString("nota"), e.optBoolean("nograto"))
        } }
        val s = j.optJSONArray("sugeridas"); val f = j.optJSONArray("fijos")
        return Empresas(lista, (0 until (s?.length() ?: 0)).map { s!!.getString(it) }, j.optBoolean("segura"),
            (0 until (f?.length() ?: 0)).map { f!!.getString(it) }, j.optString("fecha").takeIf { it.isNotBlank() && it != "null" })
    }

    /** Devolución definitiva: manda el mail con las fotos (lo manda el servidor). Devuelve la respuesta tal cual (ok / reintentar). */
    suspend fun definitiva(campos: Map<String, String>, fotos: List<File>): JSONObject {
        val jpg = "image/jpeg".toMediaType()
        return call { t ->
            val b = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("a", "definitiva")
            campos.forEach { (k, v) -> b.addFormDataPart(k, v) }
            fotos.forEach { b.addFormDataPart("fotos[]", it.name, it.asRequestBody(jpg)) }
            Request.Builder().url(BuildConfig.SERVER_URL).post(b.build()).auth(t).build()
        }
    }

    // ---------- internos ----------

    private suspend fun get(a: String, vararg q: Pair<String, String>): JSONObject {
        val url = BuildConfig.SERVER_URL.toHttpUrl().newBuilder().addQueryParameter("a", a)
            .apply { q.forEach { addQueryParameter(it.first, it.second) } }.build()
        return call { t -> Request.Builder().url(url).auth(t).build() }
    }

    private suspend fun post(a: String, vararg f: Pair<String, String>): JSONObject {
        val body = FormBody.Builder().add("a", a).apply { f.forEach { add(it.first, it.second) } }.build()
        return call { t -> Request.Builder().url(BuildConfig.SERVER_URL).post(body).auth(t).build() }
    }

    private fun Request.Builder.auth(t: String) = header("Authorization", "Bearer $t").header("X-Token", t)
        .header("X-App-Version", BuildConfig.VERSION_NAME)   // el panel muestra qué versión tiene cada celular

    /** Si el servidor dice que el token venció (401), se pide uno nuevo y se reintenta una vez. */
    private suspend fun call(build: (String) -> Request): JSONObject = withContext(Dispatchers.IO) {
        var resp = http.newCall(build(token(false))).execute()
        if (resp.code == 401) {
            resp.close()
            resp = http.newCall(build(token(true))).execute()
        }
        resp.use { r ->
            val text = r.body?.string().orEmpty()
            val j = runCatching { JSONObject(text) }.getOrNull()
                ?: throw IOException("El servidor no respondió bien (HTTP ${r.code})")
            if (!r.isSuccessful && j.optString("error").isNotEmpty()) throw ServerError(j.getString("error"))
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            j
        }
    }
}
