package cn.tonglu.app.ui.theme

import android.content.Context
import cn.tonglu.app.ui.AppPalette

/**
 * 老用户外观一次性迁移（2026-12-03 真机走查，截图 `work/ui-review-20261203/30–41`）。
 *
 * 痛点：手机上还留着旧的自定义主题色（蓝）和「液态玻璃」开启，新外观（苔林绿、
 * 磨砂关）完全看不到。这里在 [ThemeAccent.load] 读偏好之前跑一次：
 * - 主题色切成苔林绿，清掉旧自定义色；
 * - 液态玻璃关掉；
 * - 主题模式（跟随系统 / 浅 / 深）不动 —— 那是用户明确的明暗选择。
 *
 * 🔴 只跑一次：用 [VERSION_KEY] 做版本标记。迁移后用户再改任何设置都按用户的来，
 * 二次启动绝不覆盖。新用户首次启动也会走同一遍，但写入的正好是默认外观，观感不变。
 */
internal object AppearanceMigration {
    /** 下次改口径时递增，并在 [pendingWrites] 里按版本补差异。 */
    const val VERSION = 2

    internal const val VERSION_KEY = "appearance_migrated_v2"
    internal const val PALETTE_KEY = "theme_palette"
    internal const val CUSTOM_KEY = "theme_custom_accent"
    internal const val ACCENT_KEY = "theme_accent_argb"
    internal const val GLASS_KEY = "glass_nav"

    private const val PREF_FILE = "tonglu_settings"

    /**
     * 纯决策：返回这次要写入的键值；已迁移过返回 null。
     *
     * 不做成直接读写 SharedPreferences 是为了能在 JVM 单测里钉住三条规则
     * （首次生效 / 二次不覆盖 / 新用户默认不变），不用 Robolectric。
     */
    internal fun pendingWrites(storedVersion: Int): Map<String, Any>? =
        if (storedVersion >= VERSION) null else linkedMapOf(
            VERSION_KEY to VERSION,
            PALETTE_KEY to AppPalette.Moss.name,
            CUSTOM_KEY to false,
            // 旧自定义色只做缓存保留没有意义：迁移后 isCustom=false，色值不再生效；
            // 清零避免「自定义编辑器」一打开又拿旧蓝色当初始值。
            ACCENT_KEY to 0,
            GLASS_KEY to false,
        )

    /** 从本机偏好读版本号；未迁移过就写入新外观。返回 true 表示本次确实迁移了。 */
    fun apply(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
        val writes = pendingWrites(prefs.getInt(VERSION_KEY, 0)) ?: return false
        prefs.edit().apply {
            writes.forEach { (key, value) ->
                when (value) {
                    is Int -> putInt(key, value)
                    is Boolean -> putBoolean(key, value)
                    is String -> putString(key, value)
                    else -> error("外观迁移不支持的值类型：$key")
                }
            }
        }.apply()
        return true
    }
}
