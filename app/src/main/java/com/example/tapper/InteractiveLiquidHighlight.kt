package com.example.tapper

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.util.fastCoerceIn
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asComposeShader
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class InteractiveLiquidHighlight(
    private val animationScope: CoroutineScope,
    private val reduceMotion: Boolean,
    private val position: (size: Size, offset: Offset) -> Offset
) {
    private val progress = Animatable(0f, 0.001f)
    private val pointer = Animatable(
        Offset.Zero,
        Offset.VectorConverter,
        Offset.VisibilityThreshold
    )
    private var startPosition = Offset.Zero

    private val shader = if (isRuntimeShaderSupported()) {
        RuntimeShader(
            """
            uniform float2 size;
            layout(color) uniform half4 color;
            uniform float radius;
            uniform float2 position;

            half4 main(float2 coord) {
                float dist = distance(coord, position);
                float intensity = smoothstep(radius, radius * 0.5, dist);
                return color * intensity;
            }
            """.trimIndent()
        )
    } else {
        null
    }

    val modifier: Modifier = Modifier.drawWithContent {
        val press = progress.value
        if (press > 0f) {
            if (shader != null) {
                drawRect(Color.White.copy(alpha = 0.08f * press), blendMode = BlendMode.Plus)
                val highlightPosition = position(size, pointer.value)
                shader.apply {
                    setFloatUniform("size", size.width, size.height)
                    setColorUniform("color", Color.White.copy(alpha = 0.15f * press))
                    setFloatUniform("radius", size.minDimension * 1.5f)
                    setFloatUniform(
                        "position",
                        highlightPosition.x.fastCoerceIn(0f, size.width),
                        highlightPosition.y.fastCoerceIn(0f, size.height)
                    )
                }
                drawRect(ShaderBrush(shader.asComposeShader()), blendMode = BlendMode.Plus)
            } else {
                drawRect(Color.White.copy(alpha = 0.25f * press), blendMode = BlendMode.Plus)
            }
        }
        drawContent()
    }

    fun start(position: Offset) {
        startPosition = position
        animationScope.launch {
            launch {
                if (reduceMotion) progress.snapTo(1f)
                else progress.animateTo(1f, spring(0.5f, 300f, 0.001f))
            }
            launch { pointer.snapTo(startPosition) }
        }
    }

    fun move(position: Offset) {
        animationScope.launch { pointer.snapTo(position) }
    }

    fun finish() {
        animationScope.launch {
            launch {
                if (reduceMotion) progress.snapTo(0f)
                else progress.animateTo(0f, spring(0.5f, 300f, 0.001f))
            }
            launch {
                if (reduceMotion) pointer.snapTo(startPosition)
                else pointer.animateTo(
                    startPosition,
                    spring(0.5f, 300f, Offset.VisibilityThreshold)
                )
            }
        }
    }
}
