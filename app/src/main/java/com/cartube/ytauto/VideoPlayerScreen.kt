package com.cartube.ytauto

import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.annotations.RequiresCarApi
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.cartube.ytauto.queue.QueueController

/**
 * POI [MapWithContentTemplate] + [SurfaceCallback] so video can draw on the host Surface
 * at any Coolwalk size (left card or full screen) without claiming the navigation slot.
 */
class VideoPlayerScreen(carContext: CarContext) : SafeCarScreen(carContext), SurfaceCallback {

  private val mainHandler = Handler(Looper.getMainLooper())
  private var surfaceAttached = false
  private var attachedSurface: android.view.Surface? = null
  private var lastWidth = -1
  private var lastHeight = -1
  private var lastDpi = -1
  private var lastContainer: SurfaceContainer? = null
  private var lastVisibleArea: Rect? = null
  private var lastStableArea: Rect? = null
  /**
   * MapWithContentTemplate requires a content template (Message/List/Pane/Grid).
   * Show the title card briefly, then swap it for a zero-width placeholder so the
   * video is unobstructed. Reveal again on a surface tap or track change.
   */
  private var chromeVisible = true
  private var lastChromeTitle: String? = null
  private val hideChrome = Runnable {
    if (shouldKeepChrome()) return@Runnable
    if (chromeVisible) {
      chromeVisible = false
      invalidate()
    }
  }
  private val playbackListener = {
    val title = PlaybackController.title
    if (shouldKeepChrome() || title != lastChromeTitle) {
      lastChromeTitle = title
      revealChrome("playback")
    }
    invalidate()
  }

  init {
    carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
    lifecycle.addObserver(object : DefaultLifecycleObserver {
      override fun onCreate(owner: LifecycleOwner) {
        CarNavigationClaim.attachCarContext(carContext)
        PlaybackController.addPlaybackListener(playbackListener)
        revealChrome("create")
        // Do not auto-claim the navigation slot (would evict Waze).
      }

      override fun onResume(owner: LifecycleOwner) {
        CarTubeLog.i("[car] VideoPlayer RESUMED — reattach surface")
        PlaybackController.reattachCarSurfaceIfNeeded()
        PlaybackEngine.player()?.let { p ->
          if (PlaybackController.hasActivePlayback &&
            !p.isPlaying &&
            p.playbackState == androidx.media3.common.Player.STATE_READY &&
            PlaybackController.playbackErrorMessage == null
          ) {
            p.play()
          }
        }
        revealChrome("resume")
        invalidate()
      }

      override fun onPause(owner: LifecycleOwner) {
        CarTubeLog.i("[car] NavigationPlayer PAUSED (playback continues)")
      }

      override fun onDestroy(owner: LifecycleOwner) {
        mainHandler.removeCallbacks(hideChrome)
        PlaybackController.removePlaybackListener(playbackListener)
        CarNavigationClaim.detachCarContext()
        PlaybackController.releaseCarSurface()
      }
    })
  }

