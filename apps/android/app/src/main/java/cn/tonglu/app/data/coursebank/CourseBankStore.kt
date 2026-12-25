package cn.tonglu.app.data.coursebank

import android.content.Context
import android.util.AtomicFile
import androidx.core.util.writeBytes
import cn.tonglu.app.data.ApiFactory
import cn.tonglu.app.data.listening.PracticeStore
import cn.tonglu.app.data.SessionStore
import cn.tonglu.app.data.school.*
import com.google.gson.Gson
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class CampusScan(val schoolId: String, val time: Long)
internal data class GuestAccess(val canScan: Boolean, val schoolId: String?)

internal fun guestAccess(school: SchoolInfo?, scan: CampusScan?): GuestAccess {
    val supported = school.usesLiaodongData() && school.featureAvailability(SchoolFeature.JW).canOpen
    return GuestAccess(supported, scan?.schoolId?.takeIf { supported && it == school?.id })
}

data class SavedBank(val info: CourseBankInfo, val bank: CourseBank)
data class LocalDraft(
    val form: PublishForm,
    val bank: CourseBank,
    val editingId: String? = null,
    val notices: List<String> = emptyList(),
    val doubts: Map<String, Doubt> = emptyMap(),
) {
    // Gson 读取升级前没有 doubts 字段的草稿时也从空对照结果开始。
    private constructor() : this(PublishForm("", "", "", false), CourseBank(emptyList(), emptyList()))
}

private fun ByteArray.sha256() = MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }

internal class CourseBankStore(context: Context, val owner: String, client: CourseBankApi? = null) {
    val app = context.applicationContext
    val api: CourseBankApi by lazy { client ?: ApiFactory.create(readTimeoutSeconds = 90) }
    val practice by lazy { PracticeStore.of(app, owner) }
    private val session = SessionStore(app)
    private val gson = Gson()
    private val namespace = owner.toByteArray().sha256()
    private val preferences = app.getSharedPreferences("course_banks_$namespace", Context.MODE_PRIVATE)
    private val directory = File(app.noBackupFilesDir, "course-banks/$namespace")
    private fun file(id: String) = AtomicFile(File(directory, id.toByteArray().sha256() + ".json"))
    private fun conceptFile(id: String) = AtomicFile(File(directory, id.toByteArray().sha256() + ".concepts.json"))

    /** 仅背诵页使用，不写入带校验值的题库和发布草稿。 */
    fun extracted(id: String): List<CourseConcept> {
        val source = conceptFile(id)
        return try {
            gson.fromJson(source.readFully().decodeToString(), Array<CourseConcept>::class.java).toList()
        } catch (e: FileNotFoundException) {
            emptyList()
        }
    }

    fun saveExtracted(id: String, concepts: List<CourseConcept>) {
        conceptFile(id).writeBytes(gson.toJson(concepts).toByteArray())
    }

    private fun removeFiles(id: String) {
        file(id).delete()
        conceptFile(id).delete()
    }

    val bearer: String get() {
        check(owner != SessionStore.LOCAL_OWNER) { "请先登录" }
        val current = session.read()
        check(current != null && current.userId.ifBlank { current.username } == owner && current.token.isNotBlank()) {
            "请先登录当前账号"
        }
        return "Bearer ${current.token}"
    }

    fun readBearer(guestSchool: String?): String? =
        if (owner == SessionStore.LOCAL_OWNER && guestSchool != null) null else bearer

    suspend fun download(info: CourseBankInfo, guestSchool: String? = null): SavedBank = withContext(Dispatchers.IO) {
        val bytes = api.downloadCourseBank(readBearer(guestSchool), info.id, guestSchool).use { it.bytes() }
        check(bytes.sha256().equals(info.sha256, ignoreCase = true)) { "题库校验失败，请刷新列表" }
        val parsed = AiQuestionDraft.parseChunk(bytes.decodeToString())
        check(parsed.drafts.size == info.count && parsed.drafts.none { it.pending }) { "题库内容不完整" }
        val saved = SavedBank(info, CourseBank(parsed.materials, parsed.drafts.map { it.question }, concepts = parsed.concepts))
        saveDownload(saved)
        saved
    }

