package cn.tonglu.app.data.jw

import cn.tonglu.app.data.ExternalSchedule
import cn.tonglu.app.data.ExternalScheduleParser
import org.json.JSONArray
import org.json.JSONObject

/** 脚本要用户回答的问题；三种都等用户点了才继续。 */
internal sealed interface JwQuestion {
    val id: String
    val title: String

    data class Alert(override val id: String, override val title: String, val text: String, val confirm: String) : JwQuestion
    data class Input(override val id: String, override val title: String, val text: String, val initial: String,
        val validator: String?) : JwQuestion
    data class Choice(override val id: String, override val title: String, val items: List<String>, val selected: Int) : JwQuestion
}

/**
 * 拾光适配脚本的原生一侧。脚本交来的课程只暂存在这里，读完后交给导入页预览，
 * 用户确认前不写任何课表。
 */
internal class JwScriptSession(
    private val evaluate: (String, ((String?) -> Unit)?) -> Unit,
    private val onMessage: (String) -> Unit,
    private val onQuestion: (JwQuestion?) -> Unit,
    private val onFinished: (ExternalSchedule) -> Unit,
) {
    private var running = false
    private var question: JwQuestion? = null
    private var courses: String? = null
    private var slots: String? = null
    private var config: String? = null

    fun start(bridge: String, adapter: String) {
        stop()
        running = true
        evaluate(bridge, null)
        evaluate(wrapAdapter(adapter), null)
    }

    /** 页面跳转或关闭后，旧脚本已经不在了。 */
    fun stop() {
        running = false
        courses = null; slots = null; config = null
        ask(null)
    }

    fun receive(raw: String) {
        if (!running || raw.length > ExternalScheduleParser.MAX_BYTES) return
        val message = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val id = message.optString("callbackId").takeIf(callbackId::matches).orEmpty()
        val payload = runCatching { JSONObject(message.optString("payload")) }.getOrNull() ?: JSONObject()
        when (message.optString("action")) {
            "showToast" -> onMessage(payload.optString("message"))
            "showAlert" -> ask(JwQuestion.Alert(id, payload.optString("titleText"), payload.optString("contentText"),
                payload.text("confirmText") ?: "确定"))
            "showPrompt" -> ask(JwQuestion.Input(id, payload.optString("titleText"), payload.optString("tipText"),
                payload.optString("defaultText"), payload.text("validatorJsFunction")?.takeIf(identifier::matches)))
            "showSingleSelection" -> {
                val items = runCatching { JSONArray(payload.optString("itemsJsonString")) }.getOrNull()
                if (items == null || items.length() == 0) resolve(id, "null")
                else ask(JwQuestion.Choice(id, payload.optString("titleText"),
                    List(items.length()) { items.optString(it) }, payload.optInt("defaultSelectedIndex", -1)))
            }
            "saveImportedCourses" -> { courses = payload.optString("coursesJsonString"); resolve(id, "true") }
            "savePresetTimeSlots" -> { slots = payload.optString("timeSlotsJsonString"); resolve(id, "true") }
            "saveCourseConfig" -> { config = payload.optString("configJsonString"); resolve(id, "true") }
            // 组合作息我们没有对应的设置，基准作息已经单独存过，这里只让脚本继续。
            "saveComboSchedule" -> resolve(id, "true")
            "notifyTaskCompletion" -> finish()
        }
    }

    fun confirm() { (question as? JwQuestion.Alert)?.let { answer(it.id, "true") } }

    fun choose(index: Int) { (question as? JwQuestion.Choice)?.let { answer(it.id, index.toString()) } }

    fun cancel() { question?.let { answer(it.id, if (it is JwQuestion.Alert) "false" else "null") } }

    /** 校验由脚本自己的函数做；[onInvalid] 收到它给的提示。 */
    fun submit(text: String, onInvalid: (String) -> Unit) {
        val input = question as? JwQuestion.Input ?: return
        val literal = jsString(text)
        if (input.validator == null) return answer(input.id, literal)
        evaluate("${input.validator}($literal)") { result ->
            if (question !== input) return@evaluate
            val error = result?.trim('"')
            if (error.isNullOrEmpty() || error == "null" || error == "false") answer(input.id, literal) else onInvalid(error)
        }
    }

    private fun finish() {
        val saved = courses
        if (saved == null) {
            stop()
            return
        }
        val result = runCatching { ExternalScheduleParser.adapter(saved, slots, config) }
        stop()
        result.onSuccess(onFinished).onFailure { onMessage(it.message ?: "没有读到课程") }
    }

    private fun ask(next: JwQuestion?) { question = next; onQuestion(next) }

    private fun answer(id: String, value: String) { ask(null); resolve(id, value) }

    private fun resolve(id: String, value: String) {
        if (id.isNotEmpty()) evaluate("window._shiguangNativeCallback('$id', true, $value);", null)
    }

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf(String::isNotBlank)

    private companion object {
        val callbackId = Regex("cb_\\d+_\\d+")
        val identifier = Regex("[A-Za-z_$][\\w$]*")
        // U+2028/2029 在旧版 JS 字符串里算换行。
        fun jsString(text: String) = JSONObject.quote(text).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
    }
}

/** 包装方式取自拾光 WebBridgeProtocol.kt 的 wrapAdapterScript（Apache-2.0）：隔离作用域，并让输入校验函数可被调用。 */
internal fun wrapAdapter(script: String): String = """
(function() {
  var bridge__ = window.shiguangBridgePromise;
  var orig__ = bridge__.__showPrompt || (bridge__.__showPrompt = bridge__.showPrompt);
  bridge__.showPrompt = function(title, tip, def, validator) {
    if (typeof validator === "string" && /^[A-Za-z_$][\w$]*$/.test(validator)) {
      try { var fn = eval(validator); if (typeof fn === "function") window[validator] = fn; } catch (e) {}
    }
    return orig__.call(bridge__, title, tip, def, validator);
  };
  try {
""" + script + """
  } catch (e) {
    window.shiguangBridge.showToast("读取失败：" + e.message);
  }
})();
"""
