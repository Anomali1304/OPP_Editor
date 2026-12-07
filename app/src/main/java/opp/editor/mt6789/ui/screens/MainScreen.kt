package opp.editor.mt6789.ui.screens

import android.app.Activity
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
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
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import opp.editor.mt6789.R
import opp.editor.mt6789.model.CpuCluster
import opp.editor.mt6789.model.FlashPartition
import opp.editor.mt6789.model.FlashSlotTarget
import opp.editor.mt6789.model.MainTab
import opp.editor.mt6789.ui.components.CpuOppTabContent
import opp.editor.mt6789.ui.components.ExitConfirmDialog
import opp.editor.mt6789.ui.components.FlasherTabContent
import opp.editor.mt6789.ui.components.GpuOppTabContent
import opp.editor.mt6789.ui.components.HomeTabContent
import opp.editor.mt6789.ui.components.SplashIconMetrics
import opp.editor.mt6789.viewmodel.OppEditorUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
  uiState: OppEditorUiState,
  splashIconMetrics: SplashIconMetrics = SplashIconMetrics(),
  splashExited: Boolean = true,
  onSplashFrameReady: () -> Unit = {},
  snackbarHostState: SnackbarHostState,
  onSelectTab: (MainTab) -> Unit,
  onPickCpuFile: () -> Unit,
  onDumpMcupmRoot: () -> Unit,
  onPickGpuFile: () -> Unit,
  onSelectCpuCluster: (CpuCluster) -> Unit,
  onSetCpuSyncEnabled: (Boolean) -> Unit,
  onUpdateCpuEntry: (CpuCluster, Int, Int, Int, Int, Boolean) -> String?,
  onRevertCpuEntry: (CpuCluster, Int) -> String?,
  onSetGpuSyncEnabled: (Boolean) -> Unit,
  onSetGpuAutoVsramEnabled: (Boolean) -> Unit,
  onSetFreqStepMhz: (Int) -> Unit,
  onUpdateGpuEntry: (Int, Long, Long, Long, Long, Long, Boolean, Boolean) -> String?,
  onRevertGpuEntry: (Int) -> String?,
  onUndo: (MainTab) -> Unit,
  onRedo: (MainTab) -> Unit,
  onReset: (MainTab) -> Unit,
  onExport: (MainTab) -> Unit,
  onProbeFlashDevice: () -> Unit,
  onSelectFlashPartition: (FlashPartition) -> Unit,
  onSelectFlashSlotTarget: (FlashSlotTarget) -> Unit,
  onPickFlashImage: () -> Unit,
  onUseEditorCpuImageForFlash: () -> Unit,
  onRequestFlashWithBackup: () -> Unit,
  onRequestFlashWithoutBackup: () -> Unit,
  onOpenPowerOptions: () -> Unit,
) {
  val context = LocalContext.current
  val density = LocalDensity.current
  val scope = rememberCoroutineScope()

  var showExitConfirmDialog by remember { mutableStateOf(false) }

  val bottomChromeProgress by
    animateFloatAsState(
      targetValue = if (splashExited) 1f else 0f,
      animationSpec = tween(durationMillis = 360, delayMillis = 60, easing = FastOutSlowInEasing),
      label = "bottom_chrome_entrance",
    )
  val bottomChromeSlidePx = with(density) { 18.dp.toPx() }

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

  val currentSelectedTab by rememberUpdatedState(uiState.selectedTab)
  LaunchedEffect(mainPagerState) {
    snapshotFlow { mainPagerState.settledPage }
      .distinctUntilChanged()
      .collect { page ->
        val settledTab = MainTab.entries.getOrNull(page) ?: return@collect
        if (settledTab != currentSelectedTab) {
          onSelectTab(settledTab)
        }
      }
  }

  var backProgress by remember { mutableFloatStateOf(0f) }
  var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

  // Exit dialog on Home tab
  BackHandler(enabled = !uiState.showFlashLogScreen && uiState.selectedTab == MainTab.HOME) {
    showExitConfirmDialog = true
  }

  if (showExitConfirmDialog) {
    ExitConfirmDialog(
      onConfirm = {
        showExitConfirmDialog = false
        (context as? Activity)?.finish()
      },
      onDismiss = {
        showExitConfirmDialog = false
      },
    )
  }

  // Predictive back returns to Home if on another tab
  PredictiveBackHandler(
    enabled = !uiState.showFlashLogScreen && uiState.selectedTab != MainTab.HOME,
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

  val navigateToTab: (MainTab) -> Unit = { tab ->
    if (uiState.selectedTab == tab && mainPagerState.currentPage != tab.ordinal) {
      scope.launch {
        mainPagerState.animateScrollToPage(
          page = tab.ordinal,
          animationSpec = tween(durationMillis = 180),
        )
      }
    }
    onSelectTab(tab)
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
          Spacer(Modifier.weight(1f))
          AnimatedVisibility(
            visible = uiState.selectedTab == MainTab.FLASHER,
            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.8f),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.8f),
            modifier = Modifier.padding(bottom = 16.dp),
          ) {
            FloatingRebootCircleButton(
              enabled = !uiState.isFlashing,
              onClick = onOpenPowerOptions,
            )
          }
        }
      }

      Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
        val headerWindowInsets =
          WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top +
              if (useNavigationRail) WindowInsetsSides.End else WindowInsetsSides.Horizontal,
          )

        val activePageTab by remember(mainPagerState, uiState.selectedTab) {
          derivedStateOf {
            MainTab.entries.getOrNull(mainPagerState.currentPage) ?: uiState.selectedTab
          }
        }
        val isFlasherTab by remember(mainPagerState) {
          derivedStateOf { activePageTab == MainTab.FLASHER }
        }
        val showEditorToolbar by remember(mainPagerState, uiState.cpuDocument, uiState.gpuDocument) {
          derivedStateOf {
            when (activePageTab) {
              MainTab.CPU -> uiState.cpuDocument != null
              MainTab.GPU -> uiState.gpuDocument != null
              else -> false
            }
          }
        }

        Scaffold(
          containerColor = MaterialTheme.colorScheme.surface,
          contentWindowInsets = WindowInsets(0, 0, 0, 0),
          modifier =
            Modifier
              .fillMaxSize()
              .graphicsLayer {
                if (backProgress > 0f) {
                  val edgeSign = if (backSwipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
                  translationX = edgeSign * backProgress * 18.dp.toPx()
                  alpha = 1f - (backProgress * 0.12f)
                }
              },
          snackbarHost = {
            val snackbarBottomPadding =
              when {
                useNavigationRail && showEditorToolbar -> 80.dp
                useNavigationRail -> 16.dp
                showEditorToolbar -> 144.dp
                else -> 80.dp
              }
            SnackbarHost(
              hostState = snackbarHostState,
              modifier = Modifier.navigationBarsPadding().padding(bottom = snackbarBottomPadding),
            )
          },
        ) { innerPadding ->
          var pagerCenterInWindow by remember { mutableStateOf<Offset?>(null) }
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .onGloballyPositioned { coords ->
                  val pos = coords.positionInWindow()
                  val sz = coords.size
                  if (sz.width > 0 && sz.height > 0) {
                    pagerCenterInWindow = Offset(pos.x + (sz.width / 2f), pos.y + (sz.height / 2f))
                  }
                },
          ) {
            HorizontalPager(
              state = mainPagerState,
              userScrollEnabled = true,
              beyondViewportPageCount = 1,
              flingBehavior =
                PagerDefaults.flingBehavior(
                  state = mainPagerState,
                  snapPositionalThreshold = 0.2f,
                ),
              modifier = Modifier.fillMaxSize().clipToBounds(),
            ) { page ->
              when (MainTab.entries[page]) {
                MainTab.HOME -> {
                  HomeTabContent(
                    splashIconMetrics = splashIconMetrics,
                    pagerCenterInWindow = pagerCenterInWindow,
                    splashExited = splashExited,
                    onSplashFrameReady = onSplashFrameReady,
                  )
                }

                MainTab.CPU -> {
                  val cpuDoc = uiState.cpuDocument
                  Column(modifier = Modifier.fillMaxSize()) {
                    TabHeaderBar(
                      title = "CPU",
                      subtitle = cpuDoc?.fileName,
                      windowInsets = headerWindowInsets,
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                      if (cpuDoc == null) {
                        EmptyTabState(
                          title = "CPU Table Not Loaded",
                          subtitle = "Open mcupm.img from storage or dump the active partition to adjust frequencies and voltage.",
                          icon = Icons.Rounded.Memory,
                          iconBg = MaterialTheme.colorScheme.primaryContainer,
                          iconFg = MaterialTheme.colorScheme.onPrimaryContainer,
                          primaryLabel = "Open File",
                          buttonTag = "pick_cpu_file_button",
                          onPrimaryClick = onPickCpuFile,
                          bottomPadding = if (useNavigationRail) 0.dp else 80.dp,
                          secondaryLabel = if (uiState.isDumpingMcupm) "Dumping..." else "Dump",
                          secondaryEnabled = !uiState.isDumpingMcupm,
                          secondaryTag = "dump_cpu_root_button",
                          onSecondaryClick = onDumpMcupmRoot,
                        )
                      } else {
                        CpuOppTabContent(
                          document = cpuDoc,
                          selectedCpuCluster = uiState.selectedCpuCluster,
                          syncMode = uiState.cpuSyncEnabled,
                          onSyncModeChange = onSetCpuSyncEnabled,
                          freqStepMhz = uiState.freqStepMhz,
                          onFreqStepChange = onSetFreqStepMhz,
                          onSelectCpuCluster = onSelectCpuCluster,
                          onUpdateCpuEntry = onUpdateCpuEntry,
                          onRevertCpuEntry = onRevertCpuEntry,
                        )
                      }
                    }
                  }
                }

                MainTab.GPU -> {
                  val gpuDoc = uiState.gpuDocument
                  Column(modifier = Modifier.fillMaxSize()) {
                    TabHeaderBar(
                      title = "GPU",
                      subtitle = gpuDoc?.fileName,
                      windowInsets = headerWindowInsets,
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                      if (gpuDoc == null) {
                        EmptyTabState(
                          title = "GPU Table Not Loaded",
                          subtitle = "Open mtk_gpufreq_mt6789.ko from storage to adjust frequencies, voltage, and VSRAM.",
                          icon = Icons.Rounded.DeveloperBoard,
                          iconBg = MaterialTheme.colorScheme.primaryContainer,
                          iconFg = MaterialTheme.colorScheme.onPrimaryContainer,
                          primaryLabel = "Open File",
                          buttonTag = "pick_gpu_file_button",
                          onPrimaryClick = onPickGpuFile,
                          bottomPadding = if (useNavigationRail) 0.dp else 80.dp,
                        )
                      } else {
                        GpuOppTabContent(
                          document = gpuDoc,
                          syncAll = uiState.gpuSyncEnabled,
                          onSyncAllChange = onSetGpuSyncEnabled,
                          autoVsram = uiState.gpuAutoVsramEnabled,
                          onAutoVsramChange = onSetGpuAutoVsramEnabled,
                          freqStepMhz = uiState.freqStepMhz,
                          onFreqStepChange = onSetFreqStepMhz,
                          onUpdateGpuEntry = onUpdateGpuEntry,
                          onRevertGpuEntry = onRevertGpuEntry,
                        )
                      }
                    }
                  }
                }

                MainTab.FLASHER -> {
                  Column(modifier = Modifier.fillMaxSize()) {
                    val activeFlashFile =
                      when {
                        uiState.flashPartition == FlashPartition.MCUPM &&
                          uiState.flashUseEditorCpuDoc &&
                          uiState.cpuDocument != null -> uiState.cpuDocument.fileName
                        else -> uiState.flashPickedImageName
                      }
                    TabHeaderBar(
                      title = "Partition Flasher",
                      subtitle = activeFlashFile,
                      windowInsets = headerWindowInsets,
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                        onProbeDevice = onProbeFlashDevice,
                        onSelectPartition = onSelectFlashPartition,
                        onSelectSlotTarget = onSelectFlashSlotTarget,
                        onPickImageFile = onPickFlashImage,
                        onUseEditorCpuImage = onUseEditorCpuImageForFlash,
                        onRequestFlashWithBackup = onRequestFlashWithBackup,
                        onRequestFlashWithoutBackup = onRequestFlashWithoutBackup,
                      )
                    }
                  }
                }
              }
            }

            androidx.compose.animation.AnimatedVisibility(
              visible = uiState.isLoading || uiState.isDumpingMcupm,
              enter = fadeIn(tween(durationMillis = 150)),
              exit = fadeOut(tween(durationMillis = 120)),
              modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth(),
            ) {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
          }
        }

        val showBottomDock = !useNavigationRail || showEditorToolbar
        val surfaceColor = MaterialTheme.colorScheme.surface
        Box(
          contentAlignment = Alignment.BottomCenter,
          modifier =
            Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .then(
                if (showBottomDock) {
                  Modifier
                    .background(
                      Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.28f to surfaceColor.copy(alpha = 0.68f),
                        0.62f to surfaceColor.copy(alpha = 0.92f),
                        1.0f to surfaceColor.copy(alpha = 0.98f),
                      ),
                    )
                    .padding(top = 28.dp)
                } else {
                  Modifier
                },
              ),
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier =
              Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .graphicsLayer {
                  alpha = bottomChromeProgress
                  translationY = (1f - bottomChromeProgress) * bottomChromeSlidePx
                },
          ) {
            AnimatedVisibility(
              visible = showEditorToolbar,
              enter =
                fadeIn(tween(durationMillis = 150)) +
                  scaleIn(tween(durationMillis = 150), initialScale = 0.94f),
              exit =
                fadeOut(tween(durationMillis = 120)) +
                  scaleOut(tween(durationMillis = 120), targetScale = 0.94f),
            ) {
              val canUndo =
                when (activePageTab) {
                  MainTab.CPU -> uiState.cpuUndoStackSize > 0
                  MainTab.GPU -> uiState.gpuUndoStackSize > 0
                  else -> false
                }
              val canRedo =
                when (activePageTab) {
                  MainTab.CPU -> uiState.cpuRedoStackSize > 0
                  MainTab.GPU -> uiState.gpuRedoStackSize > 0
                  else -> false
                }
              val canReset =
                when (activePageTab) {
                  MainTab.CPU -> (uiState.cpuDocument?.modifiedCount ?: 0) > 0
                  MainTab.GPU -> (uiState.gpuDocument?.modifiedCount ?: 0) > 0
                  else -> false
                }
              FloatingEditorActionPill(
                canUndo = canUndo,
                canRedo = canRedo,
                canReset = canReset,
                onOpenFile = {
                  if (activePageTab == MainTab.CPU) onPickCpuFile() else onPickGpuFile()
                },
                onUndo = { onUndo(activePageTab) },
                onRedo = { onRedo(activePageTab) },
                onReset = { onReset(activePageTab) },
                onExport = { onExport(activePageTab) },
              )
            }

            if (!useNavigationRail) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier =
                  Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .animateContentSize(
                      animationSpec =
                        spring(
                          dampingRatio = 0.84f,
                          stiffness = Spring.StiffnessMediumLow,
                        ),
                    ),
              ) {
                FloatingBottomBar(
                  pagerState = mainPagerState,
                  onSelectTab = navigateToTab,
                  modifier = Modifier.weight(1f),
                )

                AnimatedVisibility(
                  visible = isFlasherTab,
                  enter =
                    fadeIn(tween(durationMillis = 220)) +
                      expandHorizontally(
                        expandFrom = Alignment.Start,
                        animationSpec =
                          spring(
                            dampingRatio = 0.78f,
                            stiffness = Spring.StiffnessMediumLow,
                          ),
                      ) +
                      scaleIn(
                        initialScale = 0.65f,
                        animationSpec =
                          spring(
                            dampingRatio = 0.68f,
                            stiffness = Spring.StiffnessMediumLow,
                          ),
                      ),
                  exit =
                    fadeOut(tween(durationMillis = 170)) +
                      shrinkHorizontally(
                        shrinkTowards = Alignment.Start,
                        animationSpec =
                          spring(
                            dampingRatio = 0.84f,
                            stiffness = Spring.StiffnessMediumLow,
                          ),
                      ) +
                      scaleOut(
                        targetScale = 0.65f,
                        animationSpec = tween(durationMillis = 170),
                      ),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(8.dp))
                    FloatingRebootCircleButton(
                      enabled = !uiState.isFlashing,
                      onClick = onOpenPowerOptions,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FloatingRebootCircleButton(
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressScale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.90f else 1f,
      animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
      label = "reboot_fab_press_scale",
    )

  Surface(
    onClick = onClick,
    enabled = enabled,
    interactionSource = interactionSource,
    color = MaterialTheme.colorScheme.secondaryContainer,
    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    shape = CircleShape,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    tonalElevation = 4.dp,
    shadowElevation = 8.dp,
    modifier =
      modifier
        .size(56.dp)
        .graphicsLayer {
          scaleX = pressScale
          scaleY = pressScale
        }
        .testTag("flasher_power_popup_button"),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = Icons.Rounded.PowerSettingsNew,
        contentDescription = "Reboot options",
        modifier = Modifier.size(22.dp),
      )
    }
  }
}

