package com.eren.muzik.ui.dj

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.story.SongStory
import androidx.compose.ui.platform.LocalUriHandler
import com.eren.muzik.dj.DjHabit
import com.eren.muzik.dj.DjPortrait
import com.eren.muzik.dj.DjWhy
import com.eren.muzik.ui.motion.Motion

internal val DjWhy.said: String
    @Composable get() = when (kind) {
        DjWhy.Kind.TONIGHT -> stringResource(R.string.dj_why_tonight, name.orEmpty())
        DjWhy.Kind.AFTER -> stringResource(R.string.dj_why_after, name.orEmpty())
        DjWhy.Kind.TOGETHER -> stringResource(R.string.dj_why_together, name.orEmpty())
        DjWhy.Kind.SOUNDS -> stringResource(R.string.dj_why_sounds, name.orEmpty())
        DjWhy.Kind.TIME -> name?.let { stringResource(R.string.dj_why_time_artist, it) } ?: stringResource(R.string.dj_why_time)
        DjWhy.Kind.PLACE -> stringResource(R.string.dj_why_place)
        DjWhy.Kind.PERIOD -> name?.let { stringResource(R.string.dj_why_period, it) } ?: stringResource(R.string.dj_why_period_decade, number, number + 9)
        DjWhy.Kind.MISSED -> stringResource(R.string.dj_why_missed, number)
        DjWhy.Kind.OFTEN -> stringResource(R.string.dj_why_often, number)
        DjWhy.Kind.FINISHED -> stringResource(R.string.dj_why_finished, number)
        DjWhy.Kind.LIKED -> stringResource(R.string.dj_why_liked)
        DjWhy.Kind.ARTIST -> stringResource(R.string.dj_why_artist, name.orEmpty())
        DjWhy.Kind.UNHEARD -> stringResource(R.string.dj_why_unheard)
        DjWhy.Kind.FOUND -> stringResource(R.string.dj_why_found, name.orEmpty())
        DjWhy.Kind.GUEST -> stringResource(R.string.dj_why_guest, name.orEmpty())
        DjWhy.Kind.ASKED -> stringResource(R.string.dj_why_asked)
    }

/** Çalan şarkının neden seçildiği: en güçlü neden hep yazar, dokununca ötekiler de açılır. */
@Composable
internal fun WhyLine(reasons: List<DjWhy>?, modifier: Modifier = Modifier) {
    if (reasons == null) return
    var open by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.22f)).clickable(reasons.size > 1, role = Role.Button) { open = !open }.padding(18.dp, 13.dp), Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.dj_why), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium)
                AnimatedContent(reasons.firstOrNull(), transitionSpec = { fadeIn(Motion.defaultEffects()) togetherWith fadeOut(Motion.fade()) }, label = "neden") { first ->
                    Text(first?.said ?: stringResource(R.string.dj_why_none), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (reasons.size > 1) Icon(painterResource(R.drawable.ic_collapse), null, Modifier.size(18.dp).rotate(if (open) 180f else 0f), Color.White.copy(alpha = 0.72f))
        }
        AnimatedVisibility(open && reasons.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { reasons.drop(1).forEach { Text(it.said, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium) } }
        }
    }
}

/** Şarkının ansiklopediden hikâyesi; dokununca madde açılır. */
@Composable
internal fun StoryLine(story: SongStory?, modifier: Modifier = Modifier) {
    val links = LocalUriHandler.current
    AnimatedVisibility(story != null, modifier) {
        val last = remember { arrayOf(story) }
        if (story != null) last[0] = story
        val shown = last[0] ?: return@AnimatedVisibility
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.22f)).clickable(onClickLabel = stringResource(R.string.wikipedia), role = Role.Button) { links.openUri(shown.url) }.padding(18.dp, 13.dp), Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.dj_story_title), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium)
            Text(shown.text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.dj_story_source), color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** DJ'in kullanıcı hakkında öğrendikleri. */
