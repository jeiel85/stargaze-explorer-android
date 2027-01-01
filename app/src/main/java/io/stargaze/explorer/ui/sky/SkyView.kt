package io.stargaze.explorer.ui.sky

import android.opengl.GLSurfaceView
import android.view.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.stargaze.explorer.astro.Site
import io.stargaze.explorer.sky.SkyCatalog
import io.stargaze.explorer.sky.SkyController
import io.stargaze.explorer.sky.SkyPose
import io.stargaze.explorer.sky.SkyRenderer

/**
 * The living sky behind every screen. One loop per display frame moves the controller, hands the
 * picture to OpenGL and lets the labels redraw from the same picture.
 */
@Composable
fun SkyView(catalog: SkyCatalog, controller: SkyController, pose: SkyPose, site: Site, glow: Float, red: Boolean, busy: Boolean, modifier: Modifier = Modifier, onReady: () -> Unit) {
    val context = LocalContext.current; val density = LocalDensity.current.density
    val owner = LocalLifecycleOwner.current; val view = LocalView.current
    var size by remember { mutableStateOf(IntSize.Zero) }
    val now by rememberUpdatedState(Settings(site, glow, red, busy))
    val ready by rememberUpdatedState(onReady)
    val renderer = remember { SkyRenderer(context.applicationContext, catalog, density) }
    val surface = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            setEGLConfigChooser(8, 8, 8, 0, 0, 0)
            preserveEGLContextOnPause = true
            renderer.onFirstPicture = { post { ready() } }
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }
    AndroidView({ surface }, modifier.fillMaxSize().onSizeChanged { size = it })

    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            surface.onResume()
            try {
                var last = 0L
                while (true) withFrameNanos { t ->
                    val dt = if (last == 0L) 0.016 else (t - last) / 1e9
                    // Twinkling needs 30 frames a second, a moving sky all of them, a covered sky very few.
                    val wait = if (!now.busy) 0.095 else if (controller.isMoving) 0.0105 else 0.029
                    if (size.height == 0 || (last != 0L && dt < wait)) return@withFrameNanos
                    last = t
                    pose.displayRotation = view.display?.rotation ?: Surface.ROTATION_0
                    renderer.picture = controller.step(dt.coerceAtMost(0.1), System.currentTimeMillis(), now.site, pose, size.width.toDouble() / size.height, catalog, now.glow, now.red)
                    surface.requestRender()
                }
            } finally { surface.onPause() }
        }
    }
    val aiming = controller.aiming && busy
    DisposableEffect(aiming, site, owner) {
        if (aiming) { pose.setSite(site.latitude, site.longitude, System.currentTimeMillis()); pose.start() }
        val watcher = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (aiming && e == Lifecycle.Event.ON_RESUME) pose.start() else if (e == Lifecycle.Event.ON_PAUSE) pose.stop()
        }
        owner.lifecycle.addObserver(watcher)
        onDispose { owner.lifecycle.removeObserver(watcher); pose.stop() }
    }
}

private class Settings(val site: Site, val glow: Float, val red: Boolean, val busy: Boolean)
