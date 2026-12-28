package dev.touchgrass.logic

import kotlin.random.Random

object Roasts {
    val tiers: List<List<String>> = listOf(
        listOf(
            "Hey. Just checking in. That's {min} min of {app}.",
            "Fun fact: other rooms exist.",
            "Your water bottle misses you.",
            "One more video, right? Sure.",
            "Blink twice if {app} is holding you hostage.",
            "Small reminder that you had plans.",
        ),
        listOf(
            "{min} minutes. You could have made a sandwich.",
            "You've seen this one already. You know you have.",
            "Your thumb has now run a half marathon. You haven't.",
            "The algorithm knows you better than your mum does.",
            "What were you looking for? Exactly.",
            "Somewhere, a tree is asking about you.",
        ),
        listOf(
            "You are the product, and you're on clearance.",
            "Your to-do list has started a support group.",
            "{min} minutes of {app} and nothing to show for it.",
            "Your posture is now a question mark.",
            "Even the ads are bored of you.",
            "Nobody on their deathbed wished for more {app}.",
        ),
        listOf(
            "PUT. THE PHONE. DOWN.",
            "{min} MINUTES. Name three things you just watched. I'll wait.",
            "Your ancestors survived famine for this.",
            "This phone would like to see other people.",
            "Your attention span has left the chat.",
            "Congratulations, you've finished the internet. GO OUTSIDE.",
        ),
    )

    fun pick(
        tier: Int, custom: List<String>, onlyCustom: Boolean, last: String?, random: Random = Random,
    ): String {
        val mine = custom.map { it.trim() }.filter { it.isNotEmpty() }
        val pool = if (onlyCustom && mine.isNotEmpty()) mine else tiers[tier.coerceIn(0, 3)] + mine
        return pool.filter { it != last }.ifEmpty { pool }.random(random)
    }

    fun fill(line: String, app: String, minutes: Int): String =
        line.replace("{app}", app).replace("{min}", minutes.toString())
}
