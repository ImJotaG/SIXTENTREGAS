package com.igomez.sixtentregas

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Token de Google (permiso de Drive) compartido entre la pantalla y la subida en segundo plano.
 * get() devuelve null si Google necesita que la persona vuelva a dar permiso (eso solo lo puede hacer la pantalla).
 */
object Tokens {
    private val lock = Mutex()
    @Volatile private var cached: String? = null

    suspend fun get(ctx: Context, force: Boolean = false): String? = lock.withLock {
        if (force) {
            cached?.let { AuthManager.clearToken(ctx, it) }
            cached = null
        }
        cached?.let { return it }
        val email = Prefs(ctx).email ?: return null
        val r = AuthManager.authorize(ctx, email)
        if (r.hasResolution()) return null
        cached = r.accessToken
        cached
    }

    fun set(token: String?) { cached = token }
}

class SinPermiso : Exception("Hay que volver a dar permiso a Google Drive: abrí la app.")
