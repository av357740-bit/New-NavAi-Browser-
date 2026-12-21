// Copyright (c) 2026 Pravej Ahmad (NavAI). All rights reserved.
// Proprietary — see LICENSE.
package com.jestk.browser.ui.viewmodel

import com.jestk.browser.engine.reader.ReaderFontFamily
import com.jestk.browser.engine.reader.ReaderOverlayState
import com.jestk.browser.engine.reader.ReaderTheme
import com.jestk.browser.engine.translate.TabTranslationState
import com.jestk.browser.ui.screens.SettingsCategory

/** Opens Settings directly to a specific category (e.g., Translate or Reader gear icon). */
data class OpenSettingsCategory(val category: SettingsCategory) : OverlayUiEvent

/** Opens the Translate half-sheet at screen level (survives PageActions sheet dismissal). */
data object OpenTranslateSheet : OverlayUiEvent

/** Opens the Shield site-protection panel at screen level (survives PageActions sheet dismissal). */
data object OpenShieldSheet : OverlayUiEvent

/** Closes whichever modal bottom sheet is currently active in [BrowserUiState.activeSheet]. */
data object CloseActiveSheet : OverlayUiEvent

/** Opens the live floating Page Zoom banner inside the page viewport layer. */
data object OpenZoomBanner : OverlayUiEvent

/** Closes the live floating Page Zoom banner. */
data object CloseZoomBanner : OverlayUiEvent

/** Opens the compact Reader appearance bottom sheet over the full-screen Reader page. */
data object OpenReaderSheet : OverlayUiEvent

/** Closes the compact Reader appearance bottom sheet while keeping Reader page open. */
data object CloseReaderSheet : OverlayUiEvent

/** Per-tab translation state updates so switching tabs preserves badge and restore state. */
data class UpdateTabTranslationState(
    val tabId: String,
    val state: TabTranslationState,
) : OverlayUiEvent

/** Opens the isolated Show Reader overlay without modifying the underlying DOM. */
data class OpenReaderOverlay(val state: ReaderOverlayState) : OverlayUiEvent

/** Live updates to Reader theme, font scale, and font family while open. */
data class UpdateReaderOverlay(
    val theme: ReaderTheme,
    val fontPercent: Int,
    val fontFamily: ReaderFontFamily? = null,
) : OverlayUiEvent

/** Closes Reader overlay, returning to the exact original page without reload. */
data object CloseReaderOverlay : OverlayUiEvent

/** Persists preferred translation target language. */
data class SetTranslateTargetLang(val langCode: String) : SettingsUiEvent

/** Adds or removes a site host from the never-translate list (overrides language rules). */
data class ToggleTranslateNeverSite(
    val host: String,
    val never: Boolean,
) : SettingsUiEvent

/** Adds or removes a language code from the never-translate list. */
data class ToggleTranslateNeverLang(
    val langCode: String,
    val never: Boolean,
) : SettingsUiEvent

/** Persists default Show Reader theme. */
data class SetReaderTheme(val theme: ReaderTheme) : SettingsUiEvent

/** Persists default Show Reader font size (100–250%). */
data class SetReaderFontPercent(val percent: Int) : SettingsUiEvent

/** Persists global default CSS page zoom (used when a site has no row in `site_zoom`). */
data class SetDefaultPageZoomPercent(val percent: Int) : SettingsUiEvent
