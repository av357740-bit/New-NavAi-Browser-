package com.jestk.browser.ui.overlays

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.jestk.browser.domain.model.Workspace
import com.jestk.browser.ui.components.workspaceDisplayName
import com.jestk.browser.ui.viewmodel.BrowserUiEvent
import com.jestk.browser.ui.viewmodel.BrowserUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val PAGE_SPACING_DP = 16
private const val CARD_HEIGHT_FRACTION = 0.94f
private const val MAX_CARD_WIDTH_FRACTION = 0.72f
private const val DISMISS_FLING_VELOCITY_PX_PER_S = 1000f

@Composable
internal fun WorkspacesCarouselArea(
    uiState: BrowserUiState,
    workspaces: List<Workspace>,
    activeWorkspaceId: String,
    pagerState: PagerState,
    switcher: WorkspaceSwitcherState,
    density: Density,
    coroutineScope: CoroutineScope,
    cardAspect: Float,
    overviewSize: IntSize,
    isDark: Boolean,
    isSettled: Boolean,
    isClosing: Boolean,
    selectingWorkspaceId: String?,
    selectProgress: Animatable<Float, AnimationVector1D>,
    selectionEase: Float,
    selectionChromeFade: Float,
    selectionTranslation: Offset,
    selectFullDragPx: Float,
    dismissThresholdPx: Float,
    rootCoordinates: () -> LayoutCoordinates?,
    pagerOrigin: () -> Offset,
    onPagerOrigin: (Offset) -> Unit,
    chromeAlphaFor: (Float) -> Float,
    neighbourAlphaFor: (Float) -> Float,
    onBeginSelection: (String) -> Unit,
    onCompleteSelection: (String) -> Unit,
    onCancelSelection: () -> Unit,
    onCloseToActive: (Boolean) -> Unit,
    onCardPositioned: (String, Offset) -> Unit,
    onSelect: (Workspace) -> Unit,
    onEdit: (Workspace) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectionActive = selectingWorkspaceId != null
    BoxWithConstraints(
        modifier = modifier.testTag("workspaces_carousel_box"),
        contentAlignment = Alignment.Center,
    ) {
        val headerPx = with(density) { CARD_HEADER_HEIGHT_DP.dp.toPx() }
        val chromePx = with(density) { (CARD_HEADER_HEIGHT_DP + CARD_FOOTER_HEIGHT_DP).dp.toPx() }
        val maxHeightPx = with(density) { maxHeight.toPx() }
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val cardWidthPx = minOf(
            (maxHeightPx * CARD_HEIGHT_FRACTION - chromePx) * cardAspect,
            maxWidthPx * MAX_CARD_WIDTH_FRACTION,
        )
        val cardHeightPx = cardWidthPx / cardAspect
        val sidePaddingDp = with(density) { ((maxWidthPx - cardWidthPx) / 2f).toDp() }
        val itemHeightPx = cardHeightPx + chromePx
        val cardWidthDp = with(density) { cardWidthPx.toDp() }
        val itemHeightDp = with(density) { itemHeightPx.toDp() }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 2,
            pageSize = PageSize.Fixed(cardWidthDp),
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                pagerSnapDistance = PagerSnapDistance.atMost(workspaces.size),
            ),
            userScrollEnabled = isSettled && !selectionActive && !isClosing,
            contentPadding = PaddingValues(horizontal = sidePaddingDp),
            pageSpacing = PAGE_SPACING_DP.dp,
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val root = rootCoordinates() ?: return@onGloballyPositioned
                    val origin = root.localPositionOf(coords, Offset.Zero)
                    onPagerOrigin(origin)
                    val centerX = origin.x + coords.size.width / 2f
                    val previewTop = origin.y + (coords.size.height - itemHeightPx) / 2f + headerPx
                    switcher.restCardRect = Rect(
                        centerX - cardWidthPx / 2f,
                        previewTop,
                        centerX + cardWidthPx / 2f,
                        previewTop + cardHeightPx,
                    )
                }
                .carouselSwipeDownGesture(
                    onStart = start@{
                        if (isClosing || selectionActive) return@start false
                        val workspace = workspaces.getOrNull(pagerState.currentPage) ?: return@start false
                        if (workspace.id != activeWorkspaceId) {
                            if (!isSettled) return@start false
                            onBeginSelection(workspace.id)
                        }
                        true
                    },
                    onDrag = { downPx ->
                        coroutineScope.launch {
                            if (selectingWorkspaceId == null) {
                                switcher.progress.snapTo((1f - downPx / switcher.fullDragDistancePx()).coerceIn(0f, 1f))
                            } else {
                                selectProgress.snapTo((downPx / selectFullDragPx).coerceIn(0f, 1f))
                            }
                        }
                    },
                    onEnd = { downPx, velocity, cancelled ->
                        val complete = !cancelled &&
                            (downPx >= dismissThresholdPx || velocity > DISMISS_FLING_VELOCITY_PX_PER_S)
                        val target = selectingWorkspaceId
                        when {
                            target != null && complete -> onCompleteSelection(target)
                            target != null -> onCancelSelection()
                            complete -> onCloseToActive(false)
                            else -> coroutineScope.launch { switcher.animateOpen() }
                        }
                    },
                )
                .graphicsLayer {
                    if (selectingWorkspaceId != null) return@graphicsLayer
                    val active = switcher.activeCardRect
                    if (active.width <= 0f) return@graphicsLayer
                    val live = switcher.liveRect
                    val k = live.width / active.width
                    val origin = pagerOrigin()
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = k
                    scaleY = k
                    translationX = live.center.x - origin.x - k * (active.center.x - origin.x)
                    translationY = live.center.y - origin.y - k * (active.center.y - origin.y)
                },
        ) { page ->
            val workspace = workspaces.getOrNull(page) ?: return@HorizontalPager
            WorkspaceCarouselPage(
                workspace = workspace,
                uiState = uiState,
                activeWorkspaceId = activeWorkspaceId,
                selectingWorkspaceId = selectingWorkspaceId,
                selectionEase = selectionEase,
                selectionChromeFade = selectionChromeFade,
                selectionTranslation = selectionTranslation,
                overviewSize = overviewSize,
                cardWidthPx = cardWidthPx,
                cardHeightPx = cardHeightPx,
                cardWidthDp = cardWidthDp,
                itemHeightDp = itemHeightDp,
                isDark = isDark,
                switcher = switcher,
                rootCoordinates = rootCoordinates,
                chromeAlphaFor = chromeAlphaFor,
                neighbourAlphaFor = neighbourAlphaFor,
                onCardPositioned = onCardPositioned,
                onSelect = onSelect,
                onEdit = { if (!selectionActive && !isClosing) onEdit(it) },
            )
        }
    }
}

