package com.jestk.browser.ui.views

import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/** Pure state transition helper for GeckoView pull-down 3-action pill gestures. */
internal object GeckoPullGestureMath {
    const val ARM_THRESHOLD_DP = 44f
    const val TRIGGER_THRESHOLD_DP = 84f
    const val CANCEL_UP_SLOP_DP = 28f
    const val SIDE_ZONE_HALF_WIDTH_DP = 56f
    const val TOP_SCROLL_EPSILON_PX = 2

    /** Returns the pill action highlighted by horizontal displacement from the latch point. */
    fun selectAction(dxPx: Float, sideZoneHalfWidthPx: Float): PullPillAction = when {
        dxPx < -sideZoneHalfWidthPx -> PullPillAction.BOOKMARK
        dxPx > sideZoneHalfWidthPx -> PullPillAction.FULLSCREEN
        else -> PullPillAction.REFRESH
    }

    /** Returns the next pill state given vertical drag distance from initial touch down. */
    fun stateForPullDistance(
        currentState: PullPillState,
        pullDownPx: Float,
        armThresholdPx: Float,
        triggerThresholdPx: Float,
    ): PullPillState = when {
        currentState == PullPillState.SELECTING -> PullPillState.SELECTING
        pullDownPx >= triggerThresholdPx -> PullPillState.SELECTING
        pullDownPx >= armThresholdPx -> PullPillState.ARMED
        else -> PullPillState.IDLE
    }

    /** True when the initial downward gesture is clearly vertical rather than horizontal scrolling. */
    fun isVerticalPullDown(dxPx: Float, dyPx: Float, touchSlopPx: Float): Boolean =
        dyPx > touchSlopPx && abs(dyPx) > abs(dxPx) * 1.25f
}

/**
 * Touch-observing [FrameLayout] wrapper bringing the Chrome-style 3-action pull-down pill
 * (Bookmark / Refresh / Fullscreen) to GeckoView tabs, which do not emit nested scroll events.
 *
 * Normal scrolling, taps, horizontal carousels, and pinch-zoom pass through untouched.
 */
internal class GeckoPullToRefreshFrameLayout(context: Context) : FrameLayout(context) {

    var isPullAllowed: () -> Boolean = { true }
    var isAtTop: () -> Boolean = { true }
    var onTriggerReached: (() -> Unit)? = null
    var onPillStateChanged: ((state: PullPillState, selectedIndex: Int) -> Unit)? = null
    var onPillAction: ((action: PullPillAction) -> Unit)? = null

    private var downRawX: Float = 0f
    private var downRawY: Float = 0f
    private var latchedRawX: Float = 0f
    private var latchedRawY: Float = 0f
    private var startedAtTop: Boolean = false
    private var gestureCancelled: Boolean = false
    private var childCancelledForPill: Boolean = false
    private var pillState: PullPillState = PullPillState.IDLE
    private var selectedIndex: Int = PullPillAction.REFRESH.index

    private val density: Float get() = resources.displayMetrics.density
    private val touchSlopPx: Float get() = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val armThresholdPx: Float get() = GeckoPullGestureMath.ARM_THRESHOLD_DP * density
    private val triggerThresholdPx: Float get() = GeckoPullGestureMath.TRIGGER_THRESHOLD_DP * density
    private val cancelUpSlopPx: Float get() = GeckoPullGestureMath.CANCEL_UP_SLOP_DP * density
    private val sideZoneHalfWidthPx: Float get() = GeckoPullGestureMath.SIDE_ZONE_HALF_WIDTH_DP * density

    fun resetPullPill() {
        startedAtTop = false
        gestureCancelled = false
        childCancelledForPill = false
        updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
    }

    override fun onDetachedFromWindow() {
        resetPullPill()
        super.onDetachedFromWindow()
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!isPullAllowed() && pillState != PullPillState.IDLE) {
            gestureCancelled = true
            updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
        }
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                resetPullPill()
                downRawX = ev.rawX
                downRawY = ev.rawY
                startedAtTop = isPullAllowed() && isAtTop()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (pillState != PullPillState.IDLE) {
                    gestureCancelled = true
                    updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
                }
                startedAtTop = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (ev.pointerCount > 1) {
                    if (pillState != PullPillState.IDLE) {
                        gestureCancelled = true
                        updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
                    }
                    startedAtTop = false
                } else if (startedAtTop && !gestureCancelled && isPullAllowed()) {
                    val dx = ev.rawX - downRawX
                    val dy = ev.rawY - downRawY
                    if (pillState == PullPillState.SELECTING) {
                        if (ev.rawY - latchedRawY < -cancelUpSlopPx) {
                            gestureCancelled = true
                            updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
                        } else {
                            val chosen = GeckoPullGestureMath.selectAction(ev.rawX - latchedRawX, sideZoneHalfWidthPx)
                            if (chosen.index != selectedIndex) {
                                updatePillState(PullPillState.SELECTING, chosen.index)
                            }
                        }
                        return true
                    } else if (pillState == PullPillState.IDLE && !isAtTop()) {
                        startedAtTop = false
                    } else if (GeckoPullGestureMath.isVerticalPullDown(dx, dy, touchSlopPx) || pillState == PullPillState.ARMED) {
                        if (dy < -touchSlopPx) {
                            startedAtTop = false
                            updatePillState(PullPillState.IDLE, PullPillAction.REFRESH.index)
                        } else {
                            val next = GeckoPullGestureMath.stateForPullDistance(
                                currentState = pillState,
                                pullDownPx = dy,
                                armThresholdPx = armThresholdPx,
                                triggerThresholdPx = triggerThresholdPx,
                            )
                            if (next == PullPillState.SELECTING) {
                                latchedRawX = ev.rawX
                                latchedRawY = ev.rawY
                                onTriggerReached?.invoke()
                                sendCancelToChildren(ev)
                                updatePillState(PullPillState.SELECTING, PullPillAction.REFRESH.index)
                                return true
                            } else if (next != pillState) {
                                updatePillState(next, PullPillAction.REFRESH.index)
                            }
                        }
                    } else if (abs(dx) > touchSlopPx * 1.5f && abs(dx) > abs(dy)) {
                        // Clearly a horizontal swipe/carousel — stop tracking pull for this gesture.
                        startedAtTop = false
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (pillState == PullPillState.SELECTING && !gestureCancelled) {
                    val chosen = PullPillAction.fromIndex(selectedIndex)
                    val allowed = isPullAllowed()
                    val alreadyCancelled = childCancelledForPill
                    resetPullPill()
                    if (allowed) onPillAction?.invoke(chosen)
                    if (!alreadyCancelled) {
                        sendCancelToChildren(ev)
                    }
                    return true
                }
                resetPullPill()
            }
            MotionEvent.ACTION_CANCEL -> resetPullPill()
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun sendCancelToChildren(source: MotionEvent) {
        childCancelledForPill = true
        val cancelEvent = MotionEvent.obtain(source)
        cancelEvent.action = MotionEvent.ACTION_CANCEL
        try {
            super.dispatchTouchEvent(cancelEvent)
        } finally {
            cancelEvent.recycle()
        }
    }

    private fun updatePillState(nextState: PullPillState, nextIndex: Int) {
        val changed = pillState != nextState || selectedIndex != nextIndex
        pillState = nextState
        selectedIndex = nextIndex
        if (changed) onPillStateChanged?.invoke(pillState, selectedIndex)
    }
}
