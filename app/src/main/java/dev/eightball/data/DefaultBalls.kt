package dev.eightball.data

/** Balls the app starts with, also offered as answer sets in the editor. */
object DefaultBalls {
    val classicAnswers = listOf(
        // Yes
        "Absolutely", "Count on it", "Yes, go for it", "Looking bright", "Odds are good",
        "Trust your gut", "Yes!", "Most definitely", "It's a sure thing", "The stars say yes",
        // Maybe
        "Ask me later", "Too foggy to tell", "Shake me again", "Can't say yet", "Think it over",
        // No
        "Not a chance", "Doubtful", "Don't bet on it", "The stars say no", "Nope",
    )

    val all = listOf(
        Ball(
            name = "Classic",
            prismColor = 0xFF3D5AFE.toInt(),
            liquidColor = 0xFF0D1440.toInt(),
            answers = classicAnswers,
            createdAt = 1,
        ),
        Ball(
            name = "Dinner tonight",
            prismColor = 0xFFFF9100.toInt(),
            liquidColor = 0xFF2A1405.toInt(),
            answers = listOf(
                "Tacos", "Pizza", "Sushi", "Ramen", "Burgers", "Thai curry", "Pasta",
                "Cook at home", "Leftovers", "Pho", "Dumplings", "Salad bowls",
            ),
            createdAt = 2,
        ),
        Ball(
            name = "Yes or no",
            prismColor = 0xFF00C853.toInt(),
            liquidColor = 0xFF04220F.toInt(),
            answers = listOf("Yes", "No"),
            createdAt = 3,
        ),
    )
}
