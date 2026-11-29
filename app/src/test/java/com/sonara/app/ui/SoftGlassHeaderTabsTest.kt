package com.sonara.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sonara.app.ui.navigation.NavigationMaterial
import com.sonara.app.ui.navigation.NavigationMaterialSettings
import com.sonara.app.ui.navigation.NavigationStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoftGlassHeaderTabsTest {
    @Test
    fun headerTabsUseMonetPrimaryAndContainerTokensInLightAndDarkThemes() {
        val light = resolveSoftGlassHeaderTabsColors(
            surface = Color(0xFFF8FAF4),
            surfaceContainer = Color(0xFFEEF2E9),
            primary = Color(0xFF2E6C00),
            primaryContainer = Color(0xFFB7F397),
            onSurface = Color(0xFF1A1C18),
        )
        assertEquals(Color(0xFF2E6C00), light.selectedContent)
        assertNotEquals(Color(0xFFEEF2E9), light.surfaceTint)
        assertTrue(light.selectedContainer.green > light.selectedContainer.red)
        assertEquals(0.38f, light.selectedContainer.alpha, .005f)
        assertEquals(0.72f, light.unselectedContent.alpha, .005f)

        val dark = resolveSoftGlassHeaderTabsColors(
            surface = Color(0xFF11140E),
            surfaceContainer = Color(0xFF1D211A),
            primary = Color(0xFF9CD67D),
            primaryContainer = Color(0xFF205107),
            onSurface = Color(0xFFE2E3DC),
        )
        assertEquals(Color(0xFF9CD67D), dark.selectedContent)
        assertNotEquals(Color(0xFF1D211A), dark.surfaceTint)
        assertTrue(dark.selectedContainer.green > dark.selectedContainer.blue)
        assertEquals(0.46f, dark.selectedContainer.alpha, .005f)
    }

    @Test
    fun searchGlassSpecFollowsNavigationMaterialParameters() {
        val hyper = resolveFloatingGlassMaterialSpec(
            NavigationMaterialSettings.defaults(NavigationStyle.HYPER_OS_FLOATING),
            dark = false,
        )
        assertEquals((18f * .24f * 2.44f), hyper.blurRadius.value, .01f)
        assertEquals(0.dp, hyper.refractionAmount)
        assertEquals(0.dp, hyper.refractionHeight)
        assertTrue(hyper.depthEffect)
        assertFalse(hyper.chromaticAberration)
        assertEquals(.42f * .42f, hyper.surfaceAlpha, .001f)
    }
}
