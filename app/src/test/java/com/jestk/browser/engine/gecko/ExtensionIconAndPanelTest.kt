package com.jestk.browser.engine.gecko

import com.google.common.truth.Truth.assertThat
import com.jestk.browser.engine.gecko.extensions.StarterExtensionCatalog
import com.jestk.browser.ui.components.ExtensionBrandIconKind
import com.jestk.browser.ui.components.resolveExtensionBrandStyle
import com.jestk.browser.ui.overlays.QuickExtensionsPanelController
import org.junit.After
import org.junit.Test

class ExtensionIconAndPanelTest {

    @After
    fun tearDown() {
        QuickExtensionsPanelController.dismiss()
    }

    @Test
    fun `every starter catalog extension maps to a recognizable non-generic vector icon`() {
        for (entry in StarterExtensionCatalog.TOP_EXTENSIONS) {
            val style = resolveExtensionBrandStyle(entry.id, entry.name)
            assertThat(style.kind).isNotEqualTo(ExtensionBrandIconKind.GENERIC)
        }
    }

    @Test
    fun `unknown extension falls back cleanly to generic puzzle icon`() {
        val style = resolveExtensionBrandStyle("unknown@example.org", "My Custom Tool")
        assertThat(style.kind).isEqualTo(ExtensionBrandIconKind.GENERIC)
    }

    @Test
    fun `QuickExtensionsPanelController toggles show and dismiss cleanly`() {
        QuickExtensionsPanelController.dismiss()
        assertThat(QuickExtensionsPanelController.isVisible.value).isFalse()
        QuickExtensionsPanelController.toggle()
        assertThat(QuickExtensionsPanelController.isVisible.value).isTrue()
        QuickExtensionsPanelController.toggle()
        assertThat(QuickExtensionsPanelController.isVisible.value).isFalse()
        QuickExtensionsPanelController.show()
        assertThat(QuickExtensionsPanelController.isVisible.value).isTrue()
        QuickExtensionsPanelController.dismiss()
        assertThat(QuickExtensionsPanelController.isVisible.value).isFalse()
    }
}
