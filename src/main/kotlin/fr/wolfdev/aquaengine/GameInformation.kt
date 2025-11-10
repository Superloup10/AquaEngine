package fr.wolfdev.aquaengine

/**
 * Data class representing a Major.Minor.Patch version
 */
data class Version(
    val variant: Int,
    val major: Int,
    val minor: Int,
    val patch: Int,
    val nickname: String = "v$major$minor$patch"
) {
    init {
        require(variant >= 0) { "Variant version cannot be negative" }
        require(major >= 0) { "Major version cannot be negative" }
        require(minor >= 0) { "Minor version cannot be negative" }
        require(patch >= 0) { "Patch version cannot be negative" }
    }
}

/**
 * Information about a game
 */
data class GameInformation(val name: String, val version: Version) {
    init {
        require(name.isNotBlank()) { "Game name cannot be blank" }
        require(version.variant >= 0) { "Variant version cannot be negative" }
        require(version.major >= 0) { "Major version cannot be negative" }
        require(version.minor >= 0) { "Minor version cannot be negative" }
        require(version.patch >= 0) { "Patch version cannot be negative" }
    }
}
