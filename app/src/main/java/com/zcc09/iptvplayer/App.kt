package com.zcc09.iptvplayer

import android.app.Application
import com.zcc09.iptvplayer.cast.CastCtl
import com.zcc09.iptvplayer.core.DebugHooks
import com.zcc09.iptvplayer.core.EpgSources
import com.zcc09.iptvplayer.core.EpgStore
import com.zcc09.iptvplayer.core.L10n
import com.zcc09.iptvplayer.core.Logx
import com.zcc09.iptvplayer.core.Repo
import com.zcc09.iptvplayer.core.Scheduler
import com.zcc09.iptvplayer.core.ThemePrefs

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        L10n.init(this)
        ThemePrefs.init(this)
        Repo.init(this)
        EpgStore.init(this)
        EpgSources.init(this)
        Logx.i("APP_STARTED version=${BuildConfig.VERSION_NAME} debug=${BuildConfig.DEBUG}")
        DebugHooks.install()
        CastCtl.init(this)
        Scheduler.scheduleAll(this)
        Repo.refreshStaleAsync()
    }
}
