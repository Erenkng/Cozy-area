package com.eren.muzik.ui.share

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.ui.components.drawRecord
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.theme.BrandInk
import kotlin.math.PI
import kotlin.math.cos

/** Nasıl yapılacağını gösterir ve açıkken telefonu daha çabuk arar. Buluşma [MeetingScreen] ile başlar. */
@Composable
fun ShareScreen(viewModel: ShareViewModel, onBack: () -> Unit) = PageColumn(stringResource(R.string.share_title), onBack) {
    val context = LocalContext.current
    val open by viewModel.radar.open.collectAsStateWithLifecycle()
    val allowed by viewModel.allowed.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        viewModel.radar.search(true)
        onDispose { viewModel.radar.search(false) }
    }
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
        Phones(open, Modifier.fillMaxWidth().height(260.dp))
        when {
            !viewModel.radar.supported -> Text(stringResource(R.string.share_no_nfc), style = MaterialTheme.typography.titleMedium)
            !allowed -> Missing(R.string.share_off, R.string.share_turn_on) { viewModel.setAllowed(true) }
            !open -> Missing(R.string.share_nfc_off, R.string.share_nfc_on) { context.startActivity(Intent(Settings.Panel.ACTION_NFC)) }
            else -> Text(stringResource(R.string.share_looking), style = MaterialTheme.typography.titleMedium)
        }
        Text(stringResource(R.string.share_lead), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.share_how), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.share_how_wifi), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Missing(text: Int, button: Int, onClick: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium)
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, BrandInk)) {
        Text(stringResource(button), style = MaterialTheme.typography.titleMedium)
    }
}

/** İki telefon sırt sırta gelene dek yaklaşır: öndeki arkadakinin üstüne kayar, değdiklerinde halka yayılır. */
@Composable
private fun Phones(searching: Boolean, modifier: Modifier) {
    val clock = if (!Motion.enabled || !searching) null else rememberInfiniteTransition(label = "telefonlar").animateFloat(0f, 1f, infiniteRepeatable(tween(3_600, easing = LinearEasing)), label = "yaklaşma")
    Canvas(modifier) {
        val t = clock?.value ?: 0.5f
        val near = (0.5f - 0.5f * cos(t * 2 * PI.toFloat()))
        val phone = Size(size.height * 0.4f, size.height * 0.8f)
        val gap = lerp(size.width * 0.24f, phone.width * 0.09f, near)
        val center = Offset(size.width / 2, size.height / 2)
        val ring = ((t - 0.46f) / 0.4f)
        if (ring in 0f..1f && clock != null) drawCircle(Color.White, size.height * lerp(0.1f, 0.62f, ring), center - Offset(0f, phone.height * 0.2f), 0.4f * (1f - ring), Stroke(2.dp.toPx()))
        phone(center + Offset(gap, -gap * 0.25f), phone)
        phone(center - Offset(gap, -gap * 0.25f), phone)
    }
}

private fun DrawScope.phone(center: Offset, size: Size) {
    val corner = CornerRadius(20.dp.toPx())
    val at = center - Offset(size.width / 2, size.height / 2)
    drawRoundRect(BrandInk, at, size, corner)
    drawRoundRect(Color.White.copy(alpha = 0.5f), at, size, corner, style = Stroke(2.dp.toPx()))
    drawRecord(center - Offset(0f, size.height * 0.16f), size.width * 0.3f, BrandInk)
}
