package dev.whizzzkid.patches.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

/**
 * Shared compatibility definitions for supported Android applications.
 */
object Constants {
    /**
     * Compatibility metadata for Brick Blast - Ball Breaker by Easybrain.
     *
     * Distributed as an XAPK bundle on Uptodown and APKPure.
     */
    val COMPATIBILITY_BRICK_BLAST = Compatibility(
        name = "Brick Blast - Ball Breaker",
        packageName = "com.easybrain.brick.balls.blast",
        apkFileType = ApkFileType.XAPK,
        appIconColor = 0x1A237E,
        targets = listOf(
            AppTarget(version = "1.11.0"),
        ),
    )

    /**
     * All supported app targets shared by reusable common patches.
     */
    val SUPPORTED_APPS = arrayOf(
        COMPATIBILITY_BRICK_BLAST,
    )
}
