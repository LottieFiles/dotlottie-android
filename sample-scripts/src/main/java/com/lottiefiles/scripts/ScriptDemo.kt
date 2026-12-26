package com.lottiefiles.scripts

/** One of the .lottie files in the assets, which are the ones of the demo page on the web. */
class ScriptDemo(
    val id: String,
    val name: String,
    val tagline: String,
    val about: String,
    /** What to do, and what it does. */
    val controls: List<Pair<String, String>>,
    /** Keys that do what nothing on the screen does, for a phone that has none. */
    val keys: List<Pair<String, Int>> = emptyList(),
) {
    val file get() = "$id.lottie"
    val poster get() = "$id.jpg"
}

// Scripts know a key by its number on the USB keyboard page.
private const val KEY_1 = 30
private const val KEY_SPACE = 44

private fun sizes(a: String, b: String, c: String) = listOf(a to KEY_1, b to KEY_1 + 1, c to KEY_1 + 2)

val scriptDemos = listOf(
    ScriptDemo(
        id = "emberline",
        name = "Emberline",
        tagline = "Nine runs over the roofs of an old city, from dusk to dawn",
        about = "A whole game: light the lanterns to keep the dark behind you, and reach the " +
            "beacon. Crates, glass and bridges have physics, the moves are from motion capture " +
            "(mocap.cs.cmu.edu), and the pictures were ray traced ahead of time.",
        controls = listOf(
            "Tap a lantern" to "Choose a level",
            "Tap" to "Jump, and again to flip",
            "Swipe down" to "Slide, and roll as you land",
        ),
    ),
    ScriptDemo(
        id = "kickshift",
        name = "KickSHIFT",
        tagline = "Football with cars, up to three a side",
        about = "Another whole game: a quick match, a cup of four rounds and a garage, in three " +
            "arenas that drive differently. The script draws the arenas and the cars in " +
            "perspective, shape by shape. The ball, the skies and the effects are Lottie " +
            "animations that it plays.",
        controls = listOf(
            "Buttons on the screen" to "Drive, boost, jump, drift and look at the ball",
            "A keyboard" to "Arrows, Shift, Space, Z and C",
        ),
    ),
    ScriptDemo(
        id = "particles",
        name = "Particles",
        tagline = "As many as your phone can move on every frame",
        about = "Up to two million particles, or as many as your phone can move 60 times a second.",
        controls = listOf("Hold" to "Pull them, with as many fingers as you like"),
        keys = listOf("Next shape" to KEY_SPACE) + sizes("Few", "More", "Most"),
    ),
    ScriptDemo(
        id = "ink",
        name = "Ink",
        tagline = "A fluid simulation that you can draw on",
        about = "The fluid and its color are worked out anew on every frame. Every drop plays a note.",
        controls = listOf("Drag" to "Draw"),
        keys = listOf("Burst" to KEY_SPACE) + sizes("Coarse", "Fine", "Finest"),
    ),
    ScriptDemo(
        id = "glide",
        name = "Glide",
        tagline = "A paper plane over an endless voxel land",
        about = "The land is 3D, and the script draws every pixel of it. It flies itself until you steer.",
        controls = listOf("Drag" to "Steer", "Hold" to "Faster"),
        keys = sizes("Soft", "Sharp", "Sharpest"),
    ),
)
