package com.jestk.browser.ui.views

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.jestk.browser.engine.NestedWebView
import kotlin.math.abs
import kotlin.math.max

/** Gesture phases for the Chrome-style pull-down three-action pill. */
enum class PullPillState {
    IDLE,
    ARMED,
    SELECTING,
}

/** The three actions offered left-to-right by the pull-down pill. */
enum class PullPillAction(val index: Int) {
    BOOKMARK(0),
    REFRESH(1),
    FULLSCREEN(2),
    ;

    companion object {
        fun fromIndex(index: Int): PullPillAction = entries.firstOrNull { it.index == index } ?: REFRESH
    }
}

/**
 * Custom SwipeRefreshLayout subclass implementing child-driven nested scrolling for the
 * pull-down three-action pill (Bookmark, Refresh, Fullscreen):
 * 1. Never intercepts touch events — NestedWebView drives nested scroll deltas.
 * 2. Suppresses the native spinner and plain auto-refresh; only releasing while SELECTING acts.
 * 3. Latches SELECTING at threshold so horizontal sliding works even after isLockedHorizontal.
 * 4. Checks [isPullBlocked] directly in canChildScrollUp() (replacing dead child-scroll callbacks).
 */
class JestkSwipeRefreshLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SwipeRefreshLayout(context, attrs) {

    /**
     * The container of the tab WebViews. Found by type, never by index: SwipeRefreshLayout keeps
     * its hidden circle view as another child.
     */
    val tabsContainer: FrameLayout?
        get() = (0 until childCount).map { getChildAt(it) }.firstOrNull { it is FrameLayout } as? FrameLayout

    /** Callback invoked when pull distance latches into SELECTING at the trigger threshold. */
    var onRefreshTriggerReached: (() -> Unit)? = null

    /** Returns true while pull gestures must be ignored (loading, video, fullscreen, AI lock, etc.). */
    var isPullBlocked: (() -> Boolean)? = null

    /** Called whenever pill visibility phase or highlighted index changes. */
    var onPillStateChanged: ((state: PullPillState, selectedIndex: Int) -> Unit)? = null

    /** Called once when the user releases while [PullPillState.SELECTING]. */
    var onPillAction: ((action: PullPillAction) -> Unit)? = null

    private var currentUnconsumed: Float = 0f
    private var pillState: PullPillState = PullPillState.IDLE
    private var selectedIndex: Int = PullPillAction.REFRESH.index
    private var latchedRawX: Float = 0f
    private var latchedRawY: Float = 0f
    private var lastObservedRawX: Float = 0f
    private var lastObservedRawY: Float = 0f
    private var hasObservedTouch: Boolean = false
    private var cancelCurrentGesture: Boolean = false
    private var gestureHandledByTouchUp: Boolean = false

    private val density: Float
        get() = resources.displayMetrics.density

    private val cancelUpSlopPx: Float
        get() = 28f * density

    private val sideZoneHalfWidthPx: Float
        get() = 56f * density

    private val defaultArmThresholdPx: Float
        get() = max(progressViewEndOffset.toFloat(), ViewConfiguration.get(context).scaledTouchSlop * 6f)

    private val refreshThreshold: Float
        get() = if (progressViewEndOffset > 0) progressViewEndOffset.toFloat() else defaultArmThresholdPx

    private val armThreshold: Float
        get() = refreshThreshold * 0.45f

    init {
        setOnRefreshListener {
            if (isRefreshing) isRefreshing = false
        }
        hideNativeSpinner()
    }

