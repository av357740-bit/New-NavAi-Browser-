package com.jestk.browser.ai

import android.content.Context
import android.net.Uri

/**
 * Protects users from automation on banking, payment, government ID sites, and incognito tabs.
 * Sensitive domains are blocked from any automated form interaction.
 */
object SensitiveDomainGuard {

    private const val PREFS_NAME = "navai_ai_domain_guard"
    private const val KEY_CUSTOM_BLOCKED = "custom_blocked_domains"

    /** Built-in high-risk domains for banking, payments, and national identity. */
    private val DEFAULT_BLOCKED_DOMAINS = setOf(
        // Indian Banking & Global Financials
        "sbi.co.in",
        "onlinesbi.sbi",
        "hdfcbank.com",
        "icicibank.com",
        "axisbank.com",
        "pnbindia.in",
        "bankofbaroda.in",
        "canarabank.com",
        "unionbankofindia.co.in",
        "idbibank.in",
        "kotak.com",
        "indusind.com",
        "yesbank.in",
        "chase.com",
        "bankofamerica.com",
        "wellsfargo.com",
        "citi.com",
        "hsbc.com",
        "barclays.co.uk",

        // Payment Gateways & UPI
        "paytm.com",
        "phonepe.com",
        "razorpay.com",
        "billdesk.com",
        "npci.org.in",
        "bhimupi.org.in",
        "ccavenue.com",
        "payu.in",
        "cashfree.com",
        "paypal.com",
        "stripe.com",

        // Government Identity & Tax Portals
        "uidai.gov.in",
        "resident.uidai.gov.in",
        "eaadhaar.uidai.gov.in",
        "myaadhaar.uidai.gov.in",
        "incometax.gov.in",
        "passportindia.gov.in",
        "epfindia.gov.in",
        "parivahan.gov.in",
    )

    private val SENSITIVE_KEYWORDS = listOf(
        "netbanking",
        "banking",
        "checkout",
        "payment",
        "otp",
        "passcode",
        "aadhaar",
    )

    private var customBlockedDomains: MutableSet<String> = mutableSetOf()
    private var isInitialized = false

    fun init(context: Context) {
        if (isInitialized) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_CUSTOM_BLOCKED, emptySet()) ?: emptySet()
        customBlockedDomains = saved.toMutableSet()
        isInitialized = true
    }

    /**
     * Checks if the given URL is blocked from automation due to sensitive nature or incognito mode.
     */
    fun isSensitive(url: String?, isIncognito: Boolean): Boolean {
        if (isIncognito) return true
        if (url.isNullOrBlank()) return true

        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return true
        val host = uri.host?.lowercase() ?: return true
        return isSensitiveHost(host)
    }

    /** Pure host-level check (safe for JVM unit tests without android.net.Uri). */
    fun isSensitiveHost(rawHost: String): Boolean {
        val host = rawHost.trim().trimEnd('.').lowercase()
        if (host.isEmpty()) return false
        if (isDomainBlocked(host)) return true
        if (SENSITIVE_KEYWORDS.any { host.contains(it) }) return true
        if (customBlockedDomains.any { host == it || host.endsWith(".$it") }) return true
        return false
    }

    private fun isDomainBlocked(host: String): Boolean {
        return DEFAULT_BLOCKED_DOMAINS.any { blocked ->
            host == blocked || host.endsWith(".$blocked")
        }
    }

    fun addCustomBlockedDomain(context: Context, domain: String) {
        init(context)
        val clean = domain.trim().lowercase().removePrefix("https://").removePrefix("http://").trimEnd('/')
        if (clean.isNotEmpty()) {
            customBlockedDomains.add(clean)
            saveCustomDomains(context)
        }
    }

    fun removeCustomBlockedDomain(context: Context, domain: String) {
        init(context)
        if (customBlockedDomains.remove(domain.trim().lowercase())) {
            saveCustomDomains(context)
        }
    }

    fun getCustomBlockedDomains(context: Context): Set<String> {
        init(context)
        return customBlockedDomains.toSet()
    }

    private fun saveCustomDomains(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putStringSet(KEY_CUSTOM_BLOCKED, customBlockedDomains).apply()
    }
}
