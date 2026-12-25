package com.navai.browser.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopUrlResolverTest {

    @Test
    fun `resolves home bare domains https urls and searches cleanly`() {
        assertEquals(DesktopNavTarget.Home, DesktopUrlResolver.resolve(""))
        assertEquals(DesktopNavTarget.Home, DesktopUrlResolver.resolve(DesktopUrlResolver.HOME_URI))
        assertEquals(
            DesktopNavTarget.Url("https://example.com"),
            DesktopUrlResolver.resolve("example.com"),
        )
        assertEquals(
            DesktopNavTarget.Url("https://addons.mozilla.org/en-US/android/"),
            DesktopUrlResolver.resolve("https://addons.mozilla.org/en-US/android/"),
        )
        val search = DesktopUrlResolver.resolve("navai browser extensions") as DesktopNavTarget.Url
        assertTrue(search.url.startsWith("https://duckduckgo.com/?q="))
        assertTrue(search.url.contains("navai+browser+extensions"))
    }

    @Test
    fun `blocks unsafe URL schemes and escapes html in start page`() {
        assertTrue(DesktopUrlResolver.resolve("javascript:alert(1)") is DesktopNavTarget.Blocked)
        assertTrue(DesktopUrlResolver.resolve("file:///etc/passwd") is DesktopNavTarget.Blocked)
        assertTrue(DesktopUrlResolver.resolve("data:text/html,hi") is DesktopNavTarget.Blocked)

        val html = DesktopUrlResolver.buildHomeHtml("<script>", tabCount = 2)
        assertTrue(html.contains("&lt;script&gt;"))
        assertTrue(!html.contains("<b><script></b>"))
    }
}
