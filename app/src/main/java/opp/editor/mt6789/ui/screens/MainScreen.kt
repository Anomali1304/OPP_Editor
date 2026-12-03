package opp.editor.mt6789.ui.screens

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import opp.editor.mt6789.R
import opp.editor.mt6789.model.BackupFileInfo
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashSlotTarget
import opp.editor.mt6789.model.MainTab
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.ui.components.CpuOppTabContent
import opp.editor.mt6789.ui.components.FlasherTabContent
import opp.editor.mt6789.ui.components.GpuOppTabContent
import opp.editor.mt6789.ui.components.HomeTabContent
import opp.editor.mt6789.viewmodel.OppEditorUiState

private sealed interface TopBarHeaderState {
  data object DefaultApp : TopBarHeaderState
  data object Flasher : TopBarHeaderState
  data class LoadedDoc(val doc: OppDocument) : TopBarHeaderState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
  uiState: OppEditorUiState,
  snackbarHostState: SnackbarHostState,
  onSelectTab: (MainTab) -> Unit,
  onPickCpuFile: () -> Unit,
  onDumpMcupmRoot: () -> Unit,
  onPickGpuFile: () -> Unit,
  onSelectCpuCluster: (CpuCluster) -> Unit,
  onUpdateCpuEntry: (CpuCluster, Int, Int, Int, Int) -> String?,
  onApplyBulkCpuVoltOffset: (CpuCluster, Int) -> Unit,
  onRevertCpuEntry: (CpuCluster, Int) -> Unit,
  onUpdateGpuEntry: (Int, Long, Long, Long, Long, Long) -> String?,
  onApplyBulkGpuVoltOffset: (Int) -> Unit,
  onRevertGpuEntry: (Int) -> Unit,
  onUndo: () -> Unit,
  onReset: () -> Unit,
  onExport: () -> Unit,
  onOpenFlasherShortcut: () -> Unit,
  onProbeFlashDevice: () -> Unit,
  onRefreshBackups: () -> Unit,
  onRestoreBackup: (BackupFileInfo) -> Unit,
  onSelectFlashPartition: (FlashPartition) -> Unit,
  onSelectFlashSlotTarget: (FlashSlotTarget) -> Unit,
  onPickFlashImage: () -> Unit,
  onUseEditorCpuImageForFlash: () -> Unit,
  onRequestFlashWithBackup: () -> Unit,
  onRequestFlashWithoutBackup: () -> Unit,
  onRequestManualReboot: () -> Unit,
) {
  val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
  val scope = rememberCoroutineScope()

  var editingCpuEntryIndex by remember { mutableStateOf<Int?>(null) }
  var editingGpuEntryIndex by remember { mutableStateOf<Int?>(null) }

  val activeDocument = uiState.document
  val isEditingSheetOpen = editingCpuEntryIndex != null || editingGpuEntryIndex != null
  val showExportFab = activeDocument != null && uiState.selectedTab != MainTab.FLASHER

  val mainPagerState = rememberPagerState(
    initialPage = uiState.selectedTab.ordinal,
    pageCount = { MainTab.entries.size },
  )

  LaunchedEffect(uiState.selectedTab) {
    val targetPage = uiState.selectedTab.ordinal
    if (mainPagerState.currentPage != targetPage || mainPagerState.currentPageOffsetFraction != 0f) {
      mainPagerState.animateScrollToPage(
        page = targetPage,
        animationSpec = tween(durationMillis = 180),
      )
    }
  }

  LaunchedEffect(mainPagerState) {
    snapshotFlow { mainPagerState.settledPage }
      .distinctUntilChanged()
      .collect { page ->
        val settledTab = MainTab.entries.getOrNull(page) ?: return@collect
        if (settledTab != uiState.selectedTab) {
          editingCpuEntryIndex = null
          editingGpuEntryIndex = null
          onSelectTab(settledTab)
        }
      }
  }

  var backProgress by remember { mutableFloatStateOf(0f) }
  var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

  PredictiveBackHandler(
    enabled = uiState.selectedTab != MainTab.HOME && !isEditingSheetOpen,
  ) { progressFlow ->
    try {
      progressFlow.collectLatest { event ->
        backProgress = event.progress
        backSwipeEdge = event.swipeEdge
      }
      backProgress = 0f
      onSelectTab(MainTab.HOME)
    } catch (e: CancellationException) {
      scope.launch {
        animate(
          initialValue = backProgress,
          targetValue = 0f,
          animationSpec = tween(durationMillis = 150),
        ) { value, _ -> backProgress = value }
      }
      throw e
    }
  }

  val headerState =
    when {
      uiState.selectedTab == MainTab.FLASHER -> TopBarHeaderState.Flasher
      activeDocument != null -> TopBarHeaderState.LoadedDoc(activeDocument)
      else -> TopBarHeaderState.DefaultApp
    }

  val navigateToTab: (MainTab) -> Unit = { tab ->
    editingCpuEntryIndex = null
    editingGpuEntryIndex = null
    onSelectTab(tab)
    scope.launch {
      mainPagerState.animateScrollToPage(
        page = tab.ordinal,
        animationSpec = tween(durationMillis = 180),
      )
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useNavigationRail = maxWidth >= 600.dp

    Row(modifier = Modifier.fillMaxSize()) {
      if (useNavigationRail) {
        NavigationRail(
          containerColor = MaterialTheme.colorScheme.surfaceContainer,
          modifier = Modifier.fillMaxHeight(),
        ) {
          Spacer(Modifier.size(12.dp))
          MainTab.entries.forEach { tab ->
            val selected = uiState.selectedTab == tab
            NavigationRailItem(
              selected = selected,
              onClick = { navigateToTab(tab) },
              icon = {
                Icon(
                  imageVector = tabIcon(tab, selected),
                  contentDescription = null,
                )
              },
              label = { Text(tabLabel(tab), maxLines = 1) },
              modifier = Modifier.testTag("bottom_tab_${tab.name.lowercase()}"),
            )
          }
        }
      }

      Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
        Scaffold(
          modifier =
            Modifier
              .fillMaxSize()
              .graphicsLayer {
                if (backProgress > 0f) {
                  val edgeSign = if (backSwipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                  translationX = edgeSign * backProgress * 18.dp.toPx()
                  alpha = 1f - (backProgress * 0.12f)
                }
              }
              .nestedScroll(scrollBehavior.nestedScrollConnection),
          topBar = {
            TopAppBar(
              title = {
                AnimatedContent(
                  targetState = headerState,
                  transitionSpec = {
                    fadeIn(tween(durationMillis = 150)) togetherWith fadeOut(tween(durationMillis = 120))
                  },
                  label = "topBarTitleTransition",
                ) { state ->
                  when (state) {
                    TopBarHeaderState.DefaultApp -> {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                      ) {
                        Surface(
                          color = MaterialTheme.colorScheme.primaryContainer,
                          shape = CircleShape,
                          modifier = Modifier.size(40.dp),
                        ) {
                          Box(contentAlignment = Alignment.Center) {
                            Icon(
                              painter = painterResource(id = R.drawable.ic_launcher_foreground),
                              contentDescription = null,
                              tint = MaterialTheme.colorScheme.onPrimaryContainer,
                              modifier = Modifier.size(36.dp),
                            )
                          }
                        }
                        Text(
                          text = stringResource(R.string.app_name),
                          style = MaterialTheme.typography.titleLarge,
                          fontWeight = FontWeight.Bold,
                        )
                      }
                    }
                    TopBarHeaderState.Flasher -> {
                      Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                      ) {
                        Surface(
                          color = MaterialTheme.colorScheme.primaryContainer,
                          shape = CircleShape,
                          modifier = Modifier.size(40.dp),
                        ) {
                          Box(contentAlignment = Alignment.Center) {
                            Icon(
                              imageVector = Icons.Rounded.FlashOn,
                              contentDescription = null,
                              tint = MaterialTheme.colorScheme.onPrimaryContainer,
                              modifier = Modifier.size(22.dp),
                            )
                          }
                        }
                        Text(
                          text = "Partition Flasher",
                          style = MaterialTheme.typography.titleLarge,
                          fontWeight = FontWeight.Bold,
                        )
                      }
                    }
                    is TopBarHeaderState.LoadedDoc -> {
                      val doc = state.doc
                      Column {
                        Text(
                          text = doc.fileName,
                          style = MaterialTheme.typography.titleMedium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle =
                          when (doc) {
                            is OppDocument.CpuMcupmDocument -> {
                              val mod = doc.visibleModifiedCount
                              if (mod > 0) "$mod edited" else "Little · Big · Bus"
                            }
                            is OppDocument.GpuFreqDocument ->
                              if (doc.modifiedCount > 0) "${doc.modifiedCount} edited" else "${doc.entries.size} levels (MHz / mV)"
                          }
                        Text(
                          text = subtitle,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              },
              actions = {
                androidx.compose.animation.AnimatedVisibility(
                  visible = activeDocument != null && uiState.selectedTab != MainTab.FLASHER,
                  enter = fadeIn(tween(durationMillis = 150)),
                  exit = fadeOut(tween(durationMillis = 120)),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                      onClick = {
                        when (uiState.selectedTab) {
                          MainTab.CPU -> onPickCpuFile()
                          MainTab.GPU -> onPickGpuFile()
                          MainTab.HOME, MainTab.FLASHER -> Unit
                        }
                      },
                      modifier = Modifier.testTag("editor_open_file_button"),
                    ) {
                      Icon(Icons.Rounded.FolderOpen, contentDescription = "Open file")
                    }
                    IconButton(
                      onClick = onUndo,
                      enabled = uiState.undoStackSize > 0,
                      modifier = Modifier.testTag("editor_undo_button"),
                    ) {
                      Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                    }
                    IconButton(
                      onClick = onReset,
                      enabled = (activeDocument?.modifiedCount ?: 0) > 0,
                      modifier = Modifier.testTag("editor_reset_button"),
                    ) {
                      Icon(Icons.Rounded.Restore, contentDescription = "Reset")
                    }
                    IconButton(
                      onClick = onOpenFlasherShortcut,
                      modifier = Modifier.testTag("editor_flash_button"),
                    ) {
                      Icon(
                        Icons.Rounded.FlashOn,
                        contentDescription = "Flash partition",
                        tint = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                }
              },
              colors =
                TopAppBarDefaults.topAppBarColors(
                  containerColor = MaterialTheme.colorScheme.surface,
                  scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
              scrollBehavior = scrollBehavior,
            )
          },
          floatingActionButton = {
            if (useNavigationRail) {
              androidx.compose.animation.AnimatedVisibility(
                visible = showExportFab,
                enter = fadeIn(tween(durationMillis = 150)),
                exit = fadeOut(tween(durationMillis = 120)),
              ) {
                FloatingActionButton(
                  onClick = onExport,
                  containerColor = MaterialTheme.colorScheme.primaryContainer,
                  contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.testTag("editor_export_fab"),
                ) {
                  Icon(Icons.Rounded.Save, contentDescription = stringResource(R.string.action_export))
                }
              }
            }
          },
          snackbarHost = {
            SnackbarHost(
              hostState = snackbarHostState,
              modifier = Modifier.padding(bottom = if (useNavigationRail) 12.dp else 92.dp),
            )
          },
        ) { innerPadding ->
          Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            AnimatedVisibility(
              visible = uiState.isLoading || uiState.isDumpingMcupm,
              enter = fadeIn(tween(durationMillis = 150)),
              exit = fadeOut(tween(durationMillis = 120)),
            ) {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            HorizontalPager(
              state = mainPagerState,
              userScrollEnabled = true,
              beyondViewportPageCount = 1,
              modifier = Modifier.fillMaxSize(),
            ) { page ->
              Box(modifier = Modifier.fillMaxSize()) {
                when (MainTab.entries[page]) {
                  MainTab.HOME -> {
                    HomeTabContent(
                      cpuDocument = uiState.cpuDocument,
                      gpuDocument = uiState.gpuDocument,
                      deviceSlotInfo = uiState.deviceSlotInfo,
                      isProbingDevice = uiState.isProbingDevice,
                      isDumpingMcupm = uiState.isDumpingMcupm,
                      onNavigateToTab = navigateToTab,
                      onPickCpuFile = onPickCpuFile,
                      onDumpMcupmRoot = onDumpMcupmRoot,
                      onPickGpuFile = onPickGpuFile,
                      onProbeDevice = onProbeFlashDevice,
                    )
                  }

                  MainTab.CPU -> {
                    val cpuDoc = uiState.cpuDocument
                    if (cpuDoc == null) {
                      EmptyTabState(
                        title = "CPU Tables",
                        subtitle = "Open mcupm.img from storage or dump the active partition with root.",
                        icon = Icons.Rounded.Memory,
                        iconBg = MaterialTheme.colorScheme.secondaryContainer,
                        iconFg = MaterialTheme.colorScheme.onSecondaryContainer,
                        primaryLabel = "Open File",
                        buttonTag = "pick_cpu_file_button",
                        onPrimaryClick = onPickCpuFile,
                        secondaryLabel = if (uiState.isDumpingMcupm) "Dumping..." else "Dump Root",
                        secondaryEnabled = !uiState.isDumpingMcupm,
                        secondaryTag = "dump_cpu_root_button",
                        onSecondaryClick = onDumpMcupmRoot,
                      )
                    } else {
                      CpuOppTabContent(
                        document = cpuDoc,
                        selectedCpuCluster = uiState.selectedCpuCluster,
                        editingEntryIndex = editingCpuEntryIndex,
                        onEditingEntryChange = { editingCpuEntryIndex = it },
                        onSelectCpuCluster = onSelectCpuCluster,
                        onUpdateCpuEntry = onUpdateCpuEntry,
                        onApplyBulkCpuVoltOffset = onApplyBulkCpuVoltOffset,
                        onRevertCpuEntry = onRevertCpuEntry,
                      )
                    }
                  }

                  MainTab.GPU -> {
                    val gpuDoc = uiState.gpuDocument
                    if (gpuDoc == null) {
                      EmptyTabState(
                        title = "GPU Table",
                        subtitle = "Open mtk_gpufreq_mt6789.ko to adjust GPU frequencies, voltage, and VSRAM.",
                        icon = Icons.Rounded.DeveloperBoard,
                        iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                        iconFg = MaterialTheme.colorScheme.onTertiaryContainer,
                        primaryLabel = "Open File",
                        buttonTag = "pick_gpu_file_button",
                        onPrimaryClick = onPickGpuFile,
                      )
                    } else {
                      GpuOppTabContent(
                        document = gpuDoc,
                        editingEntryIndex = editingGpuEntryIndex,
                        onEditingEntryChange = { editingGpuEntryIndex = it },
                        onUpdateGpuEntry = onUpdateGpuEntry,
                        onApplyBulkGpuVoltOffset = onApplyBulkGpuVoltOffset,
                        onRevertGpuEntry = onRevertGpuEntry,
                      )
                    }
                  }

                  MainTab.FLASHER -> {
                    FlasherTabContent(
                      deviceInfo = uiState.deviceSlotInfo,
                      isProbingDevice = uiState.isProbingDevice,
                      selectedPartition = uiState.flashPartition,
                      selectedSlotTarget = uiState.flashSlotTarget,
                      selectedImageName = uiState.activeFlashSourceName,
                      selectedImageSizeBytes =
                        if (uiState.flashPartition == FlashPartition.MCUPM &&
                          uiState.flashUseEditorCpuDoc &&
                          uiState.cpuDocument != null
                        ) {
                          uiState.cpuDocument.originalBytes.size.toLong()
                        } else {
                          uiState.flashPickedImageSizeBytes
                        },
                      useEditorCpuDocument = uiState.flashUseEditorCpuDoc,
                      loadedCpuDoc = uiState.cpuDocument,
                      isFlashing = uiState.isFlashing,
                      flashProgress = uiState.flashProgress,
                      lastFlashResult = uiState.lastFlashResult,
                      availableBackups = uiState.availableBackups,
                      isLoadingBackups = uiState.isLoadingBackups,
                      onProbeDevice = onProbeFlashDevice,
                      onRefreshBackups = onRefreshBackups,
                      onRestoreBackup = onRestoreBackup,
                      onSelectPartition = onSelectFlashPartition,
                      onSelectSlotTarget = onSelectFlashSlotTarget,
                      onPickImageFile = onPickFlashImage,
                      onUseEditorCpuImage = onUseEditorCpuImageForFlash,
                      onRequestFlashWithBackup = onRequestFlashWithBackup,
                      onRequestFlashWithoutBackup = onRequestFlashWithoutBackup,
                      onRequestManualReboot = onRequestManualReboot,
                    )
                  }
                }
              }
            }
          }
        }

        if (!useNavigationRail) {
          FloatingBottomBar(
            pagerState = mainPagerState,
            uiState = uiState,
            showExportAction = showExportFab,
            onSelectTab = navigateToTab,
            onExport = onExport,
            modifier =
              Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun FloatingBottomBar(
  pagerState: PagerState,
  uiState: OppEditorUiState,
  showExportAction: Boolean,
  onSelectTab: (MainTab) -> Unit,
  onExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tabs = MainTab.entries
  val maxPageIndex = (tabs.size - 1).toFloat()
  val clampedFraction =
    (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, maxPageIndex)

  Row(
    modifier = modifier.widthIn(max = 460.dp).fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      shape = CircleShape,
      tonalElevation = 4.dp,
      shadowElevation = 6.dp,
      modifier = Modifier.weight(1f, fill = false).widthIn(max = 360.dp),
    ) {
      BoxWithConstraints(modifier = Modifier.padding(5.dp)) {
        val slotWidth = (maxWidth / tabs.size).coerceAtLeast(56.dp)
        val slotHeight = 52.dp

        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = CircleShape,
          modifier =
            Modifier
              .offset {
                val leftPx = slotWidth.toPx() * clampedFraction
                IntOffset(x = leftPx.roundToInt(), y = 0)
              }
              .width(slotWidth)
              .height(slotHeight),
        ) {}

        Row(verticalAlignment = Alignment.CenterVertically) {
          tabs.forEachIndexed { idx, tab ->
            val activeWeight = (1f - abs(clampedFraction - idx.toFloat())).coerceIn(0f, 1f)
            FloatingTabPill(
              label = tabLabel(tab),
              icon = tabIcon(tab, activeWeight > 0.5f),
              activeWeight = activeWeight,
              hasIndicator = tabHasBadge(tab, uiState),
              testTag = "bottom_tab_${tab.name.lowercase()}",
              onClick = { onSelectTab(tab) },
              modifier = Modifier.width(slotWidth).height(slotHeight),
            )
          }
        }
      }
    }

    AnimatedVisibility(
      visible = showExportAction,
      enter =
        fadeIn(tween(durationMillis = 150)) +
          expandHorizontally(tween(durationMillis = 150)),
      exit =
        fadeOut(tween(durationMillis = 120)) +
          shrinkHorizontally(tween(durationMillis = 120)),
    ) {
      Row {
        Spacer(Modifier.width(10.dp))
        FloatingActionButton(
          onClick = onExport,
          shape = CircleShape,
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(56.dp).testTag("editor_export_fab"),
        ) {
          Icon(
            Icons.Rounded.Save,
            contentDescription = stringResource(R.string.action_export),
          )
        }
      }
    }
  }
}

@Composable
private fun FloatingTabPill(
  label: String,
  icon: ImageVector,
  activeWeight: Float,
  hasIndicator: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val contentColor =
    lerp(
      MaterialTheme.colorScheme.onSurfaceVariant,
      MaterialTheme.colorScheme.onSecondaryContainer,
      activeWeight,
    )

  Box(
    modifier =
      modifier
        .clip(CircleShape)
        .clickable(onClick = onClick)
        .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Box(contentAlignment = Alignment.TopEnd) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = contentColor,
          modifier = Modifier.size(20.dp),
        )
        if (hasIndicator) {
          Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = CircleShape,
            modifier = Modifier.size(6.dp).offset(x = 3.dp, y = (-1).dp),
          ) {}
        }
      }
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
        fontWeight = if (activeWeight > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
        color = contentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun tabLabel(tab: MainTab): String =
  when (tab) {
    MainTab.HOME -> stringResource(R.string.tab_home)
    MainTab.CPU -> stringResource(R.string.tab_cpu)
    MainTab.GPU -> stringResource(R.string.tab_gpu)
    MainTab.FLASHER -> stringResource(R.string.tab_flash)
  }

private fun tabIcon(tab: MainTab, selected: Boolean): ImageVector =
  when (tab) {
    MainTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    MainTab.CPU -> if (selected) Icons.Rounded.Memory else Icons.Outlined.Memory
    MainTab.GPU -> if (selected) Icons.Rounded.DeveloperBoard else Icons.Outlined.DeveloperBoard
    MainTab.FLASHER -> if (selected) Icons.Rounded.FlashOn else Icons.Outlined.FlashOn
  }

private fun tabHasBadge(tab: MainTab, uiState: OppEditorUiState): Boolean =
  when (tab) {
    MainTab.HOME -> false
    MainTab.CPU -> uiState.cpuDocument != null
    MainTab.GPU -> uiState.gpuDocument != null
    MainTab.FLASHER -> uiState.lastFlashResult?.success == true
  }

@Composable
private fun EmptyTabState(
  title: String,
  subtitle: String,
  icon: ImageVector,
  iconBg: Color,
  iconFg: Color,
  primaryLabel: String,
  buttonTag: String,
  onPrimaryClick: () -> Unit,
  secondaryLabel: String? = null,
  secondaryEnabled: Boolean = true,
  secondaryTag: String = "",
  onSecondaryClick: (() -> Unit)? = null,
) {
  Box(
    modifier = Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 96.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.widthIn(max = 360.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(
        color = iconBg,
        shape = CircleShape,
        modifier = Modifier.size(72.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconFg,
            modifier = Modifier.size(34.dp),
          )
        }
      }

      Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onPrimaryClick,
          modifier = Modifier.heightIn(min = 48.dp).testTag(buttonTag),
        ) {
          Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(primaryLabel)
        }
        if (secondaryLabel != null && onSecondaryClick != null) {
          FilledTonalButton(
            onClick = onSecondaryClick,
            enabled = secondaryEnabled,
            modifier = Modifier.heightIn(min = 48.dp).testTag(secondaryTag),
          ) {
            if (!secondaryEnabled) {
              CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else {
              Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(secondaryLabel)
          }
        }
      }
    }
  }
}
