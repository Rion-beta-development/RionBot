package com.example.agent

import org.json.JSONArray
import org.json.JSONObject

data class AgentTool(
    val name: String,
    val description: String,
    val requiredParams: List<String>,
    val properties: Map<String, Pair<String, String>>, // param -> (type, description)
    val isSensitive: Boolean = false
)

object AgentToolSpec {
    val tools: List<AgentTool> = listOf(
        AgentTool(
            name = "read_screen",
            description = "Inspect visible UI elements, text labels, and (x, y) coordinates on the active screen.",
            requiredParams = emptyList(),
            properties = emptyMap(),
            isSensitive = false
        ),
        AgentTool(
            name = "tap_screen",
            description = "Tap an exact screen coordinate using Android touch gesture.",
            requiredParams = listOf("x", "y"),
            properties = mapOf(
                "x" to ("integer" to "Horizontal pixel coordinate"),
                "y" to ("integer" to "Vertical pixel coordinate")
            ),
            isSensitive = true
        ),
        AgentTool(
            name = "tap_element",
            description = "Find a visible UI element by text, label, or view id and tap/click it.",
            requiredParams = listOf("text"),
            properties = mapOf("text" to ("string" to "Visible label, content description, or view ID")),
            isSensitive = true
        ),
        AgentTool(
            name = "long_press",
            description = "Long-press a screen coordinate.",
            requiredParams = listOf("x", "y"),
            properties = mapOf(
                "x" to ("integer" to "Horizontal pixel coordinate"),
                "y" to ("integer" to "Vertical pixel coordinate")
            ),
            isSensitive = true
        ),
        AgentTool(
            name = "swipe_screen",
            description = "Swipe/scroll in a direction: up, down, left, or right.",
            requiredParams = listOf("direction"),
            properties = mapOf("direction" to ("string" to "One of: up, down, left, right")),
            isSensitive = true
        ),
        AgentTool(
            name = "type_text",
            description = "Enter text into the focused or matching editable input field.",
            requiredParams = listOf("text"),
            properties = mapOf(
                "text" to ("string" to "Text to type"),
                "target" to ("string" to "Optional hint or label of target input")
            ),
            isSensitive = true
        ),
        AgentTool(
            name = "global_action",
            description = "Run system navigation action: back, home, recents, notifications, quick_settings, lock_screen, screenshot.",
            requiredParams = listOf("action"),
            properties = mapOf("action" to ("string" to "Action name")),
            isSensitive = false
        ),
        AgentTool(
            name = "open_app",
            description = "Launch an installed app by its display name or package name.",
            requiredParams = listOf("name"),
            properties = mapOf("name" to ("string" to "App name or package")),
            isSensitive = false
        ),
        AgentTool(
            name = "open_settings",
            description = "Open an Android settings page: wifi, bluetooth, display, sound, battery, apps, accessibility, main.",
            requiredParams = listOf("section"),
            properties = mapOf("section" to ("string" to "Settings section")),
            isSensitive = false
        ),
        AgentTool(
            name = "open_url",
            description = "Open a web URL in the default browser.",
            requiredParams = listOf("url"),
            properties = mapOf("url" to ("string" to "https:// URL to open")),
            isSensitive = false
        ),
        AgentTool(
            name = "toggle_flashlight",
            description = "Turn the device camera torch/flashlight on or off.",
            requiredParams = listOf("enabled"),
            properties = mapOf("enabled" to ("boolean" to "true to turn on, false to turn off")),
            isSensitive = false
        ),
        AgentTool(
            name = "set_volume",
            description = "Set device volume percentage (0-100) for media, ring, or alarm stream.",
            requiredParams = listOf("stream", "percent"),
            properties = mapOf(
                "stream" to ("string" to "media, ring, or alarm"),
                "percent" to ("integer" to "Target volume 0-100")
            ),
            isSensitive = false
        ),
        AgentTool(
            name = "set_alarm",
            description = "Open alarm creation with hour (0-23), minute (0-59), and optional label.",
            requiredParams = listOf("hour", "minute"),
            properties = mapOf(
                "hour" to ("integer" to "Hour 0-23"),
                "minute" to ("integer" to "Minute 0-59"),
                "label" to ("string" to "Optional alarm label")
            ),
            isSensitive = false
        ),
        AgentTool(
            name = "set_timer",
            description = "Start a countdown timer for the given duration in seconds.",
            requiredParams = listOf("seconds"),
            properties = mapOf(
                "seconds" to ("integer" to "Duration in seconds"),
                "label" to ("string" to "Optional timer label")
            ),
            isSensitive = false
        ),
        AgentTool(
            name = "copy_clipboard",
            description = "Copy text to the Android clipboard.",
            requiredParams = listOf("text"),
            properties = mapOf("text" to ("string" to "Text to copy")),
            isSensitive = false
        ),
        AgentTool(
            name = "get_device_status",
            description = "Read battery level, charging state, network status, Android version, and Accessibility state.",
            requiredParams = emptyList(),
            properties = emptyMap(),
            isSensitive = false
        ),
        AgentTool(
            name = "dial_number",
            description = "Open the phone dialer pre-filled with a phone number.",
            requiredParams = listOf("phone"),
            properties = mapOf("phone" to ("string" to "Phone number to dial")),
            isSensitive = true
        ),
        AgentTool(
            name = "send_sms_draft",
            description = "Open the SMS composer pre-filled with recipient and message body.",
            requiredParams = listOf("phone", "body"),
            properties = mapOf(
                "phone" to ("string" to "Recipient phone number"),
                "body" to ("string" to "Message text")
            ),
            isSensitive = true
        )
    )

    fun isSensitive(actionName: String): Boolean =
        tools.firstOrNull { it.name == actionName }?.isSensitive ?: true

    fun toOpenAiToolsJson(): JSONArray {
        val arr = JSONArray()
        for (tool in tools) {
            val props = JSONObject()
            for ((key, pair) in tool.properties) {
                props.put(
                    key,
                    JSONObject()
                        .put("type", pair.first)
                        .put("description", pair.second)
                )
            }
            val required = JSONArray()
            tool.requiredParams.forEach { required.put(it) }
            val params = JSONObject()
                .put("type", "object")
                .put("properties", props)
                .put("required", required)

            arr.put(
                JSONObject()
                    .put("type", "function")
                    .put(
                        "function",
                        JSONObject()
                            .put("name", tool.name)
                            .put("description", tool.description)
                            .put("parameters", params)
                    )
            )
        }
        return arr
    }

    fun toCompactPromptCatalog(): String = buildString {
        tools.forEach { tool ->
            val params = tool.properties.entries.joinToString(", ") { (k, v) ->
                val req = if (k in tool.requiredParams) "*" else ""
                "$k$req:${v.first}"
            }
            append("- ").append(tool.name).append("(").append(params).append("): ").append(tool.description).append('\n')
        }
    }.trimEnd()
}
