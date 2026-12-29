package com.eren.muzik.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eren.muzik.mix.DjMixing
import com.eren.muzik.ui.dj.MixingSketch
import com.eren.muzik.ui.dj.label
import com.eren.muzik.ui.motion.Motion

private const val EACH = 3f

/** Hazır biçimler sırayla: ayar sayfasındaki çizimin kendisi, her seçimde çıkış, giriş ve uzunluk yerine kayar. */
@Composable
internal fun RulesShow(big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val all = DjMixing.Preset.entries
    val time = clock((EACH * all.size).toInt())
    val preset by remember { derivedStateOf { if (Motion.enabled) all[(time.value / EACH).toInt().coerceIn(0, all.lastIndex)] else DjMixing.Preset.CHORUS } }
    Column(Modifier.align(Alignment.TopCenter).offset(y = maxHeight * (if (big) 0.14f else 0.09f)).width(minOf(maxWidth - 40.dp, 360.dp)), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
        MixingSketch(preset.mixing, Modifier.fillMaxWidth().height(if (big) 212.dp else 164.dp).background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(28.dp)).padding(18.dp))
        Box(Modifier.background(Color.White, CircleShape).padding(20.dp, 11.dp)) { Text(stringResource(preset.label), color = Color.Black, style = MaterialTheme.typography.titleSmall) }
    }
}
