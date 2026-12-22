package com.example.intervaltimer.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * 国产 ROM 自启动/后台管理引导。
 *
 * 各厂商自启动管理设置页入口不同，逐个尝试打开；失败则兜底打开系统应用详情页
 * （用户可自行开启"自启动"与"省电策略"）。
 */
object AutoStartGuide {

    /**
     * 尝试打开厂商自启动设置页；返回是否成功打开。
     */
    fun open(context: Context): Boolean {
        val packageName = context.packageName
        val attempts = when {
            isXiaomi() -> listOf(
                // MIUI：自启动管理（新版入口，App 信息 → 自启动）
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(Uri.parse("package:$packageName")),
                // 旧版 MIUI 自启动管理列表
                Intent().setComponent(
                    ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
                ),
            )

            isHuawei() -> listOf(
                Intent().setComponent(
                    ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
                ),
                // 鸿蒙/EMUI 备用入口
                Intent().setComponent(
                    ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")
                ),
            )

            isOppo() -> listOf(
                Intent().setComponent(
                    ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")
                ),
                Intent().setComponent(
                    ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")
                ),
            )

            isVivo() -> listOf(
                Intent().setComponent(
                    ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
                ),
            )

            else -> emptyList()
        }

        for (attempt in attempts) {
            try {
                attempt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(attempt)
                return true
            } catch (e: Exception) {
                // 继续尝试下一个入口
            }
        }

        // 兜底：应用详情页
        return openAppDetails(context)
    }

    /**
     * 打开应用详情页（用户可手动开启自启动/取消省电限制）。
     */
    fun openAppDetails(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun isXiaomi(): Boolean {
        val manufacturer = android.os.Build.MANUFACTURER.lowercase()
        return manufacturer.contains("xiaomi") || manufacturer.contains("redmi") || manufacturer.contains("poco")
    }

    private fun isHuawei(): Boolean {
        val manufacturer = android.os.Build.MANUFACTURER.lowercase()
        return manufacturer.contains("huawei") || manufacturer.contains("honor")
    }

    private fun isOppo(): Boolean {
        val manufacturer = android.os.Build.MANUFACTURER.lowercase()
        return manufacturer.contains("oppo") || manufacturer.contains("realme") || manufacturer.contains("oneplus")
    }

    private fun isVivo(): Boolean {
        return android.os.Build.MANUFACTURER.lowercase().contains("vivo")
    }
}