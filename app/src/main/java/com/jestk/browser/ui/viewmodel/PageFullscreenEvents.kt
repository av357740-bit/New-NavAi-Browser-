package com.jestk.browser.ui.viewmodel

/** Toggles browser-level page fullscreen (immersive bars, dock hidden, Back exits). */
data object TogglePageFullscreen : OverlayUiEvent

/** Explicitly sets browser-level page fullscreen state. */
data class SetPageFullscreen(val enabled: Boolean) : OverlayUiEvent

/** Tracks whether the pull-down three-action pill is visible so thumbnails never capture it. */
data class SetPullPillVisible(val visible: Boolean) : OverlayUiEvent
