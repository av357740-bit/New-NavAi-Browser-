package com.navai.browser.desktop

import java.awt.GraphicsEnvironment
import javax.swing.SwingUtilities
import javax.swing.UIManager

/**
 * JVM desktop entrypoint packaged into Windows `.exe` via `jpackage`.
 * Opens [NavAiDesktopWindow] when running with a graphical display; exits cleanly under `--headless`.
 */
fun main(args: Array<String>) {
    println(DesktopBootstrap.buildStartupBanner())
    if ("--headless" in args || GraphicsEnvironment.isHeadless()) {
        return
    }
    runCatching { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()) }
    SwingUtilities.invokeLater {
        NavAiDesktopWindow().isVisible = true
    }
}
