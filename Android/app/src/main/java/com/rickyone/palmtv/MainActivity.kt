package com.rickyone.palmtv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.rickyone.palmtv.data.Log
import com.rickyone.palmtv.ui.MainScreen
import com.rickyone.palmtv.ui.PalmTvTheme







class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        
        
        if (java.io.File("/sdcard/ckey_wait").exists()) {
            Thread {
                android.util.Log.i("PalmTV", "[ckey-wait] 预热 genCKey（挂起点交给 ensureLoaded 内层等待）")
                runCatching {
                    com.rickyone.palmtv.data.YspAndroidCKey.genCKey(
                        applicationContext, System.currentTimeMillis() / 1000, "2024075403"
                    )
                }.onFailure { android.util.Log.w("PalmTV", "[ckey-wait] 预热失败: $it") }
            }.start()
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        
        
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
        }

        
        lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> vm.onBackground()
                Lifecycle.Event.ON_START -> vm.onForeground()
                else -> {}
            }
        })

        setContent {
            PalmTvTheme {
                val ui by vm.ui.collectAsState()
                
                
                
                
                
                
                
                val isTv = remember {
                    val forceTv = intent?.getBooleanExtra("force_tv", false) == true
                    val forcePhone = intent?.getBooleanExtra("force_phone", false) == true
                    when {
                        forceTv -> true
                        forcePhone -> false
                        else -> isTvDevice(applicationContext)
                    }
                }
                
                
                LaunchedEffect(isTv) { vm.setTvPlaybackMode(isTv) }
                
                
                
                
                
                val replayMin = intent?.getIntExtra("replay_min", 0) ?: 0
                
                
                
                val debugCh = intent?.getStringExtra("debug_ch")
                val debugId = intent?.getStringExtra("debug_id")
                LaunchedEffect(replayMin, debugCh, debugId) {
                    if (replayMin <= 0 && debugCh.isNullOrBlank() && debugId.isNullOrBlank()) {
                        return@LaunchedEffect
                    }
                    
                    var waited = 0
                    while (vm.ui.value.activeChannelId.isEmpty() && waited < 25_000) {
                        kotlinx.coroutines.delay(400); waited += 400
                    }
                    val want = when {
                        !debugId.isNullOrBlank() -> com.rickyone.palmtv.data.Channels.byId(debugId)
                        !debugCh.isNullOrBlank() ->
                            com.rickyone.palmtv.data.Channels.all.firstOrNull { it.name == debugCh }
                        else -> null
                    }
                    if (want != null) {
                        android.util.Log.i("PalmTV", "[debug] 切到频道：${want.name}（cnlId=${want.cnlId}）")
                        
                        
                        if (intent?.getBooleanExtra("dump_frame", false) == true) {
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                com.rickyone.palmtv.player.FrameProbe.dump(applicationContext, want)
                            }
                        }
                        vm.playChannel(want, userInitiated = true)
                        kotlinx.coroutines.delay(3000)
                    } else if (!debugId.isNullOrBlank() || !debugCh.isNullOrBlank()) {
                        android.util.Log.w("PalmTV", "[debug] 频道不存在：id=$debugId name=$debugCh")
                    }
                    kotlinx.coroutines.delay(2500)   
                    if (replayMin > 0) {
                        vm.playReplayFrom(System.currentTimeMillis() / 1000 - replayMin * 60L, newRef = true)
                    }


                }
                
                
                
                
                
                
                
                val cfg = androidx.compose.ui.platform.LocalConfiguration.current
                LaunchedEffect(ui.fullscreen, cfg.orientation, cfg.screenWidthDp, cfg.screenHeightDp) {
                    val ctl = WindowInsetsControllerCompat(window, window.decorView)
                    
                    
                    
                    
                    ctl.isAppearanceLightStatusBars = false
                    ctl.isAppearanceLightNavigationBars = false
                    if (ui.fullscreen) {
                        ctl.hide(WindowInsetsCompat.Type.systemBars())
                        ctl.systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        
                        
                        
                        
                        requestedOrientation =
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ctl.show(WindowInsetsCompat.Type.systemBars())
                        
                        requestedOrientation =
                            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    }
                }
                if (isTv) {
                    
                    
                    
                    
                    
                    
                    
                    
                    androidx.compose.foundation.layout.BoxWithConstraints {
                        val base = androidx.compose.ui.platform.LocalDensity.current
                        val k = (maxWidth.value / 1280f).coerceIn(0.45f, 2.5f)
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalDensity provides
                                androidx.compose.ui.unit.Density(base.density * k, base.fontScale)
                        ) {
                            com.rickyone.palmtv.ui.tv.TvHomeScreen(
                                vm = vm, ui = ui, activity = this@MainActivity
                            )
                        }
                    }
                } else {
                    MainScreen(vm = vm, ui = ui)
                }
            }
        }
    }
}























private fun isTvDevice(ctx: android.content.Context): Boolean {
    val pm = ctx.packageManager
    if (pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)) return true
    val um = ctx.getSystemService(android.content.Context.UI_MODE_SERVICE) as? android.app.UiModeManager
    if (um?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION) return true
    val touch = pm.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)
    Log.i("[tv] 设备判定：leanback=false / uiMode=${um?.currentModeType} / touchscreen=$touch ⇒ ${if (touch) "手机 UI" else "TV UI"}")
    return !touch
}
