package com.auraedge.app.service

import android.content.Context
import android.content.pm.PackageManager
import com.auraedge.app.model.EdgeConfig

data class InstalledAssistant(
    val packageName: String,
    val label: String
)

/**
 * Registry of known Android voice & AI assistant packages across major OEMs and global apps.
 */
object AssistantRegistry {

    val KNOWN_PACKAGES: List<String> = listOf(
        // Xiaomi / HyperOS
        "com.miui.voiceassist",
        "com.xiaomi.voiceassistant",
        "com.xiaomi.mibrain.speech",
        "com.miui.voicetrigger",
        "com.xiaomi.aiasst.service",
        // Huawei / HarmonyOS
        "com.huawei.vassistant",
        "com.huawei.voiceassistant",
        "com.huawei.hmos.vassistant",
        // Honor / MagicOS
        "com.hihonor.magicvoice",
        "com.hihonor.vassistant",
        "com.honor.vassistant",
        "com.hihonor.yoyo",
        // OPPO / ColorOS / OnePlus / Realme
        "com.coloros.speechassist",
        "com.heytap.speechassist",
        "com.oplus.speechassist",
        "com.oppo.speechassist",
        // vivo / OriginOS / iQOO
        "com.vivo.agent",
        "com.vivo.vassistant",
        "com.vivo.voiceassistant",
        "com.vivo.ai.copilot",
        // Samsung Bixby
        "com.samsung.android.bixby.agent",
        "com.samsung.android.bixby.voiceinput",
        // Meizu / Lenovo / ZTE / Nubia
        "com.meizu.voiceassistant",
        "com.lenovo.menu_assistant",
        "com.lenovo.levoice",
        "com.zte.assistant",
        "com.zte.voiceassist",
        "com.zte.voiceassistant",
        "cn.nubia.voiceassist",
        "cn.nubia.voiceassistant",
        "com.nubia.voiceassistant",
        // Google / Gemini / Global AI Assistants
        "com.google.android.apps.googleassistant",
        "com.google.android.apps.bard",
        "com.google.android.googlequicksearchbox",
        "com.openai.chatgpt",
        "com.larus.nova",
        "com.amazon.dee.app"
    )

    private val KNOWN_SET: Set<String> = KNOWN_PACKAGES.toSet()

    fun isAssistantPackage(pkg: String?, config: EdgeConfig): Boolean {
        if (pkg.isNullOrBlank()) return false
        val normalized = pkg.trim()
        if (normalized in KNOWN_SET) return true
        val custom = config.customAssistantPackage.trim()
        if (custom.isNotEmpty() && normalized.equals(custom, ignoreCase = true)) return true
        val pref = config.preferredAssistantPackage.trim()
        if (pref.isNotEmpty() && normalized.equals(pref, ignoreCase = true)) return true
        return false
    }

    fun findInstalledAssistants(context: Context): List<InstalledAssistant> {
        val pm = context.packageManager
        val found = mutableListOf<InstalledAssistant>()
        for (pkg in KNOWN_PACKAGES) {
            try {
                val appInfo = pm.getApplicationInfo(pkg, 0)
                val label = pm.getApplicationLabel(appInfo)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                found.add(InstalledAssistant(pkg, label))
            } catch (_: PackageManager.NameNotFoundException) {
            } catch (_: Throwable) {
            }
        }
        return found
    }
}
