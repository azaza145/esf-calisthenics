package com.esf.calisthenics.core.model

import kotlinx.serialization.Serializable

/** [part] names the hair model in the parts file; null = short hair that is painted on. */
enum class HairCut(val displayName: String, val part: String?) {
    SHAVED("Shaved", null), BUZZ("Buzz cut", null), FADE("Fade", null),
    TEXTURED("Textured", "short01"), SLICK("Slicked back", "short04"),
    AFRO("Afro", "afro01"), PONYTAIL("Ponytail", "ponytail01"), BRAID("Side braid", "braid01"),
    LONG("Long", "long01"), BOB("Bob", "bob02"),
    /** The ponytail, coiled up. */
    BUN("Bun", "ponytail01"),
}

enum class Beard(val displayName: String) {
    NONE("None"), STUBBLE("Stubble"), SHORT("Short"), FULL("Full"), GOATEE("Goatee"), MOUSTACHE("Moustache")
}

/** [thick] is how far the cloth stands off the back, in metres: long hair falls over it. */
enum class Top(val displayName: String, val part: String?, val thick: Float = 0.006f) {
    NONE("No top", null),
    TANK("Tank top", "wear_tank"), STRINGER("Loose tank", "wear_stringer", 0.02f), TEE("T-shirt", "wear_tee", 0.022f),
    SPORTS_TOP("Sports top", "wear_bra"), LONG_SLEEVE("Long sleeve", "wear_compression"),
    HOODIE("Hoodie", "wear_hoodie", 0.075f), SLEEVELESS_HOODIE("Sleeveless hoodie", "wear_hoodie_sleeveless", 0.075f),
    JACKET("Track jacket", "wear_jacket", 0.03f),
}

/** [long] trousers reach the shoe, so no socks are shown. */
enum class Bottom(val displayName: String, val part: String, val long: Boolean = false) {
    SHORTS("Shorts", "wear_shorts"), LONG_SHORTS("Long shorts", "wear_shorts_long"), SHORT_TIGHTS("Short tights", "wear_tights_short"),
    LAYERED("Shorts over tights", "wear_layered", true), JOGGERS("Joggers", "wear_joggers", true),
    TRACK_PANTS("Track pants", "wear_track_pants", true), LEGGINGS("Leggings", "wear_leggings", true), SKIRT("Sports skirt", "wear_skort"),
}

enum class Headwear(val displayName: String, val part: String?) {
    NONE("None", null), HEADBAND("Headband", "wear_headband"), HEADSCARF("Headscarf", "wear_hijab")
}

enum class EyeColor(val displayName: String, val file: String) {
    BROWN("Brown", "brown"), HAZEL("Hazel", "brownlight"), GREEN("Green", "green"), BLUE("Blue", "blue"),
    GREY("Grey", "grey"), TEAL("Blue green", "bluegreen"), DEEP_BLUE("Deep blue", "deepblue"),
}

/**
 * The realistic athlete's face, hair and clothes. [face] is a number from which the whole face is worked out, so there
 * are as many faces as numbers. Colours are positions in the palettes of `LookEngine`.
 */
@Serializable
data class AthleteLook(
    val face: Int = 0,
    val skin: Int = 3,
    val eyes: EyeColor = EyeColor.BROWN,
    val brows: Int = 1,
    val hair: HairCut = HairCut.FADE,
    val hairColor: Int = 1,
    val beard: Beard = Beard.NONE,
    val top: Top = Top.TANK,
    val topColor: Int = 0,
    val bottom: Bottom = Bottom.SHORTS,
    val bottomColor: Int = 7,
    /** Stripes, waistbands, cords and the tights under shorts. */
    val accent: Int = 6,
    val head: Headwear = Headwear.NONE,
    val headColor: Int = 7,
    val shoes: Boolean = true,
    val shoeColor: Int = 6,
    /** The hair colour was chosen, so age no longer turns it grey. */
    val keepsColor: Boolean = false,
)
