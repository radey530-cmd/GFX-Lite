package com.example.domain.engine

/**
 * Single editable file defining candidate texture cache directories per game package.
 * Only decodable image files (png/jpg/webp) inside these directories are inspected.
 * Unity/encrypted asset bundles are NEVER modified.
 */
object TextureTargets {

    val DECODABLE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")

    val CANDIDATE_DIRECTORIES: Map<String, List<String>> = mapOf(
        "com.dts.freefireth" to listOf(
            "/sdcard/Android/data/com.dts.freefireth/files/ImageCache",
            "/sdcard/Android/data/com.dts.freefireth/files/contentcache",
            "/sdcard/Android/data/com.dts.freefireth/files/Textures"
        ),
        "com.dts.freefiremax" to listOf(
            "/sdcard/Android/data/com.dts.freefiremax/files/ImageCache",
            "/sdcard/Android/data/com.dts.freefiremax/files/contentcache",
            "/sdcard/Android/data/com.dts.freefiremax/files/Textures"
        )
    )

    fun candidateDirsFor(packageName: String): List<String> =
        CANDIDATE_DIRECTORIES[packageName].orEmpty()
}
