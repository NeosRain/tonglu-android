package cn.tonglu.app.notify

import android.content.Context

data class IslandSettings(
    val enabled: Boolean = true,
    val disabled: Set<IslandScene> = emptySet(),
) {
    fun allows(scene: IslandScene): Boolean = enabled && scene !in disabled
    fun show(scene: IslandScene, spec: IslandSpec?): IslandSpec? = spec?.takeIf { allows(scene) }

    fun save(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previous = read(context)
        prefs.edit().putBoolean("enabled", enabled)
            .putStringSet("disabled", disabled.map { it.name }.toSet()).apply()
        IslandActivities.settingsChanged(context, previous, this)
    }

    companion object {
        private const val PREFS = "live-island"

        fun read(context: Context): IslandSettings {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val disabled = prefs.getStringSet("disabled", emptySet()).orEmpty()
            return IslandSettings(prefs.getBoolean("enabled", true), IslandScene.entries.filter { it.name in disabled }.toSet())
        }
    }
}
