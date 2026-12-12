package com.linevoz.com

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun UpdateDialog(version: String, manual: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { UpdateRepository(context) }
    val scope = rememberCoroutineScope()
    var offer by remember { mutableStateOf<ReleaseInfo?>(null) }
    var notice by remember { mutableStateOf("") }
    var progress by remember { mutableStateOf<Int?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var waiting by remember { mutableStateOf(false) }
    val installer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        waiting = false
        if (it.resultCode == Activity.RESULT_OK) {
            offer = null
            close()
        } else notice = "Instalação não confirmada. Você pode tentar novamente."
    }
    var permissionNeeded by remember { mutableStateOf(false) }
    fun download() {
        val info = offer ?: return
        if (job?.isActive == true || waiting) return
        notice = ""
        progress = 0
        job = scope.launch {
            try {
                val file = repository.download(info) { progress = it }
                if (Api.session.isNotBlank() || Clip.active.value || Rtc.sharing.value) return@launch
                if (!context.packageManager.canRequestPackageInstalls()) {
                    permissionNeeded = true
                    notice = "Arquivo verificado. Autorize o LineVoz a abrir o instalador do Android."
                    return@launch
                }
                installer.launch(repository.install(file))
                waiting = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = (e as? UpdateError)?.message ?: "Não foi possível abrir o instalador."
            } finally {
                progress = null
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        waiting = false
        if (context.packageManager.canRequestPackageInstalls()) download()
        else notice = "Instalação não autorizada. Nenhuma alteração foi feita."
    }
    fun check() {
        if (job?.isActive == true) return
        job = scope.launch {
            notice = "Verificando…"
            try {
                offer = repository.check(true)
                notice = if (offer == null) "Você já usa a versão mais recente." else ""
            } catch (e: UpdateError) {
                notice = e.message.orEmpty()
            }
        }
    }
    var automaticAttempted by remember { mutableStateOf(false) }
    LaunchedEffect(manual) {
        if (!manual && !automaticAttempted) {
            automaticAttempted = true
            offer = repository.check(false)
        }
    }
    val info = offer
    if (!manual && info == null) return
    fun dismiss() {
        if (waiting) return
        job?.cancel()
        permissionNeeded = false
        offer = null
        notice = ""
        close()
    }
    AlertDialog(
        onDismissRequest = ::dismiss,
        title = { Text(if (info == null) "Atualizações" else "Atualização disponível") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val current = version.removePrefix("LineVoz ").substringBefore("-").substringBefore(" •")
                Text(if (info == null) "Versão instalada • $current" else "v$current  →  v${info.versionName}")
                if (info != null) {
                    if (info.notes.isNotBlank()) Text(info.notes)
                    Text("O Android pedirá confirmação para instalar o APK do LineVoz.")
                }
                progress?.let {
                    LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth())
                    Text(if (it == 100) "Arquivo verificado" else "$it%")
                }
                if (notice.isNotBlank()) Text(notice)
            }
        },
        confirmButton = {
            if (progress == null && !waiting) Button(onClick = {
                when {
                    info == null -> check()
                    !permissionNeeded || context.packageManager.canRequestPackageInstalls() -> download()
                    else -> try {
                        permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.fromParts("package", context.packageName, null)))
                        waiting = true
                    } catch (_: Exception) {
                        notice = "Abra as permissões de instalação do LineVoz nos ajustes do Android."
                    }
                }
            }) { Text(if (info == null) "Verificar agora" else if (permissionNeeded) "Autorizar" else "Atualizar agora") }
        },
        dismissButton = {
            TextButton(onClick = ::dismiss, enabled = !waiting) {
                Text(when {
                    progress != null -> "Cancelar"
                    info != null -> "Mais tarde"
                    else -> "Fechar"
                })
            }
        }
    )
}
