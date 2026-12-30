package com.igomez.sixtentregas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igomez.sixtentregas.AppViewModel
import com.igomez.sixtentregas.Traslado

private val RojoSuave = Color(0xFFFDECEC)
private val VerdeSuave = Color(0xFFDCFCE7)
private val VerdeOsc = Color(0xFF15803D)

/** Traslados entre oficinas: los que salen (fotos de salida) y los que llegan (fotos de llegada) */
@Composable
fun TrasladosScreen(vm: AppViewModel) {
    BackHandler { vm.abrirLista() }
    val t = vm.traslados
    Column(Modifier.fillMaxSize().background(Color.White)) {
        TopBar("Traslados", vm.prefs.oficinaNombre, onBack = vm::abrirLista) {
            IconButton(onClick = { vm.cargarTraslados(forzar = true) }, enabled = !vm.cargandoTraslados) { Icon(Icons.Default.Refresh, "Actualizar", tint = Tinta) }
        }
        if (vm.cargandoTraslados) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Naranja, trackColor = NaranjaSuave)
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            vm.errorTraslados?.let { e -> item { Aviso(e, RojoSuave, Rojo) } }
            item {
                Text("Las fotos del traslado son obligatorias: la oficina de donde sale saca las de salida y la que lo recibe, las de llegada.",
                    fontSize = 13.5.sp, color = Gris)
            }
            item { Titulo("Salen de tu oficina") }
            if (t != null && t.salen.isEmpty()) item { Vacio("No hay traslados que salgan de tu oficina.") }
            items(t?.salen.orEmpty(), key = { "s" + it.id }) { x ->
                TarjetaTraslado(x, salida = true, hechas = vm.fotosSalidaHechas(x)) { vm.fotosTraslado(x, "S") }
            }
            item { Titulo("Llegan a tu oficina") }
            if (t != null && t.llegan.isEmpty()) item { Vacio("No hay traslados que vengan a tu oficina.") }
            items(t?.llegan.orEmpty(), key = { "l" + it.id }) { x ->
                TarjetaTraslado(x, salida = false, hechas = vm.fotosLlegadaHechas(x)) { vm.fotosTraslado(x, "L") }
            }
            item {
                OutlinedButton(onClick = { vm.trasladoManual = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(14.dp)) {
                    Text("Sale un traslado que no aparece: escribir la matrícula", color = Naranja, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
    if (vm.trasladoManual) TrasladoManualDialog(vm)
}

@Composable
private fun Titulo(t: String) = Text(t, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Tinta, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun Vacio(t: String) = Text(t, fontSize = 14.sp, color = Gris, modifier = Modifier.padding(vertical = 6.dp))

@Composable
private fun Aviso(t: String, fondo: Color, color: Color) =
    Text(t, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = color,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(fondo).padding(12.dp))

@Composable
private fun TarjetaTraslado(x: Traslado, salida: Boolean, hechas: Boolean, onFotos: () -> Unit) {
    // falta y ya hay que sacarlas: la tarjeta late en rojo
    val urgente = !hechas && (if (salida) x.reclamarSalida else x.reclamarLlegada)
    val pulso by rememberInfiniteTransition(label = "pulso").animateFloat(1f, 0.55f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .border(if (urgente) 2.dp else 1.dp, if (urgente) Rojo.copy(alpha = pulso) else Linea, RoundedCornerShape(16.dp))
            .background(Color.White).padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Matricula(x.mat)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(if (salida) "Va a ${x.entraNombre}" else "Viene de ${x.saleNombre}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Tinta)
                if (x.modelo.isNotBlank()) Text(x.modelo, fontSize = 13.sp, color = Gris, maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        val estado = when (x.estado) {
            "cerrado" -> "Llegó ${x.hora(x.entrada)}"
            "manual" -> "Escrito a mano (todavía no está en CarFlow)"
            else -> "En camino · salió ${x.hora(x.salida)}"
        }
        Text(if (x.lleva.isNotBlank()) "Lo lleva ${x.lleva}" else "Todavía no dice quién lo lleva", fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold, color = if (x.lleva.isNotBlank()) Tinta else Gris)
        Text((if (x.abrio.isNotBlank()) "Lo abrió ${x.abrio}  ·  " else "") + estado, fontSize = 13.sp, color = Gris)
        Spacer(Modifier.height(10.dp))
        if (hechas) {
            Text("Fotos de ${if (salida) "salida" else "llegada"} listas" + (if (salida && x.fotosSalida > 0) " (${x.fotosSalida})" else if (!salida && x.fotosLlegada > 0) " (${x.fotosLlegada})" else ""),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = VerdeOsc,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(VerdeSuave).padding(10.dp))
            TextButton(onClick = onFotos) { Text("Agregar más fotos", color = Gris) }
        } else {
            Button(
                onClick = onFotos, modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (urgente) Rojo else Naranja, contentColor = Color.White)
            ) { Text(if (salida) "Sacar fotos de salida" else if (x.estado == "transito") "Llegó: sacar fotos de llegada" else "Sacar fotos de llegada", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

/** El traslado no aparece: matrícula y a qué oficina va (y de cuál sale, si el celular es de dos oficinas) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrasladoManualDialog(vm: AppViewModel) {
    val propias = vm.prefs.oficina?.split(",")?.filter { it.isNotBlank() }.orEmpty()
    val todas = vm.traslados?.oficinas.orEmpty()
    var mat by remember { mutableStateOf("") }
    var sale by remember { mutableStateOf(propias.firstOrNull() ?: "") }
    var entra by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { vm.trasladoManual = false },
        containerColor = Color.White,
        title = { Text("Traslado que no aparece", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("Si el traslado todavía no está en CarFlow, escribí la matrícula y a qué oficina va.", fontSize = 14.sp, color = Gris)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = mat, onValueChange = { mat = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(7) }, singleLine = true,
                    label = { Text("Matrícula") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
                )
                if (propias.size > 1) {
                    Text("Sale de", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Tinta, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        propias.forEach { s -> Chip(todas.firstOrNull { it.sigla == s }?.nombre ?: s, s == sale) { sale = s; if (entra == s) entra = "" } }
                    }
                }
                Text("Va a", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Tinta, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    todas.filter { it.sigla != sale }.forEach { o -> Chip(o.nombre, o.sigla == entra) { entra = o.sigla } }
                }
                if (todas.isEmpty()) Text("Actualizá la lista de traslados para ver las oficinas.", fontSize = 13.sp, color = Rojo)
            }
        },
        confirmButton = {
            Button(onClick = { vm.crearTrasladoManual(mat, entra, sale) }, enabled = mat.length == 7 && entra.isNotBlank() && !vm.busy, shape = RoundedCornerShape(12.dp)) {
                Text("Sacar fotos de salida", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { vm.trasladoManual = false }) { Text("Cancelar") } }
    )
}

@Composable
private fun Chip(t: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(99.dp)).border(1.dp, if (on) Naranja else Linea, RoundedCornerShape(99.dp))
            .background(if (on) NaranjaSuave else Color.White).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp)
    ) { Text(t, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Naranja else Tinta) }
}

/** Arriba de la lista: traslados con fotos que faltan (late en rojo hasta que se suban) */
@Composable
fun BannerTraslados(vm: AppViewModel) {
    val faltan = vm.trasladosFaltan()
    val t = vm.traslados ?: return
    val enCamino = t.llegan.count { it.estado == "transito" && !vm.fotosLlegadaHechas(it) }
    if (faltan.isEmpty() && enCamino == 0 && t.salen.none { !vm.fotosSalidaHechas(it) }) return
    val pulso by rememberInfiniteTransition(label = "b").animateFloat(1f, 0.6f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    val urgente = faltan.isNotEmpty()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
            .background(if (urgente) Rojo else NaranjaSuave).clickable { vm.abrirTraslados() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (urgente) "Traslados: ${faltan.size} sin fotos. Hay que subirlas" else "Traslados: $enCamino en camino a tu oficina",
            fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (urgente) Color.White else Color(0xFF7A2E00),
            modifier = Modifier.weight(1f).alpha(if (urgente) pulso else 1f)
        )
        Text("Ver", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (urgente) Color.White else Naranja)
    }
}

/** Cartel que vuelve cada 15 minutos mientras falten fotos de traslados */
@Composable
fun AvisoTrasladosDialog(vm: AppViewModel) {
    val faltan = vm.trasladosFaltan()
    if (faltan.isEmpty()) { androidx.compose.runtime.LaunchedEffect(Unit) { vm.avisoTraslados = false }; return }
    AlertDialog(
        onDismissRequest = { },
        containerColor = Color.White,
        title = { Text("Faltan fotos de traslados", fontWeight = FontWeight.Bold, color = Rojo) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                faltan.take(6).forEach { x ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Matricula(x.mat)
                        Text(if (x.lado == "salida") "  Salida: va a ${x.entraNombre}" else "  Llegada: vino de ${x.saleNombre}", fontSize = 14.sp, color = Tinta)
                    }
                }
                if (faltan.size > 6) Text("y ${faltan.size - 6} más", fontSize = 13.sp, color = Gris)
                Text("Si aparece un daño, estas fotos dicen dónde pasó.", fontSize = 13.sp, color = Gris)
            }
        },
        confirmButton = { Button(onClick = { vm.abrirTraslados() }, colors = ButtonDefaults.buttonColors(containerColor = Rojo), shape = RoundedCornerShape(12.dp)) { Text("Sacar las fotos", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { vm.avisoTraslados = false }) { Text("En un rato") } }
    )
}
