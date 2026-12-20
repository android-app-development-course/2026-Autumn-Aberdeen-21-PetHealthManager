package com.example.pethealthmanager.ui

import com.example.pethealthmanager.i18n.l
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.pethealthmanager.R
import com.example.pethealthmanager.ui.components.PawPrint
import com.example.pethealthmanager.ui.theme.Coral
import com.example.pethealthmanager.ui.theme.Cream
import com.example.pethealthmanager.ui.theme.CreamWarm
import com.example.pethealthmanager.ui.theme.Ink
import com.example.pethealthmanager.ui.theme.InkSoft
import com.example.pethealthmanager.ui.theme.Mango

/**
 * Opening loading screen. Uses the girl-and-dog illustration (desktop 宠物2)
 * with a soft entry, idle float and pulsing paw loader.
 */
@Composable
fun SplashScreen(modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    val enterScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.82f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "splashScale"
    )
    val enterAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 480),
        label = "splashAlpha"
    )
    val infinite = rememberInfiniteTransition(label = "splashFloat")
    val floatOffset by infinite.animateFloat(
        initialValue = -9f,
        targetValue = 9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "splashFloatOffset"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Cream, CreamWarm))),
        contentAlignment = Alignment.Center
    ) {
        PawPrint(
            color = Coral.copy(alpha = 0.10f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 28.dp, top = 100.dp)
                .size(64.dp)
        )
        PawPrint(
            color = Mango.copy(alpha = 0.24f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 30.dp, top = 156.dp)
                .size(46.dp)
        )
        PawPrint(
            color = Coral.copy(alpha = 0.08f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 26.dp, bottom = 128.dp)
                .size(72.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.pet2_splash),
                contentDescription = l("Girl playing with her dog in the rain"),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .aspectRatio(815f / 900f)
                    .graphicsLayer {
                        scaleX = enterScale
                        scaleY = enterScale
                        alpha = enterAlpha
                        translationY = floatOffset.dp.toPx()
                    }
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = l("Pet Health Manager"),
                style = MaterialTheme.typography.headlineMedium,
                color = Ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(enterAlpha)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = l("Preparing your pets' health records…"),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSoft,
                textAlign = TextAlign.Center,
                modifier = Modifier.alpha(enterAlpha)
            )
            Spacer(Modifier.height(22.dp))
            LoadingPaws()
        }
    }
}

@Composable
private fun LoadingPaws() {
    val transition = rememberInfiniteTransition(label = "loadingPaws")
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val pulse by transition.animateFloat(
                initialValue = 0.28f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = keyframes {
                        durationMillis = 900
                        0.28f at 0
                        1f at 300
                        0.28f at 620
                        0.28f at 900
                    },
                    initialStartOffset = StartOffset(index * 160)
                ),
                label = "pawPulse$index"
            )
            PawPrint(
                color = if (index == 1) Mango else Coral,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        alpha = pulse
                        val s = 0.8f + pulse * 0.3f
                        scaleX = s
                        scaleY = s
                    }
            )
        }
    }
}
