/*
 * Copyright 2025 Google LLC
 * Licensed under the Apache License, Version 2.0
 */

package com.google.ai.edge.gallery

import android.animation.ObjectAnimator
import android.content.ComponentCallbacks2
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.animation.doOnEnd
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.google.ai.edge.gallery.common.PermissionsResultListener
import com.google.ai.edge.gallery.common.VirtualDevicePermissionsHost
import com.google.ai.edge.gallery.ui.common.MobileDataDownloadConfirmationHost
import com.google.ai.edge.gallery.ui.modelmanager.ModelManagerViewModel
import com.google.ai.edge.gallery.ui.theme.GalleryTheme
import com.google.ai.edge.gallery.ui.theme.SystemBars
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.firebase.analytics.FirebaseAnalytics
import com.jarves.mh.ui.MainViewModel
import com.jarves.mh.ui.PocketDevApp
import com.jarves.mh.ui.theme.PocketTheme
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity(), VirtualDevicePermissionsHost {

  private val modelManagerViewModel: ModelManagerViewModel by viewModels()
  private val kintixViewModel: MainViewModel by viewModels()
  private val permissionsResultListeners = CopyOnWriteArraySet<PermissionsResultListener>()
  private var splashScreenAboutToExit: Boolean = false
  private var contentSet: Boolean = false

  override fun registerPermissionsResultListener(listener: PermissionsResultListener) {
    permissionsResultListeners.add(listener)
  }

  override fun unregisterPermissionsResultListener(listener: PermissionsResultListener) {
    permissionsResultListeners.remove(listener)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(null)

    intent.extras?.let { extras ->
      for (key in extras.keySet()) {
        Log.d(TAG, "onCreate Extra -> Key: $key, Value: ${extras.get(key)}")
      }
    }

    intent.getStringExtra("deeplink")?.let { link ->
      Log.d(TAG, "onCreate: Found deeplink extra: $link")
      if (link.startsWith("http://") || link.startsWith("https://")) {
        startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
      } else {
        intent.data = link.toUri()
      }
    }

    fun setContent() {
      if (contentSet) return

      setContent {
        var showKintix by rememberSaveable { mutableStateOf(false) }
        val kintixState by kintixViewModel.state.collectAsStateWithLifecycle()

        CompositionLocalProvider(LocalActivityResultRegistryOwner provides this) {
          GalleryTheme {
            Surface(modifier = Modifier.fillMaxSize()) {
              Box(modifier = Modifier.fillMaxSize()) {
                if (showKintix) {
                  PocketTheme(themeMode = kintixState.themeMode) {
                    PocketDevApp(kintixViewModel)
                  }
                } else {
                  GalleryApp(modelManagerViewModel = modelManagerViewModel)
                  MobileDataDownloadConfirmationHost(modelManagerViewModel = modelManagerViewModel)
                }

                // Quick mode switcher pill (styled with liquid glass in Phase 4)
                Surface(
                  modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
                  shape = RoundedCornerShape(999.dp),
                  tonalElevation = 6.dp,
                  shadowElevation = 8.dp,
                  color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    FilterChip(
                      selected = !showKintix,
                      onClick = { showKintix = false },
                      label = { Text("Gallery AI") },
                    )
                    FilterChip(
                      selected = showKintix,
                      onClick = { showKintix = true },
                      label = { Text("Kintix Studio") },
                    )
                  }
                }

                var startMaskFadeout by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { startMaskFadeout = true }
                AnimatedVisibility(
                  !startMaskFadeout,
                  enter = fadeIn(animationSpec = snap(0)),
                  exit = fadeOut(animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing)),
                ) {
                  Box(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                  )
                }
              }
            }
          }
        }
      }

      @OptIn(ExperimentalApi::class)
      ExperimentalFlags.enableBenchmark = false
      contentSet = true
    }

    modelManagerViewModel.loadModelAllowlist()
    val splashScreen = installSplashScreen()

    lifecycleScope.launch {
      delay(1000)
      if (!splashScreenAboutToExit) setContent()
    }

    splashScreen.setOnExitAnimationListener { splashScreenView ->
      splashScreenAboutToExit = true
      val now = System.currentTimeMillis()
      val iconAnimationStartMs = splashScreenView.iconAnimationStartMillis
      val duration = splashScreenView.iconAnimationDurationMillis
      val fadeOut = ObjectAnimator.ofFloat(splashScreenView.view, View.ALPHA, 1f, 0f)
      fadeOut.interpolator = DecelerateInterpolator()
      fadeOut.duration = 300L
      fadeOut.doOnEnd { splashScreenView.remove() }
      lifecycleScope.launch {
        val setContentDelay = duration - (now - iconAnimationStartMs) - 300
        if (setContentDelay > 0) delay(setContentDelay)
        setContent()
        fadeOut.start()
      }
    }

    SystemBars.configureEdgeToEdge(window)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    intent.getStringExtra("deeplink")?.let { link ->
      if (link.startsWith("http://") || link.startsWith("https://")) {
        startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
      } else {
        intent.data = link.toUri()
      }
    }
  }

  override fun onRequestPermissionsResult(
    requestCode: Int,
    permissions: Array<out String>,
    grantResults: IntArray,
    deviceId: Int,
  ) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults, deviceId)
    for (listener in permissionsResultListeners) {
      listener.onPermissionsResult(requestCode, permissions, grantResults, deviceId)
    }
  }

  override fun onResume() {
    super.onResume()
    firebaseAnalytics?.logEvent(
      FirebaseAnalytics.Event.APP_OPEN,
      bundleOf(
        "app_version" to BuildConfig.VERSION_NAME,
        "app_platform" to "Android",
        "os_version" to Build.VERSION.SDK_INT.toString(),
        "device_model" to Build.MODEL,
      ),
    )
  }

  @Suppress("DEPRECATION")
  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
      kintixViewModel.releaseMemoryCaches()
    }
  }

  companion object {
    private const val TAG = "AGMainActivity"
  }
}