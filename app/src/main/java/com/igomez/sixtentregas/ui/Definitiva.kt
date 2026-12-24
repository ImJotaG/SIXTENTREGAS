package com.igomez.sixtentregas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igomez.sixtentregas.AppViewModel
import com.igomez.sixtentregas.Definitiva
import com.igomez.sixtentregas.Empresa

/**
 * Devolución definitiva: después de las fotos, el mail a la empresa.
 * La empresa se propone según el cliente del contrato (planilla de mails); se confirma a quién va y se manda.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DefinitivaScreen(vm: AppViewModel) {
    val d = vm.defDatos ?: return
    var salir by remember { mutableStateOf(false) }
    var buscar by remember { mutableStateOf("") }
    var nuevo by remember { mutableStateOf("") }
    var libre by remember { mutableStateOf(false) }   // la empresa no está en la planilla
    BackHandler { salir = true }

    val elegida = vm.defElegida
    val empresas = vm.defEmpresas
    val fijos = empresas?.fijos ?: listOf("administracion@sixt.com.uy", "multas@sixt.com.uy")
    val nombre = elegida?.corto ?: vm.defNombreLibre.trim()
    val adjuntas = minOf(vm.defFotos, Definitiva.MAX_FOTOS)

    Column(Modifier.fillMaxSize()) {
        TopBar("Mail de devolución definitiva", subtitle = "Contrato ${d.contrato}  ·  ${d.mat}", onBack = { salir = true })
        HorizontalDivider(color = Linea)
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (d.prueba) Text("Prueba: el mail te llega solo a vos (${vm.prefs.email}), sin copias.", fontSize = 13.sp, color = Color(0xFFB45309),
                fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFEF3C7)).padding(12.dp))

            // ---------- empresa ----------
            Caja("Empresa", if (d.cliente.isNotBlank()) "En CarFlow: ${d.cliente}" else null) {
                when {
                    elegida != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(elegida.nombre, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Tinta)
                            if (elegida.noGrato) Text("En la planilla figura como NON GRATO", fontSize = 12.5.sp, color = Rojo, fontWeight = FontWeight.SemiBold)
                            if (elegida.nota.isNotBlank()) Text(elegida.nota, fontSize = 12.5.sp, color = Color(0xFFB45309))
                        }
                        TextButton(onClick = { vm.elegirEmpresa(null); buscar = "" }) { Text("Cambiar", color = Naranja, fontWeight = FontWeight.SemiBold) }
                    }
                    libre -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(vm.defNombreLibre, { vm.defNombreLibre = it.take(80) }, singleLine = true, label = { Text("Nombre de la empresa (va en el asunto)") },
                            modifier = Modifier.fillMaxWidth())
                        Text("Escribí abajo los mails a los que va.", fontSize = 12.5.sp, color = Gris)
                        Text("Buscar en la planilla", color = Naranja, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { libre = false }.padding(vertical = 4.dp))
                    }
                    vm.defCargando -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), color = Naranja, strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp)); Text("Leyendo la planilla de mails…", fontSize = 14.sp, color = Gris)
                    }
                    else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        vm.defError?.let {
                            Text(it, fontSize = 13.sp, color = Rojo)
                            OutlinedButton(onClick = vm::cargarEmpresas, shape = RoundedCornerShape(12.dp)) { Text("Reintentar") }
                        }
                        if (empresas != null) {
                            if (empresas.lista.isEmpty()) Text("Todavía no se cargó la planilla de mails en el panel.", fontSize = 13.sp, color = Gris)
                            else {
                                OutlinedTextField(buscar, { buscar = it }, singleLine = true, label = { Text("Buscar empresa") }, modifier = Modifier.fillMaxWidth())
                                val q = buscar.trim().lowercase()
                                val lista: List<Empresa> = if (q.isEmpty()) empresas.sugeridas.mapNotNull { id -> empresas.lista.firstOrNull { it.id == id } }
                                    else empresas.lista.filter { it.nombre.lowercase().contains(q) || it.mails.any { m -> m.contains(q) } }.take(12)
                                if (q.isEmpty() && lista.isNotEmpty()) Text("Parecidas al cliente del contrato:", fontSize = 12.5.sp, color = Gris)
                                if (q.isEmpty() && lista.isEmpty()) Text("No encontré una parecida al cliente: buscala por nombre.", fontSize = 12.5.sp, color = Gris)
                                if (q.isNotEmpty() && lista.isEmpty()) Text("No hay ninguna con \"$buscar\".", fontSize = 12.5.sp, color = Gris)
                                lista.forEach { e ->
                                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White).border(1.dp, Linea, RoundedCornerShape(12.dp))
                                        .clickable { vm.elegirEmpresa(e) }.padding(12.dp)) {
                                        Text(e.nombre, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Tinta)
                                        Text(e.mails.joinToString(", "), fontSize = 12.sp, color = Gris, maxLines = 2)
                                    }
                                }
                            }
                        }
                        Text("No está en la planilla", color = Naranja, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { libre = true; vm.elegirEmpresa(null) }.padding(vertical = 4.dp))
                    }
                }
            }

            // ---------- destinatarios ----------
            Caja("Para", "Copia siempre a ${fijos.joinToString(" y ")}") {
                if (vm.defPara.isEmpty()) Text(if (elegida == null) "Elegí la empresa o agregá los mails." else "Sacaste todos: agregá al menos uno.", fontSize = 13.sp, color = Gris)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    vm.defPara.forEach { m ->
                        Row(Modifier.clip(RoundedCornerShape(99.dp)).background(Color.White).border(1.dp, Linea, RoundedCornerShape(99.dp)).padding(start = 12.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(m, fontSize = 13.sp, color = Tinta)
                            Icon(Icons.Default.Close, "Sacar", tint = Gris, modifier = Modifier.padding(4.dp).size(28.dp).clip(RoundedCornerShape(99.dp)).clickable { vm.sacarMail(m) }.padding(6.dp))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(nuevo, { nuevo = it.trim() }, singleLine = true, label = { Text("Agregar mail") }, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (vm.agregarMail(nuevo)) nuevo = "" }))
                    OutlinedButton(onClick = { if (vm.agregarMail(nuevo)) nuevo = "" }, enabled = nuevo.contains('@'), shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(top = 8.dp)) { Text("Agregar") }
                }
            }

            // ---------- comentario ----------
            Caja("Comentario (opcional)", "Se agrega al texto del mail") {
                OutlinedTextField(vm.defComentario, { vm.defComentario = it.take(1500) }, minLines = 2, maxLines = 5,
                    placeholder = { Text("Ej.: la unidad vuelve con un golpe en el paragolpes trasero.") }, modifier = Modifier.fillMaxWidth())
            }

            // ---------- cómo va a salir ----------
            Caja("Así sale", null) {
                Text("DEVOLUCION DEFINITIVA ${nombre.uppercase().ifEmpty { "EMPRESA" }} - ${d.mat} - CTO. ${d.contrato}", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = Tinta)
                Text("Constancia de la devolución en la oficina de ${vm.prefs.oficinaNombre ?: "la oficina"}, con copia a Administración y Multas." +
                    if (adjuntas > 0) " $adjuntas foto${if (adjuntas == 1) "" else "s"} adjunta${if (adjuntas == 1) "" else "s"}." else " Sin fotos adjuntas.",
                    fontSize = 13.sp, color = Gris)
                if (vm.defFotos > Definitiva.MAX_FOTOS) Text("Sacaste ${vm.defFotos}: van ${Definitiva.MAX_FOTOS} en el mail, todas en Drive.", fontSize = 12.sp, color = Gris)
            }
            Spacer(Modifier.height(8.dp))
        }
        Button(
            onClick = vm::enviarDefinitiva, enabled = vm.defPara.isNotEmpty() && nombre.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp), shape = RoundedCornerShape(16.dp)
        ) { Text(if (vm.defPara.isEmpty()) "Mandar mail" else "Mandar mail a ${vm.defPara.size} + copias", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }

    if (salir) AlertDialog(
        onDismissRequest = { salir = false }, containerColor = Color.White,
        title = { Text("¿Salir sin mandar el mail?", fontWeight = FontWeight.Bold) },
        text = { Text("Las fotos ya quedan en Drive. El mail a la empresa no se manda.", color = Gris) },
        confirmButton = { TextButton(onClick = { salir = false; vm.descartarDefinitiva() }) { Text("Salir sin mail", color = Rojo) } },
        dismissButton = { TextButton(onClick = { salir = false }) { Text("Seguir", color = Tinta) } }
    )
}

@Composable
private fun Caja(titulo: String, sub: String?, contenido: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Fondo2).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(titulo, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Tinta)
        if (sub != null) Text(sub, fontSize = 12.5.sp, color = Gris)
        contenido()
    }
}
