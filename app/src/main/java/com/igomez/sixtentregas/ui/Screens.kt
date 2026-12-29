package com.igomez.sixtentregas.ui

import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import android.content.pm.PackageManager
import android.content.Intent
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igomez.sixtentregas.AppViewModel
import com.igomez.sixtentregas.Compartir
import com.igomez.sixtentregas.BuildConfig
import com.igomez.sixtentregas.Auxiliar
import com.igomez.sixtentregas.Avance
import com.igomez.sixtentregas.Contrato
import com.igomez.sixtentregas.R
import java.util.Calendar

// ======================= LOGIN =======================

@Composable
fun LoginScreen(busy: Boolean, onLogin: () -> Unit, onCredits: () -> Unit) {
    val appear = remember { MutableTransitionState(false).apply { targetState = true } }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        AnimatedVisibility(appear, enter = scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn()) {
            AppLogo(96.dp)
        }
        Spacer(Modifier.height(24.dp))
        AnimatedVisibility(appear, enter = fadeIn(tween(500, 200)) + slideInVertically(tween(500, 200)) { it / 2 }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.app_name), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Tinta)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Fotos de los autos que se entregan, directo a la carpeta del contrato.",
                    fontSize = 15.sp, color = Gris, textAlign = TextAlign.Center
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = onLogin, enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            else Text("Ingresar con Google", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        PoweredBy(onCredits)
    }
}

// ======================= SELECTOR DE CARPETA =======================

@Composable
fun PickerScreen(vm: AppViewModel) {
    val stack = vm.pickerStack
    BackHandler { vm.pickerBack() }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = "Carpeta de las fotos",
            subtitle = if (stack.isEmpty()) "Paso 1 de 2: unidad compartida" else stack.joinToString(" / ") { it.name },
            onBack = if (stack.isNotEmpty() || vm.prefs.configurado) vm::pickerBack else null
        )
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Naranja, trackColor = NaranjaSuave)
        else HorizontalDivider(color = Linea)

        LazyColumn(Modifier.weight(1f)) {
            if (stack.isEmpty()) {
                if (!vm.busy && vm.drives.isEmpty()) item {
                    EmptyText("No se encontraron unidades compartidas para esta cuenta.")
                }
                items(vm.drives, key = { it.id }) { d -> FolderRow(d.name, R.drawable.ic_drive) { vm.pickerOpen(d) } }
            } else {
                if (!vm.busy && vm.pickerChildren.isEmpty()) item { EmptyText("Sin subcarpetas.") }
                items(vm.pickerChildren, key = { it.id }) { f -> FolderRow(f.name) { vm.pickerOpen(f) } }
            }
        }

        if (stack.isNotEmpty()) {
            HorizontalDivider(color = Linea)
            Button(
                onClick = vm::pickerConfirm, enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().padding(16.dp).height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) { Text("Usar \"${stack.last().name}\" y elegir oficina", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(text, color = Gris, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
}

// ======================= CLAVE DE CONFIGURACIÓN =======================

@Composable
fun PinScreen(vm: AppViewModel) {
    var pin by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler { vm.cancelarConfiguracion() }

    Column(Modifier.fillMaxSize()) {
        TopBar(
            "Configurar este celular",
            subtitle = vm.prefs.email,
            onBack = if (vm.prefs.configurado) vm::cancelarConfiguracion else null,
            actions = {
                if (!vm.prefs.configurado) TextButton(onClick = { vm.signOut() }) { Text("Salir", color = Rojo) }
            }
        )
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Naranja, trackColor = NaranjaSuave)
        else HorizontalDivider(color = Linea)
        Column(
            Modifier.fillMaxWidth().padding(24.dp).weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))
            Text("Clave de configuración", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Tinta)
            Text(
                "La pone quien configura el celular (carpeta y oficina). Los auxiliares no la necesitan.",
                fontSize = 13.sp, color = Gris, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            OutlinedTextField(
                value = pin, onValueChange = { pin = it.take(20) }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (pin.isNotEmpty()) vm.probarPin(pin) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                shape = RoundedCornerShape(14.dp)
            )
        }
        Button(
            onClick = { vm.probarPin(pin) }, enabled = pin.isNotEmpty() && !vm.busy,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp), shape = RoundedCornerShape(16.dp)
        ) { Text("Entrar a la configuración", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        PoweredBy(vm::openCredits)
    }
}

// ======================= OFICINA DEL CELULAR =======================

@Composable
fun OficinaScreen(vm: AppViewModel) {
    BackHandler { vm.openPicker() }
    // se pueden marcar varias: un celular que atiende dos oficinas ve los contratos de las dos
    val elegidas = remember { mutableStateListOf<String>().apply { addAll(vm.prefs.oficina?.split(',')?.filter { it.isNotBlank() } ?: emptyList()) } }
    Column(Modifier.fillMaxSize()) {
        TopBar("Oficinas de este celular", subtitle = "Paso 2 de 2 · podés marcar más de una", onBack = vm::openPicker)
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Naranja, trackColor = NaranjaSuave)
        else HorizontalDivider(color = Linea)
        LazyColumn(Modifier.weight(1f)) {
            if (!vm.busy && vm.oficinas.isEmpty()) item { EmptyText("No se pudieron traer las oficinas. Revisá internet.") }
            items(vm.oficinas, key = { it.sigla }) { o ->
                val marcada = o.sigla in elegidas
                Row(
                    Modifier.fillMaxWidth().clickable { if (marcada) elegidas.remove(o.sigla) else elegidas.add(o.sigla) }
                        .background(if (marcada) NaranjaSuave else Color.White).padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(o.sigla, fontSize = 15.sp, fontWeight = FontWeight.Black, color = Naranja, modifier = Modifier.width(48.dp))
                    Text(o.nombre, fontSize = 17.sp, color = Tinta, modifier = Modifier.weight(1f))
                    Checkbox(checked = marcada, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = Naranja))
                }
                HorizontalDivider(color = Linea)
            }
        }
        Button(
            onClick = { vm.elegirOficinas(vm.oficinas.filter { it.sigla in elegidas }) },
            enabled = elegidas.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Naranja, contentColor = Color.White),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                when (elegidas.size) { 0 -> "Marcá al menos una oficina"; 1 -> "Usar esta oficina"; else -> "Usar estas ${elegidas.size} oficinas" },
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold
            )
        }
    }
}

