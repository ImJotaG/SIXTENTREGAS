package com.igomez.sixtentregas

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.os.Build
import androidx.core.content.ContextCompat
import com.igomez.sixtentregas.ui.AppRoot
import com.igomez.sixtentregas.ui.AppTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.WHITE, Color.BLACK),
            navigationBarStyle = SystemBarStyle.light(Color.WHITE, Color.BLACK)
        )
        setContent { AppTheme { AppRoot(vm, this) } }
        ContextCompat.registerReceiver(this, pantallaOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
        // Android 13 o más: hay que pedir permiso para mostrar la notificación de las subidas
        if (Build.VERSION.SDK_INT >= 33 && !Avisos.puede(this)) pedirAvisos.launch(Manifest.permission.POST_NOTIFICATIONS)
        VersionWorker.programar(this)   // avisa si hay versión nueva aunque la app no se abra
        RecordatorioWorker.programar(this)   // contratos sin fotos y mensajes del panel
        revisarIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        revisarIntent(intent)
    }

    /** Si vino de la notificación "Hay una versión nueva", abre el aviso con las novedades */
    private fun revisarIntent(i: Intent?) {
        if (i?.getBooleanExtra(Avisos.EXTRA_ACTUALIZAR, false) == true) {
            i.removeExtra(Avisos.EXTRA_ACTUALIZAR)
            vm.desdeNotificacionVersion()
        }
    }

    private val pedirAvisos = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Cada vez que se bloquea el celular se vuelve a pedir "¿Quién sos?" */
    private val pantallaOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { vm.pantallaApagada() }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pantallaOff) }
        super.onDestroy()
    }
}
