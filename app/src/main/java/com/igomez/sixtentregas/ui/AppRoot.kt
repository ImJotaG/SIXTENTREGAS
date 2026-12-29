package com.igomez.sixtentregas.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.igomez.sixtentregas.AppViewModel
import com.igomez.sixtentregas.Screen

@Composable
fun AppRoot(vm: AppViewModel, activity: Activity) {
    // Pantalla de Google para dar permiso a Drive (solo la primera vez)
    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { vm.onConsentResult(it.resultCode, it.data) }
    LaunchedEffect(vm.consentIntent) {
        vm.consentIntent?.let { consentLauncher.launch(IntentSenderRequest.Builder(it.intentSender).build()) }
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let {
            snackbar.showSnackbar(it)
            vm.message = null
        }
    }

    Box(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding()) {
        AnimatedContent(
            targetState = vm.screen,
            contentKey = { it::class },
            transitionSpec = {
                (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 10 }) togetherWith fadeOut(tween(140))
            },
            label = "nav"
        ) { s ->
            when (s) {
                Screen.Login -> LoginScreen(vm.busy, onLogin = { vm.signIn(activity) }, onCredits = vm::openCredits)
                Screen.Pin -> PinScreen(vm)
                Screen.PickFolder -> PickerScreen(vm)
                Screen.PickOficina -> OficinaScreen(vm)
                Screen.Lista -> ListaScreen(vm)
                Screen.Manual -> ManualScreen(vm)
                Screen.Taller -> TallerScreen(vm)
                is Screen.Camara -> CameraScreen(
                    vm.contratoCamara(s.c), vm.fotosSesion, vm.avance[s.c.contrato],
                    onPhoto = { vm.nuevaFoto(s.c, it) }, onTerminar = { vm.terminarFotos(s.c) }, onGaleria = { vm.fotosGaleria(s.c, it) }
                )
                Screen.Credits -> CreditsScreen(onBack = vm::closeCredits)
                Screen.Pruebas -> PruebasScreen(vm)
                Screen.Definitiva -> DefinitivaScreen(vm)
                Screen.Traslados -> TrasladosScreen(vm)
            }
        }
        // "¿Quién sos?" antes de la cámara: desde cualquier pantalla (lista, contrato a mano, ingreso a taller)
        vm.pedirAuxPara?.let { c -> QuienSosDialog(vm.auxiliares, c, onElegir = vm::elegirAux, onCancelar = vm::cancelarAux) }
        DialogosWhatsapp(vm)
        if (vm.tallerPedirNumero) NumeroTallerDialog(vm)
        if (vm.tallerTerminando) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
                androidx.compose.material3.CircularProgressIndicator(color = Color.White)
                androidx.compose.material3.Text("Buscando el contrato en CarFlow…", color = Color.White, modifier = Modifier.padding(top = 14.dp))
            }
        }
        // sin internet en pantallas sin aviso propio (al arrancar como pantalla de inicio sin WiFi)
        if (!vm.conectado && vm.screen != Screen.Lista && vm.screen !is Screen.Camara) {
            WifiAviso("Sin internet", Modifier.align(Alignment.TopCenter).padding(12.dp))
        }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
            Snackbar(it, containerColor = Tinta, contentColor = Color.White, shape = RoundedCornerShape(12.dp))
        }
    }
}
