package com.example

import android.content.Context
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.game.GameDetector
import com.example.data.preferences.GfxPreferencesRepository
import com.example.data.shizuku.ShizukuManager
import com.example.data.texture.TextureBackupStore
import com.example.domain.engine.LightModeApplier
import com.example.domain.engine.SettingsVerifier
import com.example.domain.engine.ShizukuTextureEngine
import com.example.ui.editor.EditorScreen
import com.example.ui.editor.EditorViewModel
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.GfxLiteTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EditorUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    private fun createEditorDependencies(): Pair<EditorViewModel, WindowSizeClass> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { tempFolder.newFile("editor_test_prefs.preferences_pb") }
        )
        val prefsRepo = GfxPreferencesRepository(dataStore, json)
        val shizukuManager = ShizukuManager(context)
        val lightModeApplier = LightModeApplier(shizukuManager)
        val backupStore = TextureBackupStore(context, json)
        val textureEngine = ShizukuTextureEngine(context, shizukuManager, backupStore)
        val gameDetector = GameDetector(context)
        val verifier = SettingsVerifier(
            context = context,
            shizukuManager = shizukuManager,
            lightModeApplier = lightModeApplier,
            textureBackend = textureEngine,
            gameDetector = gameDetector,
            prefsRepo = prefsRepo
        )
        val viewModel = EditorViewModel(
            context = context,
            gameDetector = gameDetector,
            prefsRepo = prefsRepo,
            shizukuManager = shizukuManager,
            lightModeApplier = lightModeApplier,
            settingsVerifier = verifier
        )
        val windowSizeClass = WindowSizeClass.calculateFromSize(DpSize(900.dp, 450.dp))
        return viewModel to windowSizeClass
    }

    @Test
    fun `editor tabs switch cleanly between Texture and Light Mode`() {
        val (viewModel, windowSizeClass) = createEditorDependencies()

        composeTestRule.setContent {
            GfxLiteTheme(language = AppLanguage.ARABIC) {
                EditorScreen(
                    packageName = "com.dts.freefireth",
                    windowSizeClass = windowSizeClass,
                    onBack = {},
                    viewModel = viewModel
                )
            }
        }
        composeTestRule.waitForIdle()

        // Default tab is Texture
        composeTestRule.onNodeWithTag("texture_level_slider").assertIsDisplayed()
        composeTestRule.onNodeWithTag("texture_save_button").performScrollTo().assertIsDisplayed()

        // Switch to Light Mode tab
        composeTestRule.onNodeWithTag("editor_tab_light").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("light_resolution_slider").assertIsDisplayed()
        composeTestRule.onNodeWithTag("light_save_button").performScrollTo().assertIsDisplayed()

        // Switch back to Texture tab
        composeTestRule.onNodeWithTag("editor_tab_texture").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("texture_level_slider").assertIsDisplayed()
    }

    @Test
    fun `preset switching updates texture level and sharp toggles`() {
        val (viewModel, windowSizeClass) = createEditorDependencies()

        composeTestRule.setContent {
            GfxLiteTheme(language = AppLanguage.ARABIC) {
                EditorScreen(
                    packageName = "com.dts.freefireth",
                    windowSizeClass = windowSizeClass,
                    onBack = {},
                    viewModel = viewModel
                )
            }
        }
        composeTestRule.waitForIdle()

        // Select Retro preset -> level 2, sharpPixels=true, sharpDistance=false
        composeTestRule.onNodeWithTag("preset_chip_retro").performClick()
        composeTestRule.waitForIdle()
        val retroSettings = viewModel.uiState.value.settings
        assertEquals(2, retroSettings.textureLevel)
        assertTrue(retroSettings.sharpPixels)
        assertFalse(retroSettings.sharpDistance)

        // Select Full Blocks preset -> level 3, sharpPixels=true, sharpDistance=true
        composeTestRule.onNodeWithTag("preset_chip_full_blocks").performClick()
        composeTestRule.waitForIdle()
        val blocksSettings = viewModel.uiState.value.settings
        assertEquals(3, blocksSettings.textureLevel)
        assertTrue(blocksSettings.sharpPixels)
        assertTrue(blocksSettings.sharpDistance)
    }

    @Test
    fun `light mode save flow triggers verification report bottom sheet`() {
        val (viewModel, windowSizeClass) = createEditorDependencies()

        composeTestRule.setContent {
            GfxLiteTheme(language = AppLanguage.ARABIC) {
                EditorScreen(
                    packageName = "com.dts.freefireth",
                    windowSizeClass = windowSizeClass,
                    onBack = {},
                    viewModel = viewModel
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("editor_tab_light").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("fps_option_60").performClick()
        composeTestRule.waitForIdle()
        assertEquals(60, viewModel.uiState.value.settings.fpsLimit)

        composeTestRule.onNodeWithTag("light_save_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithTag("verifier_close_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("verifier_close_button").assertIsDisplayed()
        assertNotNull(viewModel.uiState.value.verificationReport)
    }
}
