package com.keneni.finance

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.keneni.finance.data.preferences.UserPreferencesRepository
import com.keneni.finance.security.PopupTemplate
import com.keneni.finance.sms.VerifyReasonPopupActivity
import com.keneni.finance.ui.components.resolvePopupTemplateStyle
import com.keneni.finance.ui.util.V117Localization
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class V122PopupTemplatesTest {

    private lateinit var context: Context
    private lateinit var tempFile: File
    private lateinit var storeScope: CoroutineScope
    private lateinit var prefsRepo: UserPreferencesRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempFile = File.createTempFile("popup_templates_prefs_", ".preferences_pb")
        storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStore = PreferenceDataStoreFactory.create(scope = storeScope) { tempFile }
        prefsRepo = UserPreferencesRepository(dataStore)
    }

    @After
    fun tearDown() {
        storeScope.cancel()
        tempFile.delete()
    }

    @Test
    fun defaultTemplate_isGlassMorphism() = runTest {
        val prefs = prefsRepo.userPreferences.first()
        assertEquals(PopupTemplate.GLASS_MORPHISM, prefs.verifyPopupTemplate)
        assertEquals(PopupTemplate.DEFAULT, prefs.verifyPopupTemplate)
    }

    @Test
    fun saveAndLoadRoundTrip_persistsAllFiveTemplates() = runTest {
        assertEquals(5, PopupTemplate.entries.size)
        PopupTemplate.entries.forEach { template ->
            prefsRepo.setVerifyPopupTemplate(template)
            val loaded = prefsRepo.userPreferences.first().verifyPopupTemplate
            assertEquals("Expected round-trip persistence for $template", template, loaded)
        }
    }

    @Test
    fun unknownStoredValue_fallsBackToGlassMorphism() = runTest {
        val tempFile2 = File.createTempFile("popup_templates_unknown_", ".preferences_pb")
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val dataStore2 = PreferenceDataStoreFactory.create(scope = scope2) { tempFile2 }
            val repo2 = UserPreferencesRepository(dataStore2)
            val key = stringPreferencesKey("verify_popup_template")

            dataStore2.edit { it[key] = "NON_EXISTENT_FUTURE_TEMPLATE" }
            assertEquals(PopupTemplate.GLASS_MORPHISM, repo2.userPreferences.first().verifyPopupTemplate)

            dataStore2.edit { it[key] = "   " }
            assertEquals(PopupTemplate.GLASS_MORPHISM, repo2.userPreferences.first().verifyPopupTemplate)

            assertEquals(PopupTemplate.GLASS_MORPHISM, PopupTemplate.fromStorageKey(null))
            assertEquals(PopupTemplate.GLASS_MORPHISM, PopupTemplate.fromStorageKey(""))
            assertEquals(PopupTemplate.GLASS_MORPHISM, PopupTemplate.fromStorageKey("invalid"))
            assertEquals(PopupTemplate.CYBER_WIRE, PopupTemplate.fromStorageKey("cyber_wire"))
        } finally {
            scope2.cancel()
            tempFile2.delete()
        }
    }

    @Test
    fun createTestIntent_carriesTemplateOverrideWhenSpecified() {
        val defaultIntent = VerifyReasonPopupActivity.createTestIntent(context)
        assertTrue(defaultIntent.getBooleanExtra(VerifyReasonPopupActivity.EXTRA_IS_TEST_POPUP, false))
        assertNull(defaultIntent.getStringExtra(VerifyReasonPopupActivity.EXTRA_TEMPLATE_OVERRIDE))

        PopupTemplate.entries.forEach { template ->
            val intent = VerifyReasonPopupActivity.createTestIntent(context, template)
            assertTrue(intent.getBooleanExtra(VerifyReasonPopupActivity.EXTRA_IS_TEST_POPUP, false))
            assertEquals(
                template.storageKey,
                intent.getStringExtra(VerifyReasonPopupActivity.EXTRA_TEMPLATE_OVERRIDE)
            )
        }
    }

    @Test
    fun resolvePopupTemplateStyle_glassAlwaysDarkAndOthersAdaptToTheme() {
        val glassDark = resolvePopupTemplateStyle(PopupTemplate.GLASS_MORPHISM, isDarkTheme = true, isIncoming = true)
        val glassLight = resolvePopupTemplateStyle(PopupTemplate.GLASS_MORPHISM, isDarkTheme = false, isIncoming = true)
        assertEquals(glassDark.amountTextColor, glassLight.amountTextColor)
        assertTrue(glassDark.showGlassOrbsAndGoldRings)
        assertTrue(glassLight.showGlassOrbsAndGoldRings)
        assertTrue(glassDark.enableWindowBlurBehind)

        // Holo-Grid adapts to light/dark with left accent bar & monospace tabular numerals
        val holoDark = resolvePopupTemplateStyle(PopupTemplate.HOLO_GRID, isDarkTheme = true, isIncoming = true)
        val holoLight = resolvePopupTemplateStyle(PopupTemplate.HOLO_GRID, isDarkTheme = false, isIncoming = true)
        assertFalse(holoDark.amountTextColor == holoLight.amountTextColor)
        assertTrue(holoDark.leftAccentBarColor != null)
        assertTrue(holoDark.useTabularNumerals)

        // Aurora Ribbon adapts with gradient confirm pill
        val auroraIn = resolvePopupTemplateStyle(PopupTemplate.AURORA_RIBBON, isDarkTheme = true, isIncoming = true)
        val auroraOut = resolvePopupTemplateStyle(PopupTemplate.AURORA_RIBBON, isDarkTheme = true, isIncoming = false)
        assertTrue(auroraIn.confirmGradient != null)
        assertFalse(auroraIn.accent == auroraOut.accent)

        // Daylight Frost has top inner sheen & blur behind
        val daylightLight = resolvePopupTemplateStyle(PopupTemplate.DAYLIGHT_FROST, isDarkTheme = false, isIncoming = true)
        assertTrue(daylightLight.topInnerSheenAlpha > 0f)
        assertTrue(daylightLight.enableWindowBlurBehind)
        assertEquals(Color.White, daylightLight.confirmTextColor)

        // Cyber Wire has inset hairline & outer bloom
        val cyberDark = resolvePopupTemplateStyle(PopupTemplate.CYBER_WIRE, isDarkTheme = true, isIncoming = true)
        assertTrue(cyberDark.showCyberInnerHairline)
        assertTrue(cyberDark.cyberOuterBloomColor != null)
        assertTrue(cyberDark.confirmBoldMono)
    }

    @Test
    fun versionRemains122Code23_andTemplateStringsExistInAllLanguages() {
        assertEquals("com.keneni.finance", BuildConfig.APPLICATION_ID)
        assertEquals("1.2.2", BuildConfig.VERSION_NAME)
        assertEquals(23, BuildConfig.VERSION_CODE)
        assertEquals(23, FinanceApplication.CURRENT_APP_VERSION_CODE)

        listOf("en", "am", "om").forEach { lang ->
            val loc = V117Localization.get(lang)
            assertTrue(loc.popupTemplateSectionTitle.isNotBlank())
            assertTrue(loc.popupTemplateSectionDesc.isNotBlank())
            assertTrue(loc.popupTemplateDefaultSuffix.isNotBlank())
            assertTrue(loc.popupTemplatePreviewLabel.isNotBlank())
            assertTrue(loc.popupTemplateTestShortButton.isNotBlank())
        }
    }
}
