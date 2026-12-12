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
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RoomPin(value: String, onChange: (String) -> Unit, busy: Boolean = false, failed: Int = 0) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var handled by remember { mutableStateOf(failed) }
    var reveal by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf(TextRange(value.length)) }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(failed, busy) {
        if (!busy && failed > handled) {
            handled = failed
            reveal = false
            for (x in listOf(-5f, 5f, -3f, 3f, 0f)) shake.animateTo(x, tween(45))
            focus.requestFocus()
            keyboard?.show()
        }
    }
    LaunchedEffect(value.isEmpty(), busy) {
        if (value.isEmpty() || busy) reveal = false
    }
    val cyan = MaterialTheme.colorScheme.primary
    Column(Modifier.widthIn(max = 320.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Entre na sua sala", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(1f).offset(x = shake.value.dp)) {
                val cell = maxWidth / 4
                // A single editable field preserves native selection, deletion and paste.
                val spacing = with(LocalDensity.current) { (cell.toSp().value - 12f).coerceAtLeast(0f).sp }
                BasicTextField(
                    value = TextFieldValue(value, selection),
                    onValueChange = { edit ->
                        fun digits(text: String) = text.filter { it in '0'..'9' }.take(4)
                        fun position(index: Int) = digits(edit.text.take(index)).length
                        selection = TextRange(position(edit.selection.start), position(edit.selection.end))
                        val clean = digits(edit.text)
                        if (clean != value) onChange(clean)
                    },
                    enabled = !busy,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = if (reveal) VisualTransformation.None else PasswordVisualTransformation(),
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        color = Color.Transparent, fontFamily = FontFamily.Monospace,
                        fontSize = 20.sp, letterSpacing = spacing
                    ),
                    cursorBrush = SolidColor(Color.Transparent),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics {
                            contentDescription = "PIN da sala"
                            stateDescription = "${value.length} de 4 dígitos"
                        },
                    decorationBox = { input ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                                repeat(4) { i ->
                                    val active = focused && if (selection.collapsed)
                                        i == selection.end.coerceAtMost(3)
                                    else i in selection.min until selection.max
                                    Box(
                                        Modifier.weight(1f).padding(horizontal = 3.dp)
                                            .heightIn(min = 52.dp)
                                            .border(if (active) 2.dp else 1.dp,
                                                if (active) cyan else cyan.copy(alpha = .4f),
                                                RoundedCornerShape(12.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (i < value.length) Text(
                                            if (reveal) value[i].toString() else "●",
                                            style = MaterialTheme.typography.titleLarge
                                        )
                                    }
                                }
                            }
                            input()
                        }
                    }
                )
            }
            IconButton(enabled = !busy && value.isNotEmpty(), onClick = { reveal = !reveal },
                modifier = Modifier.semantics { contentDescription = if (reveal) "Ocultar PIN" else "Mostrar PIN" }) {
                val tint = LocalContentColor.current
                Canvas(Modifier.size(24.dp)) {
                    val u = size.width / 24
                    val eye = Path().apply {
                        moveTo(2*u, 12*u)
                        quadraticBezierTo(12*u, -2*u, 22*u, 12*u)
                        quadraticBezierTo(12*u, 26*u, 2*u, 12*u)
                        close()
                    }
                    drawPath(eye, tint, style = Stroke(1.8f*u))
                    drawCircle(tint, 3*u)
                    if (reveal) drawLine(tint, Offset(3*u, 3*u), Offset(21*u, 21*u), 2*u)
                }
            }
            IconButton(enabled = !busy && value.isNotEmpty(), onClick = {
                reveal = false
                selection = TextRange.Zero
                onChange("")
                focus.requestFocus()
                keyboard?.show()
            }) { Icon(Icons.Default.Clear, contentDescription = "Limpar PIN") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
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
 };Text("Equipe pronta",style=MaterialTheme.typography.headlineSmall);Text("Acesso autorizado");LinearProgressIndicator(progress={ p },modifier=Modifier.width(120.dp))
 }
}
