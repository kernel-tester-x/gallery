/*
 * Adapted from Artefact (https://github.com/ArtefactApp/Artefact),
 * licensed under the MIT License or the Apache License, Version 2.0.
 */

package com.google.ai.edge.gallery.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.ai.edge.gallery.ui.theme.Candy
import com.google.ai.edge.gallery.ui.theme.clear

/**
 * The one loader: a crisp progress indicator inside a frosted glass circle that grows in.
 */
@Composable
fun GlassLoader(modifier: Modifier = Modifier, size: Dp = 64.dp, color: Color = Candy.Sky, label: String? = null) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, Fluid.quick()) }
    Box(
        modifier
            .graphicsLayer {
                val s = 0.8f + 0.2f * appear.value
                scaleX = s
                scaleY = s
                alpha = appear.value.coerceIn(0f, 1f)
            }
            .size(size)
            .glass(CircleShape, clear.frost, blur = 12.dp)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(size * 0.56f),
            color = color,
            strokeWidth = 3.5.dp,
            strokeCap = StrokeCap.Round,
        )
    }
}