    fun markUpdatePrompt(info: CourseBankInfo): Boolean {
        val key = "prompt:${info.id}"
        if (preferences.getInt(key, -1) >= info.version) return false
        preferences.edit().putInt(key, info.version).apply()
        return true
    }

    internal fun saveDownload(saved: SavedBank) {
        val info = saved.info
        val edit = preferences.edit().putString("bank:${info.id}", courseKeyOf(info.courseName))
        lastPractice?.takeIf { it.bankId == info.id }?.let {
            edit.putString("lastPractice", gson.toJson(it.copy(total = info.count)))
        }
        // 只有保存过模拟考时才需要读旧文件，以旧版指纹定位试卷。
        if (preferences.all.keys.any { it.startsWith("mock:${info.id}:") }) {
            val old = readDownload(info.id)?.info
            if (old != null && examKey(old) != examKey(info)) mockExam(old)?.let { paper ->
                val ids = saved.bank.questions.mapTo(mutableSetOf()) { it.id }
                if (paper.ids.all { it in ids }) edit.putString(examKey(info), gson.toJson(paper))
                edit.remove(examKey(old))
            }
        }
        file(info.id).writeBytes(gson.toJson(saved).toByteArray())
        if (!edit.commit()) {
            throw java.io.IOException("题库索引保存失败")
        }
    }

    /** 登录后逐份认领。先写账号，再清访客，重跑按题库和作答 ID 去重。 */
    suspend fun claimGuest() = withContext(Dispatchers.IO) {
        if (owner == SessionStore.LOCAL_OWNER) return@withContext
        val guest = CourseBankStore(app, SessionStore.LOCAL_OWNER)
        val ids = guest.downloadedIds().filterNot { it.startsWith("local:") }.toSet()
        if (ids.isEmpty()) return@withContext
        val rows = guest.practice.courseAttemptsForClaim(ids)
        val existing = downloadedIds()
        val copied = mutableSetOf<String>()
        val progress = guest.preferences.all
        for (id in ids) {
            try {
                if (id !in existing) {
                    val saved = gson.fromJson(guest.file(id).readFully().decodeToString(), SavedBank::class.java)
                    if (saved == null || saved.info?.id != id) throw java.io.IOException("题库索引不匹配")
                    saveDownload(saved)
                }
                val concepts = guest.extracted(id)
                if (concepts.isNotEmpty()) saveExtracted(id, (extracted(id) + concepts).distinctBy { it.term })
                val edit = preferences.edit().putStringSet("favorites:$id", favorites(id) + guest.favorites(id))
                    .putStringSet("guessed:$id", guessed(id) + guest.guessed(id))
                progress.forEach { (key, value) ->
                    if (key.startsWith("mock:$id:") && !preferences.contains(key)) edit.putString(key, value as String)
                }
                if (lastPractice == null && guest.lastPractice?.bankId == id) {
                    edit.putString("lastPractice", guest.preferences.getString("lastPractice", null))
                }
                if (!edit.commit()) throw java.io.IOException("题库进度保存失败")
                copied += id
            } catch (e: java.io.IOException) {
                android.util.Log.w("CourseBank", "访客题库读写失败，保留原件", e)
            } catch (e: com.google.gson.JsonParseException) {
                android.util.Log.w("CourseBank", "访客题库格式损坏，保留原件", e)
            }
        }
        val attempts = rows.filter { it.materialId in copied }
        if (attempts.isNotEmpty()) {
            practice.recordExam(attempts)
            guest.practice.removeByIds(attempts.map { it.id })
        }
        copied.forEach { guest.removeDownload(it) }
    }

