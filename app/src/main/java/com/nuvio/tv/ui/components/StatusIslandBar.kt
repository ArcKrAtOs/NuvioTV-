package com.nuvio.tv.ui.components

import android.os.SystemClock
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.core.island.StatusIsland
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.theme.NuvioTheme
import java.util.Date
import kotlinx.coroutines.delay

private val IslandPillShape = RoundedCornerShape(50)
private val IslandHeight = 38.dp
private val IslandBackground = Color(0xFF1F232C).copy(alpha = 0.88f)

/**
 * Top-right Home floating pill showing the live clock and, when the user exits
 * an unfinished movie or episode, a compact quick-resume segment to jump straight back in.
 */
@Composable
fun StatusIslandBar(
    continueWatchingItems: List<ContinueWatchingItem>,
    onResume: (ContinueWatchingItem) -> Unit,
    modifier: Modifier = Modifier,
    showClock: Boolean = true,
    showResume: Boolean = true
) {
    val resume by StatusIsland.resume.collectAsState()
    val context = LocalContext.current
    val formatter = remember(context) { DateFormat.getTimeFormat(context) }
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(showClock) {
        if (!showClock) return@LaunchedEffect
        while (true) {
            val current = System.currentTimeMillis()
            nowMillis = current
            val delayMs = (60_000L - (current % 60_000L)).coerceAtLeast(1_000L)
            delay(delayMs)
        }
    }

    LaunchedEffect(resume) {
        val card = resume ?: return@LaunchedEffect
        val remainingTtl = (card.setAtMs + StatusIsland.RESUME_CARD_TTL_MS - SystemClock.elapsedRealtime())
            .coerceAtLeast(0L)
        delay(remainingTtl)
        StatusIsland.clearResumeIf(card.contentId)
    }

    val resumeItem = remember(resume, continueWatchingItems) {
        resume?.let { card ->
            continueWatchingItems.firstOrNull { it.islandContentId() == card.contentId }
        }
    }

    val currentCard = resume
    val hasResume = showResume && currentCard != null && resumeItem != null
    if (!showClock && !hasResume) return

    var resumeFocused by remember { mutableStateOf(false) }
    val islandFocused = resumeFocused && hasResume
    val accent = NuvioTheme.colors.Secondary

    Row(
        modifier = modifier
            .padding(top = 18.dp, end = 32.dp)
            .height(IslandHeight)
            .clip(IslandPillShape)
            .background(IslandBackground, IslandPillShape)
            .border(
                width = if (islandFocused) 1.5.dp else 1.dp,
                color = if (islandFocused) accent else Color.White.copy(alpha = 0.10f),
                shape = IslandPillShape
            )
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showClock) {
            Text(
                text = formatter.format(Date(nowMillis)),
                color = Color.White.copy(alpha = 0.94f),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 10.dp)
            )
        }

        if (hasResume) {
            if (showClock) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .width(1.dp)
                        .height(14.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                )
            }
            QuickResumeSegment(
                card = currentCard,
                item = resumeItem,
                onFocusChange = { resumeFocused = it },
                onClick = {
                    StatusIsland.clearResume()
                    onResume(resumeItem)
                }
            )
        }
    }
}

@Composable
private fun QuickResumeSegment(
    card: StatusIsland.ResumeCard,
    item: ContinueWatchingItem,
    onFocusChange: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val accent = NuvioTheme.colors.Secondary

    val posterUrl = when (item) {
        is ContinueWatchingItem.InProgress -> item.progress.poster?.takeIf { it.isNotBlank() } ?: card.poster
        is ContinueWatchingItem.NextUp -> item.info.poster?.takeIf { it.isNotBlank() } ?: card.poster
    }
    val remainingLabel = card.remainingMs?.let { ms ->
        val totalMin = ((ms + 59_999L) / 60_000L).coerceAtLeast(1L)
        if (totalMin >= 60L) {
            val h = totalMin / 60L
            val m = totalMin % 60L
            if (m > 0L) "${h}h ${m}m left" else "${h}h left"
        } else {
            "${totalMin} min left"
        }
    }
    val metaText = listOfNotNull(card.episodeLabel, remainingLabel)
        .joinToString(" • ")
        .ifBlank { "Resume" }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .height(IslandHeight - 8.dp)
            .onFocusChanged { onFocusChange(it.isFocused) }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionDown, Key.DirectionLeft -> {
                        focusManager.moveFocus(FocusDirection.Down)
                        true
                    }
                    Key.DirectionUp, Key.DirectionRight -> true
                    else -> false
                }
            },
        shape = ClickableSurfaceDefaults.shape(IslandPillShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent,
            pressedContainerColor = accent.copy(alpha = 0.18f),
            contentColor = Color.White,
            focusedContentColor = Color.White,
            pressedContentColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border.None),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .height(22.dp)
                        .width(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.width(8.dp))
            }
            Column(
                modifier = Modifier.width(IntrinsicSize.Max),
                verticalArrangement = Arrangement.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = card.title,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 220.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = metaText,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
                if (card.progressFraction > 0f) {
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(IslandPillShape)
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(card.progressFraction.coerceIn(0.02f, 1f))
                                .background(accent, IslandPillShape)
                        )
                    }
                }
            }
        }
    }
}

private fun ContinueWatchingItem.islandContentId(): String = when (this) {
    is ContinueWatchingItem.InProgress -> progress.contentId
    is ContinueWatchingItem.NextUp -> info.contentId
}
