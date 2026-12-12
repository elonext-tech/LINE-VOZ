package com.linevoz.com

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
import kotlin.math.*

@Composable
fun RoomPin(
    value: String,
    onChange: (String) -> Unit,
    busy: Boolean = false,
    failed: Int = 0
) {
    val cyan = Color(0xFF00D4FF)
    val orange = Color(0xFFFF6500)
    val shape = RoundedCornerShape(22.dp)
    val shake = remember { Animatable(0f) }
    val view = LocalView.current

    LaunchedEffect(failed) {
        if (failed > 0) {
            view.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS
            )
            for (x in listOf(-8f, 8f, -4f, 4f, 0f)) {
                shake.animateTo(x, tween(45))
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .offset(x = shake.value.dp)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = .09f),
                        Color.White.copy(alpha = .02f)
                    )
                ),
                shape
            )
            .border(
                1.dp,
                Color.White.copy(alpha = .12f),
                shape
            )
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            "Acesso privado",
            style = MaterialTheme.typography.titleLarge
        )

        Text("Digite a senha da sala")

        if (busy) {
            val transition = rememberInfiniteTransition(
                label = "verification"
            )

            val angle by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    tween(1400, easing = LinearEasing)
                ),
                label = "rotation"
            )

            Box(
                Modifier.size(72.dp).rotate(angle),
                contentAlignment = Alignment.Center
            ) {
                repeat(4) { i ->
                    Box(
                        Modifier
                            .offset(
                                x = (25 * cos(i * PI / 2)).toFloat().dp,
                                y = (25 * sin(i * PI / 2)).toFloat().dp
                            )
                            .size(11.dp)
                            .background(
                                if (i == 0) orange else cyan,
                                RoundedCornerShape(3.dp)
                            )
                    )
                }
            }
        } else {
            BasicTextField(
                value = value,
                onValueChange = {
                    onChange(
                        it.filter { c -> c in '0'..'9' }.take(4)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword
                ),
                visualTransformation = PasswordVisualTransformation(),
                decorationBox = { inner ->
                    Box {
                        Box(Modifier.size(1.dp)) {
                            inner()
                        }

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp)
                        ) {
                            repeat(4) { i ->
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(58.dp)
                                        .background(
                                            Color.White.copy(alpha = .05f),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .border(
                                            1.dp,
                                            if (i == value.length)
                                                cyan
                                            else
                                                Color.White.copy(alpha = .12f),
                                            RoundedCornerShape(12.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (i < value.length) "•" else "",
                                        style = MaterialTheme.typography.headlineMedium
                                    )
                                }
                            }
                        }
                    }
                }
            )
        }
    }
}
