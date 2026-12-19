package com.jestk.browser.engine

import com.jestk.browser.data.local.entity.SiteDesktopModeEntity
import com.jestk.browser.domain.repository.SiteDesktopModeRepository
import com.jestk.browser.util.UrlSecurityUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

class SiteDesktopMode(
    private val hostOf: (String) -> String = UrlSecurityUtils::extractHost,
) {
    private val snapshot = AtomicReference<Map<String, Boolean>>(emptyMap())

    fun update(entries: List<SiteDesktopModeEntity>) {
        snapshot.set(entries.associate { it.domain.lowercase() to it.desktopMode })
    }

    fun isDesktop(hostOrUrl: String?): Boolean? {
        if (hostOrUrl.isNullOrBlank()) return null
        val host = if (hostOrUrl.contains("://")) hostOf(hostOrUrl).lowercase() else hostOrUrl.lowercase()
        val map = snapshot.get()
        if (map.isEmpty()) return null
        var candidate = host
        while (candidate.isNotEmpty()) {
            map[candidate]?.let { return it }
            val dot = candidate.indexOf('.')
            if (dot == -1 || dot == candidate.length - 1) break
            candidate = candidate.substring(dot + 1)
        }
        return null
    }

    companion object {
        val shared = SiteDesktopMode()
    }
}

object SiteDesktopModeSync {
    @Volatile
    private var activeRepository: SiteDesktopModeRepository? = null

    fun start(
        scope: CoroutineScope,
        repository: SiteDesktopModeRepository,
        target: SiteDesktopMode = SiteDesktopMode.shared,
    ): Job {
        activeRepository = repository
        return scope.launch {
            repository.observe().collect { target.update(it) }
        }
    }

    suspend fun setDomain(domain: String, desktopMode: Boolean) {
        val clean = domain.trim().lowercase()
        if (clean.isEmpty()) return
        val repo = activeRepository ?: return
        repo.setDesktopMode(clean, desktopMode)
    }
}
