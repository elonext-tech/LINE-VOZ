package com.linevoz.com
import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import org.webrtc.RendererCommon
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.signin.*
import com.google.firebase.auth.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import org.webrtc.SurfaceViewRenderer
class MainActivity:ComponentActivity(){
 override fun onCreate(b:Bundle?){super.onCreate(b);Rtc.init(this);setContent{MaterialTheme(colorScheme=darkColorScheme(primary=Color(0xFF00D4FF),onPrimary=Color(0xFF06243A),background=Color(0xFF03121E),surface=Color(0xFF071D26),secondary=Color(0xFFFF6500),onSecondary=Color(0xFF321800),outline=Color(0xFF00D4FF))){Surface(Modifier.fillMaxSize()){Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF03121E),Color(0xFF071D26),Color(0xFF03121E))))){Screen()}}}}}
 @Composable fun Dock(label:String,active:Boolean,compact:Boolean,action:()->Unit){TextButton(onClick=action,modifier=Modifier.size(if(compact)44.dp else 52.dp),shape=CircleShape,contentPadding=PaddingValues(0.dp),colors=ButtonDefaults.textButtonColors(containerColor=Color(0x12FFFFFF),contentColor=if(active)Color(0xFF00D4FF) else Color(0xFFBDF6FF))){Text(label,style=MaterialTheme.typography.labelSmall,maxLines=1)}}
 @Composable fun Screen(){val auth=FirebaseAuth.getInstance();val scope=rememberCoroutineScope();var user by remember{mutableStateOf(auth.currentUser)};var verifying by remember{mutableStateOf(false)};var failed by remember{mutableStateOf(0)};var pass by remember{mutableStateOf("")};var msg by remember{mutableStateOf("")};var joined by remember{mutableStateOf(Api.session.isNotEmpty())};var height by remember{mutableStateOf(720)};var fps by remember{mutableStateOf(30)};var mic by remember{mutableStateOf(true)};var options by remember{mutableStateOf(false)};var focus by remember{mutableStateOf<String?>(null)};val sharing by Rtc.sharing.collectAsState();val status by Rtc.status.collectAsState();val members by Rtc.members.collectAsState();val videos by Rtc.videos.collectAsState();val names by Rtc.memberNames.collectAsState();val speaking by Rtc.speaking.collectAsState();var visible by remember{mutableStateOf(true)};var touch by remember{mutableStateOf(0)};var admin by remember{mutableState
 val gso=remember{GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN).requestIdToken(getString(R.string.default_web_client_id)).requestEmail().build()};val login=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){r->scope.launch{runCatching{val a=GoogleSignIn.getSignedInAccountFromIntent(r.data).getResult(Exception::class.java);auth.signInWithCredential(GoogleAuthProvider.getCredential(a.idToken,null)).await();user=auth.currentUser}.onFailure{msg=it.message?:"Login falhou"}}};val perms=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){};val capture=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){r->if(r.resultCode==RESULT_OK&&r.data!=null){scope.launch{runCatching{Api.call("requestShare");ContextCompat.startForegroundService(this@MainActivity,Intent(this@MainActivity,LiveService::class.java).putExtra("projection",r.data).putExtra("height",height).putExtra("fps",fps))}
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=if(!joined)Arrangement.Center else Arrangement.spacedBy(12.dp)){Text("LineVoz",style=MaterialTheme.typography.headlineLarge);if(owner&&!verifying&&!entry){TextButton({admin=true}){Text("Central ADM")}};if(entry){TacticalEntry()}else if(user==null){Button({login.launch(GoogleSignIn.getClient(this@MainActivity,gso).signInIntent)}){Text("Entrar com Google")}}else if(!joined){Text(user?.email?:"");RoomPin(pass,{pass=it},verifying,failed);Button({if(ContextCompat.checkSelfPermission(this@MainActivity,Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){perms.launch(arrayOf(Manifest.permission.RECORD_AUDIO,Manifest.permission.POST_NOTIFICATIONS));msg="Autorize o microfone e toque novamente"}else scope.launch{verifying=true;runCatching{val r=Api.call("joinRoom",JSONObject().put("password",pass));Api.session
 }
}
