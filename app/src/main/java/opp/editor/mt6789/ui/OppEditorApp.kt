package opp.editor.mt6789.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import opp.editor.mt6789.model.TargetFileType
import opp.editor.mt6789.ui.components.ErrorAlertDialog
import opp.editor.mt6789.ui.components.ExportWarningDialog
import opp.editor.mt6789.ui.components.FlashConfirmDialog
import opp.editor.mt6789.ui.components.PowerRebootHostDialog
import opp.editor.mt6789.ui.components.RebootAfterFlashDialog
import opp.editor.mt6789.ui.components.ResetConfirmDialog
import opp.editor.mt6789.ui.components.SplashIconMetrics
import opp.editor.mt6789.ui.screens.FlashLogScreen
import opp.editor.mt6789.ui.screens.MainScreen
import opp.editor.mt6789.ui.theme.OppEditorTheme
import opp.editor.mt6789.viewmodel.OppEditorViewModel

@Composable
fun OppEditorApp(
  splashIconMetrics: SplashIconMetrics = SplashIconMetrics(),
  splashExited: Boolean = true,
  onSplashFrameReady: () -> Unit = {},
  viewModel: OppEditorViewModel = viewModel(),
) {
  OppEditorTheme {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val openCpuLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
          viewModel.openDocument(context, uri, TargetFileType.MCUPM_IMG)
        }
      }

    val openGpuLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
          viewModel.openDocument(context, uri, TargetFileType.GPUFREQ_KO)
        }
      }

    val openFlashImageLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
          viewModel.pickFlashImage(context, uri)
        }
      }

    val createExportLauncher =
      rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
      ) { uri ->
        if (uri != null) {
          viewModel.exportToUri(context, uri)
        } else {
          viewModel.dismissExportWarning()
        }
      }

    LaunchedEffect(uiState.statusMessage) {
      val msg = uiState.statusMessage
      if (msg != null) {
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
      }
    }

    Box(modifier = Modifier.fillMaxSize()) {
      MainScreen(
        uiState = uiState,
        splashIconMetrics = splashIconMetrics,
        splashExited = splashExited,
        onSplashFrameReady = onSplashFrameReady,
        snackbarHostState = snackbarHostState,
        onSelectTab = viewModel::selectTab,
        onPickCpuFile = { openCpuLauncher.launch(arrayOf("*/*")) },
        onDumpMcupmRoot = viewModel::dumpMcupmFromRoot,
        onPickGpuFile = { openGpuLauncher.launch(arrayOf("*/*")) },
        onSelectCpuCluster = viewModel::selectCpuCluster,
        onSetCpuSyncEnabled = viewModel::setCpuSyncEnabled,
        onUpdateCpuEntry = viewModel::updateCpuEntry,
        onRevertCpuEntry = viewModel::revertCpuEntry,
        onSetGpuSyncEnabled = viewModel::setGpuSyncEnabled,
        onSetGpuAutoVsramEnabled = viewModel::setGpuAutoVsramEnabled,
        onSetFreqStepMhz = viewModel::setFreqStepMhz,
        onUpdateGpuEntry = { index, freqKhz, volt, vsram, posdiv, vaging, syncFreq, syncVsram ->
          viewModel.updateGpuEntry(index, freqKhz, volt, vsram, posdiv, vaging, syncFreq, syncVsram)
        },
        onRevertGpuEntry = viewModel::revertGpuEntry,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onReset = viewModel::requestResetToOriginal,
        onExport = viewModel::requestExport,
        onProbeFlashDevice = viewModel::probeFlashDevice,
        onSelectFlashPartition = viewModel::setFlashPartition,
        onSelectFlashSlotTarget = viewModel::setFlashSlotTarget,
        onPickFlashImage = { openFlashImageLauncher.launch(arrayOf("*/*")) },
        onUseEditorCpuImageForFlash = viewModel::useEditorCpuImageForFlash,
        onRequestFlashWithBackup = { viewModel.requestFlashConfirm(withBackup = true) },
        onRequestFlashWithoutBackup = { viewModel.requestFlashConfirm(withBackup = false) },
        onOpenPowerOptions = viewModel::openPowerOptions,
      )

      AnimatedVisibility(
        visible = uiState.showFlashLogScreen,
        enter =
          fadeIn(tween(durationMillis = 180)) +
            slideInHorizontally(tween(durationMillis = 220)) { it / 6 },
        exit =
          fadeOut(tween(durationMillis = 160)) +
            slideOutHorizontally(tween(durationMillis = 200)) { it / 6 },
      ) {
        FlashLogScreen(
          partition = uiState.flashPartition,
          slotTarget = uiState.flashSlotTarget,
          sourceName = uiState.activeFlashSourceName,
          backupEnabled = uiState.pendingFlashWithBackup,
          logs = uiState.liveFlashLogs,
          isFlashing = uiState.isFlashing,
          flashProgress = uiState.flashProgress,
          lastFlashResult = uiState.lastFlashResult,
          snackbarHostState = snackbarHostState,
          onBack = viewModel::closeFlashLogScreen,
          onReboot = viewModel::requestManualRebootDialog,
        )
      }
    }

    val actionDoc = uiState.activeActionDocument
    if (uiState.showExportWarningDialog && actionDoc != null) {
      ExportWarningDialog(
        suggestedFilename = viewModel.suggestedExportFilename(),
        targetType = actionDoc.targetType,
        modifiedRows = actionDoc.modifiedCount,
        warnings = uiState.exportWarnings,
        onConfirm = {
          val suggested = viewModel.suggestedExportFilename()
          viewModel.beginDocumentExport()
          createExportLauncher.launch(suggested)
        },
        onDismiss = viewModel::dismissExportWarning,
      )
    }

    if (uiState.showResetConfirmDialog && actionDoc != null) {
      ResetConfirmDialog(
        modifiedCount = actionDoc.modifiedCount,
        onConfirm = viewModel::confirmResetToOriginal,
        onDismiss = viewModel::dismissResetDialog,
      )
    }

    if (uiState.showFlashConfirmDialog) {
      FlashConfirmDialog(
        partition = uiState.flashPartition,
        slotTarget = uiState.flashSlotTarget,
        activeSlotDisplay = uiState.deviceSlotInfo.activeSlotDisplay,
        sourceName = uiState.activeFlashSourceName ?: "${uiState.flashPartition.partitionName}.img",
        backupEnabled = uiState.pendingFlashWithBackup,
        onConfirm = { viewModel.executeFlash(context) },
        onDismiss = viewModel::dismissFlashConfirmDialog,
      )
    }

    val lastFlashResult = uiState.lastFlashResult
    var keepRebootAfterFlashMounted by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.showRebootAfterFlashDialog, lastFlashResult) {
      if (uiState.showRebootAfterFlashDialog && lastFlashResult != null) {
        keepRebootAfterFlashMounted = true
      }
    }
    if (keepRebootAfterFlashMounted && lastFlashResult != null) {
      RebootAfterFlashDialog(
        visible = uiState.showRebootAfterFlashDialog,
        result = lastFlashResult,
        onRebootNow = viewModel::rebootDeviceNow,
        onLater = viewModel::dismissRebootAfterFlashDialog,
        onExitFinished = { keepRebootAfterFlashMounted = false },
      )
    }

    val isPowerFlowOpen = uiState.showRebootVariantsDialog || uiState.pendingPowerRebootTarget != null
    var keepPowerHostMounted by remember { mutableStateOf(false) }
    LaunchedEffect(isPowerFlowOpen) {
      if (isPowerFlowOpen) {
        keepPowerHostMounted = true
      }
    }
    if (keepPowerHostMounted) {
      PowerRebootHostDialog(
        showOptions = uiState.showRebootVariantsDialog,
        pendingTarget = uiState.pendingPowerRebootTarget,
        onSelectTarget = viewModel::requestPowerReboot,
        onConfirmReboot = viewModel::confirmPowerReboot,
        onDismissConfirm = viewModel::dismissPowerRebootDialog,
        onDismissOptions = viewModel::dismissPowerOptions,
        onExitFinished = { keepPowerHostMounted = false },
      )
    }

    uiState.errorDialog?.let { err ->
      ErrorAlertDialog(
        error = err,
        onDismiss = viewModel::dismissErrorDialog,
      )
    }
  }
}
