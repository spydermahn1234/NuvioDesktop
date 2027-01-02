package com.nuvio.app.features.music.fanart

internal enum class StageCategory(val label: String) {
    Playback("Playback"),
    Director("Director"),
    Performances("Performances"),
    Lyrics("Lyrics & story"),
    Artwork("Artwork"),
    Visuals("Visuals"),
    Library("Song & library")
}

// Declaration order is the TV menu order. Keep the less reversible actions at the bottom.
internal enum class StageAction(val category: StageCategory? = null) {
    Like, Queue,
    Volume(StageCategory.Playback),
    Shuffle(StageCategory.Playback),
    Repeat(StageCategory.Playback),
    Hear(StageCategory.Playback),
    Video(StageCategory.Playback),
    FillScreen(StageCategory.Playback),
    Stop(StageCategory.Playback),
    Unleashed(StageCategory.Director),
    Profiles(StageCategory.Director),
    Direction(StageCategory.Director),
    Cues(StageCategory.Director),
    Listening(StageCategory.Director),
    Commentary(StageCategory.Director),
    VisionRequest(StageCategory.Director),
    VisionMotion(StageCategory.Director),
    VisionStill(StageCategory.Director),
    Review(StageCategory.Director),
    Undo(StageCategory.Director),
    Reset(StageCategory.Director),
    Edition(StageCategory.Performances),
    EndPreview(StageCategory.Performances),
    UseLive(StageCategory.Performances),
    Save(StageCategory.Performances),
    Release(StageCategory.Performances),
    ArtistEdition(StageCategory.Performances),
    More(StageCategory.Performances),
    Less(StageCategory.Performances),
    Forget(StageCategory.Performances),
    Words(StageCategory.Lyrics),
    Timing(StageCategory.Lyrics),
    Type(StageCategory.Lyrics),
    Pictures(StageCategory.Lyrics),
    Story(StageCategory.Lyrics),
    Pops(StageCategory.Lyrics),
    NextPicture(StageCategory.Artwork),
    Refresh(StageCategory.Artwork),
    AddPhoto(StageCategory.Artwork),
    RequestPhoto(StageCategory.Artwork),
    Credit(StageCategory.Artwork),
    PersonalCredit(StageCategory.Artwork),
    ByteCredit(StageCategory.Artwork),
    SavePicture(StageCategory.Artwork),
    Exclude(StageCategory.Artwork),
    Restore(StageCategory.Artwork),
    Living(StageCategory.Visuals),
    Environment(StageCategory.Visuals),
    Interludes(StageCategory.Visuals),
    Visual(StageCategory.Visuals),
    HideTitle(StageCategory.Visuals),
    Radio(StageCategory.Library),
    Album(StageCategory.Library),
    Artist(StageCategory.Library),
    AddArtist(StageCategory.Library),
    Playlist(StageCategory.Library)
}

internal data class StageMenuRow(val id: String, val item: MusicMenuItem, val opens: StageCategory? = null)

/** Track selection by action, so a newly available credit or preview cannot move focus to another command. */
internal data class StageMenuCursor(val category: StageCategory? = null, val selected: String? = null) {
    fun parent() = StageMenuCursor(selected = category?.let { "group.$it" })

    fun index(rows: List<StageMenuRow>): Int {
        if (selected == null) return 0
        val found = rows.indexOfFirst { it.id == selected }
        return if (found >= 0) found else if (category != null) rows.lastIndex.coerceAtLeast(0) else 0
    }

    fun rows(actions: List<MusicMenuItem>, move: (StageMenuCursor) -> Unit): List<StageMenuRow> {
        val ordered = actions.sortedBy { it.stageAction?.ordinal ?: Int.MAX_VALUE }
        fun row(item: MusicMenuItem) = StageMenuRow(item.stageAction?.name ?: item.title, item)
        return buildList {
            if (category == null) {
                ordered.filter { it.stageAction?.category == null }.forEach { add(row(it)) }
                for (group in StageCategory.entries) {
                    val children = ordered.filter { it.stageAction?.category == group }
                    if (children.isEmpty()) continue
                    val preview = children.take(2).joinToString(" · ") { it.title }
                    add(StageMenuRow("group.$group", MusicMenuItem(group.label + "  ›", preview, stays = true) {
                        move(StageMenuCursor(group))
                    }, group))
                }
            } else {
                ordered.filter { it.stageAction?.category == category }.forEach { add(row(it)) }
                add(StageMenuRow("back", MusicMenuItem("‹  All categories", stays = true) { move(parent()) }))
            }
        }
    }
}