@Composable
internal fun DjPortraitSheet(load: suspend () -> DjPortrait) = Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp, 0.dp, 16.dp, 24.dp), Arrangement.spacedBy(12.dp)) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val known by produceState<DjPortrait?>(null) { value = load() }
    Column(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.dj_knows), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.dj_knows_note), color = quiet, style = MaterialTheme.typography.bodyMedium)
    }
    val portrait = known ?: return@Column LinearProgressIndicator(Modifier.fillMaxWidth().padding(6.dp, 24.dp))
    if (portrait.empty) return@Column Text(stringResource(R.string.dj_knows_empty), Modifier.padding(6.dp, 24.dp), style = MaterialTheme.typography.bodyLarge)
    portrait.score?.let { (right, all) ->
        Fact(R.drawable.ic_target, stringResource(R.string.dj_knows_score), stringResource(R.string.dj_knows_score_text, all, right)) { LinearProgressIndicator({ right.toFloat() / all }, Modifier.fillMaxWidth().padding(top = 8.dp), Color.White, Color.White.copy(alpha = 0.16f)) }
    }
    portrait.habits.forEach { (slot, habit) ->
        Fact(
            if (slot == DjPortrait.Slot.NIGHT) R.drawable.ic_moon else R.drawable.ic_repeat,
            stringResource(
                when (slot) {
                    DjPortrait.Slot.WORKDAY_MORNING -> R.string.slot_workday_morning
                    DjPortrait.Slot.WORKDAY_EVENING -> R.string.slot_workday_evening
                    DjPortrait.Slot.NIGHT -> R.string.slot_night
                    DjPortrait.Slot.WEEKEND -> R.string.slot_weekend
                },
            ), habit.said,
        )
    }
    val period = portrait.period
    listOfNotNull(
        period.artist?.let { stringResource(R.string.dj_knows_period_artist, it) }, period.decade?.let { stringResource(R.string.dj_knows_period_decade, it, it + 9) },
        if (period.energy > 0) stringResource(R.string.dj_knows_livelier) else if (period.energy < 0) stringResource(R.string.dj_knows_calmer) else null,
    ).takeIf { it.isNotEmpty() }?.let { Fact(R.drawable.ic_refresh, stringResource(R.string.dj_knows_period), it.joinToString(" ")) }
    portrait.pair?.let { (a, b) -> Fact(R.drawable.ic_heart, stringResource(R.string.dj_knows_pair), stringResource(R.string.dj_knows_pair_text, a, b)) }
    if (portrait.topics.isNotEmpty()) Fact(R.drawable.ic_lyrics, stringResource(R.string.dj_knows_topics), stringResource(R.string.dj_knows_topics_text, portrait.topics.map { stringResource(it.label) }.joinToString(", ")))
    portrait.minutes?.let { Fact(R.drawable.ic_play, stringResource(R.string.dj_knows_minutes), stringResource(R.string.dj_knows_minutes_text, it)) }
    if (portrait.tired.isNotEmpty()) Fact(R.drawable.ic_moon_filled, stringResource(R.string.dj_knows_tired), stringResource(R.string.dj_knows_tired_text, portrait.tired.joinToString(", ")))
    Text(stringResource(R.string.dj_knows_from, portrait.plays), Modifier.padding(6.dp, 4.dp), quiet, style = MaterialTheme.typography.bodySmall)
}

private val DjHabit.said: String
    @Composable get() = listOfNotNull(
        artist?.let { stringResource(R.string.habit_artist, it) }, energy?.let { stringResource(if (it > 0.35) R.string.habit_lively else if (it < -0.35) R.string.habit_calm else R.string.habit_middle) },
    ).joinToString(" ")

@Composable
private fun Fact(icon: Int, title: String, text: String, more: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.06f)).heightIn(min = 64.dp).padding(16.dp, 14.dp), Arrangement.spacedBy(14.dp),
) {
    Box(Modifier.size(40.dp).background(Color.White.copy(alpha = 0.10f), CircleShape), Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(20.dp), Color.White) }
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        more()
    }
}
