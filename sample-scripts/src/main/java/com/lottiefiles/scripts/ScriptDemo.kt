package com.lottiefiles.scripts

class ScriptDemo(
    val id: String,
    val name: String,
    val tagline: String,
    val about: String,
    val controls: List<Pair<String, String>>,
) {
    val file get() = "$id.lottie"
    val poster get() = "$id.jpg"
}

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
        id = "dial",
        name = "Dial",
        tagline = "A control for a number",
        about = "The number is an input of the script: the app sets it, and hears of it while the " +
            "dial is turned and once it is let go.",
        controls = listOf("Drag" to "Turn it"),
    ),
    ScriptDemo(
        id = "card",
        name = "Card",
        tagline = "A chart with a name and a plan",
        about = "All of what it shows are inputs, with a value each in the manifest: a name, a plan, " +
            "a color and a list of numbers.",
        controls = emptyList(),
    ),
)
