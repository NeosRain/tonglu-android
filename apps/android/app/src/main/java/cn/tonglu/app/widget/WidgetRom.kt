package cn.tonglu.app.widget

internal enum class WidgetRom(val allowsPinRequest: Boolean = true) {
    HyperOS(false),
    ColorOS,
    ColorOS16(false),
    OriginOS(false),
    MagicOS,
    Huawei,
    Android,
}

internal val widgetRomProperties = listOf(
    "ro.mi.os.version.name",
    "ro.miui.ui.version.name",
    "ro.build.version.opporom",
    "ro.build.version.oplusrom",
    "ro.vivo.os.version",
    "ro.build.version.magic",
    "ro.build.version.emui",
)

internal fun identifyWidgetRom(manufacturer: String, properties: Map<String, String>): WidgetRom {
    fun hasProperty(name: String) = !properties[name].isNullOrBlank()

    val brand = manufacturer.trim().lowercase()
    val colorOsVersions = listOfNotNull(
        properties["ro.build.version.opporom"],
        properties["ro.build.version.oplusrom"],
    ).filter { it.isNotBlank() }
    return when {
        hasProperty("ro.mi.os.version.name") || hasProperty("ro.miui.ui.version.name") ->
            WidgetRom.HyperOS
        colorOsVersions.isNotEmpty() -> {
            val isRestricted = colorOsVersions.any { version ->
                val major = version.trim().lowercase().removePrefix("coloros").trim()
                    .removePrefix("v").substringBefore('.').toIntOrNull()
                major != null && major >= 16
            }
            if (isRestricted) WidgetRom.ColorOS16 else WidgetRom.ColorOS
        }
        hasProperty("ro.vivo.os.version") -> WidgetRom.OriginOS
        hasProperty("ro.build.version.magic") || brand == "honor" -> WidgetRom.MagicOS
        hasProperty("ro.build.version.emui") -> WidgetRom.Huawei
        brand in setOf("xiaomi", "redmi", "poco") -> WidgetRom.HyperOS
        brand in setOf("oppo", "oneplus", "realme") -> WidgetRom.ColorOS
        brand in setOf("vivo", "iqoo") -> WidgetRom.OriginOS
        brand == "huawei" -> WidgetRom.Huawei
        else -> WidgetRom.Android
    }
}

internal fun hasNewWidgetBinding(before: IntArray, bound: IntArray): Boolean =
    bound.size > before.size && bound.any { it !in before }
