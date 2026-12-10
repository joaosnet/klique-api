package dev.joaosnet.omniflash

import android.app.Application
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.createAndroidDriver
import dev.joaosnet.omniflash.shared.SyncController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class OmniApp : Application() {
    /** Escopo do app (vive mais que a tela): usado para sincronizar ao sair. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val repository: OmniRepository by lazy { OmniRepository(createAndroidDriver(this)) }
    val platform: AndroidPlatform by lazy { AndroidPlatform(this) }
    val syncTarget: AndroidSyncTarget by lazy { AndroidSyncTarget(this) }
    val granSource: AndroidGranSource by lazy { AndroidGranSource(this) }
    val sync: SyncController by lazy { SyncController(repository, syncTarget, platform.deviceName) }
}
