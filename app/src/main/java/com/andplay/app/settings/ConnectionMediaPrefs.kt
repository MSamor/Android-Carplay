package com.andplay.app.settings

import android.content.Context

internal object ConnectionMediaPrefs {
    private const val NATIVE_AUDIO = "native_carwith_audio"
    private const val CLUSTER = "cluster_navigation"

    fun nativeAudio(context: Context): Boolean = preferences(context).getBoolean(NATIVE_AUDIO, true)

    fun setNativeAudio(
        context: Context,
        enabled: Boolean,
    ) {
        preferences(context).edit().putBoolean(NATIVE_AUDIO, enabled).apply()
    }

    fun clusterNavigation(context: Context): Boolean = preferences(context).getBoolean(CLUSTER, true)

    fun setClusterNavigation(
        context: Context,
        enabled: Boolean,
    ) {
        preferences(context).edit().putBoolean(CLUSTER, enabled).apply()
    }

    private fun preferences(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
}
