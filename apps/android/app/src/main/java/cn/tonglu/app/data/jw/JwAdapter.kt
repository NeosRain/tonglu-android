package cn.tonglu.app.data.jw

import java.net.URI

/** 随安装包固定版本的拾光适配脚本（assets/jw），来源与改动见 docs/THIRD_PARTY.md。 */
internal enum class JwAdapter(val script: String) {
    DLUT("dlut"), DLMU("dlmu"), DJTU("djtu"), DLNU("dlnu"), DLUTCI("dlutci"), LNU("lnu"),
    NEU("neu"), NEU_YJS("neu_yjs"),
    CHAOXING("chaoxing"), ZHENGFANG("zhengfang"), EAMS("eams"), WISEDU("wisedu"), URP("urp");

    val asset: String get() = "jw/$script.js"
}

private val schoolAdapters = mapOf(
    "jxgl.dlut.edu.cn" to JwAdapter.DLUT,
    "jw.xpaas.dlmu.edu.cn" to JwAdapter.DLMU,
    "jw.djtu.edu.cn" to JwAdapter.DJTU,
    "jwyd.dlnu.edu.cn" to JwAdapter.DLNU,
    "jw.dlutci.edu.cn" to JwAdapter.DLUTCI,
    "jwstudent.lnu.edu.cn" to JwAdapter.LNU,
    "jwxt.neu.edu.cn" to JwAdapter.NEU,
    "yjs.neu.edu.cn" to JwAdapter.NEU_YJS,
)

/**
 * 看用户当前停在哪种教务页面上，决定用哪个脚本；认不出时返回 null，改用本机网页解析。
 * [marks] 是页面特征（见 JW_PROBE_SCRIPT），只在网址看不出系统时使用。
 */
internal fun jwAdapterFor(url: String, marks: Set<String> = emptySet()): JwAdapter? {
    val uri = runCatching { URI(url.substringBefore('#')) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    schoolAdapters[host]?.let { return it }
    val path = uri.path.orEmpty().lowercase()
    fun under(vararg roots: String) = roots.any { path == it || path.startsWith("$it/") }
    return when {
        host.endsWith(".jw.chaoxing.com") || under("/admin") && "chaoxing" in marks -> JwAdapter.CHAOXING
        under("/jwglxt", "/xtgl", "/kbcx") -> JwAdapter.ZHENGFANG
        under("/eams") -> JwAdapter.EAMS
        under("/jwapp") -> JwAdapter.WISEDU
        "urp-table" in marks -> JwAdapter.URP
        else -> null
    }
}

internal const val JW_FRAME_SEPARATOR = "<!--pinggai-frame-->"

/** 返回当前网址和页面特征。 */
internal const val JW_PROBE_SCRIPT = """
(function () {
  var marks = [];
  try {
    if (document.querySelector('td .class_div')) marks.push('urp-table');
    if (/chaoxing|超星/i.test(document.documentElement.outerHTML)) marks.push('chaoxing');
  } catch (e) {}
  return JSON.stringify({ url: String(location.href), marks: marks });
})();
"""

/** 老教务的课表常放在子框架里：主页面和同源子框架一起取，跨域的取不到就跳过。 */
internal const val JW_PAGE_SCRIPT = """
(function () {
  var pages = [];
  function collect(win, depth) {
    try { pages.push(win.document.documentElement.outerHTML); } catch (e) { return; }
    if (depth > 4) return;
    for (var i = 0; i < win.frames.length; i++) { try { collect(win.frames[i], depth + 1); } catch (e) {} }
  }
  collect(window, 0);
  return pages.join('$JW_FRAME_SEPARATOR');
})();
"""
