package com.example.netschooldiary.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.netschooldiary.ui.theme.AppColors
import io.github.suqi8.coui.kmp.squircle.SquircleShape

@Composable
fun SplashLoadingScreen() {
    val headerProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        headerProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        )
    }

    val spin = rememberInfiniteTransition(label = "splash_spin")
    val angle by spin.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "splash_angle",
    )

    val textColor = AppColors.TextPrimary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp)
            .testTag("splash_loading_screen"),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = 12.dp)
                .graphicsLayer {
                    val p = headerProgress.value
                    alpha = p
                    translationY = -42f * (1f - p)
                },
        ) {
            Image(
                painter = painterResource(id = R.drawable.school_emblem),
                contentDescription = "Эмблема гимназии №79",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 76.dp, height = 64.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Электронный дневник",
                fontSize = 18.sp,
                fontWeight = FontWeight.Normal,
                color = textColor,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append("ШКО-ЛА для гимназии ")
                    }
                    withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
                        append("№79")
                    }
                },
                fontSize = 18.sp,
                color = textColor,
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = 12.dp)
                .size(56.dp)
                .background(AppColors.Card, SquircleShape(18.dp))
                .testTag("splash_spinner"),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(26.dp)) {
                drawArc(
                    color = textColor,
                    startAngle = angle,
                    sweepAngle = 265f,
                    useCenter = false,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}
