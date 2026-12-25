package cn.tonglu.app.data.coursebank

import com.google.gson.Gson
import java.text.Normalizer

val courseTypes = linkedMapOf(
    "single" to "单选", "multi" to "多选", "judge" to "判断", "blank" to "填空",
    "short" to "简答", "essay" to "论述", "open" to "开放",
)

data class CourseMaterial(val id: String, val content: String)

data class CourseQuestion(
    val id: String, val type: String, val prompt: String,
    val options: List<String> = emptyList(), val choices: List<Int> = emptyList(),
    val judge: Boolean? = null, val blanks: List<List<String>> = emptyList(),
    val reference: String? = null, val points: List<String> = emptyList(),
    val materialId: String? = null, val explanation: String? = null, val tags: List<String> = emptyList(),
)

internal val courseKinds = buildMap {
    for ((key, name) in courseTypes) {
        if (key == "short") put("term", "名词解释")
        put(key, name)
    }
}

private val termPrefix = Regex("""^(名词解释|解释名词)\s*[:：、]?\s*""")

internal fun String.withoutTermPrefix() = trim().replaceFirst(termPrefix, "")

internal val CourseQuestion.term: String?
    get() {
        if (type != "short" && type != "essay" && type != "open") return null
        val text = prompt.trim()
        return text.withoutTermPrefix().takeIf { it != text && it.isNotBlank() }
    }

val CourseQuestion.kind get() = if (term != null) "term" else type

data class CourseConcept(val id: String, val term: String, val definition: String, val tags: List<String> = emptyList())

data class CourseBank(
    val materials: List<CourseMaterial>, val questions: List<CourseQuestion>, val format: Int = 2,
    val concepts: List<CourseConcept> = emptyList(),
) {
    // Gson 读取旧版本机题库和草稿时也要初始化新增字段。
    private constructor() : this(emptyList(), emptyList())
}

fun visibleMaterial(bank: CourseBank, question: CourseQuestion): CourseMaterial? {
    val id = question.materialId ?: return null
    if (bank.questions.none { it.id != question.id && it.materialId == id }) return null
    return bank.materials.find { it.id == id }
}

fun courseKeyOf(name: String): String = buildString {
    for (ch in name) if (!ch.isWhitespace() && ch != '\uFEFF') {
        append(if (ch in '！'..'～') ch - 0xfee0 else ch)
    }
}.lowercase()

enum class SelfRating(val chosen: Int, val label: String) { UNKNOWN(0, "不会"), FUZZY(1, "模糊"), KNOWN(2, "会了") }

sealed interface CourseResponse {
    data class Choice(val selected: Set<Int>) : CourseResponse
    data class Judge(val value: Boolean) : CourseResponse
    data class Blank(val inputs: List<String>) : CourseResponse
    data class Written(val text: String) : CourseResponse
    data class SelfRated(val rating: SelfRating) : CourseResponse
}

data class CourseGrade(val correct: Boolean, val chosen: Int, val selfRated: Boolean = false)

object CourseGrading {
    private fun normalize(text: String) = Normalizer.normalize(text, Normalizer.Form.NFKC).trim()

    /** 没有答案的题（导入时没认出来）不判对错，也不记作答。 */
    fun grade(question: CourseQuestion, response: CourseResponse): CourseGrade? = with(question) {
        when {
            !gradable() -> null
            type in listOf("single", "multi") && response is CourseResponse.Choice -> {
                val selected = response.selected
                val chosen = if (type == "single") selected.singleOrNull() ?: -1
                    else if (selected.any { it !in 0..30 }) -1
                    else selected.fold(0) { bits, i -> bits or (1 shl i) }
                CourseGrade(choices.toSet() == selected, chosen)
            }
            type == "judge" && response is CourseResponse.Judge ->
                CourseGrade(judge == response.value, if (response.value) 1 else 0)
            type == "blank" && response is CourseResponse.Blank ->
                CourseGrade(blanks.size == response.inputs.size && blanks.indices.all { i ->
                    blanks[i].any { normalize(it) == normalize(response.inputs[i]) }
                }, -1)
            type in listOf("short", "essay", "open") && response is CourseResponse.SelfRated ->
                CourseGrade(response.rating == SelfRating.KNOWN, response.rating.chosen, true)
            else -> null
        }
    }
}

