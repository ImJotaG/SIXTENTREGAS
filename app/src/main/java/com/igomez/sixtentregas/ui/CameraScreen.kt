package com.igomez.sixtentregas.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import android.view.OrientationEventListener
import android.view.Surface
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.igomez.sixtentregas.Avance
import com.igomez.sixtentregas.Contrato
import kotlinx.coroutines.launch
import java.io.File

/**
 * Cámara del contrato: se sacan todas las fotos seguidas; cada una se sube sola mientras se sigue sacando.
 * Arriba: contrato, matrícula y cuántas van subidas. "Terminar" vuelve a la lista (lo que falte se sigue subiendo).
 */
@Composable
fun CameraScreen(c: Contrato, sacadas: Int, avance: Avance?, onPhoto: (Uri) -> Unit, onTerminar: () -> Unit, onGaleria: (List<Uri>) -> Unit = {}) {
    val ctx = LocalContext.current
    // fotos ya sacadas con la cámara del celular: se eligen de la galería y entran igual que las de la app
    val galeria = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(60)) { uris -> if (uris.isNotEmpty()) onGaleria(uris) }
    var permiso by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permiso = ok
        if (!ok) Toast.makeText(ctx, "Sin permiso de cámara no se pueden sacar fotos", Toast.LENGTH_LONG).show()
    }
    LaunchedEffect(Unit) { if (!permiso) pedir.launch(Manifest.permission.CAMERA) }

    // pantalla siempre prendida mientras se sacan fotos
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    var confirmarSalida by remember { mutableStateOf(false) }
    BackHandler { if (sacadas == 0) onTerminar() else confirmarSalida = true }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (permiso) Visor(onPhoto)
        else Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Text("Hace falta permiso para usar la cámara", color = Color.White, fontSize = 18.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { pedir.launch(Manifest.permission.CAMERA) }) { Text("Dar permiso") }
        }

        // Barra superior: contrato y avance
        Column(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (c.mat.isNotEmpty()) c.mat else "Contrato ${c.contrato}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text(
                        (if (c.taller.isNotEmpty()) listOf(if (c.taller.startsWith("Devolución definitiva")) "Devolución definitiva" else if (c.taller.startsWith("Devolución")) "Devolución" else "Ingreso a taller", if (c.contrato.isEmpty()) "buscando contrato…" else "Contrato ${c.contrato}", c.modelo)
                         else if (c.traslado.isNotEmpty()) listOf(if (c.traslado == "S") "Fotos de SALIDA" else "Fotos de LLEGADA", c.cliente, c.modelo)
                         else listOf("Contrato ${c.contrato}", c.modelo)).filter { it.isNotBlank() }.joinToString("  ·  "),
                        color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp
                    )
                }
                AnimatedContent(
                    targetState = sacadas,
                    transitionSpec = { scaleIn(tween(180), 1.4f) togetherWith scaleOut(tween(120)) },
                    label = "count"
                ) { n ->
                    Text(
                        "$n",
                        color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Naranja).padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }
            }
            val pend = avance?.pendientes ?: 0
            if (sacadas > 0) Text(
                if (pend == 0) "Todas subidas" else "Subiendo: faltan $pend",
                color = if (pend == 0) Color(0xFF7CE3A6) else Color.White.copy(alpha = 0.85f), fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        // Disparador + Terminar
        Row(
            Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = 36.dp, start = 24.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                Text(
                    "Galería",
                    color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.5f))
                        .clickable { galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
            Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) { /* lugar del disparador (lo dibuja el visor) */ }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    "Terminar",
                    color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(22.dp)).background(if (sacadas > 0) Verde else Color.Black.copy(alpha = 0.5f))
                        .clickable { if (sacadas == 0) onTerminar() else confirmarSalida = true }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
        }
    }

    if (confirmarSalida) AlertDialog(
        onDismissRequest = { confirmarSalida = false },
        containerColor = Color.White,
        title = { Text("¿Terminaste?") },
        text = { Text("Sacaste $sacadas foto${if (sacadas == 1) "" else "s"} ${if (c.contrato.isEmpty() || c.traslado.isNotEmpty()) "de ${c.mat}" else "del contrato ${c.contrato}"}. Las que falten se siguen subiendo solas.") },
        confirmButton = { Button(onClick = { confirmarSalida = false; onTerminar() }) { Text("Sí, terminar") } },
        dismissButton = { TextButton(onClick = { confirmarSalida = false }) { Text("Seguir sacando") } }
    )
}

/** Vista de la cámara con el disparador */
@Composable
private fun Visor(onPhoto: (Uri) -> Unit) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    // la vista muestra la foto entera (sin recortar): lo que se ve es lo que sale
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FIT_CENTER } }
    val resolucion = remember {
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
            .build()
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setJpegQuality(95)
            .setResolutionSelector(resolucion)
            .build()
    }
    val flash = remember { Animatable(0f) }
    var camara by remember { mutableStateOf<Camera?>(null) }
    var zoomMin by remember { mutableStateOf(1f) }
    var granAngular by remember { mutableStateOf(false) }

    // celular de costado: la foto se guarda derecha (la pantalla de la app queda vertical)
    DisposableEffect(Unit) {
        val listener = object : OrientationEventListener(ctx) {
            override fun onOrientationChanged(grados: Int) {
                if (grados == ORIENTATION_UNKNOWN) return
                imageCapture.targetRotation = when (grados) {
                    in 45..134 -> Surface.ROTATION_270
                    in 135..224 -> Surface.ROTATION_180
                    in 225..314 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose { listener.disable() }
    }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder().setResolutionSelector(resolucion).build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            runCatching {
                provider.unbindAll()
                val cam = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
                camara = cam
                // sin zoom: 1x (algunos celulares arrancan con zoom)
                cam.cameraControl.setZoomRatio(1f)
                zoomMin = cam.cameraInfo.zoomState.value?.minZoomRatio ?: 1f
            }.onFailure { Toast.makeText(ctx, "No se pudo abrir la cámara", Toast.LENGTH_SHORT).show() }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { runCatching { future.get().unbindAll() } }
    }

    fun shoot() {
        scope.launch {
            flash.snapTo(0.8f)
            flash.animateTo(0f, tween(250))
        }
        val dir = File(ctx.cacheDir, "camara").apply { mkdirs() }
        val file = File(dir, "IMG_${System.currentTimeMillis()}.jpg")
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(ctx),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) = onPhoto(Uri.fromFile(file))
                override fun onError(e: ImageCaptureException) {
                    Toast.makeText(ctx, "Error al sacar la foto", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().alpha(flash.value).background(Color.White))
        // gran angular (si el celular tiene): para que entre el auto entero
        if (zoomMin < 0.95f) Text(
            if (granAngular) "Gran angular" else "1x",
            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 140.dp)
                .clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.55f))
                .clickable {
                    granAngular = !granAngular
                    camara?.cameraControl?.setZoomRatio(if (granAngular) zoomMin else 1f)
                }
                .padding(horizontal = 14.dp, vertical = 9.dp)
        )
        val source = remember { MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val s by animateFloatAsState(if (pressed) 0.88f else 1f, label = "shutter")
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp)
                .size(84.dp).scale(s).border(4.dp, Color.White, CircleShape).padding(7.dp)
                .clip(CircleShape).background(Color.White)
                .clickable(interactionSource = source, indication = null) { shoot() }
        )
    }
}
