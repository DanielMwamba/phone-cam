package com.phonecam.app.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.phonecam.app.BuildConfig
import com.phonecam.app.R
import com.phonecam.app.settings.Lens
import com.phonecam.app.settings.StreamSettings
import com.phonecam.app.stream.StreamSession
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val restartMessage = stringResource(R.string.settings_restart_needed)
    val restartAction = stringResource(R.string.action_restart_now)
    LaunchedEffect(viewModel) {
        viewModel.restartNeeded.collect {
            val result = snackbar.showSnackbar(restartMessage, restartAction, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) viewModel.restartNow()
        }
    }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.cd_back))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(bottom = 24.dp)) {
                SettingsContent(state, viewModel)
            }
        }
    }
}

@Composable
private fun SettingsContent(state: SettingsUiState, viewModel: SettingsViewModel) {
    val s = state.settings
    SectionHeader(stringResource(R.string.settings_video))
    SettingRow(Icons.Outlined.HighQuality, stringResource(R.string.settings_resolution)) {
        Segmented(state.resolutions, s.resolution, { it.label }, viewModel::setResolution)
    }
    SettingRow(
        Icons.Outlined.Timer,
        stringResource(R.string.settings_frame_rate),
        supporting = stringResource(R.string.settings_frame_rate_max, state.fpsChoices.max()),
    ) {
        Segmented(state.fpsChoices, s.fps, { it.toString() }, viewModel::setFps)
    }
    BitrateRow(s.bitrateMbps, viewModel::setBitrateMbps)

    if (state.lenses.size > 1) {
        SectionHeader(stringResource(R.string.settings_camera))
        SettingRow(Icons.Outlined.Cameraswitch, stringResource(R.string.settings_lens)) {
            Segmented(state.lenses, s.lens, { lensLabel(it) }, viewModel::setLens)
        }
    }

    SectionHeader(stringResource(R.string.settings_audio))
    SettingRow(
        Icons.Outlined.Mic,
        stringResource(R.string.settings_microphone),
        supporting = stringResource(R.string.settings_microphone_hint),
    ) {
        Switch(checked = s.microphone, onCheckedChange = viewModel::setMicrophone)
    }

    SectionHeader(stringResource(R.string.settings_display))
    SettingRow(
        Icons.Outlined.Timeline,
        stringResource(R.string.settings_latency),
        supporting = stringResource(R.string.settings_latency_hint),
    ) {
        Switch(checked = s.showLatency, onCheckedChange = viewModel::setShowLatency)
    }
    SettingRow(
        Icons.Outlined.LightMode,
        stringResource(R.string.settings_keep_screen_on),
        supporting = stringResource(R.string.settings_keep_screen_on_hint),
    ) {
        Switch(checked = s.keepScreenOn, onCheckedChange = viewModel::setKeepScreenOn)
    }

    SectionHeader(stringResource(R.string.settings_about))
    SettingRow(
        Icons.Outlined.Lan,
        stringResource(R.string.settings_ports),
        supporting = stringResource(R.string.settings_ports_value, StreamSession.PCAM_PORT, StreamSession.RAW_PORT),
    )
    SettingRow(Icons.Outlined.Info, stringResource(R.string.settings_version), supporting = BuildConfig.VERSION_NAME)
}

/** Slider shows the value while dragging, saves once on release (one DataStore write, one hint). */
@Composable
private fun BitrateRow(saved: Int, onSave: (Int) -> Unit) {
    var dragging by remember(saved) { mutableFloatStateOf(saved.toFloat()) }
    val range = StreamSettings.BITRATE_RANGE_MBPS
    SettingRow(
        Icons.Outlined.Speed,
        stringResource(R.string.settings_bitrate),
        supporting = stringResource(R.string.settings_bitrate_hint, dragging.roundToInt()),
    ) {
        Slider(
            value = dragging,
            onValueChange = { dragging = it },
            onValueChangeFinished = { onSave(dragging.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            // Continuous track (no 17 tick dots); the value is rounded to whole Mbps.
            modifier = Modifier.width(200.dp),
        )
    }
}

@Composable
private fun lensLabel(lens: Lens) = stringResource(if (lens == Lens.BACK) R.string.lens_back else R.string.lens_front)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Segmented(options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { Text(label(option)) }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    supporting: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = supporting?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null) },
        trailingContent = trailing,
    )
}
