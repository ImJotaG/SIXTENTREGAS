package com.igomez.sixtentregas.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.igomez.sixtentregas.Novedad

/** Aviso "Novedades" al tocar Actualizar: fondo blanco, entrada animada, mejoras una por línea. */
@Composable
fun NovedadesDialog(version: String, lista: List<Novedad>, onActualizar: () -> Unit, onMasTarde: () -> Unit) {
    val appear = remember { MutableTransitionState(false).apply { targetState = true } }

    Dialog(onDismissRequest = onMasTarde, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        AnimatedVisibility(
            visibleState = appear,
            enter = fadeIn(tween(250)) + scaleIn(tween(320), initialScale = 0.9f)
        ) {
            Column(
                Modifier
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White)
                    .padding(24.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    AppLogo(48.dp)
                    Column {
                        Text("Novedades", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Tinta)
                        Text("Versión $version", fontSize = 13.sp, color = Gris)
                    }
                }
                Spacer(Modifier.height(20.dp))

                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    var orden = 0
                    lista.forEach { n ->
                        if (lista.size > 1) {
                            item(key = "v${n.version}") {
                                Text("Versión ${n.version}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Naranja)
                            }
                        }
                        n.cambios.forEachIndexed { i, cambio ->
                            val retraso = (orden++).coerceAtMost(8) * 70
                            item(key = "v${n.version}-$i") { CambioRow(cambio, retraso) }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = onActualizar,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Naranja, contentColor = Color.White),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("Actualizar ahora", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                TextButton(onClick = onMasTarde, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text("Más tarde", fontSize = 15.sp, color = Gris)
                }
            }
        }
    }
}

@Composable
private fun CambioRow(texto: String, retraso: Int) {
    val appear = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = appear,
        enter = fadeIn(tween(350, 200 + retraso)) + slideInVertically(tween(350, 200 + retraso)) { it / 2 }
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.padding(top = 7.dp).size(8.dp).clip(CircleShape).background(Naranja))
            Text(texto, fontSize = 15.sp, color = Tinta, modifier = Modifier.weight(1f))
        }
    }
}
