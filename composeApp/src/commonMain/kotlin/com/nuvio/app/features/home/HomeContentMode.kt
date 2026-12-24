package com.nuvio.app.features.home

/**
 * Which page [HomeScreen] shows: Home, or Search, the Library or Discover. One HomeScreen stays composed while this
 * changes, so what Home has loaded is still there when the user comes back to it.
 */
sealed class HomeContentMode {
    object Normal : HomeContentMode()
    object Search : HomeContentMode()
    object Library : HomeContentMode()
    object Discover : HomeContentMode()
}
