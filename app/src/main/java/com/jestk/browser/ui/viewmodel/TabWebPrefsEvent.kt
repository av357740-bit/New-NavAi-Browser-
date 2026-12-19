package com.jestk.browser.ui.viewmodel

import com.jestk.browser.domain.model.WebPrefs

/** The user switched JavaScript or the desktop User-Agent for one tab; [prefs] are the tab's new values. */
data class SetTabWebPrefs(val tabId: String, val prefs: WebPrefs) : PageUiEvent

/** The user toggled remember desktop site for a domain. */
data class SetDomainDesktopMode(val domain: String, val desktopMode: Boolean) : PageUiEvent