// ======================= LISTA DE CONTRATOS DE HOY =======================

@Composable
fun ListaScreen(vm: AppViewModel) {
    var menu by remember { mutableStateOf(false) }
    var salir by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    BackHandler { }   // modo app: atrás no saca de la app
    var elegido by remember { mutableStateOf<Contrato?>(null) }
    val lista = vm.contratosFiltrados()
    val cajon = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    fun ir(accion: () -> Unit) { scope.launch { cajon.close() }; accion() }
    if (cajon.isOpen) BackHandler { scope.launch { cajon.close() } }

    ModalNavigationDrawer(
        drawerState = cajon, gesturesEnabled = true, scrimColor = Color.Black.copy(alpha = 0.32f),
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = Color.White, drawerShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp), modifier = Modifier.width(300.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 18.dp)) {
                    // cabecera: logo de la app, oficina y auxiliar
                    Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(Naranja), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_camera), null, tint = Color.White, modifier = Modifier.size(24.dp))
                        }
                        Column(Modifier.padding(start = 12.dp)) {
                            Text("Sixt Entregas", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Tinta)
                            Text(vm.prefs.oficinaNombre ?: "", fontSize = 12.5.sp, color = Gris, maxLines = 2)
                        }
                    }
                    vm.auxActual?.let { Text("Usando: ${it.nombre}", fontSize = 13.sp, color = Naranja, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, top = 10.dp)) }
                    HorizontalDivider(Modifier.padding(vertical = 14.dp), color = Linea)

                    MenuTitulo("Fotos")
                    MenuItem(painterResource(R.drawable.ic_traslado), "Traslados" + vm.trasladosFaltan().size.let { if (it > 0) " ($it sin fotos)" else "" },
                        if (vm.trasladosFaltan().isNotEmpty()) Rojo else Tinta) { ir(vm::abrirTraslados) }
                    MenuItem(rememberVectorPainter(Icons.Default.Search), "Buscar por número de contrato") { ir(vm::abrirManual) }
                    MenuItem(painterResource(R.drawable.ic_devolucion), "Devolución") { ir(vm::abrirDevolucion) }
                    // en prueba: solo en el celular de ignacio.gomez hasta probarlo con la planilla y el mail de verdad
                    if (vm.esBeta) MenuItem(rememberVectorPainter(Icons.Default.Email), "Devolución definitiva") { ir(vm::abrirDefinitiva) }
                    if (vm.habilitadoTaller) MenuItem(rememberVectorPainter(Icons.Default.Build), "Ingreso a taller") { ir { vm.abrirTaller() } }

                    MenuTitulo("Celular")
                    MenuItem(painterResource(R.drawable.ic_wifi), "WiFi") { ir { abrirWifi(ctx) } }
                    if (vm.auxActual != null) MenuItem(rememberVectorPainter(Icons.Default.Person), "Cambiar de auxiliar") { ir(vm::cambiarAux) }
                    MenuItem(rememberVectorPainter(Icons.Default.Settings), "Configurar (con clave)") { ir(vm::abrirConfiguracion) }
                    if (!esInicio(ctx)) MenuItem(rememberVectorPainter(Icons.Default.Home), "Usar como pantalla de inicio") { ir { abrirAjusteInicio(ctx) } }
                    else MenuItem(painterResource(R.drawable.ic_salir), "Salir del modo app (con clave)") { ir { salir = true } }

                    if (vm.esBeta) { MenuTitulo("Solo para vos"); MenuItem(painterResource(R.drawable.ic_pruebas), "Pruebas", Naranja) { ir(vm::abrirPruebas) } }
                    HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Linea)
                    MenuItem(rememberVectorPainter(Icons.Default.Info), "Créditos") { ir(vm::openCredits) }
                }
            }
        }
    ) {
    Column(Modifier.fillMaxSize().background(Color.White)) {
        // encabezado
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { scope.launch { cajon.open() } }) { Icon(painterResource(R.drawable.ic_menu), "Menú", tint = Tinta) }
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text("Entregas de hoy", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Tinta)
                Text(
                    (vm.prefs.oficinaNombre ?: "") + (vm.actualizadoA?.let { "  ·  actualizado $it" } ?: ""),
                    fontSize = 13.sp, color = Gris
                )
                vm.auxActual?.let { Text("Usando: ${it.nombre}", fontSize = 13.sp, color = Naranja, fontWeight = FontWeight.SemiBold) }
            }
            IconButton(onClick = { vm.refrescar() }, enabled = !vm.cargandoLista) { Icon(Icons.Default.Refresh, "Actualizar", tint = Tinta) }
        }

        // buscador por matrícula
        OutlinedTextField(
            value = vm.filtro, onValueChange = { vm.filtro = it.take(10) }, singleLine = true,
            placeholder = { Text("Buscar matrícula") },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = Gris) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Search),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            shape = RoundedCornerShape(14.dp)
        )

        // versión nueva publicada en el panel
        vm.versionNueva?.let { v ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFFF1E8)).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    vm.bajandoVersion?.let { "Bajando la versión ${v.version}: $it%" }
                        ?: if (vm.buscandoNovedades) "Buscando las novedades..." else "Hay una versión nueva: ${v.version}",
                    Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Naranja
                )
                Button(
                    onClick = { vm.actualizarApp() }, enabled = vm.bajandoVersion == null && !vm.buscandoNovedades,
                    colors = ButtonDefaults.buttonColors(containerColor = Naranja, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp)
                ) { Text("Actualizar", fontWeight = FontWeight.SemiBold) }
            }
        }

        // sin señal
        if (!vm.conectado || vm.listaVieja != null) WifiAviso(
            buildString {
                append("Sin señal")
                vm.listaVieja?.let { append(": lista de las $it") }
                if (vm.pendientesTotal > 0) append(". ${vm.pendientesTotal} foto(s) esperando para subir")
            },
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        // fotos que todavía se están subiendo / que fallaron
        if ((vm.conectado && vm.pendientesTotal > 0) || vm.fallidas > 0) Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp))
                .background(if (vm.fallidas > 0) Color(0xFFFDECEC) else NaranjaSuave).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (vm.fallidas > 0) "${vm.fallidas} foto(s) no se pudieron subir" else "Subiendo ${vm.pendientesTotal} foto(s)…",
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (vm.fallidas > 0) Rojo else Color(0xFF7A2E00),
                modifier = Modifier.weight(1f)
            )
            if (vm.fallidas > 0) TextButton(onClick = vm::reintentarFallidas) { Text("Reintentar") }
        }

        // traslados: fotos de salida y de llegada (obligatorias)
        BannerTraslados(vm)
        if (vm.avisoTraslados) AvisoTrasladosDialog(vm)

        // encargados de oficina: lo que quedó sin fotos en su oficina
        vm.encargado?.let { ofis ->
            val total = ofis.sumOf { it.faltan.size }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (total > 0) Color(0xFFFDECEC) else Color(0xFFDCFCE7)).clickable(enabled = total > 0) { vm.verEncargado = true }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val donde = ofis.joinToString(" + ") { it.nombre }
                Text(
                    if (total == 0) "$donde: todas las fotos al día (últimos 7 días)"
                    else "$donde: $total contrato${if (total == 1) "" else "s"} sin fotos en los últimos 7 días",
                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (total > 0) Rojo else Color(0xFF15803D), modifier = Modifier.weight(1f)
                )
                if (total > 0) Text("Ver quién", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Rojo)
            }
        }
        if (vm.verEncargado) vm.encargado?.let { EncargadoDialog(it) { vm.verEncargado = false } }

        if (vm.cargandoLista) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = Naranja, trackColor = NaranjaSuave)

        LazyColumn(Modifier.weight(1f).padding(top = 6.dp)) {
            vm.errorLista?.let { e -> item { EmptyText(e) } }
            if (!vm.cargandoLista && vm.errorLista == null && lista.isEmpty()) item {
                EmptyText(
                    when {
                        vm.filtro.isNotBlank() -> "Ninguna matrícula con \"${vm.filtro}\"."
                        vm.contratos.isNotEmpty() -> "Todos los contratos de hoy ya tienen fotos."
                        else -> "Todavía no salió ningún contrato hoy."
                    }
                )
            }
            items(lista, key = { it.contrato }) { c ->
                FilaContrato(c, vm.avance[c.contrato], c.contrato in vm.conCarpeta, varias = vm.prefs.oficina?.contains(',') == true,
                    whatsapp = if (c.contrato in vm.fotosLocales) ({ vm.mandarWhatsapp(c) }) else null,
                    preparando = vm.whatsappDe == c.contrato) { elegido = c }
            }
            val subidos = vm.cantidadSubidos()
            if (subidos > 0 && vm.filtro.isBlank()) item {
                Text(
                    if (vm.verSubidos) "Ocultar los que ya tienen fotos" else "Ver también los que ya tienen fotos ($subidos)",
                    fontSize = 14.sp, color = Naranja, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable { vm.verSubidos = !vm.verSubidos }.padding(16.dp)
                )
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
        PoweredBy(vm::openCredits)
    }

    }   // fin del cajón

    if (salir) SalirDialog(vm, onCerrar = { salir = false })

    // novedades de la versión nueva (al tocar Actualizar)
    vm.novedadesAviso?.let { lista ->
        vm.versionNueva?.let { v ->
            NovedadesDialog(v.version, lista, onActualizar = vm::confirmarActualizacion, onMasTarde = vm::cerrarNovedades)
        }
    }

    // ¿Quién sos?

    // confirmación grande: ¿es este auto?
    elegido?.let { c ->
        AlertDialog(
            onDismissRequest = { elegido = null },
            containerColor = Color.White,
            title = { Text("¿Es este auto?", fontWeight = FontWeight.Bold) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Matricula(c.mat, grande = true)
                    Spacer(Modifier.height(12.dp))
                    Text(c.modelo, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Tinta, textAlign = TextAlign.Center)
                    Text("Contrato ${c.contrato}", fontSize = 15.sp, color = Gris)
                    if (c.cliente.isNotBlank()) Text(c.cliente, fontSize = 13.sp, color = Gris, textAlign = TextAlign.Center, maxLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = { elegido = null; vm.abrirCamara(c) }, shape = RoundedCornerShape(14.dp)) {
                    Text("Sí, sacar fotos", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { elegido = null }) { Text("No") } }
        )
    }
}

