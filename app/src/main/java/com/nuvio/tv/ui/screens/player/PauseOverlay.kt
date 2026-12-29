package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.ui.theme.NuvioTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.focusable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onKeyEvent
import android.view.KeyEvent
import kotlinx.coroutines.launch
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.domain.model.MetaCastMember
import com.nuvio.tv.domain.model.PersonDetail
import android.text.format.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import androidx.compose.ui.res.stringResource
import com.nuvio.tv.R
import com.nuvio.tv.ui.util.contentTextDirection
import com.nuvio.tv.ui.util.localizeEpisodeTitle
import com.nuvio.tv.ui.util.toAbsoluteAlignment

@Composable
fun PauseOverlay(
    visible: Boolean,
    onClose: () -> Unit,
    title: String,
    logo: String?,
    episodeTitle: String?,
    season: Int?,
    episode: Int?,
    year: String?,
    type: String?,
    description: String?,
    cast: List<MetaCastMember>,
    modifier: Modifier = Modifier,
    showClock: Boolean = true,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    castBrowsing: Boolean = false,
    selectedCastMember: MetaCastMember? = null,
    onSelectCastMember: ((MetaCastMember?) -> Unit)? = null,
    fetchPersonDetail: (suspend (Int?, String) -> PersonDetail?)? = null,
    hdrBadge: String? = null
) {
    var localSelectedCast by remember { mutableStateOf<MetaCastMember?>(null) }
    val activeCastMember = if (onSelectCastMember != null) selectedCastMember else localSelectedCast
    val setCastMember: (MetaCastMember?) -> Unit = { member ->
        if (onSelectCastMember != null) {
            onSelectCastMember(member)
        } else {
            localSelectedCast = member
        }
    }

    PlayerOverlayScaffold(
        visible = visible,
        onDismiss = onClose,
        modifier = modifier,
        captureKeys = false,
        dismissOnBackgroundClick = true,
        overlayTint = Color.Black.copy(alpha = 0.42f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = NuvioTheme.spacing.huge,
            end = NuvioTheme.spacing.huge,
            top = 40.dp,
            bottom = 48.dp
        ),
        topEndContent = {
            if (showClock) {
                PauseOverlayClock(
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Bottom
        ) {
            if (activeCastMember != null) {
                CastDetailView(
                    member = activeCastMember,
                    fetchPersonDetail = fetchPersonDetail,
                    onBack = { setCastMember(null) }
                )
            } else {
                PauseMetadataView(
                    title = title,
                    logo = logo,
                    episodeTitle = episodeTitle,
                    season = season,
                    episode = episode,
                    year = year,
                    type = type,
                    description = description,
                    cast = cast,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    showEndsAt = showClock,
                    castBrowsing = castBrowsing,
                    onCastSelected = { setCastMember(it) },
                    hdrBadge = hdrBadge
                )
            }
        }
    }
}

@Composable
private fun PauseOverlayClock(
    positionMs: Long,
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current
    val formatter = remember(context) { DateFormat.getTimeFormat(context) }

    LaunchedEffect(Unit) {
        while (true) {
            val current = System.currentTimeMillis()
            nowMillis = current
            val delayMs = (60_000L - (current % 60_000L)).coerceAtLeast(1_000L)
            delay(delayMs)
        }
    }

    val remainingMs = if (durationMs > 0L) (durationMs - positionMs).coerceAtLeast(0L) else 0L
    val hasEndsAt = durationMs > 0L && remainingMs > 0L

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = formatter.format(Date(nowMillis)),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.Light,
                fontSize = 38.sp,
                letterSpacing = (-0.5).sp
            ),
            color = Color.White.copy(alpha = 0.96f)
        )

        if (hasEndsAt) {
            Spacer(modifier = Modifier.height(6.dp))
            val endsAtText = formatter.format(Date(nowMillis + remainingMs))
            val remainingLabel = formatRemainingCompact(remainingMs)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(
                        width = 0.5.dp,
                        color = Color.White.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(50)
                    )
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.78f))
                )
                Text(
                    text = "Ends at $endsAtText",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.2.sp
                    ),
                    color = Color.White.copy(alpha = 0.92f)
                )
                Text(
                    text = "•",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.45f)
                )
                Text(
                    text = "$remainingLabel left",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }
    }
}

