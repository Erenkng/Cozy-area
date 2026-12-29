package com.eren.muzik.ui.dj

import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import android.graphics.RuntimeShader
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.ui.components.flatArt
import com.eren.muzik.dj.DjProblem
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.SHADE
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.components.snowyCard
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.flowFrame

/** Sana özel rafının ilk kartı. Dokununca DJ'in sahnesi açılır, düğmesi hemen çaldırır. */
@Composable
fun DjTile(onOpen: () -> Unit, viewModel: DjViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val source = remember { MutableInteractionSource() }
    val plays = active && now.isPlaying
    Column(Modifier.width(212.dp).pressScale(source).clickable(source, null, role = Role.Button, onClick = onOpen), Arrangement.spacedBy(9.dp)) {
        Box(Modifier.fillMaxWidth().snowyCard("dj", 26.dp, 9.dp).aspectRatio(1f).clip(RoundedCornerShape(24.dp)).djWaves(plays)) {
            Text(
                state.title.takeIf { active } ?: stringResource(R.string.dj), Modifier.padding(16.dp, 13.dp), Skin.paint?.onTertiaryContainer ?: Ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = if (active) 25.sp else 38.sp, lineHeight = if (active) 27.sp else 42.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp),
            )
            Box(Modifier.align(Alignment.BottomEnd).padding(14.dp)) {
                PlayButton(plays, Solid, OnSolid, 56.dp, { if (active) viewModel.toggle() else viewModel.start() }, connecting = state.working)
            }
        }
        Text(
            (if (active) state.line else null) ?: stringResource(if (state.problem == DjProblem.EMPTY) R.string.dj_empty else R.string.dj_card),
            Modifier.padding(horizontal = 2.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** DJ'e özgü zemin: gecenin içinden yükselen, üst üste geçen ışıklı ses dalgaları. DJ çalarken [loud] dalgalar büyür. */
@Composable
private fun Modifier.djWaves(loud: Boolean): Modifier {
    Skin.paint?.let { return flatArt(it, 1, alive = true) }
    val clock = remember { mutableFloatStateOf(LOOP * 0.2f) }
    LaunchedEffect(Unit) { while (Motion.enabled) flowFrame(25) { clock.floatValue = it % (LOOP * 1_000).toLong() / 1_000f } }
    val swell by animateFloatAsState(if (loud) 1f else 0.55f, tween(1_200), label = "dalga")
    val shader = remember { RuntimeShader(DJ_WAVES) }
    return drawBehind {
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("turn", clock.floatValue / LOOP * 6.2831855f)
        shader.setFloatUniform("swell", swell)
        drawRect(ShaderBrush(shader))
    }
}

/** Bir döngü, saniye. */
private const val LOOP = 40f

/** `turn` 0'dan 2π'ye döner; hızlar onun tam katıdır, döngünün eki görünmez. */
internal const val DJ_WAVES = SHADE + """
uniform float2 size;
uniform float turn;
uniform float swell;

half4 main(float2 p) {
    float2 uv = p / size;
    float soft = 1.5 / size.y;
    // Gece: üstte lacivert, ufka doğru mor bir ışıma.
    float3 night = toEye(half3(0.047, 0.027, 0.137));
    float3 violet = toEye(half3(0.357, 0.137, 0.878));
    float3 pink = toEye(half3(0.925, 0.220, 0.545));
    float3 amber = toEye(half3(1.0, 0.655, 0.290));
    float3 color = mix(night, violet, 0.62 * smoothstep(-0.1, 0.75, uv.y));
    color = mix(color, pink, 0.35 * exp(-12.0 * dot(uv - float2(0.78, 0.40), uv - float2(0.78, 0.40))));
    for (int i = 0; i < 6; i++) {
        float n = float(i);
        float k = n / 5.0;
        float way = mod(n, 2.0) < 0.5 ? 1.0 : -1.0;
        // Ses gibi: ortada kabarır, kenarlarda durulur.
        float middle = exp(-6.0 * (uv.x - 0.5 - 0.22 * sin(turn * 2.0 + n)) * (uv.x - 0.5 - 0.22 * sin(turn * 2.0 + n)));
        float wave = 0.060 * sin(uv.x * (4.2 + 0.7 * n) + way * turn * (3.0 + n) + n * 1.9)
                   + 0.105 * swell * middle * sin(uv.x * (11.0 + 1.6 * n) - way * turn * (6.0 + 2.0 * n) + n);
        float d = uv.y - (0.40 + 0.105 * n + wave);
        float3 body = k < 0.5 ? mix(violet, pink, k * 2.0) : mix(pink, amber, k * 2.0 - 1.0);
        // Dalganın içi aşağı indikçe koyulaşır, sırtı parlar.
        float3 deep = mix(body, night, 0.55 + 0.35 * smoothstep(0.0, 0.30, d));
        color = mix(color, deep, 0.88 * smoothstep(-soft, soft, d));
        color += (body - night) * 0.75 * exp(-abs(d) * 46.0) * smoothstep(-0.05, 0.004, d + 0.03);
        color = mix(color, mix(body, float3(1.0), 0.45), exp(-abs(d) * size.y * 0.55));
    }
    // Ad okunur kalsın.
    color = mix(color, night, 0.42 * smoothstep(0.42, 0.0, uv.y));
    return half4(fromEye(clamp(color, 0.0, 1.0)) + half(grain(p)), 1.0);
}
"""
