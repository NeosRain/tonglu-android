package cn.tonglu.app.data.coursebank

internal data class BankUpdate(val local: SavedBank, val remote: CourseBankInfo) {
    val added = (remote.count - local.info.count).coerceAtLeast(0)
}

internal fun bankUpdates(local: List<SavedBank>, remote: List<CourseBankInfo>): List<BankUpdate> {
    val published = remote.filter { it.status == null || it.status == "PUBLISHED" }.associateBy { it.id }
    return local.mapNotNull { saved ->
        val info = saved.info
        val next = published[info.id] ?: return@mapNotNull null
        if (info.id.startsWith("local:") || next.version <= info.version) null else BankUpdate(saved, next)
    }
}
