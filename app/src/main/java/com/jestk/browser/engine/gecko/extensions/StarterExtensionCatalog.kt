package com.jestk.browser.engine.gecko.extensions

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** Curated free extension entry from Mozilla Add-ons (AMO) for 1-click installation (₹0). */
data class StarterExtensionEntry(
    val id: String,
    val name: String,
    val description: String,
    val downloadUrl: String,
    val listingUrl: String,
    val recommendedForStarter: Boolean = false,
)

/**
 * Pure Kotlin catalog of popular WebExtensions compatible with GeckoView 153 / Firefox Android.
 * Zero paid SDKs or proprietary stores — installs directly from Mozilla Add-ons (AMO).
 */
object StarterExtensionCatalog {

    val TOP_EXTENSIONS: List<StarterExtensionEntry> = listOf(
        StarterExtensionEntry(
            id = "uBlock0@raymondhill.net",
            name = "uBlock Origin",
            description = "Fast, lightweight ad and tracker blocker.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/ublock-origin/",
            recommendedForStarter = true,
        ),
        StarterExtensionEntry(
            id = "addon@darkreader.org",
            name = "Dark Reader",
            description = "Dark mode for every website with adjustable contrast.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/darkreader/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/darkreader/",
            recommendedForStarter = true,
        ),
        StarterExtensionEntry(
            id = "{446900e4-71c2-419f-a6a7-df9c091e268b}",
            name = "Bitwarden",
            description = "Open-source encrypted password manager and autofill.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/bitwarden-password-manager/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/bitwarden-password-manager/",
            recommendedForStarter = true,
        ),
        StarterExtensionEntry(
            id = "sponsorBlocker@ajay.app",
            name = "SponsorBlock",
            description = "Skip sponsor segments and intros on YouTube automatically.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/sponsorblock/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/sponsorblock/",
            recommendedForStarter = true,
        ),
        StarterExtensionEntry(
            id = "{aecec67f-0d10-4fa7-b7c7-609a2db280cf}",
            name = "Violentmonkey",
            description = "Run custom userscripts on the sites you choose.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/violentmonkey/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/violentmonkey/",
            recommendedForStarter = true,
        ),
        StarterExtensionEntry(
            id = "{762f9885-5a13-409c-9c79-e08d5411a91a}",
            name = "Return YouTube Dislike",
            description = "Restore dislike counts on YouTube videos.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/return-youtube-dislikes/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/return-youtube-dislikes/",
        ),
        StarterExtensionEntry(
            id = "jid1-MnnxcxisBPnSXQ@jetpack",
            name = "Privacy Badger",
            description = "Automatically blocks invisible trackers.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/privacy-badger17/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/privacy-badger17/",
        ),
        StarterExtensionEntry(
            id = "idcac-pub@guus.ninja",
            name = "I still don't care about cookies",
            description = "Hide cookie consent banners across the web.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/istilldontcareaboutcookies/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/istilldontcareaboutcookies/",
        ),
        StarterExtensionEntry(
            id = "{531906d3-e22f-4a6c-a102-8057b88a1a63}",
            name = "SingleFile",
            description = "Save any web page as a single offline HTML file.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/single-file/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/single-file/",
        ),
        StarterExtensionEntry(
            id = "redirector@einaregilsson.com",
            name = "Redirector",
            description = "Automatically redirect URLs using custom rules.",
            downloadUrl = "https://addons.mozilla.org/firefox/downloads/latest/redirector/latest.xpi",
            listingUrl = "https://addons.mozilla.org/en-US/android/addon/redirector/",
        ),
    )

    /** Builds a safe AMO Android search URL (used by Chrome Web Store helper banner). */
    fun amoSearchUrl(query: String): String {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) {
            return "https://addons.mozilla.org/en-US/android/"
        }
        val encoded = URLEncoder.encode(cleaned, StandardCharsets.UTF_8.name())
        return "https://addons.mozilla.org/en-US/android/search/?q=$encoded"
    }
}
