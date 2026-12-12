package com.linevoz.com
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.json.JSONArray
@Composable fun AdminPanel(onClose:()->Unit,onReset:()->Unit){
 val scope=rememberCoroutineScope();var owner by remember{mutableStateOf(false)};var bootstrap by remember{mutableStateOf(false)};var busy by remember{mutableStateOf(false)};var msg by remember{mutableStateOf("")};var pin by remember{mutableStateOf("")};var name by remember{mutableStateOf("")};var email by remember{mutableStateOf("")};var players by remember{mutableStateOf(JSONArray())};var members by remember{mutableStateOf(JSONArray())};var confirm by remember{mutableStateOf<Pair<String,suspend ()->Unit>?>(null)}
 suspend fun refresh(){val s=Api.call("ownerStatus");owner=s.optBoolean("isOwner");bootstrap=s.optBoolean("canBootstrap");if(owner){val r=Api.call("listPlayers");players=r.optJSONArray("players")?:JSONArray();members=r.optJSONArray("members")?:JSONArray()}}
 fun run(block:suspend ()->Unit){if(busy)return;busy=true;scope.launch{try{block();refresh()}catch(e:Exception){msg=e.message?:"Falha"}finally{busy=false}}}
 LaunchedEffect(Unit){run{}}
 AlertDialog(onDismissRequest={if(!busy)onClose()},title={Text("Central ADM")},confirmButton={TextButton(onClose,enabled=!busy){Text("Voltar")}},text={Column(Modifier.heightIn(max=520.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
 if(busy)LinearProgressIndicator(Modifier.fillMaxWidth());if(bootstrap)Button({run{Api.call("bootstrapOwner")}},enabled=!busy){Text("Ativar proprietário")}
 if(owner){OutlinedTextField(pin,{pin=it.filter{c->c in '0'..'9'}.take(4)},label={Text("Novo PIN")},singleLine=true);Button({confirm="Alterar PIN e encerrar sessões?" to {Api.call("setRoomPassword",JSONObject().put("password",pin));pin="";onReset()}},enabled=!busy&&pin.length==4){Text("Salvar PIN")};OutlinedTextField(name,{name=it},label={Text("Nome")});OutlinedTextField(email,{email=it},label={Text("E-mail Google")});Button({run{Api.call("authorizePlayer",JSONObject().put("nome",name.trim()).put("email",email.trim()));name="";email=""}},enabled=!busy&&name.isNotBlank()&&email.contains('@')){Text("Autorizar jogador")};Text("Usuários autorizados");for(i in 0 until players.length()){val p=players.getJSONObject(i);Text(p.optString("nome")+" — "+p.optString("email"));TextButton({confirm="Revogar acesso?" to {Api.call("revokePlayer",JSONObject().put("email",p.optString("email")))}},enabled=!busy){Text("Revogar")}};Text("Conectados");for(i in 0 until members.length()){val m=members.getJSONOb
 else if(!busy&&!bootstrap)Text("Acesso exclusivo do proprietário")
 if(msg.isNotBlank())Text(msg)
 }})
 confirm?.let{(label,action)->AlertDialog(onDismissRequest={confirm=null},title={Text(label)},confirmButton={TextButton({confirm=null;run(action)}){Text("Confirmar")}},dismissButton={TextButton({confirm=null}){Text("Cancelar")}})}
}