  override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
    lastContainer = surfaceContainer
    bindSurface(surfaceContainer, "onSurfaceAvailable")
  }

  override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
    logSurfaceEvent("onSurfaceDestroyed", surfaceContainer, null, null)
    val destroyed = surfaceContainer.surface
    if (destroyed != null && attachedSurface != null && destroyed !== attachedSurface) {
      CarTubeLog.d(
        "[car] destroy ignored — different surface instance " +
          "destroy=${CarTubeLog.surfaceIdentity(destroyed)} " +
          "ours=${CarTubeLog.surfaceIdentity(attachedSurface)}"
      )
      return
    }
    lastContainer = null
    surfaceAttached = false
    attachedSurface = null
    lastWidth = -1
    lastHeight = -1
    lastDpi = -1
    PlaybackController.releaseCarSurface()
    invalidate()
  }

  override fun onVisibleAreaChanged(visibleArea: Rect) {
    lastVisibleArea = Rect(visibleArea)
    val container = lastContainer ?: return
    logSurfaceEvent("onVisibleAreaChanged", container, visibleArea, null)
    bindSurface(container, "onVisibleAreaChanged")
  }

  override fun onStableAreaChanged(stableArea: Rect) {
    lastStableArea = Rect(stableArea)
    val container = lastContainer ?: return
    logSurfaceEvent("onStableAreaChanged", container, null, stableArea)
    bindSurface(container, "onStableAreaChanged")
  }

  override fun onClick(x: Float, y: Float) {
    CarTubeLog.d("[car] surface click x=$x y=$y")
    revealChrome("click")
    invalidate()
  }

  private fun bindSurface(surfaceContainer: SurfaceContainer, reason: String) {
    val surface = surfaceContainer.surface ?: run {
      CarTubeLog.w("[car] $reason — null Surface; release player binding")
      PlaybackController.releaseCarSurface()
      surfaceAttached = false
      attachedSurface = null
      return
    }
    val w = surfaceContainer.width
    val h = surfaceContainer.height
    val dpi = surfaceContainer.dpi
    val sizeChanged = w != lastWidth || h != lastHeight || dpi != lastDpi
    val surfaceChanged = attachedSurface !== surface
    if (surfaceAttached && !surfaceChanged && !sizeChanged) {
      CarTubeLog.d("[car] $reason — no change ${w}x${h}")
      return
    }
    logSurfaceEvent(reason, surfaceContainer, lastVisibleArea, lastStableArea)
    attachedSurface = surface
    lastWidth = w
    lastHeight = h
    lastDpi = dpi
    surfaceAttached = true
    PlaybackController.attachCarSurface(surface, w, h, dpi)
    if (PlaybackController.hasActivePlayback && PlaybackController.playbackErrorMessage == null) {
      PlaybackController.reattachCarSurfaceIfNeeded()
    }
    invalidate()
  }

  private fun logSurfaceEvent(
    event: String,
    container: SurfaceContainer,
    visible: Rect?,
    stable: Rect?
  ) {
    val s = container.surface
    CarTubeLog.i(
      "[car] $event id=${CarTubeLog.surfaceIdentity(s)} " +
        "container=${container.width}x${container.height} dpi=${container.dpi} " +
        "visible=${visible ?: lastVisibleArea} stable=${stable ?: lastStableArea} " +
        PlaybackEngine.playerHashLabel()
    )
  }

  @RequiresCarApi(7)
  override fun buildTemplate(): Template {
    // The car-app library requires a Message/List/Pane/Grid content template;
    // it cannot be omitted. When chrome is hidden we use a zero-width space so
    // the host still has legal content but the card has no visible text.
    val showChrome = chromeVisible || shouldKeepChrome()
    val content = MessageTemplate.Builder(
      if (showChrome) statusLine() else HIDDEN_CONTENT_PLACEHOLDER
    ).build()
    val mapController = MapController.Builder()
      .setMapActionStrip(buildMapActionStrip())
      .build()
    return MapWithContentTemplate.Builder()
      .setContentTemplate(content)
      .setMapController(mapController)
      .setActionStrip(buildMainActionStrip())
      .build()
  }

  private fun shouldKeepChrome(): Boolean {
    return PlaybackController.playbackErrorMessage != null || PlaybackController.isLoading
  }

  private fun revealChrome(reason: String) {
    chromeVisible = true
    mainHandler.removeCallbacks(hideChrome)
    if (!shouldKeepChrome()) {
      mainHandler.postDelayed(hideChrome, CHROME_HIDE_MS)
    }
    CarTubeLog.d("[car] chrome revealed reason=$reason")
  }

  /** Icon-only map strip. Rebind video after a resize; does not claim navigation. */
  private fun buildMapActionStrip(): ActionStrip {
    return ActionStrip.Builder()
      .addAction(
        carIconAction(R.drawable.ic_car_take_map) {
          PlaybackController.reattachCarSurfaceIfNeeded()
          invalidate()
        }
      )
      .addAction(
        carIconAction(R.drawable.ic_car_help) {
          screenManager.push(CarSplitHelpScreen(carContext))
        }
      )
      .build()
  }

  private fun statusLine(): String {
    PlaybackController.playbackErrorMessage?.let { return it }
    if (PlaybackController.isLoading) {
      return carContext.getString(R.string.loading_subtitle)
    }
    if (PlaybackController.hasActivePlayback && PlaybackController.title.isNotBlank()) {
      return PlaybackController.title
    }
    val q = QueueController.allItems().size
    return if (q > 0) {
      carContext.getString(R.string.car_queue_count, q)
    } else {
      carContext.getString(R.string.car_pick_on_phone)
    }
  }

  private fun buildMainActionStrip(): ActionStrip {
    val player = PlaybackController.player
    val playing = player?.isPlaying == true
    val canPrev = QueueController.hasPrevious()
    val canNext = QueueController.hasNext()
    val error = PlaybackController.playbackErrorMessage != null
    val builder = ActionStrip.Builder()
      .addAction(carSkipAction(R.drawable.ic_car_skip_previous, canPrev && !error) {
        CarTubePlaybackService.requestSkipPrevious(carContext)
      })
    if (error) {
      builder.addAction(
        carSkipAction(R.drawable.ic_car_retry, enabled = true) {
          PlaybackController.clearPlaybackError()
          CarTubePlaybackService.requestPlayCurrent(carContext, forceRestart = true)
          invalidate()
        }
      )
    } else {
      builder.addAction(
        carSkipAction(if (playing) R.drawable.ic_pause else R.drawable.ic_play, enabled = player != null) {
          player?.let { if (it.isPlaying) it.pause() else it.play() }
          invalidate()
        }
      )
    }
    return builder
      .addAction(carSkipAction(R.drawable.ic_car_skip_next, canNext && !error) {
        CarTubePlaybackService.requestSkipNext(carContext)
      })
      .build()
  }

  private fun carIconAction(iconRes: Int, onClick: () -> Unit): Action {
    val icon = IconCompat.createWithResource(carContext, iconRes)
    return Action.Builder()
      .setIcon(CarIcon.Builder(icon).build())
      .setOnClickListener { onClick() }
      .build()
  }

  private fun carSkipAction(iconRes: Int, enabled: Boolean, onClick: () -> Unit): Action {
    val icon = IconCompat.createWithResource(carContext, iconRes)
    return Action.Builder()
      .setIcon(CarIcon.Builder(icon).build())
      .setEnabled(enabled)
      .setOnClickListener { if (enabled) onClick() }
      .build()
  }

  private companion object {
    const val CHROME_HIDE_MS = 4_000L
    /** MessageTemplate forbids an empty message; this is a zero-width space. */
    const val HIDDEN_CONTENT_PLACEHOLDER = "\u200b"
  }
}
