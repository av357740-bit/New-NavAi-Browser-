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
    private val _version = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val version: kotlinx.coroutines.flow.StateFlow<Long> = _version

    fun update(entries: List<SiteDesktopModeEntity>) {
        val next = LinkedHashMap<String, Boolean>(entries.size)
        for (entry in entries) {
            val clean = entry.domain.trim().lowercase()
            if (clean.isEmpty()) continue
            val registrable = normalizeRegistrableDomain(clean)
            if (registrable.isNotEmpty() && !next.containsKey(registrable)) {
                next[registrable] = entry.desktopMode
            }
            next[clean] = entry.desktopMode
        }
        snapshot.set(next)
        _version.value = _version.value + 1L
    }

    fun isDesktop(hostOrUrl: String?): Boolean? {
        if (hostOrUrl.isNullOrBlank()) return null
        val host = if (hostOrUrl.contains("://")) hostOf(hostOrUrl).lowercase() else hostOrUrl.trim().trimEnd('.').lowercase()
        val map = snapshot.get()
        if (map.isEmpty() || host.isEmpty()) return null
        map[host]?.let { return it }
        val registrable = normalizeRegistrableDomain(hostOrUrl)
        if (registrable.isNotEmpty()) {
            map[registrable]?.let { return it }
        }
        return null
    }

    fun setDomainImmediate(hostOrUrl: String?, desktopMode: Boolean) {
        val clean = normalizeRegistrableDomain(hostOrUrl)
        if (clean.isEmpty()) return
        val next = snapshot.get().toMutableMap()
        next[clean] = desktopMode
        snapshot.set(next)
        _version.value = _version.value + 1L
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
        val clean = normalizeRegistrableDomain(domain)
        if (clean.isEmpty()) return
        SiteDesktopMode.shared.setDomainImmediate(clean, desktopMode)
        val repo = activeRepository ?: return
        repo.setDesktopMode(clean, desktopMode)
    }

    suspend fun removeDomain(domain: String) {
        val clean = normalizeRegistrableDomain(domain)
        if (clean.isEmpty()) return
        val repo = activeRepository ?: return
        repo.removeDesktopMode(clean)
    }
}
