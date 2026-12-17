package com.igomez.sixtentregas

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class DriveItem(val id: String, val name: String)

class DriveException(val code: Int, message: String) : Exception(message)

/** Una sola conexión para toda la app: no se vuelve a conectar con Google en cada foto */
private val compartido: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(120, TimeUnit.SECONDS)
    .writeTimeout(300, TimeUnit.SECONDS)   // con señal floja una foto puede tardar; antes cortaba a los 2 minutos y empezaba de nuevo
    .retryOnConnectionFailure(true)
    .build()

/** Llamadas REST a Google Drive v3, siempre con soporte de unidades compartidas. */
class DriveApi(private val token: suspend (force: Boolean) -> String) {

    private val http get() = compartido

    private val base = "https://www.googleapis.com/drive/v3"
    private val folderMime = "application/vnd.google-apps.folder"

    // ---------- API publica ----------

    suspend fun listSharedDrives(): List<DriveItem> {
        val out = mutableListOf<DriveItem>()
        var page: String? = null
        do {
            val url = "$base/drives".toHttpUrl().newBuilder()
                .addQueryParameter("pageSize", "100")
                .addQueryParameter("fields", "nextPageToken,drives(id,name)")
                .apply { page?.let { addQueryParameter("pageToken", it) } }
                .build()
            val json = call(url, null)
            out += items(json.optJSONArray("drives"))
            page = json.optString("nextPageToken").ifEmpty { null }
        } while (page != null)
        return out.sortedBy { it.name.lowercase() }
    }

    suspend fun listFolders(driveId: String, parentId: String, limit: Int = 300): List<DriveItem> =
        queryFolders(driveId, "'$parentId' in parents and mimeType='$folderMime' and trashed=false", limit)

    suspend fun findFolder(driveId: String, parentId: String, name: String): DriveItem? =
        queryFolders(
            driveId,
            "name='${name.replace("'", "\\'")}' and '$parentId' in parents and mimeType='$folderMime' and trashed=false",
            1
        ).firstOrNull()

    suspend fun createFolder(name: String, parentId: String): DriveItem {
        val url = "$base/files".toHttpUrl().newBuilder()
            .addQueryParameter("supportsAllDrives", "true")
            .addQueryParameter("fields", "id,name")
            .build()
        val body = JSONObject()
            .put("name", name)
            .put("mimeType", folderMime)
            .put("parents", JSONArray().put(parentId))
            .toString()
            .toRequestBody("application/json; charset=UTF-8".toMediaType())
        val json = call(url, body)
        return DriveItem(json.getString("id"), json.getString("name"))
    }

    /** De estos nombres, cuáles ya tienen carpeta dentro de parentId (de a 25 por consulta) */
    suspend fun foldersExisting(driveId: String, parentId: String, names: List<String>): Set<String> {
        val out = mutableSetOf<String>()
        names.distinct().chunked(25).forEach { grupo ->
            val q = "'$parentId' in parents and mimeType='$folderMime' and trashed=false and (" +
                grupo.joinToString(" or ") { "name='${it.replace("'", "\\'")}'" } + ")"
            queryFolders(driveId, q, 100).forEach { out += it.name }
        }
        return out
    }

    /** Carpeta del contrato dentro de la raíz: si no existe la crea */
    suspend fun findOrCreate(driveId: String, parentId: String, name: String): DriveItem =
        findFolder(driveId, parentId, name) ?: findParecida(driveId, parentId, name) ?: createFolder(name, parentId)

    /** Los que suben a mano a veces crean "RA 53123", "ra 53123" o "RA53123": si existe, se usa esa carpeta */
    private suspend fun findParecida(driveId: String, parentId: String, numero: String): DriveItem? {
        if (!numero.all { it.isDigit() }) return null
        val rx = Regex("^\\s*RA\\s*[-_.]?\\s*0*$numero\\s*$", RegexOption.IGNORE_CASE)
        for (t in listOf(numero, "RA$numero")) {
            val q = "name contains '$t' and '$parentId' in parents and mimeType='$folderMime' and trashed=false"
            queryFolders(driveId, q, 20).firstOrNull { rx.matches(it.name) }?.let { return it }
        }
        return null
    }

    suspend fun uploadJpeg(parentId: String, name: String, bytes: ByteArray): String {
        val url = "https://www.googleapis.com/upload/drive/v3/files".toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("supportsAllDrives", "true")
            .addQueryParameter("fields", "id")
            .build()
        val meta = JSONObject().put("name", name).put("parents", JSONArray().put(parentId)).toString()
        val body = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(meta.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(bytes.toRequestBody("image/jpeg".toMediaType()))
            .build()
        return call(url, body).getString("id")
    }

    // ---------- internos ----------

    private suspend fun queryFolders(driveId: String, q: String, limit: Int): List<DriveItem> {
        val out = mutableListOf<DriveItem>()
        var page: String? = null
        do {
            val url = "$base/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .addQueryParameter("corpora", "drive")
                .addQueryParameter("driveId", driveId)
                .addQueryParameter("includeItemsFromAllDrives", "true")
                .addQueryParameter("supportsAllDrives", "true")
                .addQueryParameter("orderBy", "name")
                .addQueryParameter("pageSize", minOf(limit, 1000).toString())
                .addQueryParameter("fields", "nextPageToken,files(id,name)")
                .apply { page?.let { addQueryParameter("pageToken", it) } }
                .build()
            val json = call(url, null)
            out += items(json.optJSONArray("files"))
            page = json.optString("nextPageToken").ifEmpty { null }
        } while (page != null && out.size < limit)
        return out.take(limit)
    }

    /** GET si body es null, POST si no. Si el token vencio (401) lo renueva y reintenta una vez. */
    private suspend fun call(url: HttpUrl, body: RequestBody?): JSONObject = withContext(Dispatchers.IO) {
        fun build(t: String) = Request.Builder().url(url).header("Authorization", "Bearer $t")
            .apply { if (body != null) post(body) }.build()

        var resp = http.newCall(build(token(false))).execute()
        if (resp.code == 401) {
            resp.close()
            resp = http.newCall(build(token(true))).execute()
        }
        resp.use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) {
                val msg = runCatching { JSONObject(text).getJSONObject("error").getString("message") }
                    .getOrDefault("HTTP ${r.code}")
                throw DriveException(r.code, msg)
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        }
    }

    private fun items(arr: JSONArray?): List<DriveItem> =
        if (arr == null) emptyList()
        else (0 until arr.length()).map { i ->
            arr.getJSONObject(i).let { DriveItem(it.getString("id"), it.getString("name")) }
        }
}