    fun downloadedIds(course: String? = null): Set<String> {
        val key = course?.let(::courseKeyOf)
        return preferences.all.filter { it.key.startsWith("bank:") && (key == null || it.value == key) }
            .keys.mapTo(mutableSetOf()) { it.removePrefix("bank:") }
    }

    var lastPractice: LastPractice?
        get() = preferences.getString("lastPractice", null)?.let { gson.fromJson(it, LastPractice::class.java) }
        set(value) { preferences.edit().putString("lastPractice", value?.let { gson.toJson(it) }).apply() }

    private fun examKey(info: CourseBankInfo) = "mock:${info.id}:${info.sha256}"

    fun mockExam(info: CourseBankInfo) = preferences.getString(examKey(info), null)?.let {
        gson.fromJson(it, MockExam::class.java)
    }

    fun saveExam(info: CourseBankInfo, exam: MockExam?) {
        preferences.edit().putString(examKey(info), exam?.let { gson.toJson(it) }).apply()
    }

    suspend fun downloads(course: String? = null): List<SavedBank> = withContext(Dispatchers.IO) {
        downloadedIds(course).mapNotNull(::readDownload)
    }

    private fun readDownload(id: String): SavedBank? = try {
        gson.fromJson(file(id).readFully().decodeToString(), SavedBank::class.java)
    } catch (e: java.io.IOException) {
        android.util.Log.w("CourseBank", "跳过无法读取的本机题库（${e.javaClass.simpleName}），可重新下载")
        null
    } catch (e: com.google.gson.JsonParseException) {
        android.util.Log.w("CourseBank", "跳过格式损坏的本机题库（${e.javaClass.simpleName}），可重新下载")
        null
    }

    private fun existingLocalId(course: String) = downloadedIds(course).firstOrNull { it.startsWith("local:") }

    /** 改名保留题库 ID，收藏、模拟考和作答记录仍然指向原题库。 */
    fun renameLocal(course: String, name: String) {
        require(name.isNotBlank() && name.length <= 120) { "请填写课程名（最多 120 字）" }
        val id = existingLocalId(course) ?: error("找不到本机题库")
        val key = draftKey(course, null)
        val next = draftKey(name, null)
        check(next == key || (existingLocalId(name) == null && !preferences.contains(next))) { "已有同名本机题库或草稿" }
        val draft = readDraft(key) ?: error("找不到这门课的草稿")
        val form = draft.form.copy(courseName = name, title = if (draft.form.title == course) name else draft.form.title)
        writeLocal(name, draft.bank, id)
        preferences.edit().remove(key).putString(next, encodeDraft(draft.copy(form = form))).apply()
        lastPractice?.takeIf { it.bankId == id }?.let { lastPractice = it.copy(course = name) }
    }

    /** 导入转完的课：存成本机题库（马上能刷），同时留一份草稿供校对和发布。同名课再导入就覆盖。 */
    fun saveLocal(course: String, bank: CourseBank, notices: List<String> = emptyList(), doubts: Map<String, Doubt> = emptyMap()) {
        val initial = "local:" + courseKeyOf(course)
        val id = existingLocalId(course) ?: if (initial in downloadedIds()) "local:${java.util.UUID.randomUUID()}" else initial
        writeLocal(course, bank, id)
        saveDraft(draftKey(course, null), LocalDraft(PublishForm(course, course, "", false), bank,
            notices = notices, doubts = doubts))
    }

    private fun writeLocal(course: String, bank: CourseBank, id: String) {
        val info = CourseBankInfo(id, course, course, null, 0, bank.questions.size,
            bank.questions.groupingBy { it.type }.eachCount(), gson.toJson(bank).toByteArray().sha256(),
            0, 0, null, mine = true, starred = false)
        file(id).writeBytes(gson.toJson(SavedBank(info, bank)).toByteArray())
        preferences.edit().putString("bank:$id", courseKeyOf(course)).apply()
    }

