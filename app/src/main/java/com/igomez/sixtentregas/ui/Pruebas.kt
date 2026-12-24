package com.igomez.sixtentregas.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igomez.sixtentregas.AppViewModel
import com.igomez.sixtentregas.Compartir

/**
 * Modo pruebas: solo aparece para la cuenta ignacio.gomez.
 * Nada de acá escribe en CarFlow: las fotos van a la carpeta PRUEBA de Drive y las lecturas son solo lectura.
 */
@Composable
fun PruebasScreen(vm: AppViewModel) {
    BackHandler { vm.abrirLista() }
    var tel by remember { mutableStateOf(vm.prefs.pruebaTel.orEmpty()) }
    var contrato by remember { mutableStateOf("") }
    var mat by remember { mutableStateOf("") }
    var cliente by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        TopBar("Pruebas", subtitle = "Solo para vos. Nada de acá toca CarFlow.", onBack = vm::abrirLista)
        HorizontalDivider(color = Linea)
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {

            Seccion("Fotos y WhatsApp", "Contrato de mentira PRUEBA (auto TEST001). Las fotos van a la carpeta PRUEBA de Drive; no avisa al panel ni a CarFlow.") {
                OutlinedTextField(
                    value = tel, onValueChange = { tel = it; vm.guardarTelPrueba(it) }, singleLine = true,
                    label = { Text("Teléfono para la prueba de WhatsApp") }, placeholder = { Text("099 123 456 o +54 9 11…") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth()
                )
                if (tel.isNotBlank()) Text("Queda como: " + (Compartir.numero(tel)?.let { "+$it" } ?: "no sirve para WhatsApp"), fontSize = 12.sp, color = Gris)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = vm::fotosDePrueba, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("Sacar fotos de prueba") }
                    Button(
                        onClick = vm::whatsappPrueba, enabled = vm.fotosPrueba > 0 && vm.whatsappDe == null, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1FA855))
                    ) { Text(if (vm.fotosPrueba > 0) "WhatsApp (${vm.fotosPrueba})" else "WhatsApp") }
                }
                if (vm.fotosPrueba > 0) Text("Borrar las fotos de prueba del celular", color = Naranja, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.borrarFotosPrueba() }.padding(vertical = 4.dp))
            }

            Seccion("Leer CarFlow", "Solo lectura: no abre ni guarda nada.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(contrato, { contrato = it.filter(Char::isDigit).take(7) }, singleLine = true, label = { Text("Contrato") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { vm.probarTelefono(contrato) }, enabled = contrato.length >= 4 && !vm.pruebaCargando, shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(top = 8.dp)) { Text("Teléfono") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(mat, { v -> mat = v.uppercase().filter { it.isLetterOrDigit() }.take(7) }, singleLine = true, label = { Text("Matrícula") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters), modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { vm.probarMatricula(mat, "taller") }, enabled = mat.length == 7 && !vm.pruebaCargando, shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(top = 8.dp)) { Text("Taller") }
                    OutlinedButton(onClick = { vm.probarMatricula(mat, "devolucion") }, enabled = mat.length == 7 && !vm.pruebaCargando, shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(top = 8.dp)) { Text("Devol.") }
                }
            }

            Seccion("Mail de devolución definitiva", "Lo arma igual que el de verdad (empresa de la planilla, texto, fotos de prueba), pero te llega solo a vos: ${vm.prefs.email}.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(cliente, { cliente = it.take(60) }, singleLine = true, label = { Text("Cliente como en CarFlow") },
                        placeholder = { Text("SECURITAS URUGUAY SA") }, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { vm.probarDefinitiva(cliente) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(top = 8.dp)) { Text("Probar") }
                }
                if (vm.fotosPrueba == 0) Text("Sin fotos de prueba el mail va sin adjuntos: sacá algunas arriba.", fontSize = 12.sp, color = Gris)
            }

            Seccion("Notificaciones", "Muestra los avisos como les llegan a los auxiliares.") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::probarAvisoVersion, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("Versión nueva") }
                    OutlinedButton(onClick = vm::probarMensaje, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) { Text("Mensaje") }
                }
            }

            vm.pruebaResultado?.let {
                Text(it, fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = Tinta,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Fondo2).padding(12.dp))
            }

            Seccion("Estado del celular", null) {
                Text(vm.estadoPrueba(), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Gris)
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun Seccion(titulo: String, sub: String?, contenido: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Fondo2).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(titulo, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Tinta)
        if (sub != null) Text(sub, fontSize = 12.5.sp, color = Gris)
        contenido()
    }
}
