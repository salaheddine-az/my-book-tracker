package com.family.rawi

import android.app.Application
import android.content.Context
import com.family.rawi.data.CoverSearch
import com.family.rawi.data.Library
import com.family.rawi.data.SettingsStore
import com.family.rawi.playback.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class RawiApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val settings by lazy { SettingsStore(this) }
    val library by lazy { Library(this, scope, settings) }
    val coverSearch by lazy { CoverSearch() }
    val engine by lazy { Engine(this, scope, library, settings) }
}

val Context.rawi get() = applicationContext as RawiApp
