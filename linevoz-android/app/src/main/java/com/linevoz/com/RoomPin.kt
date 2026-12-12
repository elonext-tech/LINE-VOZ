package com.linevoz.com

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun RoomPin(
    value: String,
    onChange: (String) -> Unit,
    busy: Boolean = false,
    failed: Int = 0
) {
    val cyan = Color(0xFF00D4FF)
    val orange = Color(0xFFFF6500)
    val crystal = Color(0xFFBDF6FF)
    val dark = Color(0xFF03121E)

    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val shake = remember { Animatable(0f) }

    var reveal by remember {
        mutableStateOf(false)
    }

    var handledFailure by remember {
        mutableStateOf(failed)
    }

    val currentChange by rememberUpdatedState(onChange)

    LaunchedEffect(failed, busy) {
        if (!busy && failed > handledFailure) {

            handledFailure = failed

            currentChange("")
            reveal = false

            view.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS
            )

            for (x in listOf(-5f, 5f, -3f, 3f, 0f)) {
                shake.animateTo(x, tween(50))
            }

            delay(100)

            focus.requestFocus()
            keyboard?.show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text(
            text = "Acesso privado",
            color = crystal,
            style = MaterialTheme.typography.headlineSmall
        )

        Text(
            text = "Digite o PIN da sala",
            color = crystal.copy(alpha = 0.65f),
            style = MaterialTheme.typography.bodySmall
        )

        Row(
            modifier = Modifier
                .offset(x = shake.value.dp)
                .fillMaxWidth()
                .widthIn(max = 280.dp),
            horizontalArrangement =
                Arrangement.spacedBy(
                    8.dp,
                    Alignment.CenterHorizontally
                )
        ) {
            repeat(4) { index ->

                val active = index == value.length
                val filled = index < value.length

                val borderColor by animateColorAsState(
                    targetValue = when {
                        busy -> cyan.copy(alpha = 0.5f)
                        active -> cyan
                        filled -> cyan.copy(alpha = 0.35f)
                        else -> Color.White.copy(alpha = 0.12f)
                    },
                    animationSpec = tween(180),
                    label = "pinBorder"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xFF203B48),
                                    Color(0xFF102630)
                                )
                            ),
                            RoundedCornerShape(12.dp)
                        )
                        .border(
                            1.dp,
                            borderColor,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable(enabled = !busy) {
                            focus.requestFocus()
                            keyboard?.show()
                        },
                    contentAlignment = Alignment.Center
                ) {

                    Text(
                        text = if (filled) {
                            if (reveal) {
                                value[index].toString()
                            } else {
                                "●"
                            }
                        } else {
                            ""
                        },
                        color = crystal,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
        }

        OutlinedTextField(
            value = value,
            onValueChange = { input ->
                if (!busy) {
                    onChange(
                        input
                            .filter { it in '0'..'9' }
                            .take(4)
                    )
                }
            },
            modifier = Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth()
                .focusRequester(focus),
            enabled = !busy,
            singleLine = true,
            label = {
                Text("PIN")
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.NumberPassword
            ),
            visualTransformation =
                if (reveal) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
            shape = RoundedCornerShape(12.dp)
        )

        Row(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .fillMaxWidth(),
            horizontalArrangement =
                Arrangement.spacedBy(8.dp)
        ) {

            OutlinedButton(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                enabled = !busy,
                shape = RoundedCornerShape(12.dp),
                onClick = {
                    onChange("")
                    focus.requestFocus()
                    keyboard?.show()
                }
            ) {
                Text("Limpar", color = orange)
            }

            OutlinedButton(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp),
                enabled = !busy,
                shape = RoundedCornerShape(12.dp),
                onClick = {
                    reveal = !reveal
                }
            ) {
                Text(
                    if (reveal) "Ocultar" else "Mostrar",
                    color = cyan
                )
            }
        }

        if (busy) {

            LinearProgressIndicator(
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .fillMaxWidth()
                    .height(3.dp),
                color = cyan,
                trackColor = dark
            )

            Text(
                text = "Verificando acesso...",
                color = crystal,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
