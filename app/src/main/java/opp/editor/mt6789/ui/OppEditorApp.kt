package opp.editor.mt6789.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import opp.editor.mt6789.model.TargetFileType
import opp.editor.mt6789.ui.components.ErrorAlertDialog
import opp.editor.mt6789.ui.components.ExportWarningDialog
import opp.editor.mt6789.ui.components.FlashConfirmDialog
import opp.editor.mt6789.ui.components.RebootAfterFlashDialog
import opp.editor.mt6789.ui.components.ResetConfirmDialog
import opp.editor.mt6789.ui.screens.MainScreen
import opp.editor.mt6789.ui.theme.OppEditorTheme
import opp.editor.mt6789.viewmodel.OppEditorViewModel

@Composable
fun OppEditorApp(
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
        }
      }

    LaunchedEffect(uiState.statusMessage) {
      val msg = uiState.statusMessage
      if (msg != null) {
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
      }
    }

    MainScreen(
      uiState = uiState,
      snackbarHostState = snackbarHostState,
      onSelectTab = viewModel::selectTab,
      onPickCpuFile = { openCpuLauncher.launch(arrayOf("*/*")) },
      onDumpMcupmRoot = viewModel::dumpMcupmFromRoot,
      onPickGpuFile = { openGpuLauncher.launch(arrayOf("*/*")) },
      onSelectCpuCluster = viewModel::selectCpuCluster,
      onUpdateCpuEntry = viewModel::updateCpuEntry,
      onApplyBulkCpuVoltOffset = viewModel::applyBulkCpuVoltOffset,
      onRevertCpuEntry = viewModel::revertCpuEntry,
      onUpdateGpuEntry = viewModel::updateGpuEntry,
      onApplyBulkGpuVoltOffset = viewModel::applyBulkGpuVoltOffset,
      onRevertGpuEntry = viewModel::revertGpuEntry,
      onUndo = viewModel::undo,
      onReset = viewModel::requestResetToOriginal,
      onExport = viewModel::requestExport,
      onOpenFlasherShortcut = viewModel::openFlasherFromActiveEditor,
      onProbeFlashDevice = viewModel::probeFlashDevice,
      onRefreshBackups = viewModel::refreshBackups,
      onRestoreBackup = viewModel::selectBackupForRestore,
      onSelectFlashPartition = viewModel::setFlashPartition,
      onSelectFlashSlotTarget = viewModel::setFlashSlotTarget,
      onPickFlashImage = { openFlashImageLauncher.launch(arrayOf("*/*")) },
      onUseEditorCpuImageForFlash = viewModel::useEditorCpuImageForFlash,
      onRequestFlashWithBackup = { viewModel.requestFlashConfirm(withBackup = true) },
      onRequestFlashWithoutBackup = { viewModel.requestFlashConfirm(withBackup = false) },
      onRequestManualReboot = viewModel::requestManualRebootDialog,
    )

    val activeDoc = uiState.document
    if (uiState.showExportWarningDialog && activeDoc != null) {
      ExportWarningDialog(
        suggestedFilename = viewModel.suggestedExportFilename(),
        targetType = activeDoc.targetType,
        modifiedRows = activeDoc.modifiedCount,
        warnings = uiState.exportWarnings,
        onConfirm = {
          viewModel.dismissExportWarning()
          createExportLauncher.launch(viewModel.suggestedExportFilename())
        },
        onDismiss = viewModel::dismissExportWarning,
      )
    }

    if (uiState.showResetConfirmDialog && activeDoc != null) {
      ResetConfirmDialog(
        modifiedCount = activeDoc.modifiedCount,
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

    val flashResult = uiState.lastFlashResult
    if (uiState.showRebootAfterFlashDialog && flashResult != null && flashResult.success) {
      RebootAfterFlashDialog(
        result = flashResult,
        onRebootNow = viewModel::rebootDeviceNow,
        onLater = viewModel::dismissRebootAfterFlashDialog,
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