@Composable
private fun PauseMetadataView(
    title: String,
    logo: String?,
    episodeTitle: String?,
    season: Int?,
    episode: Int?,
    year: String?,
    type: String?,
    description: String?,
    cast: List<MetaCastMember>,
    positionMs: Long,
    durationMs: Long,
    showEndsAt: Boolean,
    castBrowsing: Boolean,
    onCastSelected: (MetaCastMember) -> Unit,
    hdrBadge: String? = null
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Bottom
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle Apple TV-style pause bars + uppercase eyebrow
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 2.5.dp, height = 9.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color.White.copy(alpha = 0.85f))
                    )
                    Box(
                        modifier = Modifier
                            .size(width = 2.5.dp, height = 9.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(Color.White.copy(alpha = 0.85f))
                    )
                }
                Text(
                    text = stringResource(R.string.pause_you_are_watching).uppercase(Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.6.sp
                    ),
                    color = Color.White.copy(alpha = 0.62f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (!logo.isNullOrBlank()) {
                var logoFailed by remember(logo) { mutableStateOf(false) }
                if (!logoFailed) {
                    val context = LocalContext.current
                    val logoRequest = remember(context, logo) {
                        ImageRequest.Builder(context)
                            .data(logo)
                            .memoryCacheKey(logo)
                            .crossfade(true)
                            .build()
                    }
                    AsyncImage(
                        model = logoRequest,
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        modifier = Modifier
                            .height(100.dp)
                            .widthIn(max = 460.dp),
                        onError = { logoFailed = true }
                    )
                } else {
                    Text(
                        text = title,
                        modifier = Modifier.align(title.contentTextDirection().toAbsoluteAlignment()),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.5).sp
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = title,
                    modifier = Modifier.align(title.contentTextDirection().toAbsoluteAlignment()),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val isSeriesEpisode = type in listOf("series", "tv") && season != null && episode != null
            val activeHdrBadge = hdrBadge?.takeIf { it.isNotBlank() && !it.equals("SDR", ignoreCase = true) }
            if (!year.isNullOrBlank() || isSeriesEpisode || activeHdrBadge != null) {
                Row(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isSeriesEpisode) {
                        PauseMetadataPill(
                            text = stringResource(R.string.season_episode_format, season!!, episode!!)
                        )
                    }
                    if (!year.isNullOrBlank()) {
                        PauseMetadataPill(text = year)
                    }
                    if (activeHdrBadge != null) {
                        PauseMetadataPill(text = activeHdrBadge)
                    }
                }
            }

            if (!episodeTitle.isNullOrBlank()) {
                val context = LocalContext.current
                val episodeName = episodeTitle.localizeEpisodeTitle(context)
                Text(
                    text = episodeName,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Medium,
                        textDirection = episodeName.contentTextDirection()
                    ),
                    color = Color.White.copy(alpha = 0.96f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(episodeName.contentTextDirection().toAbsoluteAlignment())
                        .padding(top = 10.dp)
                )
            }

            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        lineHeight = 22.sp,
                        textDirection = description.contentTextDirection()
                    ),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = 680.dp)
                        .padding(top = 10.dp)
                )
            }

            // Slim cinematic progress bar with playhead dot + centered total duration
            if (showEndsAt && durationMs > 0L) {
                val clampedPos = positionMs.coerceIn(0L, durationMs)
                val fraction = (clampedPos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                val remainingMs = (durationMs - clampedPos).coerceAtLeast(0L)

                Spacer(modifier = Modifier.height(14.dp))
                Column(modifier = Modifier.fillMaxWidth(0.62f)) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val dotSize = 8.dp
                        val trackWidth = maxWidth
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.94f))
                            )
                        }
                        val dotOffset = ((trackWidth - dotSize) * fraction).coerceAtLeast(0.dp)
                        Box(
                            modifier = Modifier
                                .offset(x = dotOffset)
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatClockDuration(clampedPos),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = Color.White.copy(alpha = 0.82f)
                        )
                        Text(
                            text = formatClockDuration(durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.45f)
                        )
                        Text(
                            text = "-${formatClockDuration(remainingMs)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = Color.White.copy(alpha = 0.62f)
                        )
                    }
                }
            }

            if (cast.isNotEmpty()) {
                val mergedCast = remember(cast) { mergePauseCast(cast).take(8) }
                val firstChipFocusRequester = remember { FocusRequester() }

                LaunchedEffect(castBrowsing, mergedCast.size) {
                    if (castBrowsing && mergedCast.isNotEmpty()) {
                        runCatching { firstChipFocusRequester.requestFocus() }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.pause_cast_label).uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.2.sp
                        ),
                        color = Color.White.copy(alpha = if (castBrowsing) 0.85f else 0.50f)
                    )
                    Text(
                        text = if (castBrowsing) "•  OK BIO  •  ↑ BACK" else "•  ↓ BROWSE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.8.sp
                        ),
                        color = Color.White.copy(alpha = if (castBrowsing) 0.65f else 0.35f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 36.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colorStops = arrayOf(
                                        0.0f to Color.Black,
                                        0.90f to Color.Black,
                                        1.0f to Color.Transparent
                                    )
                                ),
                                blendMode = BlendMode.DstIn
                            )
                        },
                    content = {
                        itemsIndexed(mergedCast) { index, member ->
                            CastChip(
                                member = member,
                                onClick = { onCastSelected(member) },
                                modifier = if (index == 0) {
                                    Modifier.focusRequester(firstChipFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PauseMetadataPill(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.3.sp
        ),
        color = Color.White.copy(alpha = 0.90f),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(
                width = 0.5.dp,
                color = Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun CastChip(
    member: MetaCastMember,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var photoFailed by remember(member.photo) { mutableStateOf(false) }

    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.08f),
            focusedContainerColor = Color.White.copy(alpha = 0.22f)
        ),
        border = CardDefaults.border(
            border = androidx.tv.material3.Border(
                border = androidx.compose.foundation.BorderStroke(
                    width = 0.5.dp,
                    color = Color.White.copy(alpha = 0.16f)
                ),
                shape = RoundedCornerShape(50)
            ),
            focusedBorder = androidx.tv.material3.Border(
                border = androidx.compose.foundation.BorderStroke(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(50)
            )
        ),
        shape = CardDefaults.shape(shape = RoundedCornerShape(50))
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!member.photo.isNullOrBlank() && !photoFailed) {
                val avatarRequest = remember(context, member.photo) {
                    ImageRequest.Builder(context)
                        .data(member.photo)
                        .memoryCacheKey(member.photo)
                        .size(72)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = avatarRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                    onError = { photoFailed = true }
                )
            } else {
                val initial = member.name.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
            }
            Text(
                text = member.name,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatRemainingCompact(ms: Long): String {
    val totalMinutes = ((ms + 59_999L) / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        else -> "${minutes}m"
    }
}

private fun formatClockDuration(ms: Long): String {
    val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3_600L
    val minutes = (totalSeconds % 3_600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

@Composable
private fun CastDetailView(
    member: MetaCastMember,
    fetchPersonDetail: (suspend (Int?, String) -> PersonDetail?)?,
    onBack: () -> Unit
) {
    var personDetail by remember(member.tmdbId, member.name) { mutableStateOf<PersonDetail?>(null) }
    var isLoading by remember(member.tmdbId, member.name) {
        mutableStateOf(fetchPersonDetail != null && (member.tmdbId != null || member.name.isNotBlank()))
    }

    LaunchedEffect(member.tmdbId, member.name, fetchPersonDetail) {
        if (fetchPersonDetail != null && (member.tmdbId != null || member.name.isNotBlank())) {
            isLoading = true
            personDetail = fetchPersonDetail(member.tmdbId, member.name)
            isLoading = false
        } else {
            personDetail = null
            isLoading = false
        }
    }

    val photoUrl = personDetail?.profilePhoto?.takeIf { it.isNotBlank() } ?: member.photo
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    val canScroll = scrollState.maxValue > 0

    LaunchedEffect(member.tmdbId, member.name) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 24.dp)
            .focusRequester(focusRequester)
            .onKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) {
                    return@onKeyEvent false
                }
                val step = 160
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (scrollState.maxValue > 0 && scrollState.value < scrollState.maxValue) {
                            val target = (scrollState.value + step).coerceAtMost(scrollState.maxValue)
                            scope.launch {
                                scrollState.animateScrollTo(target)
                            }
                            true
                        } else {
                            true
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (scrollState.value > 0) {
                            val target = (scrollState.value - step).coerceAtLeast(0)
                            scope.launch {
                                scrollState.animateScrollTo(target)
                            }
                            true
                        } else {
                            onBack()
                            true
                        }
                    }
                    KeyEvent.KEYCODE_BACK,
                    KeyEvent.KEYCODE_ESCAPE -> {
                        onBack()
                        true
                    }
                    else -> false
                }
            }
            .focusable(),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                    .clickable(onClick = onBack)
                    .semantics { role = Role.Button }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.pause_back_to_details),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            if (canScroll) {
                Text(
                    text = "•  ↓/↑ SCROLL",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 0.8.sp
                    ),
                    color = Color.White.copy(alpha = 0.50f)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            if (!photoUrl.isNullOrBlank()) {
                val context = LocalContext.current
                val photoRequest = remember(context, photoUrl) {
                    ImageRequest.Builder(context)
                        .data(photoUrl)
                        .memoryCacheKey(photoUrl)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = photoRequest,
                    contentDescription = member.name,
                    modifier = Modifier
                        .size(width = 170.dp, height = 255.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Crop
                )
            } else {
                val initial = member.name.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()
                Box(
                    modifier = Modifier
                        .size(width = 170.dp, height = 255.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }

            Spacer(modifier = Modifier.width(28.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(300.dp)
            ) {
                Text(
                    text = personDetail?.name?.takeIf { it.isNotBlank() } ?: member.name,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (!member.character.isNullOrBlank()) {
                    Text(
                        text = stringResource(R.string.pause_as_character, member.character ?: ""),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.padding(top = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val metaItems = listOfNotNull(
                    personDetail?.knownFor?.takeIf { it.isNotBlank() },
                    personDetail?.birthday?.takeIf { it.isNotBlank() },
                    personDetail?.placeOfBirth?.takeIf { it.isNotBlank() }
                )
                if (metaItems.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        metaItems.take(3).forEach { label ->
                            PauseMetadataPill(text = label)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                when {
                    isLoading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                            Text(
                                text = "Loading biography…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.62f)
                            )
                        }
                    }
                    !personDetail?.biography.isNullOrBlank() -> {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = personDetail?.biography.orEmpty().trim(),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    lineHeight = 22.sp
                                ),
                                color = Color.White.copy(alpha = 0.84f),
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                    .drawWithContent {
                                        drawContent()
                                        if (scrollState.maxValue > 0) {
                                            val topAlpha = if (scrollState.value > 0) Color.Transparent else Color.Black
                                            val bottomAlpha = if (scrollState.value < scrollState.maxValue) Color.Transparent else Color.Black
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    colorStops = arrayOf(
                                                        0.0f to topAlpha,
                                                        0.10f to Color.Black,
                                                        0.88f to Color.Black,
                                                        1.0f to bottomAlpha
                                                    )
                                                ),
                                                blendMode = BlendMode.DstIn
                                            )
                                        }
                                    }
                                    .verticalScroll(scrollState)
                                    .padding(end = 4.dp)
                            )

                            if (canScroll) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(Color.White.copy(alpha = 0.14f))
                                ) {
                                    val totalH = maxHeight
                                    val thumbFraction = (1f / (1f + scrollState.maxValue.toFloat() / 360f))
                                        .coerceIn(0.18f, 0.85f)
                                    val thumbH = totalH * thumbFraction
                                    val scrollFraction = if (scrollState.maxValue > 0) {
                                        scrollState.value.toFloat() / scrollState.maxValue.toFloat()
                                    } else 0f
                                    val thumbOffset = (totalH - thumbH) * scrollFraction
                                    Box(
                                        modifier = Modifier
                                            .offset(y = thumbOffset)
                                            .fillMaxWidth()
                                            .height(thumbH)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White.copy(alpha = 0.72f))
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = "No biography available.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.50f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Directors, writers and actors arrive as one list, so a person credited more than once (for example
 * a director who also acts) would get one chip per credit. Keep one entry per person, in first-seen
 * order, with their roles joined.
 */
internal fun mergePauseCast(cast: List<MetaCastMember>): List<MetaCastMember> {
    val merged = LinkedHashMap<String, MetaCastMember>()
    for (member in cast) {
        val key = member.tmdbId?.let { "tmdb:$it" } ?: "name:${member.name.trim().lowercase()}"
        val existing = merged[key]
        if (existing == null) {
            merged[key] = member
            continue
        }
        val roles = listOfNotNull(existing.character, member.character)
            .flatMap { it.split(" / ") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        merged[key] = existing.copy(
            character = roles.joinToString(" / ").ifEmpty { null },
            photo = existing.photo ?: member.photo
        )
    }
    return merged.values.toList()
}
