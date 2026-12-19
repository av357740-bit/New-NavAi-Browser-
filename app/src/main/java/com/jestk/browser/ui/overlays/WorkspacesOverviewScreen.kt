package com.jestk.browser.ui.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.jestk.browser.domain.model.Workspace
import com.jestk.browser.ui.theme.LocalIsDarkTheme
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import kotlinx.coroutines.launch

private const val DISMISS_THRESHOLD_DP = 100
private const val SELECT_FULL_DRAG_DP = 240
private const val SELECTION_DURATION_MS = 340

/** Header and card chrome appear over the last part of the open transition. */
private fun chromeAlphaFor(progress: Float): Float = ((progress - 0.45f) / 0.55f).coerceIn(0f, 1f)

/** Neighbour cards slide in with the live card; they only fade at the very start. */
private fun neighbourAlphaFor(progress: Float): Float = (progress * 2.5f).coerceIn(0f, 1f)

private val HiddenOverview = Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {}

/** Plain holder so layout callbacks can share coordinates without triggering recomposition. */
private class CoordinatesHolder {
    var root: LayoutCoordinates? = null
    var pagerOrigin: Offset = Offset.Zero
}

/**
 * Android Recents-style Workspaces Overview Screen: a horizontal carousel of workspace cards, a
 * "New workspace" button below it, and an options sheet to edit or delete.
 *
 * The transition is driven by [switcher] ([WorkspaceSwitcherState.progress]): the live app content
 * shrinks into the active card's slot and the whole carousel is transformed with it, so opening
 * from the dock follows the finger seamlessly. The active card is a transparent window over the
 * live content.
 *
 * - Tap / swipe down on the active card (or back / close) reverses the same transition.
 * - Tap / swipe down on another card expands that card's snapshot to full screen, then switches.
 */