@Composable
internal fun WorkspaceCarouselPage(
    workspace: Workspace,
    uiState: BrowserUiState,
    activeWorkspaceId: String,
    selectingWorkspaceId: String?,
    selectionEase: Float,
    selectionChromeFade: Float,
    selectionTranslation: Offset,
    overviewSize: IntSize,
    cardWidthPx: Float,
    cardHeightPx: Float,
    cardWidthDp: Dp,
    itemHeightDp: Dp,
    isDark: Boolean,
    switcher: WorkspaceSwitcherState,
    rootCoordinates: () -> LayoutCoordinates?,
    chromeAlphaFor: (Float) -> Float,
    neighbourAlphaFor: (Float) -> Float,
    onCardPositioned: (String, Offset) -> Unit,
    onSelect: (Workspace) -> Unit,
    onEdit: (Workspace) -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val isActive = workspace.id == activeWorkspaceId
        val isSelected = selectingWorkspaceId == workspace.id
        val selectionActive = selectingWorkspaceId != null

        val allTabs = if (uiState.allTabs.isNotEmpty()) uiState.allTabs else uiState.tabs
        val wsTabs = allTabs.filter { it.workspaceId == workspace.id }
        val activeTab = if (isActive) {
            uiState.activeTab ?: wsTabs.find { it.id == uiState.activeTabId } ?: wsTabs.firstOrNull()
        } else {
            wsTabs.find { it.isActive }
                ?: wsTabs.maxByOrNull { it.lastActiveTimestamp }
                ?: wsTabs.firstOrNull()
        }
        val activeTabIndex = activeTab?.let { tab ->
            wsTabs.indexOfFirst { it.id == tab.id }.coerceAtLeast(0)
        } ?: 0

        val fullScale = if (overviewSize.width > 0) {
            maxOf(overviewSize.width / cardWidthPx, overviewSize.height / cardHeightPx)
        } else 1f
        val cardScale = when {
            isSelected -> lerp(1f, fullScale, selectionEase)
            isActive -> 1f
            else -> 1f - selectionEase * 0.1f
        }
        val cardCornerRadius = if (isSelected) {
            (WORKSPACE_CARD_CORNER_RADIUS_DP * (1f - selectionEase)).dp
        } else WORKSPACE_CARD_CORNER_RADIUS_DP.dp
        val selectionFade = if (isSelected) 1f else 1f - selectionEase
        val cardTranslation = if (isSelected) selectionTranslation * selectionEase else Offset.Zero

        WorkspaceOverviewCard(
            workspace = workspace,
            isActive = isActive,
            isDark = isDark,
            tabCount = wsTabs.size,
            activeTab = activeTab,
            activeTabIndex = activeTabIndex,
            uiState = uiState,
            cornerRadiusDp = cardCornerRadius,
            isLiveCard = isActive,
            onSelect = { onSelect(workspace) },
            onEdit = { onEdit(workspace) },
            chromeAlpha = {
                chromeAlphaFor(switcher.progress.value) *
                    if (isSelected) selectionChromeFade else selectionFade
            },
            modifier = Modifier.size(cardWidthDp, itemHeightDp),
            previewModifier = Modifier
                .zIndex(if (isSelected) 1f else 0f)
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                    alpha = when {
                        isSelected || isActive -> 1f
                        else -> neighbourAlphaFor(switcher.progress.value) * selectionFade
                    }
                    translationX = cardTranslation.x
                    translationY = cardTranslation.y
                    transformOrigin = TransformOrigin.Center
                }
                .onGloballyPositioned { coords ->
                    val root = rootCoordinates()
                    if (!selectionActive && root != null) {
                        onCardPositioned(
                            workspace.id,
                            root.localPositionOf(
                                coords,
                                Offset(coords.size.width / 2f, coords.size.height / 2f),
                            ),
                        )
                    }
                },
        )
    }
}

