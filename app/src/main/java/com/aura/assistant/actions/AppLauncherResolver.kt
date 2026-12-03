package com.aura.assistant.actions

import android.content.Context
import android.content.Intent

data class ResolvedApp(
    val label: String,
    val packageName: String
)

class AppLauncherResolver(private val context: Context) {

    private val commonAliases = mapOf(
        "youtube" to "com.google.android.youtube",
        "whatsapp" to "com.whatsapp",
        "maps" to "com.google.android.apps.maps",
        "google maps" to "com.google.android.apps.maps",
        "chrome" to "com.android.chrome",
        "gmail" to "com.google.android.gm",
        "spotify" to "com.spotify.music",
        "calendar" to "com.google.android.calendar"
    )

    fun findApp(query: String): ResolvedApp? {
        val normalized = query.lowercase().trim()
        val pm = context.packageManager

        // Fast-path well-known aliases if installed
        commonAliases[normalized]?.let { pkg ->
            if (pm.getLaunchIntentForPackage(pkg) != null) {
                val appInfo = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                val label = appInfo?.let { pm.getApplicationLabel(it).toString() } ?: query
                return ResolvedApp(label, pkg)
            }
        }

        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val activities = pm.queryIntentActivities(mainIntent, 0)
        val exact = activities.firstOrNull {
            it.loadLabel(pm).toString().equals(normalized, ignoreCase = true)
        }
        val partial = exact ?: activities.firstOrNull {
            it.loadLabel(pm).toString().lowercase().contains(normalized)
        }
        return partial?.let {
            ResolvedApp(
                label = it.loadLabel(pm).toString(),
                packageName = it.activityInfo.packageName
            )
        }
    }
}
