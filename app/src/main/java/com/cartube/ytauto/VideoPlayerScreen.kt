package com.cartube.ytauto

import android.graphics.Rect
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.annotations.RequiresCarApi
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.Header
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.MapController
import androidx.car.app.navigation.model.MapTemplate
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

  private var surfaceAttached = false
  private var attachedSurface: android.view.Surface? = null
  private var lastWidth = -1
  private var lastHeight = -1
  private var lastDpi = -1
  private var lastContainer: SurfaceContainer? = null
  private var lastVisibleArea: Rect? = null
  private var lastStableArea: Rect? = null
  /**
   * MapWithContentTemplate requires a content template. Never put the song title
   * in it — v1.4.2 auto-hide failed because playback/loading events kept
   * re-revealing the card and cancelled the hide timer. Keep a zero-width
   * placeholder so the host has legal content and the video stays unobstructed.
   * Errors still use the message card.
   */
  private val playbackListener = {
    invalidate()
  }

  init {
    carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
    lifecycle.addObserver(object : DefaultLifecycleObserver {
      override fun onCreate(owner: LifecycleOwner) {
        CarNavigationClaim.attachCarContext(carContext)
        PlaybackController.addPlaybackListener(playbackListener)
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
        invalidate()
      }

      override fun onPause(owner: LifecycleOwner) {
        CarTubeLog.i("[car] NavigationPlayer PAUSED (playback continues)")
      }

      override fun onDestroy(owner: LifecycleOwner) {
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
    CarConnection.lastSurface = "${w}x$h dpi=$dpi via $reason"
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

  override fun buildTemplate(): Template {
    val api = carContext.carAppApiLevel
    val error = PlaybackController.playbackErrorMessage
    CarTubeLog.i("[car] buildTemplate api=$api error=${!error.isNullOrBlank()}")
    return when {
      api >= 7 -> buildMapWithContent(error)
      api >= 5 -> buildMapTemplate(error)
      else -> MessageTemplate.Builder(
        error ?: carContext.getString(R.string.car_api_too_old)
      ).setTitle(carContext.getString(R.string.app_name)).build()
    }
  }

  @RequiresCarApi(7)
  private fun buildMapWithContent(error: String?): Template {
    val message = if (error.isNullOrBlank()) HIDDEN_CONTENT_PLACEHOLDER else error
    val content = MessageTemplate.Builder(message).build()
    return MapWithContentTemplate.Builder()
      .setContentTemplate(content)
      .setMapController(mapController())
      .setActionStrip(buildMainActionStrip())
      .build()
  }

  @RequiresCarApi(5)
  private fun buildMapTemplate(error: String?): Template {
    val rowTitle = if (error.isNullOrBlank()) HIDDEN_CONTENT_PLACEHOLDER else error
    val pane = Pane.Builder()
      .addRow(Row.Builder().setTitle(rowTitle).build())
      .build()
    return MapTemplate.Builder()
      .setHeader(Header.Builder().setTitle(HIDDEN_CONTENT_PLACEHOLDER).build())
      .setPane(pane)
      .setMapController(mapController())
      .setActionStrip(buildMainActionStrip())
      .build()
  }

  private fun mapController(): MapController =
    MapController.Builder().setMapActionStrip(buildMapActionStrip()).build()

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
    /** MessageTemplate forbids an empty message; this is a zero-width space. */
    const val HIDDEN_CONTENT_PLACEHOLDER = "\u200b"
  }
}
