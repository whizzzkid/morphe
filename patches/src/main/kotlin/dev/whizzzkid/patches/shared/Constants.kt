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
     * Compatibility metadata for Blind - Professional Community by TeamBlind.
     *
     * Distributed as an XAPK bundle on Uptodown.
     */
    val COMPATIBILITY_BLIND = Compatibility(
        name = "Blind",
        packageName = "com.teamblind.blind",
        apkFileType = ApkFileType.XAPK,
        appIconColor = 0xE53935,
        targets = listOf(
            AppTarget(version = "3.99.1", minSdk = 28),
        ),
    )

    /**
     * Compatibility metadata for HouseSigma: Canada Real Estate.
     *
     * Distributed as an XAPK bundle on Uptodown and APKPure.
     */
    val COMPATIBILITY_HOUSESIGMA = Compatibility(
        name = "HouseSigma",
        packageName = "com.housesigma.android",
        apkFileType = ApkFileType.XAPK,
        appIconColor = 0x1E88E5,
        targets = listOf(
            AppTarget(version = "7.44.0"),
        ),
    )

    /**
     * Compatibility metadata for Shoppers Drug Mart by Loblaw Companies.
     *
     * Distributed as an XAPK bundle on Uptodown (Android 8.0+ / API 26).
     */
    val COMPATIBILITY_SHOPPERS_DRUG_MART = Compatibility(
        name = "Shoppers Drug Mart",
        packageName = "com.loblaw.shoppersdrugmart",
        apkFileType = ApkFileType.XAPK,
        appIconColor = 0xE31837,
        targets = listOf(
            AppTarget(version = "26.10.23", minSdk = 26),
        ),
    )

    /**
     * Compatibility metadata for VeSync by Vesync Technology Corporation.
     *
     * Distributed as an XAPK bundle on Uptodown and APKPure.
     */
    val COMPATIBILITY_VESYNC = Compatibility(
        name = "VeSync",
        packageName = "com.etekcity.vesyncplatform",
        apkFileType = ApkFileType.XAPK,
        appIconColor = 0x00B8B0,
        targets = listOf(
            AppTarget(version = "6.0.30"),
        ),
    )

    /**
     * All supported app targets shared by reusable common patches.
     */
    val SUPPORTED_APPS = arrayOf(
        COMPATIBILITY_BRICK_BLAST,
        COMPATIBILITY_BLIND,
        COMPATIBILITY_HOUSESIGMA,
        COMPATIBILITY_SHOPPERS_DRUG_MART,
        COMPATIBILITY_VESYNC,
    )
}
