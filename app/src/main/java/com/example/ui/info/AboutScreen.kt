package com.example.ui.info

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.BuildConfig
import com.example.R
import com.example.core.AppConfig
import com.example.ui.components.GfxBackButton
import com.example.ui.components.GfxSurfaceCard
import com.example.ui.theme.GfxBackground
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.gfxString
import kotlinx.coroutines.launch

@Composable
fun AboutAndBackupScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AboutBackupViewModel = hiltViewModel()
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val exportSuccessTpl = gfxString(R.string.backup_export_success, 0).replace("0", "%d")
    val importSuccessTpl = gfxString(R.string.backup_import_success, 0).replace("0", "%d")
    val ioErrorTpl = gfxString(R.string.backup_io_error, "%s")

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportToUri(uri) { result ->
                coroutineScope.launch {
                    result.fold(
                        onSuccess = { count ->
                            snackbarHostState.showSnackbar(String.format(exportSuccessTpl, count))
                        },
                        onFailure = { err ->
                            snackbarHostState.showSnackbar(String.format(ioErrorTpl, err.message ?: "Error"))
                        }
                    )
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importFromUri(uri) { result ->
                coroutineScope.launch {
                    result.fold(
                        onSuccess = { count ->
                            snackbarHostState.showSnackbar(String.format(importSuccessTpl, count))
                        },
                        onFailure = { err ->
                            snackbarHostState.showSnackbar(String.format(ioErrorTpl, err.message ?: "Error"))
                        }
                    )
                }
            }
        }
    }

    BackHandler(onBack = onBack)

    GfxBackground(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GfxBackButton(onClick = onBack, testTag = "about_back_button")
                    Text(
                        text = "${gfxString(R.string.nav_about)} — ${AppConfig.APP_NAME}",
                        style = GfxTextStyles.SectionTitle,
                        color = GfxColors.TextPrimary
                    )
                }

                // App identity & version card
                GfxSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_gfx_logo),
                            contentDescription = AppConfig.APP_NAME,
                            modifier = Modifier.size(44.dp)
                        )
                        Column {
                            Text(
                                text = AppConfig.APP_NAME,
                                style = GfxTextStyles.SectionTitle,
                                color = GfxColors.TextPrimary
                            )
                            Text(
                                text = "${gfxString(R.string.about_version_label)}: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                style = GfxTextStyles.Helper,
                                color = GfxColors.TextSecondary
                            )
                        }
                    }
                }

                // SAF Export / Import JSON Settings
                GfxSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = gfxString(R.string.backup_section_title),
                        style = GfxTextStyles.CardTitle,
                        color = GfxColors.AccentSky
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = gfxString(R.string.backup_section_desc),
                        style = GfxTextStyles.Helper,
                        color = GfxColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { exportLauncher.launch("gfx_lite_settings.json") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_settings_json_button"),
                            shape = RoundedCornerShape(GfxRadii.Button),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GfxColors.AccentSky,
                                contentColor = GfxColors.OnAccentDark
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = gfxString(R.string.backup_export_btn),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("import_settings_json_button"),
                            shape = RoundedCornerShape(GfxRadii.Button),
                            border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GfxColors.TextPrimary)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = gfxString(R.string.backup_import_btn),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Known Limitations card (honesty & transparency)
                GfxSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = gfxString(R.string.about_limitations_title),
                        style = GfxTextStyles.CardTitle,
                        color = GfxColors.PremiumGold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val limitations = listOf(
                        gfxString(R.string.about_playtime_limitation),
                        gfxString(R.string.about_limitation_texture),
                        gfxString(R.string.about_limitation_cmd),
                        gfxString(R.string.about_limitation_fps),
                        gfxString(R.string.about_limitation_affiliation),
                        gfxString(R.string.consent_texture_warning)
                    )
                    limitations.forEachIndexed { idx, line ->
                        Text(
                            text = "• $line",
                            style = GfxTextStyles.Helper,
                            color = GfxColors.TextSecondary
                        )
                        if (idx != limitations.lastIndex) {
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
            )
        }
    }
}
