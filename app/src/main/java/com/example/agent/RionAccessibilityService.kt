package com.example.agent

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class ScreenElement(
    val index: Int,
    val role: String,
    val label: String,
    val viewId: String?,
    val centerX: Int,
    val centerY: Int,
    val bounds: String,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean
)

data class ScreenSnapshot(
    val packageName: String,
    val screenWidth: Int,
    val screenHeight: Int,
    val elements: List<ScreenElement>,
    val compactSummary: String
)

class RionAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        _instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            _lastPackageName.value = pkg
        }
        val root = rootInActiveWindow
        if (root != null) {
            _lastNodeCount.value = countNodes(root, limit = 160)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        _isConnected.value = false
        _instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        _isConnected.value = false
        _instance = null
        super.onDestroy()
    }

    private fun countNodes(node: AccessibilityNodeInfo?, limit: Int): Int {
        if (node == null) return 0
        var count = 0
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(node)
        while (stack.isNotEmpty() && count < limit) {
            val current = stack.removeLast()
            count++
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { stack.addLast(it) }
            }
        }
        return count
    }

    fun captureScreenSnapshot(maxElements: Int = 50): ScreenSnapshot {
        val dm = resources.displayMetrics
        val width = dm.widthPixels
        val height = dm.heightPixels
        val root = rootInActiveWindow
            ?: return ScreenSnapshot(
                packageName = _lastPackageName.value ?: "unknown",
                screenWidth = width,
                screenHeight = height,
                elements = emptyList(),
                compactSummary = "Screen tree unavailable (no active window)."
            )

        val pkg = root.packageName?.toString() ?: "unknown"
        val items = mutableListOf<ScreenElement>()
        val rect = Rect()

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 14 || items.size >= maxElements) return
            node.getBoundsInScreen(rect)
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val label = when {
                text.isNotEmpty() && desc.isNotEmpty() && text != desc -> "$text ($desc)"
                text.isNotEmpty() -> text
                desc.isNotEmpty() -> desc
                else -> ""
            }
            val isActionable = node.isClickable || node.isEditable || node.isScrollable
            val isVisible = rect.width() > 0 && rect.height() > 0

            if (isVisible && (label.isNotEmpty() || isActionable)) {
                val role = node.className?.toString()?.substringAfterLast('.') ?: "View"
                val viewId = node.viewIdResourceName?.substringAfterLast('/')
                items.add(
                    ScreenElement(
                        index = items.size + 1,
                        role = role,
                        label = label.take(64),
                        viewId = viewId,
                        centerX = rect.centerX(),
                        centerY = rect.centerY(),
                        bounds = "${rect.left},${rect.top}-${rect.right},${rect.bottom}",
                        clickable = node.isClickable,
                        editable = node.isEditable,
                        scrollable = node.isScrollable
                    )
                )
            }
            for (i in 0 until node.childCount) {
                if (items.size >= maxElements) break
                walk(node.getChild(i), depth + 1)
            }
        }

        walk(root, 0)
        _lastNodeCount.value = items.size
        _lastPackageName.value = pkg

        val summary = buildString {
            append("App: ").append(pkg)
            append(" | Display: ").append(width).append("x").append(height)
            append(" | Elements: ").append(items.size).append('\n')
            items.forEach { el ->
                append("[").append(el.index).append("] ")
                append(el.role)
                if (el.label.isNotEmpty()) append(" \"").append(el.label).append('"')
                if (el.viewId != null) append(" #").append(el.viewId)
                append(" @(").append(el.centerX).append(',').append(el.centerY).append(')')
                val flags = buildList {
                    if (el.clickable) add("tap")
                    if (el.editable) add("edit")
                    if (el.scrollable) add("scroll")
                }
                if (flags.isNotEmpty()) append(" [").append(flags.joinToString(",")).append(']')
                append('\n')
            }
        }.trimEnd()

        return ScreenSnapshot(
            packageName = pkg,
            screenWidth = width,
            screenHeight = height,
            elements = items,
            compactSummary = summary
        )
    }

    suspend fun performTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f)) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun performLongPress(x: Float, y: Float, durationMs: Long = 650L): Boolean {
        val path = Path().apply { moveTo(x.coerceAtLeast(1f), y.coerceAtLeast(1f)) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(300L, 2000L))
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun performSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 280L
    ): Boolean {
        val path = Path().apply {
            moveTo(startX.coerceAtLeast(1f), startY.coerceAtLeast(1f))
            lineTo(endX.coerceAtLeast(1f), endY.coerceAtLeast(1f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(100L, 1200L))
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun performSwipeDirection(direction: String): Boolean {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val cx = w * 0.5f
        val cy = h * 0.5f
        return when (direction.lowercase().trim()) {
            "up" -> performSwipe(cx, h * 0.72f, cx, h * 0.28f)
            "down" -> performSwipe(cx, h * 0.28f, cx, h * 0.72f)
            "left" -> performSwipe(w * 0.80f, cy, w * 0.20f, cy)
            "right" -> performSwipe(w * 0.20f, cy, w * 0.80f, cy)
            else -> false
        }
    }

    suspend fun clickElementByText(query: String): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active window available."
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return false to "Empty target query."

        val found = findNode(root) { node ->
            val t = node.text?.toString()?.lowercase().orEmpty()
            val d = node.contentDescription?.toString()?.lowercase().orEmpty()
            val id = node.viewIdResourceName?.substringAfterLast('/')?.lowercase().orEmpty()
            t.contains(normalized) || d.contains(normalized) || id == normalized
        } ?: return false to "No element matching \"$query\" found on screen."

        var clickableNode: AccessibilityNodeInfo? = found
        while (clickableNode != null && !clickableNode.isClickable) {
            clickableNode = clickableNode.parent
        }
        if (clickableNode != null && clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true to "Clicked \"$query\" via Accessibility node."
        }

        val rect = Rect()
        found.getBoundsInScreen(rect)
        if (rect.width() > 0 && rect.height() > 0) {
            val tapped = performTap(rect.centerX().toFloat(), rect.centerY().toFloat())
            return tapped to if (tapped) {
                "Tapped \"$query\" at (${rect.centerX()}, ${rect.centerY()})."
            } else {
                "Touch gesture failed at (${rect.centerX()}, ${rect.centerY()})."
            }
        }
        return false to "Found \"$query\" but it has empty bounds."
    }

    fun inputText(text: String, targetQuery: String?): Pair<Boolean, String> {
        val root = rootInActiveWindow ?: return false to "No active window available."
        val targetNode = if (!targetQuery.isNullOrBlank()) {
            val q = targetQuery.trim().lowercase()
            findNode(root) { node ->
                node.isEditable && (
                    node.text?.toString()?.lowercase()?.contains(q) == true ||
                        node.contentDescription?.toString()?.lowercase()?.contains(q) == true ||
                        node.viewIdResourceName?.lowercase()?.contains(q) == true ||
                        node.hintText?.toString()?.lowercase()?.contains(q) == true
                    )
            }
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?.takeIf { it.isEditable }
                ?: findNode(root) { it.isEditable }
        } ?: return false to "No editable input field found on screen."

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        return ok to if (ok) {
            "Typed \"${text.take(40)}\" into focused field."
        } else {
            "Input field rejected text injection."
        }
    }

    fun executeGlobalActionByName(name: String): Pair<Boolean, String> {
        val action = when (name.lowercase().trim()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents", "overview" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings", "quicksettings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "power_dialog" -> GLOBAL_ACTION_POWER_DIALOG
            "lock_screen", "lock" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                GLOBAL_ACTION_LOCK_SCREEN
            } else {
                return false to "Lock screen requires Android 9+."
            }
            "screenshot" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                GLOBAL_ACTION_TAKE_SCREENSHOT
            } else {
                return false to "Screenshot requires Android 9+."
            }
            else -> return false to "Unknown global action: $name"
        }
        val ok = performGlobalAction(action)
        return ok to if (ok) "Executed global action: $name." else "System rejected action: $name."
    }

    private fun findNode(
        root: AccessibilityNodeInfo,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.addLast(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 220) {
            val node = queue.removeFirst()
            visited++
            if (predicate(node)) return node
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.addLast(it) }
            }
        }
        return null
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }

    companion object {
        @Volatile
        private var _instance: RionAccessibilityService? = null
        val instance: RionAccessibilityService?
            get() = _instance

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _lastPackageName = MutableStateFlow<String?>(null)
        val lastPackageName: StateFlow<String?> = _lastPackageName.asStateFlow()

        private val _lastNodeCount = MutableStateFlow(0)
        val lastNodeCount: StateFlow<Int> = _lastNodeCount.asStateFlow()
    }
}
