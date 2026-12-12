package com.linevoz.com
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
@Composable fun RoomPin(value:String,onChange:(String)->Unit,busy:Boolean=false,failed:Int=0){
 val focus=remember{FocusRequester()}; val keyboard=LocalSoftwareKeyboardController.current
 var handled by remember{mutableStateOf(failed)}; var reveal by remember{mutableStateOf(false)}
 val shake=remember{Animatable(0f)}
 LaunchedEffect(failed,busy){if(!busy && failed>handled){handled=failed;reveal=false;for(x in listOf(-5f,5f,-3f,3f,0f))shake.animateTo(x,tween(45));focus.requestFocus();keyboard?.show()}}
 Column(Modifier.widthIn(max=320.dp).fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
 OutlinedTextField(
     value = value,
     onValueChange = { onChange(it.filter { c -> c in '0'..'9' }.take(4)) },
     modifier = Modifier.fillMaxWidth().offset(x=shake.value.dp).focusRequester(focus),
     enabled = !busy,
     singleLine = true,
     label = { Text("PIN da sala") },
     keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
     visualTransformation = if (reveal && value.isNotEmpty()) VisualTransformation.None else PasswordVisualTransformation(),
     shape = RoundedCornerShape(12.dp),
     trailingIcon = {
         if (value.isNotEmpty()) {
             Row {
                 IconButton(enabled = !busy, onClick = {
                     reveal = false
                     onChange("")
                     focus.requestFocus()
                     keyboard?.show()
                 }) {
                     Icon(Icons.Default.Clear, contentDescription = "Limpar PIN")
                 }
                 TextButton(enabled = !busy, onClick = { reveal = !reveal }) {
                     Text(if (reveal) "Ocultar" else "Mostrar")
                 }
             }
         }
     }
 )
 LaunchedEffect(value.isEmpty()) { if (value.isEmpty()) reveal = false }
 if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
 }
}
@Composable fun TacticalEntry(){
 val progress=remember{Animatable(0f)}
 LaunchedEffect(Unit){progress.animateTo(1f,tween(2100,easing=LinearEasing))}
 val p=progress.value
 Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)){
 Canvas(Modifier.size(80.dp).graphicsLayer{rotationY=(1f-p)*30f;alpha=(p*5f).coerceIn(0f,1f)}){
 val w=size.width;val h=size.height;val c=Color(0xFF00D4FF)
 val points=listOf(listOf(.5f,.08f,.46f,.42f,.12f,.5f,.27f,.25f),listOf(.5f,.08f,.73f,.25f,.88f,.5f,.54f,.42f),listOf(.12f,.5f,.46f,.58f,.5f,.92f,.27f,.75f),listOf(.88f,.5f,.73f,.75f,.5f,.92f,.54f,.58f))
 points.forEachIndexed{i,a->val dx=(if(i%2==0)-1 else 1)*w*.18f*(1-p);val dy=(if(i<2)-1 else 1)*h*.18f*(1-p);val path=Path().apply{moveTo(a[0]*w+dx,a[1]*h+dy);for(j in 2..6 step 2)lineTo(a[j]*w+dx,a[j+1]*h+dy);close()};drawPath(path,c.copy(alpha=.75f))};drawCircle(Color(0xFFFF6500),w*.035f,Offset(w/2,h/2))
 };Text("Equipe pronta",style=MaterialTheme.typography.headlineSmall);Text("Acesso autorizado");LinearProgressIndicator(progress=p,modifier=Modifier.width(120.dp))
 }
}
