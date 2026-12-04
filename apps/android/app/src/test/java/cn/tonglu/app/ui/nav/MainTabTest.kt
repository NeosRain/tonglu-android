package cn.tonglu.app.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class MainTabTest {
    @Test fun keepsHomeForTheOldFirstSlot() {
        assertEquals(MainTab.Home, restoreMainTab("0", communityAvailable = true))
    }

    @Test fun mapsTheRetiredLearningTabToHome() {
        assertEquals(MainTab.Home, restoreMainTab("1", communityAvailable = true))
        assertEquals(MainTab.Home, restoreMainTab("学习", communityAvailable = false))
    }

    @Test fun interpretsTheOldThirdSlotWithCommunityEnabled() {
        assertEquals(MainTab.Community, restoreMainTab("2", communityAvailable = true))
    }

    @Test fun interpretsTheOldThirdSlotWithCommunityDisabled() {
        assertEquals(MainTab.Profile, restoreMainTab("2", communityAvailable = false))
    }

    @Test fun keepsProfileFromTheOldFourthSlot() {
        assertEquals(MainTab.Profile, restoreMainTab("3", communityAvailable = false))
    }

    @Test fun fallsBackToHomeForAnUnavailableSavedCommunityTab() {
        assertEquals(MainTab.Home, restoreMainTab(MainTab.Community.name, communityAvailable = false))
    }

    @Test fun restoresBooksByNameWithOrWithoutCommunity() {
        assertEquals(MainTab.Books, restoreMainTab(MainTab.Books.name, communityAvailable = true))
        assertEquals(MainTab.Books, restoreMainTab(MainTab.Books.name, communityAvailable = false))
    }

    @Test fun excludesCommunityFromPagerWhenDisabled() {
        assertEquals(listOf(MainTab.Home, MainTab.Books, MainTab.Profile), mainTabs(communityAvailable = false))
    }
}
