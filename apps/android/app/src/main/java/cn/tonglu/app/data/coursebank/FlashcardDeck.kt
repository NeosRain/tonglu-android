package cn.tonglu.app.data.coursebank

internal class FlashcardDeck(private val ids: List<String>) {
    companion object {
        fun cards(bank: CourseBank): List<CourseQuestion> = if (bank.concepts.isEmpty()) bank.questions
            else bank.concepts.map { CourseQuestion(it.id, "short", it.term, reference = it.definition, tags = it.tags) }
    }

    private val queue = ArrayDeque(ids)
    private val misses = mutableMapOf<String, Int>()
    val current get() = queue.firstOrNull()
    val remaining get() = queue.size

    fun restart() {
        misses.clear()
        queue.clear()
        queue.addAll(ids)
    }

    fun rate(rating: SelfRating) {
        val id = queue.removeFirst()
        if (rating == SelfRating.UNKNOWN) {
            val count = misses.getOrDefault(id, 0) + 1
            misses[id] = count
            if (count < 3) queue.addLast(id)
        }
    }
}
