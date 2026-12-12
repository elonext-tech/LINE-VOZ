package com.linevoz.com

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONArray

@Composable
fun AdminPanel(
    onClose: () -> Unit,
    onReset: () -> Unit
) {

    val scope = rememberCoroutineScope()

    val cyan = Color(0xFF00D4FF)
    val orange = Color(0xFFFF6500)
    val crystal = Color(0xFFBDF6FF)

    var owner by remember { mutableStateOf(false) }
    var bootstrap by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }

    var msg by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }

    var players by remember {
        mutableStateOf(JSONArray())
    }

    var members by remember {
        mutableStateOf(JSONArray())
    }

    var confirm by remember {
        mutableStateOf<Pair<String, suspend () -> Unit>?>(null)
    }

    suspend fun refresh() {

        val s = Api.call("ownerStatus")

        owner = s.optBoolean("isOwner")
        bootstrap = s.optBoolean("canBootstrap")
        locked = s.optBoolean("locked")

        if (owner) {

            val r = Api.call("listPlayers")

            players =
                r.optJSONArray("players") ?: JSONArray()

            members =
                r.optJSONArray("members") ?: JSONArray()

        } else {

            players = JSONArray()
            members = JSONArray()
        }
    }

    fun execute(action: suspend () -> Unit) {

        if (busy) return

        busy = true
        msg = ""

        scope.launch {

            try {

                action()
                refresh()

            } catch (e: Exception) {

                msg = e.message ?: "Falha na operação"

            } finally {

                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {

        busy = true

        try {
            refresh()
        } catch (e: Exception) {
            msg = e.message ?: "Falha ao carregar ADM"
        } finally {
            busy = false
        }
    }

    AlertDialog(

        onDismissRequest = {
            if (!busy) onClose()
        },

        title = {

            Column {

                Text(
                    "Central ADM",
                    color = crystal
                )

                Text(
                    "Gerenciamento da sala",
                    color = cyan,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },

        confirmButton = {

            TextButton(
                onClick = onClose,
                enabled = !busy
            ) {
                Text("Voltar")
            }
        },

        text = {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement =
                    Arrangement.spacedBy(12.dp)
            ) {

                if (busy) {

                    LinearProgressIndicator(
                        Modifier.fillMaxWidth()
                    )
                }

                if (bootstrap) {

                    Button(
                        onClick = {

                            execute {
                                Api.call("bootstrapOwner")
                                msg = "Proprietário ativado"
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Ativar proprietário")
                    }
                }

                if (owner) {

                    Text(
                        if (locked) {
                            "Sala bloqueada"
                        } else {
                            "Sala disponível"
                        },
                        color = if (locked) orange else cyan
                    )

                    Text(
                        "${members.length()}/8 conectados • ${Api.calls.get()} operações locais"
                    )

                    val daily = members.length() * 2160
                    val alert = when {
                        Api.calls.get() >= 95000 -> "Proteção"
                        Api.calls.get() >= 85000 -> "Reduzir operações"
                        Api.calls.get() >= 70000 -> "Atenção"
                        Api.calls.get() >= 50000 -> "Monitorar"
                        else -> "Normal"
                    }
                    Text("$alert • Estimativa para 3 h de consultas e pulsos: $daily/dia • ${daily * 20}/mês. Exclui sinalização. Não é medição do provedor.",
                        style = MaterialTheme.typography.bodySmall)

                    HorizontalDivider()

                    Text(
                        "Senha da sala",
                        style = MaterialTheme.typography.titleMedium
                    )

                    OutlinedTextField(
                        value = pin,
                        onValueChange = {
                            pin = it
                                .filter { c -> c in '0'..'9' }
                                .take(4)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy,
                        singleLine = true,
                        label = { Text("Novo PIN") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType =
                                KeyboardType.NumberPassword
                        ),
                        visualTransformation =
                            PasswordVisualTransformation(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Button(
                        onClick = {

                            confirm =
                                "Alterar PIN e encerrar sessões?" to {

                                    Api.call(
                                        "setRoomPassword",
                                        JSONObject()
                                            .put("password", pin)
                                    )

                                    pin = ""
                                    onReset()

                                    msg = "PIN atualizado"
                                }
                        },
                        enabled = !busy && pin.length == 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Salvar PIN")
                    }

                    HorizontalDivider()

                    Text(
                        "Autorizar jogador",
                        style = MaterialTheme.typography.titleMedium
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Nome do jogador") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("E-mail Google") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email
                        ),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Button(
                        onClick = {

                            execute {

                                Api.call(
                                    "authorizePlayer",
                                    JSONObject()
                                        .put("nome", name.trim())
                                        .put("email", email.trim())
                                )

                                name = ""
                                email = ""

                                msg = "Jogador autorizado"
                            }
                        },
                        enabled =
                            !busy &&
                            name.isNotBlank() &&
                            email.contains("@"),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Autorizar jogador")
                    }

                    HorizontalDivider()

                    Text(
                        "Usuários autorizados",
                        style = MaterialTheme.typography.titleMedium
                    )

                    if (players.length() == 0) {

                        Text("Nenhum jogador cadastrado")
                    }

                    for (i in 0 until players.length()) {

                        val p = players.getJSONObject(i)

                        val playerName = p.optString("nome")
                        val playerEmail = p.optString("email")

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Color(0x12FFFFFF),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp)
                        ) {

                            Text(
                                playerName,
                                color = crystal
                            )

                            Text(
                                playerEmail,
                                style =
                                    MaterialTheme.typography.bodySmall
                            )

                            TextButton(
                                onClick = {

                                    confirm =
                                        "Revogar acesso de $playerName?" to {

                                            Api.call(
                                                "revokePlayer",
                                                JSONObject()
                                                    .put(
                                                        "email",
                                                        playerEmail
                                                    )
                                            )

                                            msg = "Acesso revogado"
                                        }
                                },
                                enabled = !busy
                            ) {

                                Text(
                                    "Revogar acesso",
                                    color = orange
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Text(
                        "Jogadores conectados",
                        style = MaterialTheme.typography.titleMedium
                    )

                    if (members.length() == 0) {

                        Text("Nenhum jogador conectado")
                    }

                    for (i in 0 until members.length()) {

                        val m = members.getJSONObject(i)

                        val uid = m.optString("uid")
                        val memberName = m.optString("nome")

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Color(0x12FFFFFF),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp),
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {

                            Text(
                                memberName,
                                modifier = Modifier.weight(1f),
                                color = crystal
                            )

                            TextButton(
                                onClick = {

                                    confirm =
                                        "Expulsar $memberName?" to {

                                            Api.call(
                                                "kick",
                                                JSONObject()
                                                    .put("uid", uid)
                                            )

                                            msg = "Jogador removido"
                                        }
                                },
                                enabled = !busy && uid.isNotBlank()
                            ) {

                                Text(
                                    "Expulsar",
                                    color = orange
                                )
                            }
                        }
                    }

                    HorizontalDivider()

                    Text(
                        "Controle da sala",
                        style = MaterialTheme.typography.titleMedium
                    )

                    OutlinedButton(
                        onClick = {

                            confirm =
                                "Bloquear sala e encerrar sessões?" to {

                                    Api.call(
                                        "closeRoom",
                                        JSONObject()
                                            .put("lock", true)
                                    )

                                    onReset()

                                    msg = "Sala bloqueada"
                                }
                        },
                        enabled = !busy && !locked,
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        Text(
                            "Bloquear sala",
                            color = orange
                        )
                    }

                    OutlinedButton(
                        onClick = {

                            confirm =
                                "Desbloquear sala?" to {

                                    Api.call(
                                        "closeRoom",
                                        JSONObject()
                                            .put("lock", false)
                                    )

                                    onReset()

                                    msg = "Sala desbloqueada"
                                }
                        },
                        enabled = !busy && locked,
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        Text("Desbloquear sala")
                    }

                    OutlinedButton(
                        onClick = {

                            confirm =
                                "Encerrar todas as sessões?" to {

                                    Api.call(
                                        "closeRoom",
                                        JSONObject()
                                            .put("lock", locked)
                                    )

                                    onReset()

                                    msg = "Sessões encerradas"
                                }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        Text(
                            "Encerrar sessões",
                            color = orange
                        )
                    }

                    TextButton(
                        onClick = {
                            execute {
                                msg = "Lista atualizada"
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        Text("Atualizar lista")
                    }

                } else if (!busy && !bootstrap) {

                    Text(
                        "Acesso exclusivo do proprietário",
                        color = orange
                    )
                }

                if (msg.isNotBlank()) {

                    Text(
                        msg,
                        color = crystal
                    )
                }
            }
        }
    )

    confirm?.let { (label, action) ->

        AlertDialog(

            onDismissRequest = {
                confirm = null
            },

            title = {
                Text(label)
            },

            text = {
                Text("Confirme para continuar.")
            },

            confirmButton = {

                TextButton(
                    onClick = {
                        confirm = null
                        execute(action)
                    }
                ) {
                    Text("Confirmar")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        confirm = null
                    }
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}
