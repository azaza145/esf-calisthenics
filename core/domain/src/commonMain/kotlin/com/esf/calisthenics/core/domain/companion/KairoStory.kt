package com.esf.calisthenics.core.domain.companion

/** One chapter of his story. It opens after [from] workouts together, and he shows [move] with it. */
data class KairoChapter(val number: Int, val title: String, val from: Int, val move: String, val text: List<String>)

/** Who Kairo is. An original story, told in order: training opens it, never money. */
object KairoStory {
    val chapters = listOf(
        KairoChapter(1, "The bar behind the bakery", 0, "negative_pullup", listOf(
            "I was fourteen and I couldn't do one pull-up. Not one. There was a bar behind the bakery on my street, and every evening I jumped up, held on, and came down as slowly as I could.",
            "Five months. The baker watched me through the window the whole time and never said a word.",
            "The evening my chin went over that bar, he knocked on the glass and held up one finger. One. I still think it was the best number I ever did.",
        )),
        KairoChapter(2, "Why they call me Doc", 2, "scapula_pullup", listOf(
            "I'm not a doctor. I want that clear, because people do ask.",
            "It started with a notebook. I wrote down every set for years, mine first and then my friends'. When somebody got stuck, they came to me and I read their pages. Usually it was sleep, or too much of one thing.",
            "One of them said: you read these like a doctor reads a heartbeat. The name stayed. When something really hurts, I send people to a real one.",
        )),
        KairoChapter(3, "The wrist", 5, "planche_lean", listOf(
            "At nineteen I wanted the planche by summer. My wrist said no in March. I trained on. It said no again in April, louder.",
            "I lost seven months for the three weeks I didn't want to wait.",
            "So when I tell you to go easy on something, it isn't a rule I read. It's the most expensive thing I know.",
        )),
        KairoChapter(4, "The man who never counted", 9, "chinup", listOf(
            "There was an old man at the park in the harbour. He came every morning at six, did his chin-ups, and left. Perfect ones. I asked him how many he did.",
            "He looked at me as if I had asked how many times he breathes. \"Until the next one would be ugly,\" he said.",
            "I count everything, you know that. But I look for the ugly one first.",
        )),
        KairoChapter(5, "The year without", 14, "pushup", listOf(
            "Once I stopped for a whole year. No injury and no good reason. A day became a week, and the week had friends.",
            "When I came back I did two push-ups and had to lie down. I wrote it in the notebook: 2. Under it was a page from the year before: 41.",
            "I didn't tear out the page and I didn't chase it. The next day I wrote 3. If you ever come back to me after a long time, I'll be holding a pen, not a clock.",
        )),
        KairoChapter(6, "The Loft", 20, "bar_muscle_up", listOf(
            "The bakery closed. The owner's daughter was clearing it out and found a bar in the yard, rusted into its two posts. She asked around whose it was.",
            "I rent the floor above it now. The bar is in the middle of the room. It still leaves rust on your hands.",
            "You have done enough sets in here to know it isn't a gym. It's a place where somebody notices whether you came. That is really all I do.",
        )),
    )

    fun open(workouts: Int): List<KairoChapter> = chapters.filter { workouts >= it.from }
    fun next(workouts: Int): KairoChapter? = chapters.firstOrNull { workouts < it.from }
}
