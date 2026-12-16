package com.example.ui.info

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.shizuku.ShizukuLiveState
import com.example.data.shizuku.ShizukuManager
import com.example.ui.components.GfxBackButton
import com.example.ui.components.GfxSurfaceCard
import com.example.ui.theme.GfxBackground
import com.example.ui.theme.GfxColors
import com.example.ui.theme.GfxRadii
import com.example.ui.theme.GfxTextStyles
import com.example.ui.theme.gfxString
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ShizukuDiagnosticsUiState(
    val liveState: ShizukuLiveState = ShizukuLiveState(),
    val isRunningCheck: Boolean = false,
    val idCommandOutput: String? = null
)

@HiltViewModel
class ShizukuDiagnosticsViewModel @Inject constructor(
    private val shizukuManager: ShizukuManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ShizukuDiagnosticsUiState(liveState = shizukuManager.liveState.value)
    )
    val uiState: StateFlow<ShizukuDiagnosticsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            shizukuManager.liveState.collectLatest { state ->
                _uiState.update { it.copy(liveState = state) }
            }
        }
        recheckAndRunId()
    }

    fun refreshOnly() {
        shizukuManager.refreshStatus()
    }

    fun recheckAndRunId() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningCheck = true) }
            shizukuManager.recheckAndBind()
            val result = shizukuManager.execShell("id")
            val text = result.fold(
                onSuccess = { exec ->
                    buildString {
                        append("exitCode=${exec.exitCode}")
                        if (exec.stdout.isNotBlank()) append("\nstdout: ${exec.stdout.trim()}")
                        if (exec.stderr.isNotBlank()) append("\nstderr: ${exec.stderr.trim()}")
                    }
                },
                onFailure = { err ->
                    "${err.javaClass.simpleName}: ${err.message ?: "Error"}"
                }
            )
            shizukuManager.refreshStatus()
            _uiState.update {
                it.copy(
                    isRunningCheck = false,
                    idCommandOutput = text
                )
            }
        }
    }

    fun openShizukuApp() {
        shizukuManager.openShizukuAppOrStore()
    }

    fun requestPermission() {
        shizukuManager.requestPermission()
    }
}

@Composable
fun ShizukuDiagnosticsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ShizukuDiagnosticsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val live = uiState.liveState

    BackHandler(onBack = onBack)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshOnly()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    GfxBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GfxBackButton(onClick = onBack, testTag = "shizuku_diag_back_button")
                    Text(
                        text = gfxString(R.string.shizuku_diag_title),
                        style = GfxTextStyles.SectionTitle,
                        color = GfxColors.TextPrimary
                    )
                }

                OutlinedButton(
                    onClick = viewModel::recheckAndRunId,
                    enabled = !uiState.isRunningCheck,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("shizuku_diag_recheck_button"),
                    shape = RoundedCornerShape(GfxRadii.Button),
                    border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GfxColors.AccentSky)
                ) {
                    Text(text = gfxString(R.string.verifier_action_recheck))
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    GfxSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = gfxString(R.string.shizuku_diag_live_section),
                            style = GfxTextStyles.CardTitle,
                            color = GfxColors.AccentSky
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        DiagnosticRow(
                            key = gfxString(R.string.shizuku_diag_ping_binder),
                            value = live.binderAlive.toString(),
                            valueColor = if (live.binderAlive) GfxColors.StatusVerified else GfxColors.StatusFailed
                        )
                        DiagnosticRow(
                            key = gfxString(R.string.shizuku_diag_pre_v11),
                            value = live.preV11.toString()
                        )
                        DiagnosticRow(
                            key = gfxString(R.string.shizuku_diag_version),
                            value = live.shizukuVersion?.let { "v$it" } ?: "—"
                        )
                        DiagnosticRow(
                            key = gfxString(R.string.shizuku_diag_server_uid),
                            value = when (live.serverUid) {
                                2000 -> "2000 (shell)"
                                0 -> "0 (root)"
                                null -> "—"
                                else -> live.serverUid.toString()
                            }
                        )
                        DiagnosticRow(
                            key = gfxString(R.string.shizuku_diag_permission),
                            value = when {
                                !live.binderAlive -> "NOT_CHECKED"
                                live.permissionGranted -> "GRANTED"
                                else -> "DENIED"
                            },
                            valueColor = if (live.permissionGranted) GfxColors.StatusVerified else GfxColors.StatusPartial
                        )
                        DiagnosticRow(
                            key = gfxString(R.string.shizuku_diag_userservice),
                            value = live.userServiceConnected.toString(),
                            valueColor = if (live.userServiceConnected) GfxColors.StatusVerified else GfxColors.StatusPartial
                        )
                        DiagnosticRow(
                            key = gfxString(R.string.shizuku_diag_last_error),
                            value = live.lastException ?: gfxString(R.string.shizuku_diag_none),
                            valueColor = if (live.lastException != null) GfxColors.StatusFailed else GfxColors.TextSecondary
                        )
                    }
                }

                item {
                    GfxSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = gfxString(R.string.shizuku_diag_id_section),
                            style = GfxTextStyles.CardTitle,
                            color = GfxColors.AccentSky
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.idCommandOutput ?: gfxString(R.string.shizuku_diag_not_run),
                            style = GfxTextStyles.Helper,
                            color = GfxColors.TextPrimary,
                            modifier = Modifier.testTag("shizuku_diag_id_output")
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = viewModel::recheckAndRunId,
                                enabled = !uiState.isRunningCheck,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("shizuku_diag_run_id_button"),
                                shape = RoundedCornerShape(GfxRadii.Button),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GfxColors.AccentSky,
                                    contentColor = GfxColors.OnAccentDark
                                )
                            ) {
                                Text(
                                    text = gfxString(R.string.shizuku_diag_run_id),
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = viewModel::openShizukuApp,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("shizuku_diag_open_app_button"),
                                shape = RoundedCornerShape(GfxRadii.Button),
                                border = BorderStroke(1.dp, GfxColors.BorderSubtle),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = GfxColors.TextPrimary)
                            ) {
                                Text(text = gfxString(R.string.verifier_action_open_shizuku))
                            }
                        }

                        if (live.binderAlive && !live.preV11 && !live.permissionGranted) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = viewModel::requestPermission,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("shizuku_diag_request_perm_button"),
                                shape = RoundedCornerShape(GfxRadii.Button),
                                border = BorderStroke(1.dp, GfxColors.AccentSky.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = GfxColors.AccentSky)
                            ) {
                                Text(text = gfxString(R.string.verifier_action_grant_shizuku))
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    key: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = GfxColors.TextPrimary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = key,
            style = GfxTextStyles.Helper,
            color = GfxColors.TextSecondary,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = GfxTextStyles.Helper,
            color = valueColor,
            fontWeight = FontWeight.SemiBold
        )
    }
}
