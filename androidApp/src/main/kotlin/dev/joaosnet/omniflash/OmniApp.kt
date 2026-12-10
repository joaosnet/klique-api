package dev.joaosnet.omniflash

import android.app.Application
import dev.joaosnet.omniflash.core.data.OmniRepository
import dev.joaosnet.omniflash.core.data.createAndroidDriver

class OmniApp : Application() {
    val repository: OmniRepository by lazy { OmniRepository(createAndroidDriver(this)) }
}
