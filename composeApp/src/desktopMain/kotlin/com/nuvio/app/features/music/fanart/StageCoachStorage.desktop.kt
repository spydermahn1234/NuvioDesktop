package com.nuvio.app.features.music.fanart

import com.nuvio.app.core.storage.DesktopStorage
import java.nio.file.Files
import java.util.Properties

/** Local account-slot storage only; no export or sync. Approved lessons and local delivery outcomes are written on IO. */
internal actual object StageCoachStorage : StageCoachStore {
    private const val NAME = "nuvio_stage_coach"
    private val store by lazy { DesktopStorage.store(NAME) }
    actual override fun load(owner: StageCoachOwner): String? = store.getString(owner.key)
    actual override fun save(owner: StageCoachOwner, value: String): Boolean {
        val before = store.getString(owner.key)
        store.putString(owner.key, value)
        store.flush()
        val durable = runCatching {
            Properties().also { file -> Files.newInputStream(DesktopStorage.storeFile(NAME)).use(file::load) }
                .getProperty(owner.key) == value
        }.getOrDefault(false)
        if (!durable) {
            // Don't claim or apply a new approval if the disk didn't accept it.
            store.putString(owner.key, before)
        }
        return durable
    }
}
