package com.phonecam.app.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.phonecam.app.R
import kotlinx.coroutines.launch

/** Landscape Home: picture on the left, control panel (296dp, as in the design) on the right. */
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.address_copied)

    KeepScreenOn(state.isRunning && state.settings.keepScreenOn)

    // Surface, not a plain background: it also sets the content colour (onSurface) for the text.
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxSize()) {
                VideoArea(
                    state = state,
                    onTextureAvailable = viewModel::attachPreview,
                    onTextureDestroyed = viewModel::detachPreview,
                    onTorch = viewModel::setTorch,
                    onSwitchLens = viewModel::switchLens,
                    onZoom = viewModel::setZoom,
                    onFocus = viewModel::focusAt,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                ControlPanel(
                    state = state,
                    onStart = viewModel::start,
                    onStop = viewModel::stop,
                    onOpenSettings = onOpenSettings,
                    onAddressCopied = { scope.launch { snackbar.showSnackbar(copiedMessage) } },
                    modifier = Modifier
                        .width(PANEL_WIDTH)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End + WindowInsetsSides.Vertical)),
                )
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}

private val PANEL_WIDTH = 296.dp

/** Keeps the screen on while [enabled]; the stream itself does not need it (it survives a lock). */
@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}
