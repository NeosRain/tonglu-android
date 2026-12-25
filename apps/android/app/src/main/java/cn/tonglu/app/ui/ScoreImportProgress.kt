package cn.tonglu.app.ui

internal class ScoreImportProgress {
    data class Request(val page: Int, val id: Int)

    private var jumped = false
    private var demo = false
    private var pageCount = 0
    private var nextId = 0
    private var inFlight: Request? = null
    private var templateAvailable = false
    private var awaitingFirstPage = true
    private var autoSaveTaken = false
    private var autoSaveArmed = false
    private val receivedPages = mutableSetOf<Int>()
    private val failures = mutableMapOf<Int, Int>()
    private val contents = mutableMapOf<Int, Any>()

    var reading = false
        private set

    val missing: List<Int>
        get() = if (pageCount > 0 && !reading) {
            (1..pageCount).filterNot(receivedPages::contains)
        } else {
            emptyList()
        }

    val totalPages: Int
        get() = pageCount

    val completedPages: Int
        get() = receivedPages.count { it in 1..pageCount }

    val needsFirstPage: Boolean
        get() = awaitingFirstPage

    fun shouldJump(path: String): Boolean {
        if (path.contains("/sys/cjcx/")) {
            jumped = true
            return false
        }
        if (jumped) return false
        jumped = true
        return true
    }

    fun firstPage(total: Int, pageSize: Int, demo: Boolean = false, content: Any? = null) {
        awaitingFirstPage = false
        contents.remove(1)
        if (content != null) contents[1] = content
        this.demo = demo
        if (demo) {
            pageCount = 0
            receivedPages.clear()
            failures.clear()
            inFlight = null
            reading = false
            autoSaveArmed = false
            return
        }
        if (total <= 0 || pageSize <= 0) {
            pageCount = 0
            receivedPages.clear()
            failures.clear()
            inFlight = null
            reading = false
            autoSaveArmed = false
            return
        }
        pageCount = (total + pageSize - 1) / pageSize
        receivedPages += 1
        receivedPages.removeAll { it > pageCount }
        failures.remove(1)
        if (allReceived()) {
            reading = false
            armAutoSave()
        } else {
            reading = true
        }
    }

    fun templateReady() {
        templateAvailable = true
    }

    fun templateLost(request: Request) {
        if (inFlight != request) return
        inFlight = null
        templateAvailable = false
    }

    fun reload() {
        awaitingFirstPage = true
        templateAvailable = false
        inFlight = null
        failures.clear()
    }

    fun next(): Request? {
        if (!reading || awaitingFirstPage || !templateAvailable || inFlight != null || pageCount <= 0) return null
        val page = (1..pageCount).firstOrNull { it !in receivedPages }
        if (page == null) {
            reading = false
            armAutoSave()
            return null
        }
        if ((failures[page] ?: 0) >= MAX_ATTEMPTS) {
            reading = false
            return null
        }
        val request = Request(page, ++nextId)
        inFlight = request
        return request
    }

    /** [content] 是这一页认出的成绩；认不出，或和别的页一模一样（教务没理会页码），都不算读到。 */
    fun received(request: Request, content: List<Any>) {
        if (inFlight != request) return
        if (content.isEmpty() || contents.any { (page, old) -> page != request.page && old == content }) return failed(request)
        contents[request.page] = content
        inFlight = null
        receivedPages += request.page
        failures.remove(request.page)
        if (allReceived()) {
            reading = false
            armAutoSave()
        }
    }

    fun failed(request: Request) {
        if (inFlight != request) return
        inFlight = null
        val attempts = (failures[request.page] ?: 0) + 1
        failures[request.page] = attempts
        if (attempts >= MAX_ATTEMPTS) reading = false
    }

    /** 教务迟迟没有回应：停下来，把缺页交给用户决定。 */
    fun stalled() {
        inFlight = null
        reading = false
    }

    val needsReload: Boolean
        get() = awaitingFirstPage || !templateAvailable

    fun resume() {
        if (pageCount <= 0 || demo || allReceived()) return
        failures.clear()
        reading = true
    }

    fun takeAutoSave(): Boolean {
        if (!autoSaveArmed || autoSaveTaken) return false
        autoSaveArmed = false
        autoSaveTaken = true
        return true
    }

    private fun allReceived(): Boolean =
        pageCount > 0 && receivedPages.count { it in 1..pageCount } == pageCount

    private fun armAutoSave() {
        if (!demo && !autoSaveTaken) autoSaveArmed = true
    }

    private companion object {
        const val MAX_ATTEMPTS = 2
    }
}