    /** 校对时改的内容同步回本机题库。 */
    fun syncLocal(draft: LocalDraft) {
        if (draft.editingId == null) existingLocalId(draft.form.courseName)?.let {
            writeLocal(draft.form.courseName, draft.bank, it)
        }
    }

    /** 只删这台手机上的题库，不碰已发布的那份。本机导入的题库连同校对草稿一起删，否则同名课改不了名（#084）。 */
    suspend fun removeDownload(id: String) {
        withContext(Dispatchers.IO) { removeFiles(id) }
        if (lastPractice?.bankId == id) lastPractice = null
        val edit = preferences.edit()
        if (id.startsWith("local:")) preferences.getString("bank:$id", null)?.let { edit.remove("draft:$it") }
        preferences.all.keys.filter { it.startsWith("mock:$id:") }.forEach(edit::remove)
        edit.remove("bank:$id").remove("favorites:$id").remove("guessed:$id").apply()
    }

    /**
     * 题库按学校区分：账号换校后移除旧学校下载的题库。自己导入和自己发布的保留；
     * 作答记录和收藏也保留，换回来重新下载就能接着用。
     */
    suspend fun keepSchool(schoolId: String) = withContext(Dispatchers.IO) {
        val previous = preferences.getString("school", null)
        if (previous == schoolId) return@withContext
        if (previous != null) {
            val removed = downloads().map { it.info }.filterNot { it.mine || it.id.startsWith("local:") }.map { it.id }
            if (lastPractice?.bankId in removed) lastPractice = null
            val edit = preferences.edit()
            removed.forEach { removeFiles(it); edit.remove("bank:$it") }
            edit.apply()
        }
        preferences.edit().putString("school", schoolId).apply()
    }

    /** 作者删除已发布的题库：服务器和本机都删。 */
    suspend fun delete(id: String) {
        api.deleteCourseBank(bearer, id)
        removeDownload(id)
        preferences.edit().remove("edit:$id").apply()
    }

    fun draftKey(course: String, id: String?) = if (id == null) "draft:${courseKeyOf(course)}" else "edit:$id"

    /** 导入的课还留着草稿，可以继续校对和发布。已发布或放弃草稿后为 false。 */
    fun canReview(info: CourseBankInfo) =
        info.id.startsWith("local:") && preferences.contains(draftKey(info.courseName, null))

    fun readDraft(key: String): LocalDraft? =
        preferences.getString(key, null)?.let { gson.fromJson(it, LocalDraft::class.java) }

    fun encodeDraft(draft: LocalDraft): String =
        gson.toJson(draft.copy(form = draft.form.copy(copyrightAgreed = false)))

    fun writeDraft(key: String, encoded: String) {
        preferences.edit().putString(key, encoded).apply()
    }

    fun saveDraft(key: String, draft: LocalDraft) = writeDraft(key, encodeDraft(draft))

    fun discardDraft(key: String) {
        preferences.edit().remove(key).apply()
    }

    suspend fun publish(key: String, draft: LocalDraft) {
        val form = draft.form
        val upload = BankUpload(form.courseName, form.title, form.description, form.copyrightAgreed, draft.bank)
        if (draft.editingId == null) api.publishCourseBank(bearer, upload)
        else api.updateCourseBank(bearer, draft.editingId, upload)
        preferences.edit().remove(key).apply()
    }

    fun favorites(id: String) = preferences.getStringSet("favorites:$id", emptySet()).orEmpty().toSet()

    fun saveFavorites(id: String, ids: Set<String>) {
        preferences.edit().putStringSet("favorites:$id", ids).apply()
    }

    /** 标了「蒙的」的作答 ID。记作答而不是题目，之后真答对就自动不算错题（#121）。 */
    fun guessed(id: String) = preferences.getStringSet("guessed:$id", emptySet()).orEmpty().toSet()

    fun saveGuessed(id: String, attempts: Set<String>) {
        preferences.edit().putStringSet("guessed:$id", attempts).apply()
    }
}