private val blankMarker = Regex("_{4,}")

data class DraftQuestion(val question: CourseQuestion, val problems: List<String>) {
    val pending get() = problems.isNotEmpty()

    companion object {
        fun of(question: CourseQuestion, materialIds: Set<String> = emptySet()) = DraftQuestion(question, buildList {
            with(question) {
                if (id.isBlank() || ':' in id) add("题号不能为空或包含冒号")
                if (prompt.isBlank()) add("请填写题干")
                if (materialId != null && materialId !in materialIds) add("找不到关联材料")
                if (explanation?.isBlank() == true || tags.any(String::isBlank)) add("解析或章节不能为空白")
                val missing = "没找到答案，请补充"
                when (type) {
                    "single", "multi" -> {
                        if (options.size < 2 || options.any(String::isBlank)) add("至少填写两个选项，不能留空")
                        when {
                            choices.isEmpty() -> add(missing)
                            choices.any { it !in options.indices } || choices.distinct().size != choices.size ->
                                add("答案重复或超出选项范围")
                            type == "single" && choices.size != 1 -> add("单选只能有一个答案")
                            type == "multi" && choices.size < 2 -> add("多选至少需要两个答案")
                        }
                    }
                    "judge" -> if (judge == null) add(missing)
                    "blank" -> {
                        if (blanks.isEmpty() || blanks.size != blankMarker.findAll(prompt).count())
                            add("请用 ____ 标出每一空，答案数须与空数一致")
                        if (blanks.any { it.isEmpty() || it.any(String::isBlank) }) add(missing)
                    }
                    "short", "essay", "open" -> {
                        if (reference.isNullOrBlank() && points.isEmpty()) add(missing)
                        if (points.any(String::isBlank)) add("得分点不能为空")
                    }
                    else -> add("请选择题型")
                }
            }
        })
    }
}

data class PublishForm(val courseName: String, val title: String, val description: String, val copyrightAgreed: Boolean)

/** [replacement] 是原文里最像的那一段，只对应对不上的那一项；[excerpt] 是给人看的前后文，不能拿来替换。 */
data class Doubt(val reason: String, val excerpt: String, val replacement: String? = null)

/** 点「用原文」：把对不上的那一项换成原文。没有可换的内容时返回 null。 */
internal fun CourseQuestion.withSource(doubt: Doubt): CourseQuestion? {
    val text = doubt.replacement ?: return null
    return if (doubt.reason == SourceText.STEM_REASON) copy(prompt = text)
    else copy(reference = text, points = points.filter { SourceText.contains(text, it) })
}

object CourseBankPublish {
    fun blockers(drafts: List<DraftQuestion>, form: PublishForm, materials: List<CourseMaterial> = emptyList(),
                 concepts: List<CourseConcept> = emptyList(), doubts: Map<String, Doubt> = emptyMap()) = buildList {
        if (form.courseName.isBlank() || form.courseName.length > 120) add("请填写课程名（最多 120 字）")
        if (form.title.isBlank() || form.title.length > 120) add("请填写标题（最多 120 字）")
        if (form.description.length > 1000) add("简介最多 1000 字")
        if (drafts.size !in 1..2000) add("题数必须为 1 至 2000")
        val ids = materials.map { it.id.trim() }.toSet()
        if (ids.size != materials.size || materials.any { it.id.isBlank() || ':' in it.id || it.content.isBlank() })
            add("材料编号重复、无效或缺少正文")
        if (drafts.distinctBy { it.question.id.trim() }.size != drafts.size) add("题号重复")
        val pending = drafts.filter { it.pending || it.question.materialId?.trim()?.let { id -> id !in ids } == true }
            .map { it.question.id }.toMutableSet()
        doubts.keys.filter { id -> drafts.any { it.question.id == id } }.forEach(pending::add)
        if (pending.isNotEmpty()) add("还有 ${pending.size} 道题待确认")
        if (!form.copyrightAgreed) add("请勾选「我确认有权分享这些内容」")
        if (isEmpty() && Gson().toJson(CourseBank(materials, drafts.map { it.question }, concepts = concepts)).toByteArray().size > 1024 * 1024)
            add("题库不能超过 1 MB")
    }
}
