package com.aura.assistant.ui.main

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aura.assistant.domain.model.AssistantPhase

@Composable
fun VoiceOrbVisualizer(
    phase: AssistantPhase,
    audioLevel: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary

    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 90),
        label = "audioLevel"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "orbPulse")
    val idlePulse by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idlePulse"
    )

    val activeRingScale = when (phase) {
        AssistantPhase.LISTENING -> 1.0f + (smoothLevel * 0.48f)
        AssistantPhase.THINKING -> 1.08f * idlePulse
        AssistantPhase.SPEAKING -> 1.04f * idlePulse
        else -> 0.92f
    }

    val coreColor = when (phase) {
        AssistantPhase.LISTENING -> primary
        AssistantPhase.THINKING -> tertiary
        AssistantPhase.SPEAKING -> secondary
        AssistantPhase.ERROR -> MaterialTheme.colorScheme.error
        else -> primary
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(136.dp)
            .semantics { contentDescription = phase.label }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Canvas(modifier = Modifier.size(136.dp)) {
            val baseRadius = size.minDimension * 0.30f

            if (phase == AssistantPhase.LISTENING || phase == AssistantPhase.SPEAKING || phase == AssistantPhase.THINKING) {
                drawCircle(
                    color = coreColor.copy(alpha = 0.14f),
                    radius = baseRadius * activeRingScale * 1.45f
                )
                drawCircle(
                    color = coreColor.copy(alpha = 0.24f),
                    radius = baseRadius * activeRingScale * 1.18f
                )
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(coreColor, coreColor.copy(alpha = 0.78f))
                ),
                radius = baseRadius * (if (phase == AssistantPhase.LISTENING) 1f + smoothLevel * 0.14f else 1f)
            )
        }

        val icon = when (phase) {
            AssistantPhase.LISTENING -> Icons.Rounded.GraphicEq
            AssistantPhase.SPEAKING -> Icons.Rounded.Stop
            else -> Icons.Rounded.Mic
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(36.dp)
        )
    }
}
