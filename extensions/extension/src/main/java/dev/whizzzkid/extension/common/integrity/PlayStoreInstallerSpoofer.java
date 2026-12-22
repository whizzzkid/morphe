package dev.whizzzkid.extension.common.integrity;

import android.annotation.TargetApi;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Runtime hooks that report Google Play Store ({@code com.android.vending}) as the installing
 * source so sideloaded or patched apps pass Play Store installer checks cleanly.
 */
@SuppressWarnings("unused")
public final class PlayStoreInstallerSpoofer {
    private static final String PLAY_STORE_PACKAGE = "com.android.vending";

    private PlayStoreInstallerSpoofer() {
    }

    /**
     * Intercepts {@link PackageManager#getInstallerPackageName(String)} and returns
     * {@code "com.android.vending"} for installed packages while preserving
     * {@link IllegalArgumentException} for unknown package names.
     *
     * @param packageManager Target {@link PackageManager} instance.
     * @param packageName Queried package name.
     * @return {@code "com.android.vending"}.
     */
    @SuppressWarnings("deprecation")
    public static String getInstallerPackageName(PackageManager packageManager, String packageName) {
        packageManager.getInstallerPackageName(packageName);
        return PLAY_STORE_PACKAGE;
    }

    /**
     * Android 11+ (API 30+) hooks isolated in a separate class so loading
     * {@link PlayStoreInstallerSpoofer} on API 26–29 never triggers ART soft-verification
     * failures for {@link InstallSourceInfo}.
     */
    @SuppressWarnings("unused")
    @TargetApi(Build.VERSION_CODES.R)
    public static final class Api30 {
        private Api30() {
        }

        /**
         * Intercepts {@link InstallSourceInfo#getInstallingPackageName()} on Android 11+ (API 30+)
         * and returns {@code "com.android.vending"}.
         *
         * @param installSourceInfo Target {@link InstallSourceInfo} instance.
         * @return {@code "com.android.vending"}.
         */
        public static String getInstallingPackageName(InstallSourceInfo installSourceInfo) {
            installSourceInfo.getInstallingPackageName();
            return PLAY_STORE_PACKAGE;
        }

        /**
         * Intercepts {@link InstallSourceInfo#getInitiatingPackageName()} on Android 11+ (API 30+)
         * and returns {@code "com.android.vending"}.
         *
         * @param installSourceInfo Target {@link InstallSourceInfo} instance.
         * @return {@code "com.android.vending"}.
         */
        public static String getInitiatingPackageName(InstallSourceInfo installSourceInfo) {
            installSourceInfo.getInitiatingPackageName();
            return PLAY_STORE_PACKAGE;
        }

        /**
         * Intercepts {@link InstallSourceInfo#getOriginatingPackageName()} on Android 11+ (API 30+)
         * and returns {@code "com.android.vending"}.
         *
         * @param installSourceInfo Target {@link InstallSourceInfo} instance.
         * @return {@code "com.android.vending"}.
         */
        public static String getOriginatingPackageName(InstallSourceInfo installSourceInfo) {
            installSourceInfo.getOriginatingPackageName();
            return PLAY_STORE_PACKAGE;
        }
    }
}
