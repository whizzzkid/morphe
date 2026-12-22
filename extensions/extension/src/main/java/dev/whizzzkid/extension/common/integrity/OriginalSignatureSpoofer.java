package dev.whizzzkid.extension.common.integrity;

import android.annotation.TargetApi;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.os.Process;
import android.util.Base64;
import java.util.WeakHashMap;

/**
 * Runtime hooks that return the original unpatched APK's signing certificate for the host app's
 * own package queries while leaving signature checks for third-party packages (such as Google Play
 * Services) untouched.
 */
@SuppressWarnings("unused")
public final class OriginalSignatureSpoofer {
    private static volatile Signature cachedSignature;
    private static volatile boolean signatureInitialized;

    private OriginalSignatureSpoofer() {
    }

    /**
     * Returns the Base64-encoded DER bytes of the original APK signing certificate.
     * Replaced at patch time with the unpatched APK's certificate.
     *
     * @return Base64-encoded X.509 certificate bytes, or an empty string when unavailable.
     */
    private static String getOriginalSignatureBase64() {
        return "";
    }

    /**
     * Lazily decodes and caches the original {@link Signature} from
     * {@link #getOriginalSignatureBase64()}.
     */
    static Signature getOriginalSignature() {
        if (!signatureInitialized) {
            synchronized (OriginalSignatureSpoofer.class) {
                if (!signatureInitialized) {
                    String encoded = getOriginalSignatureBase64();
                    if (encoded != null && !encoded.isEmpty()) {
                        try {
                            cachedSignature = new Signature(Base64.decode(encoded, Base64.DEFAULT));
                        } catch (IllegalArgumentException ignored) {
                            cachedSignature = null;
                        }
                    }
                    signatureInitialized = true;
                }
            }
        }
        return cachedSignature;
    }

    /**
     * Intercepts {@link PackageManager#getPackageInfo(String, int)} and replaces signatures only
     * when the returned {@link PackageInfo} belongs to the running app's UID.
     *
     * @param packageManager Target {@link PackageManager} instance.
     * @param packageName Queried package name.
     * @param flags PackageInfo query flags.
     * @return The {@link PackageInfo}, with spoofed signatures when querying the host app.
     * @throws PackageManager.NameNotFoundException Propagated from the underlying call.
     */
    @SuppressWarnings("deprecation")
    public static PackageInfo getPackageInfo(
        PackageManager packageManager,
        String packageName,
        int flags
    ) throws PackageManager.NameNotFoundException {
        PackageInfo info = packageManager.getPackageInfo(packageName, flags);
        spoofIfOwnPackage(info);
        return info;
    }

    /**
     * Spoofs {@code info.signatures} and tracks {@code info.signingInfo} when {@code info} belongs
     * to the current process UID.
     */
    @SuppressWarnings("deprecation")
    static void spoofIfOwnPackage(PackageInfo info) {
        if (info == null || info.applicationInfo == null) {
            return;
        }
        if (info.applicationInfo.uid != Process.myUid()) {
            return;
        }
        Signature original = getOriginalSignature();
        if (original == null) {
            return;
        }
        if (info.signatures != null && info.signatures.length > 0) {
            info.signatures = new Signature[]{original};
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Api28.registerOwnSigningInfo(info);
        }
    }

    /**
     * Android 9+ (API 28+) {@link SigningInfo} hooks isolated in a separate class so loading
     * {@link OriginalSignatureSpoofer} on API 26–27 avoids ART soft-verification failures.
     */
    @SuppressWarnings("unused")
    @TargetApi(Build.VERSION_CODES.P)
    public static final class Api28 {
        private static final WeakHashMap<SigningInfo, Boolean> OWN_SIGNING_INFOS =
            new WeakHashMap<>();

        private Api28() {
        }

        static void registerOwnSigningInfo(PackageInfo info) {
            SigningInfo signingInfo = info.signingInfo;
            if (signingInfo != null) {
                synchronized (OWN_SIGNING_INFOS) {
                    OWN_SIGNING_INFOS.put(signingInfo, Boolean.TRUE);
                }
            }
        }

        private static boolean isOwnSigningInfo(SigningInfo signingInfo) {
            if (signingInfo == null) {
                return false;
            }
            synchronized (OWN_SIGNING_INFOS) {
                return Boolean.TRUE.equals(OWN_SIGNING_INFOS.get(signingInfo));
            }
        }

        /**
         * Intercepts {@link SigningInfo#getApkContentsSigners()} and returns the original APK
         * certificate only for tracked host-app {@link SigningInfo} instances.
         *
         * @param signingInfo Target {@link SigningInfo} instance.
         * @return Spoofed signature array for the host app, or the real signers otherwise.
         */
        public static Signature[] getApkContentsSigners(SigningInfo signingInfo) {
            Signature[] actual = signingInfo.getApkContentsSigners();
            if (isOwnSigningInfo(signingInfo)) {
                Signature original = getOriginalSignature();
                if (original != null) {
                    return new Signature[]{original};
                }
            }
            return actual;
        }

        /**
         * Intercepts {@link SigningInfo#getSigningCertificateHistory()} and returns the original
         * APK certificate only for tracked host-app {@link SigningInfo} instances.
         *
         * @param signingInfo Target {@link SigningInfo} instance.
         * @return Spoofed signature array for the host app, or the real history otherwise.
         */
        public static Signature[] getSigningCertificateHistory(SigningInfo signingInfo) {
            Signature[] actual = signingInfo.getSigningCertificateHistory();
            if (isOwnSigningInfo(signingInfo)) {
                Signature original = getOriginalSignature();
                if (original != null) {
                    return new Signature[]{original};
                }
            }
            return actual;
        }
    }

    /**
     * Android 13+ (API 33+) {@link PackageManager.PackageInfoFlags} hook isolated in a separate
     * class so API 26–32 devices avoid ART soft-verification failures.
     */
    @SuppressWarnings("unused")
    @TargetApi(Build.VERSION_CODES.TIRAMISU)
    public static final class Api33 {
        private Api33() {
        }

        /**
         * Intercepts {@link PackageManager#getPackageInfo(String, PackageManager.PackageInfoFlags)}
         * and replaces signatures only when the returned {@link PackageInfo} belongs to the
         * running app's UID.
         *
         * @param packageManager Target {@link PackageManager} instance.
         * @param packageName Queried package name.
         * @param flags PackageInfo query flags.
         * @return The {@link PackageInfo}, with spoofed signatures when querying the host app.
         * @throws PackageManager.NameNotFoundException Propagated from the underlying call.
         */
        public static PackageInfo getPackageInfo(
            PackageManager packageManager,
            String packageName,
            PackageManager.PackageInfoFlags flags
        ) throws PackageManager.NameNotFoundException {
            PackageInfo info = packageManager.getPackageInfo(packageName, flags);
            spoofIfOwnPackage(info);
            return info;
        }
    }
}
