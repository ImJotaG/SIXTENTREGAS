package com.igomez.sixtentregas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.igomez.sixtentregas.BuildConfig
import com.igomez.sixtentregas.R

val Naranja = Color(0xFFFF5F00)
val NaranjaSuave = Color(0xFFFFEEE3)
val Tinta = Color(0xFF16161A)
val Gris = Color(0xFF6E6E76)
val Linea = Color(0xFFE4E4E8)
val Fondo2 = Color(0xFFF5F5F7)
val Verde = Color(0xFF1E9E5A)
val Rojo = Color(0xFFD32F2F)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Naranja, onPrimary = Color.White,
            primaryContainer = NaranjaSuave, onPrimaryContainer = Color(0xFF7A2E00),
            background = Color.White, onBackground = Tinta,
            surface = Color.White, onSurface = Tinta,
            surfaceVariant = Fondo2, onSurfaceVariant = Gris,
            error = Rojo
        ),
        content = content
    )
}

@Composable
fun TopBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = Tinta) }
        } else Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Tinta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = Gris, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

@Composable
fun AppLogo(size: Dp = 84.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Naranja),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(R.drawable.ic_camera), null, tint = Color.White, modifier = Modifier.size(size * 0.5f))
    }
}

/** Pie "Con la tecnología de IGOMEZ" con la versión; al tocarlo abre Créditos. */
@Composable
fun PoweredBy(onClick: () -> Unit) {
    Text(
        "Con la tecnología de IGOMEZ  ·  v${BuildConfig.VERSION_NAME}",
        fontSize = 12.sp, color = Gris, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(12.dp)
    )
}

@Composable
fun FolderRow(name: String, icon: Int = R.drawable.ic_folder, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Icon(painterResource(icon), null, tint = Naranja, modifier = Modifier.size(24.dp))
        Text(name, fontSize = 16.sp, color = Tinta, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
