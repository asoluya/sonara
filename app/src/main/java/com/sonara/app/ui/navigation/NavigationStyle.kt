// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package com.sonara.app.ui.navigation

enum class NavigationStyle(val preferenceValue: String, val displayName: String) {
    HYPER_OS_FLOATING("hyper_os_floating", "HyperOS 悬浮导航栏");

    companion object {
        @JvmStatic
        fun fromPreference(value: String?): NavigationStyle =
            entries.firstOrNull { it.preferenceValue == value } ?: HYPER_OS_FLOATING
    }
}

enum class AppColorMode(val preferenceValue: String, val displayName: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "浅色模式"),
    DARK("dark", "深色模式");

    companion object {
        const val DEFAULT_VALUE = "system"

        @JvmStatic
        fun fromPreference(value: String?): AppColorMode =
            entries.firstOrNull { it.preferenceValue == value } ?: SYSTEM
    }
}