    private fun hideNativeSpinner() {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child !is FrameLayout && child !is NestedWebView) {
                child.alpha = 0f
                child.visibility = View.INVISIBLE
            }
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        hideNativeSpinner()
    }

    /** Installs a defensive no-op refresh listener so plain pulls never auto-reload. */
    fun setOnPullRefreshListener(@Suppress("UNUSED_PARAMETER") onRefresh: () -> Unit) {
        setOnRefreshListener {
            if (isRefreshing) isRefreshing = false
        }
    }

    /** Keeps the native spinner off during page loads. */
    fun syncWithPageLoading(@Suppress("UNUSED_PARAMETER") isLoading: Boolean) {
        if (isRefreshing) isRefreshing = false
    }

    /** Resets the pill gesture cleanly (e.g. on tab switch, detach, or AI touch-lock). */
    fun resetPullPill() {
        currentUnconsumed = 0f
        cancelCurrentGesture = false
        gestureHandledByTouchUp = false
        hasObservedTouch = false
        updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
        if (isRefreshing) isRefreshing = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if ((oldw != 0 || oldh != 0) && (w != oldw || h != oldh)) {
            resetPullPill()
        }
    }

    override fun onDetachedFromWindow() {
        resetPullPill()
        super.onDetachedFromWindow()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = false

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        // Never allow SwipeRefreshLayout's built-in spinner/refresh drag path to run.
        if (isRefreshing) isRefreshing = false
        return false
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (isPullBlocked?.invoke() == true && pillState != PullPillState.IDLE) {
            gestureHandledByTouchUp = true
            resetStateOnly()
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (pillState != PullPillState.IDLE) resetStateOnly()
                lastObservedRawX = ev.rawX
                lastObservedRawY = ev.rawY
                hasObservedTouch = true
                cancelCurrentGesture = false
                gestureHandledByTouchUp = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (pillState != PullPillState.IDLE) {
                    gestureHandledByTouchUp = true
                    resetStateOnly()
                    cancelCurrentGesture = true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                lastObservedRawX = ev.rawX
                lastObservedRawY = ev.rawY
                hasObservedTouch = true
                if (ev.pointerCount > 1 && pillState != PullPillState.IDLE) {
                    gestureHandledByTouchUp = true
                    resetStateOnly()
                    cancelCurrentGesture = true
                } else if (pillState == PullPillState.SELECTING) {
                    if (ev.rawY - latchedRawY < -cancelUpSlopPx) {
                        cancelCurrentGesture = true
                        updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
                    } else {
                        updateSelectedIndexFromRawX(ev.rawX)
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                lastObservedRawX = ev.rawX
                lastObservedRawY = ev.rawY
                if (pillState == PullPillState.SELECTING && !cancelCurrentGesture) {
                    val chosen = PullPillAction.fromIndex(selectedIndex)
                    val allowed = isPullBlocked?.invoke() != true
                    gestureHandledByTouchUp = true
                    resetStateOnly()
                    if (allowed) onPillAction?.invoke(chosen)
                    // Forward ACTION_CANCEL instead of ACTION_UP so releasing the pill never taps a link beneath.
                    val cancelEvent = MotionEvent.obtain(ev)
                    cancelEvent.action = MotionEvent.ACTION_CANCEL
                    return try {
                        super.dispatchTouchEvent(cancelEvent)
                    } finally {
                        cancelEvent.recycle()
                    }
                } else if (pillState != PullPillState.IDLE) {
                    gestureHandledByTouchUp = true
                    resetStateOnly()
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                if (pillState != PullPillState.IDLE) {
                    gestureHandledByTouchUp = true
                    resetStateOnly()
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun canChildScrollUp(): Boolean {
        if (isPullBlocked?.invoke() == true) return true
        val nested = activeNestedWebView()
        if (nested != null) {
            return !nested.isPullToRefreshEligible() || nested.canScrollVertically(-1) || nested.scrollY > 0
        }
        val container = tabsContainer
        if (container != null && container.childCount > 0) {
            val topChild = container.getChildAt(container.childCount - 1)
            return topChild.canScrollVertically(-1) || topChild.scrollY > 0
        }
        return false
    }

    override fun onNestedScroll(
        target: View,
        dxConsumed: Int,
        dyConsumed: Int,
        dxUnconsumed: Int,
        dyUnconsumed: Int,
        type: Int,
        consumed: IntArray,
    ) {
        super.onNestedScroll(target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, type, consumed)
        handleNestedScrollForHaptic(dyUnconsumed)
        if (pillState == PullPillState.SELECTING) {
            updateSelectedIndexFromChild()
        }
    }

    override fun onNestedScroll(
        target: View,
        dxConsumed: Int,
        dyConsumed: Int,
        dxUnconsumed: Int,
        dyUnconsumed: Int,
        type: Int,
    ) {
        super.onNestedScroll(target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, type)
        handleNestedScrollForHaptic(dyUnconsumed)
        if (pillState == PullPillState.SELECTING) {
            updateSelectedIndexFromChild()
        }
    }

    override fun onNestedPreScroll(target: View, dx: Int, dy: Int, consumed: IntArray, type: Int) {
        super.onNestedPreScroll(target, dx, dy, consumed, type)
        if (dy > 0 && currentUnconsumed > 0f) {
            currentUnconsumed = max(0f, currentUnconsumed - dy)
            if (pillState == PullPillState.ARMED && currentUnconsumed < armThreshold) {
                updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
            }
        }
    }

    override fun onStopNestedScroll(target: View, type: Int) {
        super.onStopNestedScroll(target, type)
        finishNestedScrollGesture()
    }

    override fun onStopNestedScroll(target: View) {
        super.onStopNestedScroll(target)
        finishNestedScrollGesture()
    }

    private fun handleNestedScrollForHaptic(dyUnconsumed: Int) {
        if (cancelCurrentGesture || isPullBlocked?.invoke() == true || !isEnabled) {
            if (pillState != PullPillState.IDLE) resetStateOnly()
            return
        }
        if (pillState == PullPillState.SELECTING) {
            // Latched once threshold is crossed; isLockedHorizontal cannot cancel it.
            return
        }
        if (dyUnconsumed < 0 && !canChildScrollUp()) {
            currentUnconsumed += abs(dyUnconsumed)
            if (currentUnconsumed >= refreshThreshold) {
                val nested = activeNestedWebView()
                latchedRawY = nested?.lastTouchRawY?.takeIf { it > 0f }
                    ?: lastObservedRawY.takeIf { hasObservedTouch }
                    ?: latchedRawY
                latchedRawX = nested?.lastTouchRawX?.takeIf { it > 0f }
                    ?: lastObservedRawX.takeIf { hasObservedTouch }
                    ?: (width / 2f)
                onRefreshTriggerReached?.invoke()
                updatePillState(PullPillState.SELECTING, PullPillAction.REFRESH.index)
            } else if (currentUnconsumed >= armThreshold && pillState == PullPillState.IDLE) {
                updatePillState(PullPillState.ARMED, PullPillAction.REFRESH.index)
            }
        }
    }

    private fun finishNestedScrollGesture() {
        if (gestureHandledByTouchUp) {
            gestureHandledByTouchUp = false
            return
        }
        if (hasObservedTouch && pillState == PullPillState.SELECTING && !cancelCurrentGesture) {
            // If NestedWebView ended nested scroll due to horizontal lock while finger is still down,
            // do not dispatch until ACTION_UP fires in dispatchTouchEvent.
            return
        }
        resetStateOnly()
    }

    private fun updateSelectedIndexFromChild() {
        val rawX = activeNestedWebView()?.lastTouchRawX?.takeIf { it > 0f }
            ?: lastObservedRawX.takeIf { hasObservedTouch }
            ?: return
        updateSelectedIndexFromRawX(rawX)
    }

    private fun updateSelectedIndexFromRawX(rawX: Float) {
        val dx = rawX - latchedRawX
        val nextIndex = when {
            dx < -sideZoneHalfWidthPx -> PullPillAction.BOOKMARK.index
            dx > sideZoneHalfWidthPx -> PullPillAction.FULLSCREEN.index
            else -> PullPillAction.REFRESH.index
        }
        if (nextIndex != selectedIndex) {
            updatePillState(PullPillState.SELECTING, nextIndex)
        }
    }

    private fun updatePillState(nextState: PullPillState, nextIndex: Int) {
        val changed = pillState != nextState || selectedIndex != nextIndex
        pillState = nextState
        selectedIndex = nextIndex
        if (changed) onPillStateChanged?.invoke(pillState, selectedIndex)
    }

    private fun resetStateOnly() {
        currentUnconsumed = 0f
        cancelCurrentGesture = false
        if (isRefreshing) isRefreshing = false
        updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
    }

    private fun activeNestedWebView(): NestedWebView? {
        val container = tabsContainer
        if (container != null) {
            for (i in container.childCount - 1 downTo 0) {
                val child = container.getChildAt(i)
                if (child is NestedWebView && child.visibility == View.VISIBLE) return child
            }
            for (i in container.childCount - 1 downTo 0) {
                val child = container.getChildAt(i)
                if (child is NestedWebView) return child
            }
        }
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child is NestedWebView) return child
        }
        return null
    }
}
