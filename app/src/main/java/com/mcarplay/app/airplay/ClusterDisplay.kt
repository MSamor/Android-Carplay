package com.mcarplay.app.airplay

internal data class ClusterDisplay(
    val uuid: String,
    val width: Int,
    val height: Int,
    val maxFps: Int,
) {
    companion object {
        const val STREAM_TYPE = 111L

        private const val DIPLAY_MAP_UUID = "b7e6c5a0-2222-4000-8000-000000000002"
        private const val MAP_URL_PREFIX = "maps:/car/instrumentcluster/map"

        fun fromInfo(info: Map<*, *>?): ClusterDisplay? =
            (info?.get("displays") as? List<*>)
                .orEmpty()
                .asSequence()
                .filterIsInstance<Map<*, *>>()
                .mapNotNull(::mapDisplay)
                .firstOrNull()

        private fun mapDisplay(display: Map<*, *>): ClusterDisplay? {
            if ((display["type"] as? Number)?.toLong() != STREAM_TYPE) return null
            val uuid = (display["uuid"] as? String)?.takeIf { it.isNotBlank() } ?: return null
            val url = display["initialURL"] as? String
            if (!uuid.equals(DIPLAY_MAP_UUID, ignoreCase = true) && url?.startsWith(MAP_URL_PREFIX) != true) return null
            val width = (display["widthPixels"] as? Number)?.toLong()?.takeIf { it in 2..4096 }?.toInt() ?: return null
            val height = (display["heightPixels"] as? Number)?.toLong()?.takeIf { it in 2..4096 }?.toInt() ?: return null
            val maxFps =
                (display["maxFPS"] as? Number)
                    ?.toLong()
                    ?.takeIf { it > 0 }
                    ?.coerceAtMost(60)
                    ?.toInt() ?: 30
            val (fittedWidth, fittedHeight) = DisplaySurfaceReport.fitWithinCanvasLimits(width, height)
            return ClusterDisplay(uuid, fittedWidth / 2 * 2, fittedHeight / 2 * 2, maxFps)
        }
    }
}
