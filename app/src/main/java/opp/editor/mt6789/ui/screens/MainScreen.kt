package opp.editor.mt6789.ui.screens

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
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
import opp.editor.mt6789.model.OppDocument
import opp.editor.mt6789.ui.components.CpuOppTabContent
import opp.editor.mt6789.ui.components.FlasherTabContent
import opp.editor.mt6789.ui.components.GpuOppTabContent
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
  onPickGpuFile: () -> Unit,
  onSelectCpuCluster: (CpuCluster) -> Unit,
  onUpdateCpuEntry: (CpuCluster, Int, Int, Int, Int) -> String?,
  onRevertCpuEntry: (CpuCluster, Int) -> Unit,
  onGpuAutoVsramChange: (Boolean) -> Unit,
  onGpuEnterVoltAsEffectiveChange: (Boolean) -> Unit,
  onUpdateGpuEntry: (Int, Long, Long, Long, Long, Long) -> String?,
  onRevertGpuEntry: (Int) -> Unit,
  onUndo: () -> Unit,
  onReset: () -> Unit,
  onExport: () -> Unit,
  onOpenFlasherShortcut: () -> Unit,
  onProbeFlashDevice: () -> Unit,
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

  val mainPagerState = rememberPagerState(
    initialPage = uiState.selectedTab.ordinal,
    pageCount = { MainTab.entries.size },
  )

  LaunchedEffect(uiState.selectedTab) {
    val targetPage = uiState.selectedTab.ordinal
    if (mainPagerState.currentPage != targetPage || mainPagerState.currentPageOffsetFraction != 0f) {
      mainPagerState.animateScrollToPage(
        page = targetPage,
        animationSpec =
          spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
          ),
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
    enabled = uiState.selectedTab != MainTab.CPU && !isEditingSheetOpen,
  ) { progressFlow ->
    try {
      progressFlow.collectLatest { event ->
        backProgress = event.progress
        backSwipeEdge = event.swipeEdge
      }
      backProgress = 0f
      onSelectTab(MainTab.CPU)
    } catch (e: CancellationException) {
      scope.launch {
        animate(
          initialValue = backProgress,
          targetValue = 0f,
          animationSpec =
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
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

  Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
      modifier =
        Modifier
          .fillMaxSize()
          .graphicsLayer {
            if (backProgress > 0f) {
              val scale = 1f - (backProgress * 0.06f)
              scaleX = scale
              scaleY = scale
              val edgeSign = if (backSwipeEdge == BackEventCompat.EDGE_LEFT) 1f else -1f
              translationX = edgeSign * backProgress * 22.dp.toPx()
              shape = RoundedCornerShape((backProgress * 24f).dp)
              clip = true
            }
          }
          .nestedScroll(scrollBehavior.nestedScrollConnection),
      topBar = {
        TopAppBar(
          title = {
            AnimatedContent(
              targetState = headerState,
              transitionSpec = {
                (fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                  slideInVertically(
                    spring(
                      dampingRatio = Spring.DampingRatioNoBouncy,
                      stiffness = Spring.StiffnessMediumLow,
                    ),
                  ) { it / 3 })
                  .togetherWith(
                    fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                      slideOutVertically(
                        spring(
                          dampingRatio = Spring.DampingRatioNoBouncy,
                          stiffness = Spring.StiffnessMediumLow,
                        ),
                      ) { -it / 3 },
                  )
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
                      modifier = Modifier.size(44.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          painter = painterResource(id = R.drawable.ic_launcher_foreground),
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.onPrimaryContainer,
                          modifier = Modifier.size(40.dp),
                        )
                      }
                    }
                    Text(
                      text = "OPP Editor",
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
                      modifier = Modifier.size(44.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector = Icons.Rounded.FlashOn,
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.onPrimaryContainer,
                          modifier = Modifier.size(24.dp),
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
                        is OppDocument.CpuMcupmDocument ->
                          if (doc.modifiedCount > 0) "${doc.modifiedCount} modified" else "3 tables (Little/Big/Bus)"
                        is OppDocument.GpuFreqDocument ->
                          if (doc.modifiedCount > 0) "${doc.modifiedCount} modified" else "${doc.entries.size} entries (freq/volt/VSRAM)"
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
            AnimatedVisibility(
              visible = activeDocument != null && uiState.selectedTab != MainTab.FLASHER,
              enter =
                fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
                  scaleIn(spring(stiffness = Spring.StiffnessMediumLow), initialScale = 0.85f),
              exit =
                fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
                  scaleOut(spring(stiffness = Spring.StiffnessMedium), targetScale = 0.85f),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                  onClick = {
                    when (uiState.selectedTab) {
                      MainTab.CPU -> onPickCpuFile()
                      MainTab.GPU -> onPickGpuFile()
                      MainTab.FLASHER -> Unit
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
      snackbarHost = {
        SnackbarHost(
          hostState = snackbarHostState,
          modifier = Modifier.padding(bottom = 84.dp),
        )
      },
    ) { innerPadding ->
      Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        AnimatedVisibility(
          visible = uiState.isLoading,
          enter = fadeIn(spring(stiffness = Spring.StiffnessMedium)),
          exit = fadeOut(spring(stiffness = Spring.StiffnessMedium)),
        ) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        HorizontalPager(
          state = mainPagerState,
          userScrollEnabled = true,
          beyondViewportPageCount = 1,
          modifier = Modifier.fillMaxSize(),
        ) { page ->
          val pageOffset =
            ((mainPagerState.currentPage - page) + mainPagerState.currentPageOffsetFraction)
          val absOffset = abs(pageOffset).coerceIn(0f, 1f)
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .graphicsLayer {
                  val scale = 1f - (absOffset * 0.08f)
                  scaleX = scale
                  scaleY = scale
                  alpha = 1f - (absOffset * 0.4f)
                  rotationY = pageOffset * -12f
                  cameraDistance = 12f * density
                },
          ) {
            when (MainTab.entries[page]) {
              MainTab.CPU -> {
                val cpuDoc = uiState.cpuDocument
                if (cpuDoc == null) {
                  EmptyTabState(
                    title = "CPU",
                    subtitle = "Little CPU, Big CPU, and Bus tables",
                    icon = Icons.Rounded.Memory,
                    iconBg = MaterialTheme.colorScheme.secondaryContainer,
                    iconFg = MaterialTheme.colorScheme.onSecondaryContainer,
                    buttonTag = "pick_cpu_file_button",
                    parallaxOffset = pageOffset,
                    onOpenClick = onPickCpuFile,
                  )
                } else {
                  CpuOppTabContent(
                    document = cpuDoc,
                    selectedCpuCluster = uiState.selectedCpuCluster,
                    editingEntryIndex = editingCpuEntryIndex,
                    onEditingEntryChange = { editingCpuEntryIndex = it },
                    onSelectCpuCluster = onSelectCpuCluster,
                    onUpdateCpuEntry = onUpdateCpuEntry,
                    onRevertCpuEntry = onRevertCpuEntry,
                  )
                }
              }

              MainTab.GPU -> {
                val gpuDoc = uiState.gpuDocument
                if (gpuDoc == null) {
                  EmptyTabState(
                    title = "GPU",
                    subtitle = "Frequency, voltage, and VSRAM table",
                    icon = Icons.Rounded.DeveloperBoard,
                    iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                    iconFg = MaterialTheme.colorScheme.onTertiaryContainer,
                    buttonTag = "pick_gpu_file_button",
                    parallaxOffset = pageOffset,
                    onOpenClick = onPickGpuFile,
                  )
                } else {
                  GpuOppTabContent(
                    document = gpuDoc,
                    autoVsram = uiState.gpuAutoVsram,
                    enterVoltAsEffective = uiState.gpuEnterVoltAsEffective,
                    onAutoVsramChange = onGpuAutoVsramChange,
                    onEnterVoltAsEffectiveChange = onGpuEnterVoltAsEffectiveChange,
                    editingEntryIndex = editingGpuEntryIndex,
                    onEditingEntryChange = { editingGpuEntryIndex = it },
                    onUpdateGpuEntry = onUpdateGpuEntry,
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
                  selectedImageName = uiState.flashPickedImageName,
                  selectedImageSizeBytes = uiState.flashPickedImageSizeBytes,
                  useEditorCpuDocument = uiState.flashUseEditorCpuDoc,
                  loadedCpuDoc = uiState.cpuDocument,
                  isFlashing = uiState.isFlashing,
                  lastFlashResult = uiState.lastFlashResult,
                  onProbeDevice = onProbeFlashDevice,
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

    FloatingBottomBar(
      pagerState = mainPagerState,
      hasCpuDoc = uiState.cpuDocument != null,
      hasGpuDoc = uiState.gpuDocument != null,
      hasFlashIndicator = uiState.lastFlashResult?.success == true,
      showExportAction = activeDocument != null && uiState.selectedTab != MainTab.FLASHER,
      onSelectTab = { tab ->
        editingCpuEntryIndex = null
        editingGpuEntryIndex = null
        onSelectTab(tab)
      },
      onExport = onExport,
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(horizontal = 10.dp, vertical = 14.dp),
    )
  }
}

@Composable
private fun EmptyTabState(
  title: String,
  subtitle: String,
  icon: ImageVector,
  iconBg: Color,
  iconFg: Color,
  buttonTag: String,
  parallaxOffset: Float = 0f,
  onOpenClick: () -> Unit,
) {
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(start = 24.dp, end = 24.dp, bottom = 96.dp),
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
        modifier =
          Modifier
            .size(72.dp)
            .graphicsLayer {
              translationX = -parallaxOffset * 36.dp.toPx()
            },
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

      Button(
        onClick = onOpenClick,
        modifier = Modifier.padding(top = 6.dp).heightIn(min = 48.dp).testTag(buttonTag),
      ) {
        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Open file")
      }
    }
  }
}

@Composable
private fun FloatingBottomBar(
  pagerState: PagerState,
  hasCpuDoc: Boolean,
  hasGpuDoc: Boolean,
  hasFlashIndicator: Boolean,
  showExportAction: Boolean,
  onSelectTab: (MainTab) -> Unit,
  onExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scope = rememberCoroutineScope()
  val slotWidth = 90.dp
  val slotHeight = 48.dp
  val maxPageIndex = (MainTab.entries.size - 1).toFloat()

  val clampedFraction =
    (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, maxPageIndex)
  val cpuWeight = (1f - abs(clampedFraction - 0f)).coerceIn(0f, 1f)
  val gpuWeight = (1f - abs(clampedFraction - 1f)).coerceIn(0f, 1f)
  val flasherWeight = (1f - abs(clampedFraction - 2f)).coerceIn(0f, 1f)

  val selectPage: (Int) -> Unit = { targetPage ->
    val targetTab = MainTab.entries.getOrNull(targetPage) ?: MainTab.CPU
    onSelectTab(targetTab)
    scope.launch {
      pagerState.animateScrollToPage(
        page = targetPage,
        animationSpec =
          spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
      )
    }
  }

  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      shape = CircleShape,
      tonalElevation = 4.dp,
      shadowElevation = 6.dp,
    ) {
      Box(modifier = Modifier.padding(6.dp)) {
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
          FloatingTabPill(
            label = "CPU",
            icon = Icons.Rounded.Memory,
            activeWeight = cpuWeight,
            hasIndicator = hasCpuDoc,
            testTag = "bottom_tab_cpu",
            onClick = { selectPage(0) },
            modifier = Modifier.width(slotWidth).height(slotHeight),
          )
          FloatingTabPill(
            label = "GPU",
            icon = Icons.Rounded.DeveloperBoard,
            activeWeight = gpuWeight,
            hasIndicator = hasGpuDoc,
            testTag = "bottom_tab_gpu",
            onClick = { selectPage(1) },
            modifier = Modifier.width(slotWidth).height(slotHeight),
          )
          FloatingTabPill(
            label = "Flash",
            icon = Icons.Rounded.FlashOn,
            activeWeight = flasherWeight,
            hasIndicator = hasFlashIndicator,
            testTag = "bottom_tab_flasher",
            onClick = { selectPage(2) },
            modifier = Modifier.width(slotWidth).height(slotHeight),
          )
        }
      }
    }

    AnimatedVisibility(
      visible = showExportAction,
      enter =
        fadeIn(spring(stiffness = Spring.StiffnessMedium)) +
          scaleIn(
            spring(
              dampingRatio = Spring.DampingRatioLowBouncy,
              stiffness = Spring.StiffnessMediumLow,
            ),
            initialScale = 0.8f,
          ) +
          expandHorizontally(spring(stiffness = Spring.StiffnessMediumLow)),
      exit =
        fadeOut(spring(stiffness = Spring.StiffnessMedium)) +
          scaleOut(spring(stiffness = Spring.StiffnessMedium), targetScale = 0.8f) +
          shrinkHorizontally(spring(stiffness = Spring.StiffnessMediumLow)),
    ) {
      FloatingActionButton(
        onClick = onExport,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.testTag("editor_export_fab"),
      ) {
        Icon(Icons.Rounded.Save, contentDescription = "Export")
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

  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()
  val pressScale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.94f else 1f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMedium,
        ),
      label = "pillScale",
    )

  Box(
    modifier =
      modifier
        .graphicsLayer {
          scaleX = pressScale
          scaleY = pressScale
        }
        .clip(CircleShape)
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          onClick = onClick,
        )
        .testTag(testTag),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = contentColor,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (activeWeight > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
        color = contentColor,
        maxLines = 1,
      )
      if (hasIndicator) {
        Surface(
          color =
            if (activeWeight > 0.5f) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            },
          shape = CircleShape,
          modifier = Modifier.size(5.dp),
        ) {}
      }
    }
  }
}
