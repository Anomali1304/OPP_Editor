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
import androidx.compose.material.icons.rounded.Home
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
  onPickGpuFile: () -> Unit,
  onSelectCpuCluster: (CpuCluster) -> Unit,
  onUpdateCpuEntry: (CpuCluster, Int, Int, Int, Int) -> String?,
  onRevertCpuEntry: (CpuCluster, Int) -> Unit,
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
  val activeDocument = uiState.document

  val mainPagerState = rememberPagerState(
    initialPage = uiState.selectedTab.ordinal,
    pageCount = { MainTab.entries.size },
  )

  LaunchedEffect(uiState.selectedTab) {
    val targetPage = uiState.selectedTab.ordinal
    if (mainPagerState.currentPage != targetPage || mainPagerState.currentPageOffsetFraction != 0f) {
      mainPagerState.animateScrollToPage(
        page = targetPage,
        animationSpec = tween(durationMillis = 200),
      )
    }
  }

  LaunchedEffect(mainPagerState) {
    snapshotFlow { mainPagerState.settledPage }
      .distinctUntilChanged()
      .collect { page ->
        val settledTab = MainTab.entries.getOrNull(page) ?: return@collect
        if (settledTab != uiState.selectedTab) {
          onSelectTab(settledTab)
        }
      }
  }

  var backProgress by remember { mutableFloatStateOf(0f) }
  var backSwipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

  PredictiveBackHandler(
    enabled = uiState.selectedTab != MainTab.HOME,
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
      uiState.selectedTab == MainTab.HOME -> TopBarHeaderState.DefaultApp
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
                      modifier = Modifier.size(42.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          painter = painterResource(id = R.drawable.ic_launcher_foreground),
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.onPrimaryContainer,
                          modifier = Modifier.size(38.dp),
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
                      modifier = Modifier.size(42.dp),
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
                          val visibleMod =
                            doc.tables.sumOf { table ->
                              val visible =
                                if (table.entries.size > 1 && table.entries.last().isDup) {
                                  table.entries.dropLast(1)
                                } else {
                                  table.entries
                                }
                              visible.count { it.isModified }
                            }
                          if (visibleMod > 0) "$visibleMod modified" else "Little · Big · Bus"
                        }
                        is OppDocument.GpuFreqDocument ->
                          if (doc.modifiedCount > 0) "${doc.modifiedCount} modified" else "${doc.entries.size} levels (MHz / mV)"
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
              visible = activeDocument != null &&
                (uiState.selectedTab == MainTab.CPU || uiState.selectedTab == MainTab.GPU),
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
      snackbarHost = {
        SnackbarHost(
          hostState = snackbarHostState,
          modifier = Modifier.padding(bottom = 88.dp),
        )
      },
    ) { innerPadding ->
      Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        AnimatedVisibility(
          visible = uiState.isLoading,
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
          when (MainTab.entries[page]) {
            MainTab.HOME -> {
              HomeTabContent(
                cpuDocument = uiState.cpuDocument,
                gpuDocument = uiState.gpuDocument,
                deviceSlotInfo = uiState.deviceSlotInfo,
                isProbingDevice = uiState.isProbingDevice,
                onNavigateToTab = onSelectTab,
                onPickCpuFile = onPickCpuFile,
                onPickGpuFile = onPickGpuFile,
              )
            }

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
                  onOpenClick = onPickCpuFile,
                )
              } else {
                CpuOppTabContent(
                  document = cpuDoc,
                  selectedCpuCluster = uiState.selectedCpuCluster,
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
                  subtitle = "Frequency, voltage & VSRAM table (MHz / mV)",
                  icon = Icons.Rounded.DeveloperBoard,
                  iconBg = MaterialTheme.colorScheme.tertiaryContainer,
                  iconFg = MaterialTheme.colorScheme.onTertiaryContainer,
                  buttonTag = "pick_gpu_file_button",
                  onOpenClick = onPickGpuFile,
                )
              } else {
                GpuOppTabContent(
                  document = gpuDoc,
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

    FloatingBottomBar(
      pagerState = mainPagerState,
      hasCpuDoc = uiState.cpuDocument != null,
      hasGpuDoc = uiState.gpuDocument != null,
      hasFlashIndicator = uiState.lastFlashResult?.success == true,
      showExportAction =
        activeDocument != null &&
          (uiState.selectedTab == MainTab.CPU || uiState.selectedTab == MainTab.GPU),
      onSelectTab = onSelectTab,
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
  val slotWidth = 64.dp
  val slotHeight = 52.dp
  val maxPageIndex = (MainTab.entries.size - 1).toFloat()

  val clampedFraction =
    (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, maxPageIndex)
  val homeWeight = (1f - abs(clampedFraction - 0f)).coerceIn(0f, 1f)
  val cpuWeight = (1f - abs(clampedFraction - 1f)).coerceIn(0f, 1f)
  val gpuWeight = (1f - abs(clampedFraction - 2f)).coerceIn(0f, 1f)
  val flasherWeight = (1f - abs(clampedFraction - 3f)).coerceIn(0f, 1f)

  val selectPage: (Int) -> Unit = { targetPage ->
    val targetTab = MainTab.entries.getOrNull(targetPage) ?: MainTab.HOME
    onSelectTab(targetTab)
    scope.launch {
      pagerState.animateScrollToPage(
        page = targetPage,
        animationSpec = tween(durationMillis = 200),
      )
    }
  }

  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Surface(
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      shape = RoundedCornerShape(28.dp),
      tonalElevation = 4.dp,
      shadowElevation = 6.dp,
    ) {
      Box(modifier = Modifier.padding(6.dp)) {
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer,
          shape = RoundedCornerShape(24.dp),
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
            label = "Home",
            icon = Icons.Rounded.Home,
            activeWeight = homeWeight,
            hasIndicator = false,
            testTag = "bottom_tab_home",
            onClick = { selectPage(MainTab.HOME.ordinal) },
            modifier = Modifier.width(slotWidth).height(slotHeight),
          )
          FloatingTabPill(
            label = "CPU",
            icon = Icons.Rounded.Memory,
            activeWeight = cpuWeight,
            hasIndicator = hasCpuDoc,
            testTag = "bottom_tab_cpu",
            onClick = { selectPage(MainTab.CPU.ordinal) },
            modifier = Modifier.width(slotWidth).height(slotHeight),
          )
          FloatingTabPill(
            label = "GPU",
            icon = Icons.Rounded.DeveloperBoard,
            activeWeight = gpuWeight,
            hasIndicator = hasGpuDoc,
            testTag = "bottom_tab_gpu",
            onClick = { selectPage(MainTab.GPU.ordinal) },
            modifier = Modifier.width(slotWidth).height(slotHeight),
          )
          FloatingTabPill(
            label = "Flash",
            icon = Icons.Rounded.FlashOn,
            activeWeight = flasherWeight,
            hasIndicator = hasFlashIndicator,
            testTag = "bottom_tab_flasher",
            onClick = { selectPage(MainTab.FLASHER.ordinal) },
            modifier = Modifier.width(slotWidth).height(slotHeight),
          )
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

  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(24.dp))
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
          modifier = Modifier.padding(horizontal = 4.dp).size(19.dp),
        )
        if (hasIndicator) {
          Surface(
            color =
              if (activeWeight > 0.5f) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
              },
            shape = CircleShape,
            modifier = Modifier.size(6.dp),
          ) {}
        }
      }
      Spacer(Modifier.height(2.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = if (activeWeight > 0.5f) FontWeight.SemiBold else FontWeight.Medium,
        color = contentColor,
        maxLines = 1,
      )
    }
  }
}
