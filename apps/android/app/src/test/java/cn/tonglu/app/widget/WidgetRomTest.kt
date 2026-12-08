package cn.tonglu.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRomTest {
    @Test
    fun xiaomiFamilyUsesManualGuide() {
        for (brand in listOf("Xiaomi", " Redmi ", "POCO")) {
            val rom = identifyWidgetRom(brand, emptyMap())
            assertEquals(WidgetRom.HyperOS, rom)
            assertFalse(rom.allowsPinRequest)
        }
    }

    @Test
    fun hyperOsPropertyIdentifiesRomWithUnknownManufacturer() {
        assertEquals(WidgetRom.HyperOS, identifyWidgetRom("unknown", mapOf("ro.mi.os.version.name" to "OS4.0")))
    }

    @Test
    fun colorOs16AndLaterUseManualGuide() {
        for (version in listOf("V16.0.0", "ColorOS V17.0", "16")) {
            val rom = identifyWidgetRom("OPPO", mapOf("ro.build.version.opporom" to version))
            assertEquals(WidgetRom.ColorOS16, rom)
            assertFalse(rom.allowsPinRequest)
        }
    }

    @Test
    fun earlierColorOsMayRequestPin() {
        val rom = identifyWidgetRom("OPPO", mapOf("ro.build.version.opporom" to "V15.0.0"))
        assertEquals(WidgetRom.ColorOS, rom)
        assertTrue(rom.allowsPinRequest)
    }

    @Test
    fun onePlusUsesOplusVersionWhenPresent() {
        assertEquals(WidgetRom.ColorOS16,
            identifyWidgetRom("OnePlus", mapOf("ro.build.version.oplusrom" to "V16.0.0")))
    }

    @Test
    fun missingColorOsVersionPreservesPinOnRecognizedManufacturers() {
        for (brand in listOf("OPPO", "OnePlus", "realme")) {
            val rom = identifyWidgetRom(brand, mapOf("ro.build.version.opporom" to " "))
            assertEquals(WidgetRom.ColorOS, rom)
            assertTrue(rom.allowsPinRequest)
        }
    }

    @Test
    fun vivoFamilyUsesManualGuide() {
        for (brand in listOf("vivo", "iQOO")) {
            val rom = identifyWidgetRom(brand, emptyMap())
            assertEquals(WidgetRom.OriginOS, rom)
            assertFalse(rom.allowsPinRequest)
        }
        assertEquals(WidgetRom.OriginOS, identifyWidgetRom("unknown", mapOf("ro.vivo.os.version" to "6")))
    }

    @Test
    fun magicOsWinsWhenHuaweiMarkersAreAlsoPresent() {
        val rom = identifyWidgetRom("HUAWEI", mapOf(
            "ro.build.version.magic" to "10.0",
            "ro.build.version.emui" to "EmotionUI_10.0",
        ))
        assertEquals(WidgetRom.MagicOS, rom)
        assertTrue(rom.allowsPinRequest)
    }

    @Test
    fun honorManufacturerUsesMagicOsGuideWithoutRomProperty() {
        assertEquals(WidgetRom.MagicOS, identifyWidgetRom("HONOR", emptyMap()))
    }

    @Test
    fun huaweiUsesOwnGuide() {
        assertEquals(WidgetRom.Huawei, identifyWidgetRom("HUAWEI", emptyMap()))
    }

    @Test
    fun stockAndroidMayRequestPin() {
        val rom = identifyWidgetRom("Google", emptyMap())
        assertEquals(WidgetRom.Android, rom)
        assertTrue(rom.allowsPinRequest)
    }
}
