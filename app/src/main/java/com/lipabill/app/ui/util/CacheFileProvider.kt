package com.lipabill.app.ui.util

import androidx.core.content.FileProvider

/** Hands another app a read-only file from the cache, such as a ticket's original pass. */
class CacheFileProvider : FileProvider() {
    companion object {
        fun authority(packageName: String) = "$packageName.cacheshare"
    }
}
