package com.nuvio.tv.ui.screens.player

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.nuvio.tv.core.player.streamFallbackMessages
import com.nuvio.tv.core.usenet.UsenetLiveStats
import com.nuvio.tv.core.usenet.UsenetProviderLive
import com.nuvio.tv.core.usenet.UsenetSidecar
import com.nuvio.tv.core.usenet.UsenetSourceStats
import java.net.URI
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class UsenetServerMeta(
    val name: String,
    val priority: Int?,
    val maxConnections: Int?
)

private data class UsenetMonitorProviderRow(
    val serverIndex: Int,
    val name: String,
    val priority: Int?,
    val maxConnections: Int?,
    val isActiveNow: Boolean,
    val speedMBs: Double,
    val bytes: Long,
    val shareFraction: Float,
    val articles: Long,
    val missing: Long,
    val errors: Long,
    val ttfbMs: Double?,
    val completionPercent: Double?
)

private data class UsenetLiveMonitorSnapshot(
    val indexerName: String?,
    val totalSpeedMBs: Double,
    val avgSpeedMBs: Double,
    val totalBytes: Long,
    val totalArticles: Long,
    val totalMissing: Long,
    val filledArticles: Long,
    val totalErrors: Long,
    val overallCompletion: Double?,
    val memoryRssMiB: Long?,
    val memoryTargetMiB: Int?,
    val memoryProfile: String?,
    val failureReason: String?,
    val activeProviderCount: Int,
    val rows: List<UsenetMonitorProviderRow>
)

internal enum class UsenetMonitorMode {
    OFF,
    FULL,
    MINI;

    fun next(): UsenetMonitorMode = when (this) {
        OFF -> FULL
        FULL -> MINI
        MINI -> OFF
    }
}

@Composable
internal fun UsenetLiveMonitorOverlay(
    visible: Boolean,
    streamUrl: String?,
    indexerName: String?,
    modifier: Modifier = Modifier,
    mode: UsenetMonitorMode = UsenetMonitorMode.FULL
) {
    val context = LocalContext.current
    val sampler = remember { UsenetLiveMonitorSampler(context) }
    var snapshot by remember { mutableStateOf<UsenetLiveMonitorSnapshot?>(null) }

    LaunchedEffect(visible, streamUrl, indexerName) {
        if (!visible) return@LaunchedEffect
        while (true) {
            snapshot = withContext(Dispatchers.IO) {
                sampler.sample(streamUrl, indexerName)
            }
            delay(1_000L)
        }
    }

    AnimatedVisibility(
        visible = visible && mode != UsenetMonitorMode.OFF && snapshot != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        snapshot?.let { data ->
            if (mode == UsenetMonitorMode.MINI) {
                UsenetLiveMonitorMiniPill(data)
            } else {
                UsenetLiveMonitorCard(data)
            }
        }
    }
}

@Composable
private fun UsenetLiveMonitorMiniPill(data: UsenetLiveMonitorSnapshot) {
    val isDownloading = data.totalSpeedMBs >= 0.05 || data.activeProviderCount > 0
    val statusDotColor = when {
        data.failureReason != null -> Color(0xFFF44336)
        data.totalMissing > data.filledArticles -> Color(0xFFFFB300)
        isDownloading -> Color(0xFF4CAF50)
        else -> Color(0xFF9E9E9E)
    }
    val speedLabel = if (data.totalSpeedMBs >= 0.05) {
        String.format(Locale.US, "↓ %.1f MB/s (%.0f Mbps)", data.totalSpeedMBs, data.totalSpeedMBs * 8.0)
    } else {
        "IDLE"
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xDE0C1017))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(statusDotColor)
        )
        Text(
            text = speedLabel,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (data.totalSpeedMBs >= 0.05) Color(0xFF4CAF50) else Color(0xFFCFD8E3)
        )
        if (data.rows.isNotEmpty()) {
            Text(
                text = "${data.activeProviderCount}/${data.rows.size}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Color(0xFF9AA4B2)
            )
        }
        data.overallCompletion?.let { pct ->
            val artColor = when {
                data.failureReason != null -> Color(0xFFF44336)
                data.totalMissing > data.filledArticles -> Color(0xFFFFB300)
                else -> Color(0xFFCFD8E3)
            }
            Text(
                text = if (data.totalMissing > 0L) {
                    String.format(Locale.US, "Art %.1f%% (%dm)", pct, data.totalMissing)
                } else {
                    String.format(Locale.US, "Art %.1f%%", pct)
                },
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = if (data.totalMissing > 0L) FontWeight.SemiBold else FontWeight.Normal,
                color = artColor
            )
        }
    }
}

