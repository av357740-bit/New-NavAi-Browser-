package com.jestk.browser.engine

import com.jestk.browser.domain.model.Tab
import com.jestk.browser.domain.model.WebPrefs
import com.jestk.browser.domain.model.Workspace

/**
 * The WebView profiles of incognito tabs, one per incognito session.
 *
 * Chromium cannot delete a profile that this process has loaded (see [ProfileCleanup]). So when
 * the last incognito tab closes, [endSession] wipes the session's cookies and web storage at once
 * and moves to a fresh profile name, so a later incognito tab never sees the earlier session's
 * data. [ProfileCleanup.start] deletes the profile directories on the next app start, before any
 * WebView loads them. [WebViewPool] never keeps a spare WebView or warms a renderer for an
 * incognito profile.
 */
object IncognitoProfile {
    // Also matches the plain "incognito" profile of early debug builds, so their cleanup deletes it.
    private const val PREFIX = "incognito"

    @Volatile
    private var session = 0

    /** The profile of the current incognito session. */
    val name: String get() = "$PREFIX-$session"

    fun isIncognito(profileName: String?): Boolean = profileName?.startsWith(PREFIX) == true

    /** Ends the current session: its data is wiped now and the next incognito tab gets a new profile. */
    fun endSession() {
        val ended = name
        session++
        onMainThread { wipeProfile(ended) }
    }
}

/**
 * The WebView profile a tab must use: [IncognitoProfile.name] for an incognito [tab], otherwise
 * the profile of the workspace [workspaceId].
 */
fun profileNameFor(tab: Tab?, workspaces: List<Workspace>, workspaceId: String): String =
    if (tab?.isIncognito == true) {
        IncognitoProfile.name
    } else {
        workspaces.find { it.id == workspaceId }?.profileName ?: workspaceId
    }

/**
 * The [WebPrefs] [tab] of the workspace [workspaceId] must use: its own switches over the
 * workspace's, which a null [tab] (a popup not listed yet) takes as they are. Unlike the profile
 * this holds for incognito tabs too: they share one profile but follow their own workspace.
 *
 * Desktop mode follows the single precedence order:
 * exempted site (false) > in-memory page choice > PSL site rule > workspace default > false.
 */
fun webPrefsFor(tab: Tab?, workspaces: List<Workspace>, workspaceId: String): WebPrefs {
    val workspace = workspaces.find { it.id == workspaceId }
    val workspacePrefs = workspace?.webPrefs ?: WebPrefs()
    val base = tab?.webPrefs(workspacePrefs) ?: workspacePrefs
    val url = tab?.url
    val isExempt = DesktopModeExemptions.isExempt(url)
    val pageOverride = tab?.let { PageDesktopOverrides.get(it.id, url) }
    val siteRule = if (!url.isNullOrBlank()) SiteDesktopMode.shared.isDesktop(url) else null
    val effectiveDesktop = resolveDesktopMode(
        pageOverride = pageOverride,
        siteRule = siteRule,
        workspaceDesktop = workspace?.webPrefs?.desktopUa,
        appDefault = false,
        isExempt = isExempt,
    )
    return if (base.desktopUa == effectiveDesktop) base else base.copy(desktopUa = effectiveDesktop)
}