@Composable
internal fun WorkspacesOverviewSheets(
    workspaces: List<Workspace>,
    editingWorkspace: Workspace?,
    isNewWorkspaceSheetVisible: Boolean,
    workspaceToDelete: Workspace?,
    onEvent: (BrowserUiEvent) -> Unit,
    onDismissEdit: () -> Unit,
    onRequestDelete: (Workspace) -> Unit,
    onDismissNew: () -> Unit,
    onDismissDelete: () -> Unit,
) {
    if (editingWorkspace != null) {
        WorkspaceEditBottomSheet(
            workspace = editingWorkspace,
            isLastWorkspace = workspaces.size <= 1,
            onDismiss = onDismissEdit,
            onSave = { newName, newColor, webPrefs ->
                onEvent(BrowserUiEvent.UpdateWorkspace(editingWorkspace.copy(name = newName, color = newColor, webPrefs = webPrefs)))
                onDismissEdit()
            },
            onDelete = {
                onRequestDelete(editingWorkspace)
                onDismissEdit()
            },
        )
    }

    if (isNewWorkspaceSheetVisible) {
        WorkspaceEditBottomSheet(
            workspace = null,
            isLastWorkspace = false,
            onDismiss = onDismissNew,
            onSave = { name, color, webPrefs ->
                onEvent(BrowserUiEvent.CreateWorkspace(name, color, webPrefs))
                onDismissNew()
            },
        )
    }

    if (workspaceToDelete != null) {
        WorkspaceDeleteConfirmPrompt(
            workspaceName = workspaceDisplayName(workspaceToDelete),
            onConfirm = {
                onEvent(BrowserUiEvent.DeleteWorkspace(workspaceToDelete.id))
                onDismissDelete()
            },
            onDismiss = onDismissDelete,
        )
    }
}