@Composable
private fun UsenetLiveMonitorCard(data: UsenetLiveMonitorSnapshot) {
    val isDownloading = data.totalSpeedMBs >= 0.05 || data.activeProviderCount > 0
    val statusDotColor = when {
        data.failureReason != null -> Color(0xFFF44336)
        isDownloading -> Color(0xFF4CAF50)
        else -> Color(0xFF9E9E9E)
    }

    Column(
        modifier = Modifier
            .widthIn(min = 500.dp, max = 600.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xD60C1017))
            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Header: NZBGet / SABnzbd style status + live speed
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Text(
                    text = buildString {
                        append("USENET LIVE")
                        data.indexerName?.trim()?.takeIf { it.isNotEmpty() && !it.equals("Usenet", ignoreCase = true) }?.let {
                            append(" · ")
                            append(it)
                        }
                    },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF5F7FA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            val speedLabel = if (data.totalSpeedMBs >= 0.05) {
                val mbps = data.totalSpeedMBs * 8.0
                String.format(Locale.US, "↓ %.1f MB/s (%.0f Mbps)", data.totalSpeedMBs, mbps)
            } else {
                "IDLE · 0.0 MB/s"
            }
            Text(
                text = speedLabel,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (data.totalSpeedMBs >= 0.05) Color(0xFF4CAF50) else Color(0xFF9AA4B2)
            )
        }

        // Summary metrics bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (data.rows.isNotEmpty()) {
                val activeColor = if (data.activeProviderCount > 0) Color(0xFF66BB6A) else Color(0xFF9AA4B2)
                Text(
                    text = "${data.activeProviderCount}/${data.rows.size} active",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = activeColor
                )
            }
            Text(
                text = "Total ${formatBytes(data.totalBytes)}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Color(0xFFCFD8E3)
            )
            Text(
                text = String.format(Locale.US, "Avg %.1f MB/s", data.avgSpeedMBs),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Color(0xFF9AA4B2)
            )
            data.overallCompletion?.let { pct ->
                val artColor = when {
                    data.failureReason != null -> Color(0xFFF44336)
                    data.totalMissing > data.filledArticles -> Color(0xFFFFB300)
                    else -> Color(0xFFCFD8E3)
                }
                val artText = when {
                    data.filledArticles > 0L -> String.format(
                        Locale.US,
                        "Art %.1f%% (%dm/%df)",
                        pct,
                        data.totalMissing,
                        data.filledArticles
                    )
                    data.totalMissing > 0L -> String.format(
                        Locale.US,
                        "Art %.1f%% (%dm)",
                        pct,
                        data.totalMissing
                    )
                    else -> String.format(Locale.US, "Art %.1f%%", pct)
                }
                Text(
                    text = artText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = if (data.totalMissing > data.filledArticles) FontWeight.SemiBold else FontWeight.Normal,
                    color = artColor
                )
            }
            if (data.memoryRssMiB != null && data.memoryTargetMiB != null) {
                Text(
                    text = "RAM ${data.memoryRssMiB}/${data.memoryTargetMiB}MB",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = Color(0xFF8C97A8)
                )
            }
        }

        // Divider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x26FFFFFF))
        )

        // Column headers
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PROVIDER",
                modifier = Modifier.weight(1.4f),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF7D8796)
            )
            Text(
                text = "SPEED",
                modifier = Modifier.width(66.dp),
                textAlign = TextAlign.End,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF7D8796)
            )
            Text(
                text = "DATA / SHARE",
                modifier = Modifier.width(126.dp),
                textAlign = TextAlign.End,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF7D8796)
            )
            Text(
                text = "ART",
                modifier = Modifier.width(42.dp),
                textAlign = TextAlign.End,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF7D8796)
            )
            Text(
                text = "TTFB",
                modifier = Modifier.width(42.dp),
                textAlign = TextAlign.End,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF7D8796)
            )
            Text(
                text = "OK",
                modifier = Modifier.width(38.dp),
                textAlign = TextAlign.End,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF7D8796)
            )
        }

        // Provider rows
        if (data.rows.isEmpty()) {
            Text(
                text = "Waiting for NNTP provider activity...",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = Color(0xFF9AA4B2)
            )
        } else {
            data.rows.forEach { row ->
                UsenetProviderMonitorRowItem(row)
            }
        }

        // Error / failure footer
        if (data.totalErrors > 0L || data.failureReason != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color(0x26FFFFFF))
            )
            val errColor = if (data.failureReason != null) Color(0xFFF44336) else Color(0xFFFFB300)
            val failingProviders = data.rows
                .filter { it.errors > 0L }
                .sortedByDescending { it.errors }
            val failingSummary = failingProviders
                .joinToString(", ") { "${it.name} (${it.errors})" }
                .ifEmpty { null }
            val errText = buildList {
                if (data.totalErrors > 0L) add("NNTP errors: ${data.totalErrors}")
                failingSummary?.let { add(it) }
                data.failureReason?.let { add(it) }
            }.joinToString(" · ")
            Text(
                text = errText,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = errColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UsenetProviderMonitorRowItem(row: UsenetMonitorProviderRow) {
    val hasTraffic = row.bytes > 0L || row.articles > 0L
    val dotColor = when {
        row.errors > 0L && !row.isActiveNow -> Color(0xFFF44336)
        row.isActiveNow -> Color(0xFF4CAF50)
        hasTraffic -> Color(0xFF38BDF8)
        else -> Color(0xFF556070)
    }
    val nameColor = when {
        row.isActiveNow -> Color(0xFF66BB6A)
        hasTraffic -> Color(0xFFF0F4F8)
        else -> Color(0xFF7F8A9B)
    }
    val speedColor = when {
        row.speedMBs >= 0.05 -> Color(0xFF4CAF50)
        row.isActiveNow -> Color(0xFF81C784)
        else -> Color(0xFF6B7686)
    }
    val barColor = if (row.isActiveNow) Color(0xFF4CAF50) else Color(0xFF38BDF8)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(if (row.isActiveNow) Color(0x1A4CAF50) else Color.Transparent)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Provider name + status dot + priority/connections tag
        Row(
            modifier = Modifier.weight(1.4f),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = buildString {
                    append(row.name)
                    val meta = buildList {
                        row.priority?.let { add("P$it") }
                        row.maxConnections?.let { add("${it}c") }
                    }.joinToString("·")
                    if (meta.isNotEmpty()) {
                        append(" [")
                        append(meta)
                        append("]")
                    }
                },
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = if (row.isActiveNow) FontWeight.Bold else FontWeight.Normal,
                color = nameColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Instantaneous speed
        Text(
            text = String.format(Locale.US, "%.1f MB/s", row.speedMBs),
            modifier = Modifier.width(66.dp),
            textAlign = TextAlign.End,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = if (row.speedMBs >= 0.05) FontWeight.Bold else FontWeight.Normal,
            color = speedColor
        )

        // Downloaded bytes + % share + visual bar
        Row(
            modifier = Modifier.width(126.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val roundedPct = (row.shareFraction * 100f).roundToInt()
            val shareText = if (row.bytes > 0L && roundedPct == 0) "<1%" else "${roundedPct}%"
            Text(
                text = "${formatBytesCompact(row.bytes)} $shareText",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = if (hasTraffic) Color(0xFFE2E8F0) else Color(0xFF6B7686),
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .width(34.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0x2BFFFFFF))
            ) {
                val fill = row.shareFraction.coerceIn(0f, 1f)
                if (fill > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fill)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(2.dp))
                            .background(barColor)
                    )
                }
            }
        }

        // Articles (plus error/missing tint)
        val artColor = when {
            row.errors > 0L -> Color(0xFFF44336)
            row.missing > 0L -> Color(0xFFFFB300)
            hasTraffic -> Color(0xFFCFD8E3)
            else -> Color(0xFF6B7686)
        }
        Text(
            text = formatCount(row.articles),
            modifier = Modifier.width(42.dp),
            textAlign = TextAlign.End,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = artColor
        )

        // TTFB ms
        val ttfbText = row.ttfbMs?.let { String.format(Locale.US, "%.0fms", it) } ?: "-"
        val ttfbColor = when {
            row.ttfbMs == null -> Color(0xFF6B7686)
            row.ttfbMs >= 300.0 -> Color(0xFFFFB300)
            else -> Color(0xFFCFD8E3)
        }
        Text(
            text = ttfbText,
            modifier = Modifier.width(42.dp),
            textAlign = TextAlign.End,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = ttfbColor
        )

        // Completion %
        val okText = row.completionPercent?.let {
            if (row.missing == 0L) "100%" else String.format(Locale.US, "%.0f%%", it)
        } ?: "-"
        val okColor = when {
            row.completionPercent == null -> Color(0xFF6B7686)
            row.errors > 0L -> Color(0xFFF44336)
            row.missing > 0L -> Color(0xFFFFB300)
            else -> Color(0xFF81C784)
        }
        Text(
            text = okText,
            modifier = Modifier.width(38.dp),
            textAlign = TextAlign.End,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = if (row.missing > 0L || row.errors > 0L) FontWeight.Bold else FontWeight.Normal,
            color = okColor
        )
    }
}

