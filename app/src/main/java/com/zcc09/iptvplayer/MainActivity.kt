package com.zcc09.iptvplayer

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.zcc09.iptvplayer.core.DebugHooks
import com.zcc09.iptvplayer.core.L10n
import com.zcc09.iptvplayer.core.Logx
import com.zcc09.iptvplayer.core.TvDetector
import com.zcc09.iptvplayer.ui.AppRoot
import com.zcc09.iptvplayer.ui.IptvTheme

class MainActivity : ComponentActivity() {

    /**
     * No appcompat here, so the chosen language is applied by wrapping the base
     * context: every resource lookup (res/values-ar), the configuration and the
     * RTL layout direction follow the saved locale. L10n.apply() persists the
     * language and calls recreate(), which runs this again.
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L10n.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L10n.init(applicationContext)
        setContent {
            IptvTheme {
                AppRoot()
            }
        }
        handleExtras(intent)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            TvDetector.notifyInputKey(event.keyCode)
        }
        return super.dispatchKeyEvent(event)
    }

    /**
     * Debug builds accept `-e e2e <action>` commands from `adb shell am start`
     * (used by the CI end-to-end job). No-op in release builds.
     */
    private fun handleExtras(intent: Intent?) {
        val action = intent?.getStringExtra("e2e") ?: return
        val bundle = intent.extras ?: Bundle()
        val extras = HashMap<String, String>()
        for (key in bundle.keySet()) {
            val value = bundle.getString(key)
            if (value != null) extras[key] = value
        }
        Logx.i("E2E command received: $action")
        DebugHooks.handle(this, action, extras)
    }
}
