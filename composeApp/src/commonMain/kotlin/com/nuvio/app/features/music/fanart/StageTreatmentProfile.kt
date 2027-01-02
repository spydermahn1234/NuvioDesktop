package com.nuvio.app.features.music.fanart

/** Local art direction. Album and song rules only replace the fields they own.
 * Matching by display name is cosmetic and must never be used to select remote artwork. */
internal data class StageTreatmentProfile(
    val label: String,
    val light: Long,
    val atmosphere: Atmosphere,
    val camera: Float = 1f,
    val tracking: Float = 0f,
    val pulse: Float = 1f,
    val quiet: Boolean = false,
) {
    enum class Atmosphere { Dust, Rain, Lines, Embers }

    companion object {
        private fun key(value: String?) = value.orEmpty().trim().lowercase().filter { it.isLetterOrDigit() }

        fun resolve(artist: String?, album: String?, title: String?): StageTreatmentProfile? {
            val name = key(artist)
            val base = when (name) {
                "ren" -> StageTreatmentProfile("Footlights", 0xFFFFC69A, Atmosphere.Dust, .85f)
                "portishead" -> StageTreatmentProfile("Blue hour", 0xFFA3C5EE, Atmosphere.Rain, .74f, .008f, .7f)
                "metallica" -> StageTreatmentProfile("Foundry", 0xFFFFAB73, Atmosphere.Embers)
                "jamiroquai" -> StageTreatmentProfile("Prism", 0xFF68F6CB, Atmosphere.Lines, tracking = .006f)
                "massiveattack" -> StageTreatmentProfile("Undertow", 0xFF72D8E2, Atmosphere.Dust, .72f)
                "radiohead" -> StageTreatmentProfile("Interference", 0xFFBAC5FF, Atmosphere.Lines, .8f, .012f)
                "fugees", "thefugees" -> StageTreatmentProfile("Amber street", 0xFFFFD18A, Atmosphere.Rain)
                else -> return null
            }
            val record = when (name to key(album)) {
                "ren" to "sickboi" -> base.copy(label = "Red curtain", light = 0xFFFF8777, atmosphere = Atmosphere.Embers)
                "portishead" to "dummy" -> base.copy(label = "Midnight", light = 0xFF87ADFF, quiet = true)
                "metallica" to "andjusticeforall" -> base.copy(label = "Cold steel", light = 0xFFCCD4DD)
                "radiohead" to "kida" -> base.copy(label = "Ice field", light = 0xFF86D8FF)
                else -> base
            }
            return when (name to key(title)) {
                "ren" to "hiren" -> record.copy(label = "Single spotlight", atmosphere = Atmosphere.Dust,
                    light = 0xFFFFE4BE, camera = .58f, quiet = true, tracking = .01f, pulse = .6f)
                "portishead" to "roads" -> record.copy(label = "Rain on glass", camera = .48f, quiet = true)
                "metallica" to "one" -> record.copy(label = "Ash", quiet = true, pulse = .82f)
                "jamiroquai" to "virtualinsanity" -> record.copy(label = "Moving floor", light = 0xFFB0FF86, tracking = .014f)
                "massiveattack" to "teardrop" -> record.copy(label = "Suspension", camera = .52f, tracking = .012f)
                "radiohead" to "everythinginitsrightplace" -> record.copy(label = "Phase shift", pulse = .52f, quiet = true)
                "fugees" to "readyornot", "thefugees" to "readyornot" -> record.copy(label = "Streetlights", camera = .76f)
                else -> record
            }
        }
    }
}
