package com.github.damontecres.wholphin.ui.playback.overlay

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.github.damontecres.wholphin.R
import com.github.damontecres.wholphin.ui.PreviewTvSpec
import com.github.damontecres.wholphin.ui.components.Button
import com.github.damontecres.wholphin.ui.theme.NetflixxShapes
import com.github.damontecres.wholphin.ui.theme.WholphinTheme
import com.github.damontecres.wholphin.ui.tryRequestFocus
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

const val CREDITS_COUNTDOWN_SECONDS = 10

/**
 * Shown over the credits: a red "Next episode" button that fills up over [countdownSeconds] and then
 * starts the next episode, and Cancel to keep watching. Playback carries on underneath.
 *
 * With [autoPlay] off (pass-out protection), the button waits for a press instead of counting down.
 */
@Composable
fun CreditsNextEpisode(
    title: String?,
    autoPlay: Boolean,
    onPlayNext: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    countdownSeconds: Int = CREDITS_COUNTDOWN_SECONDS,
) {
    var timeLeft by remember { mutableIntStateOf(countdownSeconds) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.tryRequestFocus() }
    if (autoPlay) {
        LaunchedEffect(Unit) {
            while (timeLeft > 0) {
                delay(1.seconds)
                timeLeft--
            }
            onPlayNext()
        }
    }
    // Fills left to right as the countdown runs
    val progress by animateFloatAsState(
        targetValue = if (autoPlay) 1f - timeLeft / countdownSeconds.toFloat() else 0f,
        animationSpec = tween(durationMillis = 1000, easing = LinearEasing),
        label = "CreditsNextEpisode_progress",
    )

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .widthIn(max = 360.dp)
                        .background(Color.Black.copy(alpha = .5f), NetflixxShapes.control)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { onCancel() },
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                contentHeight = 44.dp,
            ) {
                Text(stringResource(R.string.cancel), style = MaterialTheme.typography.titleSmall)
            }
            val red = MaterialTheme.colorScheme.primary
            Button(
                onClick = { onPlayNext() },
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor = red.copy(alpha = .75f),
                        contentColor = Color.White,
                        focusedContainerColor = red,
                        focusedContentColor = Color.White,
                        pressedContainerColor = red,
                        pressedContentColor = Color.White,
                    ),
                contentPadding = PaddingValues(),
                contentHeight = 44.dp,
                modifier = Modifier.focusRequester(focusRequester),
            ) {
                Box(contentAlignment = Alignment.CenterStart) {
                    // The countdown fill, a lighter band over the red
                    Box(
                        Modifier
                            .matchParentSize()
                            .clip(NetflixxShapes.control),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progress)
                                .background(Color.White.copy(alpha = .22f)),
                        )
                    }
                    Text(
                        text =
                            if (autoPlay && timeLeft > 0) {
                                stringResource(R.string.next_episode_countdown, timeLeft)
                            } else {
                                stringResource(R.string.next_episode)
                            },
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@PreviewTvSpec
@Composable
private fun CreditsNextEpisodePreview() {
    WholphinTheme {
        CreditsNextEpisode(
            title = "S1:E2 - The Second One",
            autoPlay = false,
            onPlayNext = {},
            onCancel = {},
            modifier = Modifier.padding(32.dp),
        )
    }
}
