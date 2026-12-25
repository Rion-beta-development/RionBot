package com.example.agent

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.AlarmClock
import android.provider.Settings
import com.example.data.db.ActionLogEntity
import com.example.data.db.RionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class ActionExecutionResult(
    val success: Boolean,
    val detail: String,
    val durationMs: Long,
    val requiresAccessibility: Boolean = false
)

data class DeviceTelemetry(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val networkLabel: String,
    val androidVersion: String,
    val deviceModel: String,
    val accessibilityEnabled: Boolean,
    val flashlightOn: Boolean
)

class DeviceActionExecutor(
    private val context: Context,
    private val repository: RionRepository
) {
    private val appContext = context.applicationContext

    private val _flashlightOn = MutableStateFlow(false)
    val flashlightOn: StateFlow<Boolean> = _flashlightOn.asStateFlow()

    fun getTelemetry(): DeviceTelemetry {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = appContext.getSystemService(ConnectivityManager::class.java)
        val caps = cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val network = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = charging,
            networkLabel = network,
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            accessibilityEnabled = RionAccessibilityService.isConnected.value,
            flashlightOn = _flashlightOn.value
        )
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(intent) }
    }

    suspend fun execute(
        actionName: String,
        params: JSONObject,
        conversationId: Long? = null,
        source: String = "AGENT",
        hapticsEnabled: Boolean = true
    ): ActionExecutionResult = withContext(Dispatchers.Main) {
        val start = System.currentTimeMillis()
        val result = try {
            dispatch(actionName, params)
        } catch (e: Exception) {
            ActionExecutionResult(
                success = false,
                detail = e.localizedMessage ?: "Action failed: $actionName",
                durationMs = System.currentTimeMillis() - start
            )
        }
        val elapsed = (System.currentTimeMillis() - start).coerceAtLeast(1L)
        val finalResult = result.copy(durationMs = elapsed)

        if (hapticsEnabled && finalResult.success) {
            triggerHaptic()
        }

        repository.logAction(
            ActionLogEntity(
                conversationId = conversationId,
                actionName = actionName,
                paramsJson = params.toString(),
                status = if (finalResult.success) "EXECUTED" else "FAILED",
                detail = finalResult.detail,
                source = source,
                durationMs = elapsed
            )
        )
        finalResult
    }

    private suspend fun dispatch(name: String, params: JSONObject): ActionExecutionResult {
        val service = RionAccessibilityService.instance
        return when (name) {
            "read_screen" -> {
                if (service == null) return needsAccessibility("read screen elements")
                val snap = service.captureScreenSnapshot()
                ActionExecutionResult(true, snap.compactSummary, 0L)
            }
            "tap_screen" -> {
                if (service == null) return needsAccessibility("execute touch gestures")
                val x = params.optDouble("x", -1.0).toFloat()
                val y = params.optDouble("y", -1.0).toFloat()
                if (x < 0f || y < 0f) {
                    return ActionExecutionResult(false, "Invalid coordinates ($x, $y).", 0L)
                }
                val ok = service.performTap(x, y)
                ActionExecutionResult(ok, if (ok) "Tapped screen at (${x.toInt()}, ${y.toInt()})." else "Tap gesture cancelled.", 0L)
            }
            "tap_element" -> {
                if (service == null) return needsAccessibility("tap UI elements by text")
                val text = params.optString("text")
                val (ok, msg) = service.clickElementByText(text)
                ActionExecutionResult(ok, msg, 0L)
            }
            "long_press" -> {
                if (service == null) return needsAccessibility("perform long-press gestures")
                val x = params.optDouble("x", -1.0).toFloat()
                val y = params.optDouble("y", -1.0).toFloat()
                if (x < 0f || y < 0f) {
                    return ActionExecutionResult(false, "Invalid coordinates ($x, $y).", 0L)
                }
                val ok = service.performLongPress(x, y)
                ActionExecutionResult(ok, if (ok) "Long-pressed at (${x.toInt()}, ${y.toInt()})." else "Long-press cancelled.", 0L)
            }
            "swipe_screen" -> {
                if (service == null) return needsAccessibility("swipe the screen")
                val dir = params.optString("direction", "up")
                val ok = service.performSwipeDirection(dir)
                ActionExecutionResult(ok, if (ok) "Swiped $dir." else "Swipe failed for direction '$dir'.", 0L)
            }
            "type_text" -> {
                if (service == null) return needsAccessibility("type text into inputs")
                val text = params.optString("text")
                val target = params.optString("target").takeIf { it.isNotBlank() }
                val (ok, msg) = service.inputText(text, target)
                ActionExecutionResult(ok, msg, 0L)
            }
            "global_action" -> {
                if (service == null) return needsAccessibility("run system navigation actions")
                val action = params.optString("action")
                val (ok, msg) = service.executeGlobalActionByName(action)
                ActionExecutionResult(ok, msg, 0L)
            }
            "open_app" -> openApp(params.optString("name"))
            "open_settings" -> openSettings(params.optString("section", "main"))
            "open_url" -> openUrl(params.optString("url"))
            "toggle_flashlight" -> toggleFlashlight(params.optBoolean("enabled", !_flashlightOn.value))
            "set_volume" -> setVolume(params.optString("stream", "media"), params.optInt("percent", 50))
            "set_alarm" -> setAlarm(
                hour = params.optInt("hour", 8),
                minute = params.optInt("minute", 0),
                label = params.optString("label", "Rion Bot")
            )
            "set_timer" -> setTimer(
                seconds = params.optInt("seconds", 60),
                label = params.optString("label", "Rion Timer")
            )
            "copy_clipboard" -> {
                val text = params.optString("text")
                val cb = appContext.getSystemService(ClipboardManager::class.java)
                cb?.setPrimaryClip(ClipData.newPlainText("Rion Bot", text))
                ActionExecutionResult(true, "Copied \"${text.take(40)}\" to clipboard.", 0L)
            }
            "get_device_status" -> {
                val t = getTelemetry()
                val summary = "Battery ${t.batteryPercent}%${if (t.isCharging) " (charging)" else ""}, " +
                    "Network: ${t.networkLabel}, ${t.androidVersion}, " +
                    "Touch Access: ${if (t.accessibilityEnabled) "Connected" else "Off"}, " +
                    "Torch: ${if (t.flashlightOn) "On" else "Off"}"
                ActionExecutionResult(true, summary, 0L)
            }
            "dial_number" -> {
                val phone = params.optString("phone").trim()
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
                ActionExecutionResult(true, "Opened dialer with $phone.", 0L)
            }
            "send_sms_draft" -> {
                val phone = params.optString("phone").trim()
                val body = params.optString("body")
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
                    putExtra("sms_body", body)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                appContext.startActivity(intent)
                ActionExecutionResult(true, "Opened SMS draft to $phone.", 0L)
            }
            else -> ActionExecutionResult(false, "Unknown action tool: $name", 0L)
        }
    }

    private fun needsAccessibility(capability: String) = ActionExecutionResult(
        success = false,
        detail = "Enable 'Rion Bot Touch Control' in Android Accessibility Settings to $capability.",
        durationMs = 0L,
        requiresAccessibility = true
    )

    private fun openApp(query: String): ActionExecutionResult {
        val target = query.trim().lowercase()
        if (target.isEmpty()) return ActionExecutionResult(false, "No app name provided.", 0L)

        val pm = appContext.packageManager
        // Direct package check first
        pm.getLaunchIntentForPackage(query.trim())?.let { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            return ActionExecutionResult(true, "Launched $query.", 0L)
        }

        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_DEFAULT_ONLY)
        val match = activities.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            label == target || pkg == target
        } ?: activities.firstOrNull { info ->
            info.loadLabel(pm).toString().lowercase().contains(target) ||
                info.activityInfo.packageName.lowercase().contains(target)
        }

        return if (match != null) {
            val label = match.loadLabel(pm).toString()
            val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(launch)
                ActionExecutionResult(true, "Launched $label.", 0L)
            } else {
                ActionExecutionResult(false, "Found $label but could not launch it.", 0L)
            }
        } else {
            ActionExecutionResult(false, "App \"$query\" not found among launchable apps.", 0L)
        }
    }

    private fun openSettings(section: String): ActionExecutionResult {
        val action = when (section.lowercase().trim()) {
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound", "audio", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "battery", "power" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "date", "time" -> Settings.ACTION_DATE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        appContext.startActivity(intent)
        return ActionExecutionResult(true, "Opened $section settings.", 0L)
    }

    private fun openUrl(rawUrl: String): ActionExecutionResult {
        val normalized = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            rawUrl
        } else {
            "https://$rawUrl"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        return ActionExecutionResult(true, "Opened $normalized.", 0L)
    }

    private fun toggleFlashlight(enabled: Boolean): ActionExecutionResult {
        val cm = appContext.getSystemService(CameraManager::class.java)
            ?: return ActionExecutionResult(false, "CameraManager unavailable.", 0L)
        val cameraId = cm.cameraIdList.firstOrNull { id ->
            runCatching {
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }.getOrDefault(false)
        } ?: return ActionExecutionResult(false, "No flashlight hardware detected on this device.", 0L)

        cm.setTorchMode(cameraId, enabled)
        _flashlightOn.value = enabled
        return ActionExecutionResult(true, "Flashlight turned ${if (enabled) "ON" else "OFF"}.", 0L)
    }

    private fun setVolume(stream: String, percent: Int): ActionExecutionResult {
        val am = appContext.getSystemService(AudioManager::class.java)
            ?: return ActionExecutionResult(false, "AudioManager unavailable.", 0L)
        val streamType = when (stream.lowercase().trim()) {
            "ring", "ringer" -> AudioManager.STREAM_RING
            "alarm" -> AudioManager.STREAM_ALARM
            else -> AudioManager.STREAM_MUSIC
        }
        val max = am.getStreamMaxVolume(streamType)
        val clamped = percent.coerceIn(0, 100)
        val target = (max * clamped / 100f).toInt().coerceIn(0, max)
        am.setStreamVolume(streamType, target, AudioManager.FLAG_SHOW_UI)
        return ActionExecutionResult(true, "Set $stream volume to $clamped% ($target/$max).", 0L)
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Rion Bot" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        return ActionExecutionResult(
            true,
            "Opened alarm setup for %02d:%02d (%s).".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59), label),
            0L
        )
    }

    private fun setTimer(seconds: Int, label: String): ActionExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Rion Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
        return ActionExecutionResult(true, "Started timer setup for ${seconds.coerceAtLeast(1)}s.", 0L)
    }

    private fun triggerHaptic() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Vibrator::class.java)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createOneShot(22L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(22L)
            }
        }
    }
}
