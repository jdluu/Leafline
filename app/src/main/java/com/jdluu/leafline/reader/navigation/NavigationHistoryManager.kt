package com.jdluu.leafline.reader.navigation

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.readium.r2.shared.publication.Locator
import kotlin.math.abs

data class NavigationHistoryEntry(
    val locator: Locator,
    val description: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class JumpNotice(
    val returnLocator: Locator,
    val sourceDescription: String,
    val timestamp: Long = System.currentTimeMillis()
)

class NavigationHistoryManager(
    private val maxHistorySize: Int = 50
) {
    private val backStack = mutableListOf<NavigationHistoryEntry>()
    private val forwardStack = mutableListOf<NavigationHistoryEntry>()

    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(false)
    val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    private val _jumpNotice = MutableStateFlow<JumpNotice?>(null)
    val jumpNotice: StateFlow<JumpNotice?> = _jumpNotice.asStateFlow()

    val backStackCount: Int get() = backStack.size
    val forwardStackCount: Int get() = forwardStack.size

    fun recordJump(from: Locator, to: Locator? = null, description: String? = null) {
        if (to != null && areLocatorsSimilar(from, to)) {
            return
        }

        val top = backStack.lastOrNull()
        if (top != null && areLocatorsSimilar(top.locator, from)) {
            updateJumpNotice(from, description)
            return
        }

        backStack.add(NavigationHistoryEntry(from, description))
        if (backStack.size > maxHistorySize) {
            backStack.removeAt(0)
        }
        forwardStack.clear()

        updateState()
        updateJumpNotice(from, description)
    }

    fun goBack(current: Locator): Locator? {
        if (backStack.isEmpty()) return null
        val target = backStack.removeAt(backStack.lastIndex)
        forwardStack.add(NavigationHistoryEntry(current))
        if (forwardStack.size > maxHistorySize) {
            forwardStack.removeAt(0)
        }
        _jumpNotice.value = null
        updateState()
        return target.locator
    }

    fun goForward(current: Locator): Locator? {
        if (forwardStack.isEmpty()) return null
        val target = forwardStack.removeAt(forwardStack.lastIndex)
        backStack.add(NavigationHistoryEntry(current))
        if (backStack.size > maxHistorySize) {
            backStack.removeAt(0)
        }
        _jumpNotice.value = null
        updateState()
        return target.locator
    }

    fun dismissJumpNotice() {
        _jumpNotice.value = null
    }

    fun clear() {
        backStack.clear()
        forwardStack.clear()
        _jumpNotice.value = null
        updateState()
    }

    private fun updateJumpNotice(returnLocator: Locator, description: String?) {
        val label = description?.takeIf { it.isNotBlank() }
            ?: returnLocator.title?.takeIf { it.isNotBlank() }
            ?: "previous location"
        _jumpNotice.value = JumpNotice(returnLocator, label)
    }

    private fun updateState() {
        _canGoBack.value = backStack.isNotEmpty()
        _canGoForward.value = forwardStack.isNotEmpty()
    }

    companion object {
        fun areLocatorsSimilar(a: Locator, b: Locator): Boolean {
            if (a.href != b.href) return false
            val progA = a.locations.progression ?: a.locations.totalProgression
            val progB = b.locations.progression ?: b.locations.totalProgression
            if (progA != null && progB != null) {
                return abs(progA - progB) < 0.005
            }
            return a == b
        }
    }
}