@Composable
private fun FloatingBottomBar(
  pagerState: PagerState,
  onSelectTab: (MainTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tabs = MainTab.entries
  val maxPageIndex = (tabs.size - 1).toFloat()
  val clampedFraction =
    (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, maxPageIndex)

  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHighest,
    shape = CircleShape,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    tonalElevation = 4.dp,
    shadowElevation = 8.dp,
    modifier = modifier.fillMaxWidth(),
  ) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
      val slotWidth = maxWidth / tabs.size
      val slotHeight = 48.dp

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

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        tabs.forEachIndexed { idx, tab ->
          val activeWeight = (1f - abs(clampedFraction - idx.toFloat())).coerceIn(0f, 1f)
          FloatingTabPill(
            label = tabLabel(tab),
            icon = tabIcon(tab, activeWeight > 0.5f),
            activeWeight = activeWeight,
            testTag = "bottom_tab_${tab.name.lowercase()}",
            onClick = { onSelectTab(tab) },
            modifier = Modifier.width(slotWidth).height(slotHeight),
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
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      modifier = Modifier.padding(horizontal = 4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(17.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (activeWeight > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
        color = contentColor,
        maxLines = 1,
        softWrap = false,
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

@Composable
private fun FloatingEditorActionPill(
  canUndo: Boolean,
  canRedo: Boolean,
  canReset: Boolean,
  onOpenFile: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onReset: () -> Unit,
  onExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainerHighest,
    shape = CircleShape,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    tonalElevation = 4.dp,
    shadowElevation = 8.dp,
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
      IconButton(
        onClick = onOpenFile,
        modifier = Modifier.testTag("editor_open_file_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.FolderOpen,
          contentDescription = "Open File",
          modifier = Modifier.size(20.dp),
        )
      }

      IconButton(
        onClick = onUndo,
        enabled = canUndo,
        modifier = Modifier.testTag("editor_undo_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Undo,
          contentDescription = "Undo",
          modifier = Modifier.size(20.dp),
        )
      }

      IconButton(
        onClick = onRedo,
        enabled = canRedo,
        modifier = Modifier.testTag("editor_redo_button"),
      ) {
        Icon(
          imageVector = Icons.AutoMirrored.Rounded.Redo,
          contentDescription = "Redo",
          modifier = Modifier.size(20.dp),
        )
      }

      IconButton(
        onClick = onReset,
        enabled = canReset,
        modifier = Modifier.testTag("editor_reset_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Restore,
          contentDescription = "Reset",
          modifier = Modifier.size(20.dp),
        )
      }

      Spacer(Modifier.width(4.dp))

      FilledTonalButton(
        onClick = onExport,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        shape = CircleShape,
        modifier = Modifier.height(40.dp).testTag("editor_export_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Save,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text("Export", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabHeaderBar(
  title: String,
  subtitle: String?,
  windowInsets: WindowInsets,
) {
  CenterAlignedTopAppBar(
    title = {
      Column(
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    },
    windowInsets = windowInsets,
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.surface,
      ),
  )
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
  bottomPadding: androidx.compose.ui.unit.Dp = 80.dp,
  secondaryLabel: String? = null,
  secondaryEnabled: Boolean = true,
  secondaryTag: String = "",
  onSecondaryClick: (() -> Unit)? = null,
) {
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .navigationBarsPadding()
        .padding(start = 24.dp, end = 24.dp, bottom = bottomPadding),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerLow,
      shape = MaterialTheme.shapes.medium,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)),
      modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Surface(
          color = iconBg,
          shape = CircleShape,
          modifier = Modifier.size(64.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = iconFg,
              modifier = Modifier.size(30.dp),
            )
          }
        }

        Spacer(Modifier.height(16.dp))

        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.onSurface,
          textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(6.dp))

        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(22.dp))

        if (secondaryLabel != null && onSecondaryClick != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Button(
              onClick = onPrimaryClick,
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(buttonTag),
            ) {
              Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(8.dp))
              Text(primaryLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
              onClick = onSecondaryClick,
              enabled = secondaryEnabled,
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
              modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(secondaryTag),
            ) {
              if (!secondaryEnabled) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
              } else {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
              }
              Spacer(Modifier.width(8.dp))
              Text(secondaryLabel, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
          }
        } else {
          Button(
            onClick = onPrimaryClick,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(buttonTag),
          ) {
            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(primaryLabel, maxLines = 1, softWrap = false)
          }
        }
      }
    }
  }
}
