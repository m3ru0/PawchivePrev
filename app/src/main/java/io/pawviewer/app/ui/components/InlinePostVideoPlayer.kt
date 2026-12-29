package io.pawviewer.app.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import io.pawviewer.app.data.model.PostVideoCandidate
import io.pawviewer.app.data.model.VideoSourceKind
import io.pawviewer.app.data.network.MediaFireResolver
import io.pawviewer.app.data.network.PawchiveClient
import io.pawviewer.app.ui.theme.PawColors
import okhttp3.OkHttpClient

@OptIn(UnstableApi::class)
@Composable
fun InlinePostVideoPlayer(
    candidate: PostVideoCandidate,
    autoPlay: Boolean,
    okHttpClient: OkHttpClient,
    hasMultipleReady: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenFullscreen: (url: String, title: String, resolveExternal: Boolean) -> Unit,
    onPlaybackError: (candidateId: String, errorMessage: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val streamUrl = candidate.resolvedUrl ?: return
    val context = LocalContext.current
    val latestOnError by rememberUpdatedState(onPlaybackError)
    val isExternal = candidate.kind == VideoSourceKind.EXTERNAL_LINK

    val nativeClient = remember(okHttpClient) {
        okHttpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
    val externalClient = remember {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val exoPlayer = remember(candidate.id, streamUrl, candidate.headers, isExternal) {
        val activeClient = if (isExternal) externalClient else nativeClient
        val userAgent = candidate.headers["User-Agent"]
            ?: if (isExternal) MediaFireResolver.DESKTOP_USER_AGENT
            else PawchiveClient.MOBILE_USER_AGENT
        val extraHeaders = candidate.headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }

        val dataSourceFactory = OkHttpDataSource.Factory(activeClient)
            .setUserAgent(userAgent)
            .apply {
                if (extraHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(extraHeaders)
                }
            }

        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(streamUrl))
                playWhenReady = autoPlay
                prepare()
            }
    }

    DisposableEffect(exoPlayer, candidate.id) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                latestOnError(candidate.id, "Error de reproducción (${error.errorCodeName})")
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = PawColors.card,
        shape = RoundedCornerShape(18.dp),
        border = if (PawColors.isDark) BorderStroke(1.dp, PawColors.stroke) else null,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    color = PawColors.accent,
                    shape = RoundedCornerShape(50),
                ) {
                    Text(
                        text = candidate.hostType.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = PawColors.onAccent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        maxLines = 1,
                    )
                }
                Text(
                    text = candidate.label,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PawColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (hasMultipleReady) {
                    IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "Video anterior",
                            tint = PawColors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = "Siguiente video",
                            tint = PawColors.textPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(
                    onClick = { onOpenFullscreen(candidate.originalUrl, candidate.label, isExternal) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Filled.Fullscreen,
                        contentDescription = "Pantalla completa",
                        tint = PawColors.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(PawColors.playerBg),
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            keepScreenOn = true
                            useController = true
                            player = exoPlayer
                        }
                    },
                    update = { it.player = exoPlayer },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
