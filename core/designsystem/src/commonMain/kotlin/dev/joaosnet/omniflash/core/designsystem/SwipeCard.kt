package dev.joaosnet.omniflash.core.designsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Card de arrastar: ← errei / acertei →. Use com key(id) para reiniciar a posição a cada card. */
@Composable
fun SwipeCard(
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    modifier: Modifier = Modifier,
    thresholdPx: Float = 220f,
    content: @Composable () -> Unit,
) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val left by rememberUpdatedState(onSwipeLeft)
    val right by rememberUpdatedState(onSwipeRight)

    Box(
        modifier
            .graphicsLayer {
                translationX = offset.value
                rotationZ = offset.value / 40f
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            val v = offset.value
                            when {
                                v > thresholdPx -> { offset.animateTo(size.width * 1.5f); right(); offset.snapTo(0f) }
                                v < -thresholdPx -> { offset.animateTo(-size.width * 1.5f); left(); offset.snapTo(0f) }
                                else -> offset.animateTo(0f)
                            }
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                ) { change, dragAmount ->
                    change.consume()
                    scope.launch { offset.snapTo(offset.value + dragAmount) }
                }
            },
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
            color = MaterialTheme.colorScheme.surface,
        ) { content() }
        when {
            offset.value > 40f -> Tag("ACERTEI ✓", OmniColors.Right, Modifier.align(Alignment.TopStart))
            offset.value < -40f -> Tag("ERREI ✗", OmniColors.Wrong, Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun Tag(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Surface(color = color, shape = RoundedCornerShape(8.dp), modifier = modifier.padding(16.dp)) {
        Text(text, color = androidx.compose.ui.graphics.Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}
