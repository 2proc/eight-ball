package dev.eightball.data

/** Balls the app starts with, also offered as answer sets in the editor. */
object DefaultBalls {
    /** The twenty sides of the original toy's die. */
    val classicAnswers = listOf(
        // Yes
        "It is certain", "It is decidedly so", "Without a doubt", "Yes definitely",
        "You may rely on it", "As I see it, yes", "Most likely", "Outlook good", "Yes",
        "Signs point to yes",
        // Maybe
        "Reply hazy, try again", "Ask again later", "Better not tell you now",
        "Cannot predict now", "Concentrate and ask again",
        // No
        "Don't count on it", "My reply is no", "My sources say no", "Outlook not so good",
        "Very doubtful",
    )

    /** Classic's answers before 1.1.0, which [BallDatabase] swaps for [classicAnswers] if unedited. */
    val oldClassicAnswers = listOf(
        "Absolutely", "Count on it", "Yes, go for it", "Looking bright", "Odds are good",
        "Trust your gut", "Yes!", "Most definitely", "It's a sure thing", "The stars say yes",
        "Ask me later", "Too foggy to tell", "Shake me again", "Can't say yet", "Think it over",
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
