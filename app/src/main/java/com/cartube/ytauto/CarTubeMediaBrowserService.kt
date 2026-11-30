package com.cartube.ytauto

import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.media.MediaBrowserServiceCompat
import com.cartube.ytauto.queue.QueueController

/**
 * Android Auto media entry so sideloaded builds stay visible in the launcher
 * and occupy the Coolwalk **left** media pane (Waze keeps navigation on the right).
 * Does not hand off to a NavigationTemplate session.
 */
class CarTubeMediaBrowserService : MediaBrowserServiceCompat() {

    private lateinit var mediaSession: MediaSessionCompat

    override fun onCreate() {
        super.onCreate()
        mediaSession = MediaSessionCompat(this, TAG).apply {
            setCallback(SessionCallback())
            setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(PLAYBACK_ACTIONS)
                    .setState(PlaybackStateCompat.STATE_NONE, 0, 0f)
                    .build()
            )
            isActive = true
        }
        sessionToken = mediaSession.sessionToken
        QueueController.init(this)
        syncPlaybackState()
        PlaybackController.addPlaybackListener(playbackSyncListener)
        QueueController.addListener(queueListener)
    }

    private val playbackSyncListener: () -> Unit = { syncPlaybackState() }
    private val queueListener = { notifyChildrenChanged(ROOT_ID) }

    override fun onDestroy() {
        QueueController.removeListener(queueListener)
        PlaybackController.removePlaybackListener(playbackSyncListener)
        mediaSession.release()
        super.onDestroy()
    }

    override fun onGetRoot(
        clientPackageName: String,
        clientUid: Int,
        rootHints: Bundle?
    ): BrowserRoot? {
        CarTubeLog.i("[media] browse root client=$clientPackageName")
        return BrowserRoot(ROOT_ID, null)
    }

    override fun onLoadChildren(
        parentId: String,
        result: Result<MutableList<MediaBrowserCompat.MediaItem>>
    ) {
        if (parentId != ROOT_ID) {
            result.sendResult(mutableListOf())
            return
        }
        val items = mutableListOf<MediaBrowserCompat.MediaItem>()
        val queue = QueueController.allItems()
        if (queue.isEmpty()) {
            // Sideloaded AA builds often require a non-empty media root to list the app.
            val description = MediaDescriptionCompat.Builder()
                .setMediaId(ROOT_ID)
                .setTitle(getString(R.string.app_name))
                .setSubtitle(getString(R.string.aa_media_root_hint))
                .build()
            items.add(
                MediaBrowserCompat.MediaItem(
                    description,
                    MediaBrowserCompat.MediaItem.FLAG_BROWSABLE
                )
            )
        } else {
            queue.forEachIndexed { index, item ->
                val description = MediaDescriptionCompat.Builder()
                    .setMediaId("queue:$index")
                    .setTitle(item.title)
                    .setSubtitle(item.channel)
                    .setIconUri(YouTubeArtwork.thumbnailUri(item.videoId))
                    .build()
                items.add(
                    MediaBrowserCompat.MediaItem(
                        description,
                        MediaBrowserCompat.MediaItem.FLAG_PLAYABLE
                    )
                )
            }
        }
        result.sendResult(items)
    }

    private fun syncPlaybackState() {
        val player = PlaybackController.player
        val state = when {
            player == null -> PlaybackStateCompat.STATE_NONE
            player.isPlaying -> PlaybackStateCompat.STATE_PLAYING
            player.playbackState == androidx.media3.common.Player.STATE_BUFFERING ->
                PlaybackStateCompat.STATE_BUFFERING
            else -> PlaybackStateCompat.STATE_PAUSED
        }
        mediaSession.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(PLAYBACK_ACTIONS)
                .setState(state, player?.currentPosition ?: 0L, 1f)
                .build()
        )
        val title = PlaybackController.title
        val videoId = PlaybackController.videoId
        val builder = android.support.v4.media.MediaMetadataCompat.Builder()
        if (title.isNotBlank()) {
            builder.putString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_TITLE, title)
        }
        if (videoId.isNotBlank()) {
            val art = YouTubeArtwork.thumbnailUri(videoId).toString()
            builder.putString(
                android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ALBUM_ART_URI,
                art
            )
            builder.putString(
                android.support.v4.media.MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON_URI,
                art
            )
        }
        if (title.isNotBlank() || videoId.isNotBlank()) {
            mediaSession.setMetadata(builder.build())
        }
    }

    private inner class SessionCallback : MediaSessionCompat.Callback() {
        override fun onPlay() {
            CarUiLauncher.launchCarVideoUi(applicationContext, "media-session-play")
            PlaybackController.player?.play()
            if (PlaybackController.player == null) {
                CarTubePlaybackService.requestPlayCurrent(this@CarTubeMediaBrowserService)
            }
            syncPlaybackState()
        }

        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
            CarUiLauncher.launchCarVideoUi(applicationContext, "media-play-id-$mediaId")
            if (mediaId != null && mediaId.startsWith("queue:")) {
                val index = mediaId.removePrefix("queue:").toIntOrNull()
                if (index != null) {
                    QueuePlayback.jumpTo(this@CarTubeMediaBrowserService, index)
                    syncPlaybackState()
                    return
                }
            }
            onPlay()
        }

        override fun onPause() {
            PlaybackController.player?.pause()
            syncPlaybackState()
        }

        override fun onSeekTo(pos: Long) {
            PlaybackController.player?.seekTo(pos)
            syncPlaybackState()
        }

        override fun onSkipToNext() {
            if (!QueueController.hasNext()) return
            CarTubePlaybackService.requestSkipNext(this@CarTubeMediaBrowserService)
            syncPlaybackState()
        }

        override fun onSkipToPrevious() {
            if (!QueueController.hasPrevious()) return
            CarTubePlaybackService.requestSkipPrevious(this@CarTubeMediaBrowserService)
            syncPlaybackState()
        }
    }

    companion object {
        private const val TAG = "CarTubeMedia"
        const val ROOT_ID = "cartube_root"
        const val GEARHEAD_PACKAGE = "com.google.android.projection.gearhead"
        private const val PLAYBACK_ACTIONS =
            PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_SEEK_TO or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID
    }
}