private val VerdeWa = Color(0xFF1FA855)

@Composable
private fun FilaContrato(c: Contrato, avance: Avance?, tieneCarpeta: Boolean, varias: Boolean = false,
                         whatsapp: (() -> Unit)? = null, preparando: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp)).border(1.5.dp, Linea, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Matricula(c.mat)
        Column(Modifier.weight(1f)) {
            Text(c.modelo.ifBlank { "Contrato ${c.contrato}" }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Contrato ${c.contrato}" + (if (c.hora.isNotBlank()) "  ·  ${c.hora}" else "") + (if (varias && c.ofi.isNotBlank()) "  ·  ${c.ofi}" else ""), fontSize = 13.sp, color = Gris)
            if (tieneCarpeta && (avance == null || avance.pendientes + avance.subidas == 0)) Text(
                "Ya tiene carpeta en Drive", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Verde
            )
            if (avance != null && (avance.pendientes + avance.subidas) > 0) Text(
                if (avance.pendientes > 0) "Subiendo ${avance.pendientes} foto(s)" else "${avance.subidas} foto(s) subidas",
                fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (avance.pendientes > 0) Naranja else Verde
            )
        }
        // mandar las fotos al cliente
        if (whatsapp != null) Box(
            Modifier.clip(RoundedCornerShape(12.dp)).background(VerdeWa).clickable(enabled = !preparando, onClick = whatsapp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (preparando) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            else Text("WhatsApp", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Matrícula estilo chapa Mercosur */
@Composable
fun Matricula(mat: String, grande: Boolean = false) {
    Column(
        Modifier.width(IntrinsicSize.Max).clip(RoundedCornerShape(8.dp)).border(2.dp, Tinta, RoundedCornerShape(8.dp)).background(Color.White),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.fillMaxWidth().height(if (grande) 8.dp else 5.dp).background(Color(0xFF0B3D91)))
        Text(
            mat.ifBlank { "S/M" },
            fontSize = if (grande) 30.sp else 19.sp, fontWeight = FontWeight.Black, color = Tinta, letterSpacing = 1.5.sp,
            modifier = Modifier.padding(horizontal = if (grande) 18.dp else 10.dp, vertical = if (grande) 6.dp else 3.dp)
        )
    }
}

// ======================= CONTRATO A MANO =======================

@Composable
fun ManualScreen(vm: AppViewModel) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler { vm.abrirLista() }

    Column(Modifier.fillMaxSize()) {
        TopBar("Número de contrato", subtitle = "Si el auto no aparece en la lista", onBack = vm::abrirLista)
        HorizontalDivider(color = Linea)
        Column(Modifier.fillMaxWidth().padding(24.dp).weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(24.dp))
            Text("Se crea la carpeta con este número", fontSize = 14.sp, color = Gris)
            Spacer(Modifier.height(24.dp))
            BasicTextField(
                value = text,
                onValueChange = { v -> text = v.filter(Char::isDigit).take(5) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (text.length == 5) vm.contratoManual(text) }),
                modifier = Modifier.focusRequester(focus),
                decorationBox = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(5) { i ->
                            val c = text.getOrNull(i)
                            val border by animateColorAsState(
                                when {
                                    i == text.length -> Naranja
                                    c != null -> Tinta
                                    else -> Linea
                                }, label = "b$i"
                            )
                            Box(
                                Modifier.size(54.dp, 66.dp).border(2.dp, border, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) { Text(c?.toString() ?: "", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Tinta) }
                        }
                    }
                }
            )
        }
        Button(
            onClick = { vm.contratoManual(text) }, enabled = text.length == 5,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp), shape = RoundedCornerShape(16.dp)
        ) { Text("Sacar fotos", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }
}


/** Diálogos de WhatsApp (en cualquier pantalla: lista, pruebas) */
@Composable
fun DialogosWhatsapp(vm: AppViewModel) {
    // terminó de sacar fotos: ¿se las mandás al cliente?
    vm.ofrecerWhatsapp?.let { c ->
        AlertDialog(
            onDismissRequest = { vm.ofrecerWhatsapp = null },
            containerColor = Color.White,
            title = { Text("¿Le mandás las fotos al cliente?", fontWeight = FontWeight.Bold) },
            text = { Text("Se abre WhatsApp en el chat del teléfono que figura en el contrato ${c.contrato}, con las fotos de ${c.mat} ya cargadas. Solo tenés que tocar enviar.", color = Gris) },
            confirmButton = {
                Button(onClick = { vm.ofrecerWhatsapp = null; vm.mandarWhatsapp(c) }, shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VerdeWa)) { Text("Mandar por WhatsApp", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { vm.ofrecerWhatsapp = null }) { Text("Ahora no") } }
        )
    }

    // tiene WhatsApp y WhatsApp Business: cuál usar (se acuerda)
    vm.elegirWhatsappPara?.let { c ->
        AlertDialog(
            onDismissRequest = vm::cancelarElegirWhatsapp,
            containerColor = Color.White,
            title = { Text("¿Con cuál WhatsApp?", fontWeight = FontWeight.Bold) },
            text = { Text("Este celular tiene los dos. La app se acuerda de lo que elijas.", color = Gris) },
            confirmButton = {
                Button(onClick = { vm.mandarWhatsapp(c, Compartir.WA_BUSINESS) }, shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VerdeWa)) { Text("WhatsApp Business", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { vm.mandarWhatsapp(c, Compartir.WA) }) { Text("WhatsApp") } }
        )
    }

}

// ======================= INGRESO A TALLER =======================

/** Matrícula: 3 letras y 4 números. Con las letras sale el teclado de letras; después, el de números. */
@Composable
fun TallerScreen(vm: AppViewModel) {
    // dos campos aparte (3 letras / 4 números): así el teclado de letras no queda escribiendo encima de los números
    var letrasTxt by remember { mutableStateOf(vm.tallerMat.take(3).filter { it in 'A'..'Z' }) }
    var numerosTxt by remember { mutableStateOf(vm.tallerMat.drop(3).filter(Char::isDigit)) }
    val fLetras = remember { FocusRequester() }
    val fNumeros = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (letrasTxt.length < 3) fLetras.requestFocus() else fNumeros.requestFocus() }
    BackHandler { vm.abrirLista() }
    val text = letrasTxt + numerosTxt
    val letras = letrasTxt.length < 3
    val completa = letrasTxt.length == 3 && numerosTxt.length == 4

    @Composable
    fun Casilla(c: Char?, activa: Boolean) {
        val border by animateColorAsState(when { activa -> Naranja; c != null -> Tinta; else -> Linea }, label = "m")
        Box(Modifier.size(40.dp, 56.dp).border(2.dp, border, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Text(c?.toString() ?: "", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Tinta)
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (vm.esDefinitiva) TopBar("Devolución definitiva", subtitle = "Fotos en Drive y mail a la empresa", onBack = vm::abrirLista)
        else if (vm.esDevolucion) TopBar("Devolución", subtitle = "Fotos de cómo vuelve el auto, en la carpeta del contrato", onBack = vm::abrirLista)
        else TopBar("Ingreso a taller", subtitle = "Fotos del estado del auto al entrar a service", onBack = vm::abrirLista)
        HorizontalDivider(color = Linea)
        Column(Modifier.fillMaxWidth().padding(20.dp).weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(20.dp))
            Text("Matrícula del auto", fontSize = 14.sp, color = Gris)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = letrasTxt,
                    onValueChange = { v ->
                        val n = v.uppercase().filter { it in 'A'..'Z' }.take(3)
                        letrasTxt = n
                        vm.matriculaTaller(n + numerosTxt)
                        if (n.length == 3) fNumeros.requestFocus()
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { fNumeros.requestFocus() }),
                    modifier = Modifier.focusRequester(fLetras),
                    decorationBox = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(3) { i -> Casilla(letrasTxt.getOrNull(i), letras && i == letrasTxt.length) } }
                    }
                )
                Box(Modifier.size(10.dp, 3.dp).background(Linea, RoundedCornerShape(2.dp)))
                BasicTextField(
                    value = numerosTxt,
                    onValueChange = { v ->
                        val n = v.filter(Char::isDigit).take(4)
                        numerosTxt = n
                        vm.matriculaTaller(letrasTxt + n)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (completa) vm.confirmarTaller() }),
                    modifier = Modifier.focusRequester(fNumeros).onKeyEvent {
                        // borrar con los números vacíos: vuelve a las letras
                        if (it.key == Key.Backspace && numerosTxt.isEmpty()) { fLetras.requestFocus(); true } else false
                    },
                    decorationBox = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(4) { i -> Casilla(numerosTxt.getOrNull(i), !letras && i == numerosTxt.length) } }
                    }
                )
            }
            Spacer(Modifier.height(24.dp))
            // lo que encontró CarFlow (se busca solo apenas está completa)
            when (val b = vm.tallerBusqueda) {
                null -> Text(if (letras) "Primero las 3 letras" else "Ahora los 4 números", fontSize = 14.sp, color = Gris)
                AppViewModel.BusquedaTaller.Buscando -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = Naranja, strokeWidth = 2.dp)
                    Spacer(Modifier.size(8.dp))
                    Text("Buscando el contrato en CarFlow… podés empezar igual", fontSize = 14.sp, color = Gris)
                }
                is AppViewModel.BusquedaTaller.Encontrado -> Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF0FDF4)).padding(14.dp)
                ) {
                    Text("Contrato ${b.c.contrato}", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF15803D))
                    Text(listOf(b.c.modelo, b.c.cliente).filter { it.isNotBlank() }.joinToString("  ·  "), fontSize = 13.sp, color = Gris)
                    if (b.otros > 0) Text("Tiene ${b.otros + 1} contratos abiertos: se usa el más nuevo", fontSize = 12.sp, color = Naranja)
                }
                is AppViewModel.BusquedaTaller.NoEncontrado -> Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFF7ED)).padding(14.dp)
                ) {
                    Text(b.motivo, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color(0xFFB45309))
                    Text("Podés sacar las fotos igual: al terminar te pide el número de contrato.", fontSize = 13.sp, color = Gris)
                }
            }
        }
        Button(
            onClick = { vm.confirmarTaller() }, enabled = completa,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp), shape = RoundedCornerShape(16.dp)
        ) { Text(if (completa) "Es $text: sacar fotos" else "Sacar fotos", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
    }

}

