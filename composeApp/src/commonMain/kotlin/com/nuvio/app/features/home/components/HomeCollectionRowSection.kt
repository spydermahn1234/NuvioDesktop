package com.nuvio.app.features.home.components

import com.nuvio.app.features.collection.CollectionFolder

/** Enough to cover a long row without turning one screen into a hundred queued requests. */
internal const val COLLECTION_ARTWORK_PREFETCH_LIMIT = 40

internal fun collectionFolderCardImageUrl(folder: CollectionFolder, animateGifs: Boolean): String? {
    return if (folder.mobileFocusGifEnabled && animateGifs) {
        firstNonBlank(folder.focusGifUrl, folder.coverImageUrl)
    } else {
        firstNonBlank(folder.coverImageUrl, folder.focusGifUrl.takeIf { folder.mobileFocusGifEnabled })
    }
}

private fun firstNonBlank(vararg candidates: String?): String? {
    return candidates.firstOrNull { !it.isNullOrBlank() }?.trim()
}
