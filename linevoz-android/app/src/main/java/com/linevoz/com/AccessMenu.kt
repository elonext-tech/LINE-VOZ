package com.linevoz.com

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp

private enum class AccessPage(val title: String) {
    MENU("LineVoz"), ACCOUNT("Minha conta"), SETTINGS("Ajustes"), ABOUT("Sobre")
}

@Composable
private fun AccessItem(icon: ImageVector, title: String, action: () -> Unit) {
    TextButton(
        onClick = action,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessMenu(
    name: String,
    email: String,
    version: String,
    authorized: Boolean,
    enabled: Boolean,
    onAdmin: () -> Unit,
    onLogout: () -> Unit,
    onUpdates: () -> Unit
) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var page by remember(email, enabled) { mutableStateOf<AccessPage?>(null) }
    val installed = version.removePrefix("LineVoz ").substringBefore(" •")
    val release = installed.substringBefore("-")
    val revision = installed.substringAfter("-", "Indisponível")
    fun open(target: AccessPage) {
        focus.clearFocus()
        page = target
    }
    fun updates() {
        page = null
        onUpdates()
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(enabled = enabled, onClick = { open(AccessPage.MENU) }) {
            Icon(Icons.Default.Menu, contentDescription = "Abrir menu")
        }
        IconButton(enabled = enabled, onClick = { open(AccessPage.SETTINGS) }) {
            Icon(Icons.Default.Settings, contentDescription = "Ajustes")
        }
    }
    val current = page ?: return
    ModalBottomSheet(
        onDismissRequest = { page = null },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        BackHandler(current != AccessPage.MENU) { page = AccessPage.MENU }
        Column(
            Modifier.fillMaxWidth().verticalScroll(key(current) { rememberScrollState() })
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (current != AccessPage.MENU) {
                    IconButton(onClick = { page = AccessPage.MENU }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Voltar ao menu")
                    }
                }
                Text(current.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = { page = null }) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar menu")
                }
            }
            Spacer(Modifier.height(8.dp))
            when (current) {
                AccessPage.MENU -> {
                    AccessItem(Icons.Default.Person, "Minha conta") { page = AccessPage.ACCOUNT }
                    if (authorized) AccessItem(Icons.Default.Lock, "Central ADM") {
                        page = null
                        onAdmin()
                    }
                    AccessItem(Icons.Default.Settings, "Ajustes") { page = AccessPage.SETTINGS }
                    AccessItem(Icons.Default.Refresh, "Atualizações", ::updates)
                    AccessItem(Icons.Default.Info, "Sobre") { page = AccessPage.ABOUT }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    AccessItem(Icons.AutoMirrored.Filled.ExitToApp, "Sair da conta") {
                        page = null
                        onLogout()
                    }
                    Text("v$release", style = MaterialTheme.typography.labelSmall)
                }
                AccessPage.ACCOUNT -> {
                    if (name.isNotBlank()) Text(name, style = MaterialTheme.typography.titleMedium)
                    if (email.isNotBlank() && email != name) Text(email)
                }
                AccessPage.SETTINGS -> {
                    var unavailable by remember { mutableStateOf(false) }
                    AccessItem(Icons.Default.Refresh, "Atualizações", ::updates)
                    AccessItem(Icons.Default.Lock, "Permissões do aplicativo") {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null))
                        unavailable = runCatching { context.startActivity(intent) }.isFailure
                    }
                    if (unavailable) Text("Abra Ajustes › Aplicativos › LineVoz no Android.")
                    Text("Durante a chamada, abra Ajustes na sala para configurar áudio e vídeo.",
                        style = MaterialTheme.typography.bodySmall)
                }
                AccessPage.ABOUT -> {
                    var expanded by remember { mutableStateOf(false) }
                    Text("LineVoz • Voz e transmissão de tela em salas privadas.")
                    Spacer(Modifier.height(12.dp))
                    Text("Versão $release")
                    Text("Compilação ${version.substringAfter("build ", "Indisponível")}")
                    Text("Commit $revision")
                    AccessItem(Icons.Default.Build,
                        if (expanded) "Ocultar diagnóstico" else "Diagnóstico técnico") {
                        expanded = !expanded
                    }
                    if (expanded) {
                        Text("Android ${Build.VERSION.RELEASE} • API ${Build.VERSION.SDK_INT}")
                        Text(context.packageName)
                        Text("O diagnóstico WebRTC fica em Ajustes durante a chamada.")
                    }
                }
            }
        }
    }
}