private class UsenetLiveMonitorSampler(context: Context) {
    private val appContext = context.applicationContext
    private val failureReasons by lazy { streamFallbackMessages(appContext).reasons }

    private var trackedUrl: String? = null
    private var sessionStartMs: Long = 0L
    private var lastSampleAtMs: Long = 0L
    private val lastProviderBytes = mutableMapOf<Int, Long>()
    private val lastProviderActiveAtMs = mutableMapOf<Int, Long>()

    fun sample(streamUrl: String?, indexerName: String?): UsenetLiveMonitorSnapshot? {
        val url = streamUrl?.takeIf { UsenetSidecar.isSessionUrl(it) } ?: return null
        val now = System.currentTimeMillis()
        if (url != trackedUrl) {
            trackedUrl = url
            sessionStartMs = now
            lastSampleAtMs = 0L
            lastProviderBytes.clear()
            lastProviderActiveAtMs.clear()
        }

        val sidecar = UsenetSidecar.peek() ?: return null
        val live = sidecar.liveStats(url) ?: return null
        val memory = sidecar.engineMemory()

        val elapsedMs = if (lastSampleAtMs > 0L) (now - lastSampleAtMs).coerceAtLeast(1L) else 0L
        lastSampleAtMs = now

        val statsByServer = live.providers.associateBy { it.server }
        val serverCount = maxOf(live.servers.size, (live.providers.maxOfOrNull { it.server } ?: -1) + 1)
        val totalBytes = live.bytes.coerceAtLeast(0L)

        var totalDeltaBytes = 0L
        var activeCount = 0
        val rows = buildList {
            for (index in 0 until serverCount) {
                val serverUrl = live.servers.getOrNull(index)
                val stats: UsenetProviderLive? = statsByServer[index]
                if (serverUrl == null && stats == null) continue

                val bytes = stats?.bytes ?: 0L
                val prevBytes = lastProviderBytes.put(index, bytes)
                val delta = if (prevBytes != null && bytes >= prevBytes) bytes - prevBytes else 0L
                totalDeltaBytes += delta
                if (delta > 0L) lastProviderActiveAtMs[index] = now

                val activeNow = lastProviderActiveAtMs[index]?.let { now - it <= ACTIVE_HOLD_MS } == true
                if (activeNow) activeCount++

                val speedMBs = if (delta > 0L && elapsedMs > 0L) {
                    delta.toDouble() * 1000.0 / elapsedMs / BYTES_PER_MB
                } else {
                    0.0
                }

                val meta = parseServerMeta(serverUrl, index)
                val share = if (totalBytes > 0L) bytes.toFloat() / totalBytes.toFloat() else 0f

                add(
                    UsenetMonitorProviderRow(
                        serverIndex = index,
                        name = meta.name,
                        priority = meta.priority,
                        maxConnections = meta.maxConnections,
                        isActiveNow = activeNow,
                        speedMBs = speedMBs,
                        bytes = bytes,
                        shareFraction = share,
                        articles = stats?.articles ?: 0L,
                        missing = stats?.missing ?: 0L,
                        errors = stats?.errors ?: 0L,
                        ttfbMs = stats?.ttfbMs,
                        completionPercent = stats?.completion
                    )
                )
            }
        }.sortedWith(compareBy<UsenetMonitorProviderRow>({ it.priority ?: Int.MAX_VALUE }, { it.serverIndex }))

        val totalSpeedMBs = if (totalDeltaBytes > 0L && elapsedMs > 0L) {
            totalDeltaBytes.toDouble() * 1000.0 / elapsedMs / BYTES_PER_MB
        } else {
            0.0
        }
        val sessionElapsedSec = ((now - sessionStartMs).coerceAtLeast(1_000L)) / 1000.0
        val avgSpeedMBs = totalBytes.toDouble() / sessionElapsedSec / BYTES_PER_MB

        return UsenetLiveMonitorSnapshot(
            indexerName = indexerName,
            totalSpeedMBs = totalSpeedMBs,
            avgSpeedMBs = avgSpeedMBs,
            totalBytes = totalBytes,
            totalArticles = live.articles,
            totalMissing = live.missing,
            filledArticles = live.filledArticles,
            totalErrors = live.errors,
            overallCompletion = live.completion,
            memoryRssMiB = memory?.rssMiB,
            memoryTargetMiB = memory?.targetMiB,
            memoryProfile = memory?.profile,
            failureReason = live.failure?.let { failureReasons[it] ?: it },
            activeProviderCount = activeCount,
            rows = rows
        )
    }