/** No apareció el contrato de ingreso a taller: se escribe a mano al terminar */
@Composable
fun NumeroTallerDialog(vm: AppViewModel) {
    var t by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = vm::cancelarNumeroTaller,
        containerColor = Color.White,
        title = { Text("Número de contrato", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("No se encontró el contrato abierto de ${vm.tallerMat}. Escribí el número para guardar las fotos en su carpeta.", color = Gris)
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = t, onValueChange = { v -> t = v.filter(Char::isDigit).take(5) }, singleLine = true,
                    placeholder = { Text("5 números") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (t.length == 5) vm.numeroTaller(t) })
                )
            }
        },
        confirmButton = { Button(onClick = { vm.numeroTaller(t) }, enabled = t.length == 5, shape = RoundedCornerShape(14.dp)) { Text("Guardar fotos") } },
        dismissButton = { TextButton(onClick = vm::cancelarNumeroTaller) { Text("Seguir sacando") } }
    )
}


// ======================= CREDITOS =======================

@Composable
fun CreditsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val appear = remember { MutableTransitionState(false).apply { targetState = true } }
    Column(Modifier.fillMaxSize()) {
        TopBar("Créditos", onBack = onBack)
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AppLogo(80.dp)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.app_name), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Tinta)
            Text("Versión ${BuildConfig.VERSION_NAME}  ·  build ${BuildConfig.VERSION_CODE}", fontSize = 14.sp, color = Gris)
            Spacer(Modifier.height(40.dp))
            Text("Con la tecnología de", fontSize = 13.sp, color = Gris)
            Spacer(Modifier.height(6.dp))
            AnimatedVisibility(appear, enter = fadeIn(tween(700, 150)) + scaleIn(tween(700, 150), initialScale = 0.85f)) {
                Text("IGOMEZ", fontSize = 38.sp, fontWeight = FontWeight.Black, color = Tinta, letterSpacing = 8.sp)
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.size(40.dp, 3.dp).background(Naranja))
            Spacer(Modifier.height(24.dp))
            Text("Desarrollo y soporte", fontSize = 13.sp, color = Gris)
            Text("contacto@imjotag.com", fontSize = 15.sp, color = Tinta, fontWeight = FontWeight.Medium)
        }
        Text(
            "© ${Calendar.getInstance().get(Calendar.YEAR)} IGOMEZ. Todos los derechos reservados.",
            fontSize = 12.sp, color = Gris, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
    }
}


