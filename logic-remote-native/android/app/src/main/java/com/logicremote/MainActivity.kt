package com.logicremote

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {
    private lateinit var link: Link

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val prefs = getSharedPreferences("logic_remote", MODE_PRIVATE)
        link = Link(applicationContext, lifecycleScope)
        link.setManualHost(prefs.getString("host", null))
        link.start()

        setContent {
            RemoteTheme {
                RemoteScreen(link, prefs)
            }
        }
    }

    override fun onDestroy() {
        link.stop()
        super.onDestroy()
    }
}