@Composable
fun WorkspacesOverviewScreen(
    uiState: BrowserUiState,
    onEvent: (BrowserUiEvent) -> Unit,
    modifier: Modifier = Modifier,
    switcher: WorkspaceSwitcherState = rememberWorkspaceSwitcherState(),
    isShown: Boolean = true,
) {
    // Composed ahead of opening, the screen is laid out but not drawn, read out or listening.
    var wasShown by remember { mutableStateOf(isShown) }
    if (isShown) wasShown = true
    val isDark = LocalIsDarkTheme.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val currentOnEvent by rememberUpdatedState(onEvent)

    val workspaces = uiState.workspaces
    val activeWorkspaceId = uiState.activeWorkspaceId
    val activeWorkspaceIndex = remember(workspaces, activeWorkspaceId) {
        workspaces.indexOfFirst { it.id == activeWorkspaceId }.coerceAtLeast(0)
    }
    val currentActiveIndex by rememberUpdatedState(activeWorkspaceIndex)

    val pageCount = workspaces.size
    val pagerState = rememberPagerState(initialPage = activeWorkspaceIndex, pageCount = { pageCount })
    LaunchedEffect(activeWorkspaceIndex) {
        if (activeWorkspaceIndex in 0 until pageCount && pagerState.currentPage != activeWorkspaceIndex) {
            pagerState.scrollToPage(activeWorkspaceIndex)
        }
    }

    // Programmatic opens (hint tap, tests) shrink the live app on their own;
    // a dock drag already drives the progress with the finger.
    LaunchedEffect(isShown) {
        if (isShown && switcher.progress.value < 1f) switcher.animateOpen()
    }

    // The live card follows the active card while the carousel scrolls.
    DisposableEffect(switcher, pagerState) {
        switcher.activeCardScrollX = {
            val info = pagerState.layoutInfo
            (currentActiveIndex - pagerState.currentPage - pagerState.currentPageOffsetFraction) *
                (info.pageSize + info.pageSpacing)
        }
        onDispose { switcher.activeCardScrollX = { 0f } }
    }

    var editingWorkspace by remember { mutableStateOf<Workspace?>(null) }
    var isNewWorkspaceSheetVisible by remember { mutableStateOf(false) }
    var workspaceToDelete by remember { mutableStateOf<Workspace?>(null) }

    val coordinates = remember { CoordinatesHolder() }
    var overviewSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val isSettled by remember { derivedStateOf { switcher.progress.value >= 1f } }
    var isClosing by remember { mutableStateOf(false) }

    // Selecting another workspace: its snapshot scales from its own center to full screen.
    var selectingWorkspaceId by remember { mutableStateOf<String?>(null) }
    val selectProgress = remember { Animatable(0f) }
    var selectionTranslation by remember { mutableStateOf(Offset.Zero) }
    val cardCenters = remember { mutableStateMapOf<String, Offset>() }
    val selectFullDragPx = with(density) { SELECT_FULL_DRAG_DP.dp.toPx() }
    val dismissThresholdPx = with(density) { DISMISS_THRESHOLD_DP.dp.toPx() }

    val closeToActive: (scrollFirst: Boolean) -> Unit = { scrollFirst ->
        if (!isClosing && selectingWorkspaceId == null) {
            isClosing = true
            coroutineScope.launch {
                if (scrollFirst && pagerState.currentPage != activeWorkspaceIndex) {
                    pagerState.animateScrollToPage(activeWorkspaceIndex)
                }
                switcher.animateClose()
                currentOnEvent(BrowserUiEvent.CloseWorkspacesOverview)
            }
        }
    }
    val beginSelection: (String) -> Unit = { targetId ->
        selectingWorkspaceId = targetId
        val rootCenter = Offset(overviewSize.width / 2f, overviewSize.height / 2f)
        selectionTranslation = rootCenter - (cardCenters[targetId] ?: rootCenter)
        switcher.liveAlphaOverride = { 1f - selectProgress.value }
    }
    val completeSelection: (String) -> Unit = { targetId ->
        coroutineScope.launch {
            selectProgress.animateTo(1f, tween(SELECTION_DURATION_MS, easing = FastOutSlowInEasing))
            // The expanded snapshot now covers the screen: restore the live app to full screen
            // underneath, so the exit fade reveals the switched workspace in place.
            switcher.liveAlphaOverride = null
            switcher.progress.snapTo(0f)
            if (targetId != activeWorkspaceId) currentOnEvent(BrowserUiEvent.SwitchWorkspace(targetId))
            currentOnEvent(BrowserUiEvent.CloseWorkspacesOverview)
        }
    }
    val cancelSelection: () -> Unit = {
        coroutineScope.launch {
            selectProgress.animateTo(0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium))
            selectingWorkspaceId = null
            switcher.liveAlphaOverride = null
        }
    }
    val selectWorkspace: (Workspace) -> Unit = { workspace ->
        when {
            isClosing || selectingWorkspaceId != null -> Unit
            workspace.id == activeWorkspaceId -> closeToActive(false)
            isSettled -> {
                beginSelection(workspace.id)
                completeSelection(workspace.id)
            }
        }
    }

    BackHandler(enabled = isShown) { closeToActive(true) }

    val selectionEase = selectProgress.value
    val selectionActive = selectingWorkspaceId != null
    // Chrome fades out faster than the selected card reaches full screen.
    val selectionChromeFade = (1f - selectionEase * 1.6f).coerceIn(0f, 1f)

    // Card size keeps the root aspect ratio so the live app scales into it uniformly.
    val configuration = LocalConfiguration.current
    val rootSize = switcher.rootSize
    val cardAspect = if (rootSize.width > 0 && rootSize.height > 0) {
        rootSize.width.toFloat() / rootSize.height.toFloat()
    } else {
        configuration.screenWidthDp.toFloat() / configuration.screenHeightDp.toFloat()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates.root = it }
            .onSizeChanged {
                overviewSize = it
                if (switcher.rootSize == androidx.compose.ui.unit.IntSize.Zero) switcher.rootSize = it
            }
            // Blocks touches from reaching the (faded) dock and page underneath.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .then(if (wasShown) Modifier.testTag("workspaces_overview_screen") else HiddenOverview),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            WorkspacesOverviewHeader(
                onClose = { closeToActive(true) },
                modifier = Modifier.graphicsLayer {
                    alpha = chromeAlphaFor(switcher.progress.value) * selectionChromeFade
                },
            )

            WorkspacesCarouselArea(
                uiState = uiState,
                workspaces = workspaces,
                activeWorkspaceId = activeWorkspaceId,
                pagerState = pagerState,
                switcher = switcher,
                density = density,
                coroutineScope = coroutineScope,
                cardAspect = cardAspect,
                overviewSize = overviewSize,
                isDark = isDark,
                isSettled = isSettled,
                isClosing = isClosing,
                selectingWorkspaceId = selectingWorkspaceId,
                selectProgress = selectProgress,
                selectionEase = selectionEase,
                selectionChromeFade = selectionChromeFade,
                selectionTranslation = selectionTranslation,
                selectFullDragPx = selectFullDragPx,
                dismissThresholdPx = dismissThresholdPx,
                rootCoordinates = { coordinates.root },
                pagerOrigin = { coordinates.pagerOrigin },
                onPagerOrigin = { coordinates.pagerOrigin = it },
                chromeAlphaFor = ::chromeAlphaFor,
                neighbourAlphaFor = ::neighbourAlphaFor,
                onBeginSelection = beginSelection,
                onCompleteSelection = completeSelection,
                onCancelSelection = cancelSelection,
                onCloseToActive = closeToActive,
                onCardPositioned = { id, center -> cardCenters[id] = center },
                onSelect = selectWorkspace,
                onEdit = { editingWorkspace = it },
                modifier = Modifier.fillMaxWidth().weight(1f),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 16.dp)
                    .graphicsLayer { alpha = chromeAlphaFor(switcher.progress.value) * selectionChromeFade },
            ) {
                WorkspacesBrandFooter(modifier = Modifier.weight(1f))
                NewWorkspaceButton(
                    onClick = { if (isSettled && !selectionActive && !isClosing) isNewWorkspaceSheetVisible = true },
                )
            }
        }

        WorkspacesOverviewSheets(
            workspaces = workspaces,
            editingWorkspace = editingWorkspace,
            isNewWorkspaceSheetVisible = isNewWorkspaceSheetVisible,
            workspaceToDelete = workspaceToDelete,
            onEvent = onEvent,
            onDismissEdit = { editingWorkspace = null },
            onRequestDelete = { workspaceToDelete = it },
            onDismissNew = { isNewWorkspaceSheetVisible = false },
            onDismissDelete = { workspaceToDelete = null },
        )
    }
}