// ======================= ¿QUIÉN SOS? =======================

@Composable
fun QuienSosDialog(auxiliares: List<Auxiliar>, c: Contrato, onElegir: (Auxiliar, String) -> Boolean, onCancelar: () -> Unit) {
    var elegido by remember { mutableStateOf<Auxiliar?>(null) }
    var pin by remember { mutableStateOf("") }
    var mal by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onCancelar,
        containerColor = Color.White,
        title = { Text(if (elegido == null) "¿Quién sos?" else elegido!!.nombre, fontWeight = FontWeight.Bold) },
        text = {
            val a = elegido
            if (a == null) {
                Column {
                    Text("Fotos del ${c.mat.ifBlank { "contrato " + c.contrato }}", fontSize = 14.sp, color = Gris)
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(Modifier.height((auxiliares.size.coerceAtMost(6) * 62).dp)) {
                        items(auxiliares, key = { it.id }) { x ->
                            Text(
                                x.nombre, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Tinta,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp))
                                    .border(1.5.dp, Linea, RoundedCornerShape(14.dp)).clickable { elegido = x; pin = ""; mal = false }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        }
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(if (mal) "PIN incorrecto, probá de nuevo" else "Tu PIN de 4 números", fontSize = 14.sp, color = if (mal) Rojo else Gris)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(4) { i ->
                            Box(
                                Modifier.size(18.dp).clip(RoundedCornerShape(9.dp))
                                    .background(if (i < pin.length) Naranja else Linea)
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    // teclado numérico grande
                    val teclas = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "<")
                    teclas.chunked(3).forEach { fila ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                            fila.forEach { t ->
                                Box(
                                    Modifier.size(64.dp, 52.dp).clip(RoundedCornerShape(12.dp))
                                        .background(if (t.isEmpty()) Color.Transparent else Fondo2)
                                        .clickable(enabled = t.isNotEmpty()) {
                                            mal = false
                                            if (t == "<") pin = pin.dropLast(1)
                                            else if (pin.length < 4) {
                                                pin += t
                                                if (pin.length == 4 && !onElegir(a, pin)) { mal = true; pin = "" }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) { Text(if (t == "<") "Borrar" else t, fontSize = if (t == "<") 13.sp else 22.sp, fontWeight = FontWeight.Bold, color = Tinta) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = { if (elegido != null) elegido = null else onCancelar() }) { Text(if (elegido != null) "Volver" else "Cancelar") }
        }
    )
}


// ======================= MODO APP (pantalla de inicio) =======================

/** ¿Sixt Entregas es la pantalla de inicio del celular? */
fun esInicio(ctx: Context): Boolean {
    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return ctx.packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == ctx.packageName
}

/** Abre el ajuste de Android para elegir la pantalla de inicio */
fun abrirAjusteInicio(ctx: Context) {
    val intentos = listOf(Intent(Settings.ACTION_HOME_SETTINGS), Intent(Settings.ACTION_SETTINGS))
    for (i in intentos) {
        if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

/** Salir del modo app: pide la clave de configuración y abre el ajuste de pantalla de inicio para elegir otra */
@Composable
fun SalirDialog(vm: AppViewModel, onCerrar: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var mal by remember { mutableStateOf(false) }
    var probando by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCerrar,
        containerColor = Color.White,
        title = { Text("Salir del modo app", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "Con la clave de configuración se abre el ajuste de Android para elegir otra pantalla de inicio.",
                    fontSize = 14.sp, color = Gris
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = pin, onValueChange = { pin = it.take(20); mal = false }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), isError = mal,
                    label = { Text(if (mal) "Clave incorrecta" else "Clave") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(enabled = pin.isNotEmpty() && !probando, onClick = {
                probando = true
                scope.launch {
                    val ok = vm.claveSalida(pin)
                    probando = false
                    if (ok) { onCerrar(); abrirAjusteInicio(ctx) } else { mal = true; pin = "" }
                }
            }) { Text("Salir") }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar") } }
    )
}


/** Abre la ventanita de WiFi de Android (encima de la app, sirve también en modo pantalla de inicio) */
fun abrirWifi(ctx: Context) {
    val intentos = buildList {
        if (android.os.Build.VERSION.SDK_INT >= 29) add(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        add(Intent(Settings.ACTION_WIFI_SETTINGS))
        add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
    }
    for (i in intentos) {
        if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

/** Aviso de "sin internet" con botón para conectar el WiFi */
@Composable
fun WifiAviso(texto: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF4E5))
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(texto, Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFB45309))
        Button(
            onClick = { abrirWifi(ctx) },
            colors = ButtonDefaults.buttonColors(containerColor = Naranja, contentColor = Color.White),
            shape = RoundedCornerShape(10.dp)
        ) { Text("Conectar WiFi", fontWeight = FontWeight.SemiBold) }
    }
}

/** Encargados: contratos de sus oficinas que quedaron sin fotos (hoy y ayer) y quién los sacó */
@Composable
fun EncargadoDialog(ofis: List<com.igomez.sixtentregas.OfiEncargado>, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose, containerColor = Color.White,
        title = { Text("Sin fotos en tu oficina", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Contratos de los últimos 7 días que todavía no tienen fotos.", fontSize = 13.sp, color = Gris)
                // resumen por quién lo sacó
                val porQuien = ofis.flatMap { it.faltan }.groupingBy { it.quien ?: "Sin dato" }.eachCount().entries.sortedByDescending { it.value }
                if (porQuien.isNotEmpty()) Text(porQuien.joinToString("  ·  ") { "${it.key} ${it.value}" }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Tinta)
                ofis.filter { it.faltan.isNotEmpty() }.forEach { o ->
                    if (ofis.size > 1) Text(o.nombre, fontWeight = FontWeight.Bold, color = Naranja, fontSize = 14.sp)
                    o.faltan.forEach { f ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFF6F6F8)).padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(f.mat, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Tinta, modifier = Modifier.weight(1f))
                                Text("Contrato ${f.contrato}", fontSize = 12.sp, color = Gris)
                            }
                            Text("${f.modelo}  ·  salió ${f.salida.takeLast(5)}${if (f.salida.length >= 10) " del " + f.salida.substring(8, 10) + "/" + f.salida.substring(5, 7) else ""}", fontSize = 12.5.sp, color = Gris)
                            Text(if (f.quien != null) "Lo sacó: ${f.quien}" else "Lo sacó: todavía no se sabe", fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold, color = if (f.quien != null) Rojo else Gris)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Cerrar", color = Tinta) } }
    )
}


@Composable
private fun MenuTitulo(t: String) {
    Text(t.uppercase(), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Gris, letterSpacing = 0.6.sp,
        modifier = Modifier.padding(start = 24.dp, top = 10.dp, bottom = 4.dp))
}

@Composable
private fun MenuItem(icono: androidx.compose.ui.graphics.painter.Painter, texto: String, color: Color = Tinta, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(if (color == Tinta) Color(0xFFF4F4F6) else NaranjaSuave), contentAlignment = Alignment.Center) {
            Icon(icono, null, tint = if (color == Tinta) Tinta else color, modifier = Modifier.size(19.dp))
        }
        Text(texto, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = color, modifier = Modifier.padding(start = 14.dp))
    }
}