    private fun parseServerMeta(serverUrl: String?, index: Int): UsenetServerMeta {
        if (serverUrl.isNullOrBlank()) {
            return UsenetServerMeta(name = "Server #${index + 1}", priority = null, maxConnections = null)
        }
        val friendlyName = UsenetSourceStats.get(appContext).providerName(serverUrl)
            ?: runCatching { URI(serverUrl).host }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: "Server #${index + 1}"
        val uri = runCatching { URI(serverUrl) }.getOrNull()
        val connections = uri?.path?.trim('/')?.toIntOrNull()?.takeIf { it > 0 }
        val priority = uri?.query
            ?.split('&')
            ?.firstOrNull { it.startsWith("priority=") }
            ?.substringAfter('=')
            ?.toIntOrNull()
        return UsenetServerMeta(
            name = friendlyName,
            priority = priority,
            maxConnections = connections
        )
    }

    private companion object {
        const val BYTES_PER_MB = 1024.0 * 1024.0
        const val ACTIVE_HOLD_MS = 2_500L
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.US, "%.2f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.0f KB", bytes / 1_024.0)
    else -> "$bytes B"
}

private fun formatBytesCompact(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1fG", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.US, "%.0fM", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.US, "%.0fK", bytes / 1_024.0)
    else -> "0M"
}

private fun formatCount(count: Long): String = when {
    count >= 10_000L -> String.format(Locale.US, "%.1fk", count / 1_000.0)
    else -> count.toString()
}
