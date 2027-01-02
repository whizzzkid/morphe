package dev.whizzzkid.extension.common.share;

import android.content.ClipData;
import android.content.Intent;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Runtime hooks that strip tracking query parameters from shared and copied URLs while preserving
 * functional parameters (such as listing IDs, search filters, and page anchors).
 */
@SuppressWarnings("unused")
public final class ShareUrlSanitizer {
    private static final Pattern URL_PATTERN = Pattern.compile("https?://[^\\s<>\"']+");
    private static final String TRAILING_PUNCTUATION = ".,;:!?)]}";

    private static final String[] TRACKING_PARAM_PREFIXES = {
        "utm_",
        "ga_",
        "mc_",
        "hsa_",
        "mtm_",
        "pk_",
        "sfmc_",
    };

    private static final Set<String> TRACKING_PARAM_NAMES = new HashSet<>(Arrays.asList(
        "ign",
        "si",
        "sh",
        "share_id",
        "share_source",
        "share_medium",
        "share_from",
        "shared_by",
        "fbclid",
        "gclid",
        "gbraid",
        "wbraid",
        "dclid",
        "msclkid",
        "twclid",
        "ttclid",
        "yclid",
        "igshid",
        "ref_src",
        "ref_url",
        "referrer",
        "mkt_tok",
        "vero_id",
        "_hsenc",
        "_hsmi",
        "icid",
        "spm",
        "scm",
        "srsltid",
        "cmpid",
        "s_cid",
        "refid",
        "csnid",
        "slid"
    ));

    private ShareUrlSanitizer() {
    }

    /**
     * Intercepts {@link Intent#putExtra(String, String)} and sanitizes URLs when setting
     * {@link Intent#EXTRA_TEXT}.
     *
     * @param intent Target intent instance.
     * @param name Extra key name.
     * @param value String extra value.
     * @return The same {@link Intent} instance returned by {@link Intent#putExtra(String, String)}.
     */
    public static Intent putExtra(Intent intent, String name, String value) {
        if (Intent.EXTRA_TEXT.equals(name) && value != null) {
            return intent.putExtra(name, sanitizeText(value));
        }
        return intent.putExtra(name, value);
    }

    /**
     * Intercepts {@link Intent#putExtra(String, CharSequence)} and sanitizes URLs when setting
     * {@link Intent#EXTRA_TEXT}, preserving the original {@link CharSequence} if nothing changed.
     *
     * @param intent Target intent instance.
     * @param name Extra key name.
     * @param value CharSequence extra value.
     * @return The same {@link Intent} instance returned by
     *     {@link Intent#putExtra(String, CharSequence)}.
     */
    public static Intent putExtra(Intent intent, String name, CharSequence value) {
        if (Intent.EXTRA_TEXT.equals(name) && value != null) {
            return intent.putExtra(name, sanitizeCharSequence(value));
        }
        return intent.putExtra(name, value);
    }

    /**
     * Intercepts {@link ClipData#newPlainText(CharSequence, CharSequence)} and sanitizes URLs
     * copied to the clipboard.
     *
     * @param label User-visible label for the clip data.
     * @param text Plain-text content being copied.
     * @return The {@link ClipData} created with sanitized URLs.
     */
    public static ClipData newPlainText(CharSequence label, CharSequence text) {
        if (text == null) {
            return ClipData.newPlainText(label, null);
        }
        return ClipData.newPlainText(label, sanitizeCharSequence(text));
    }

    /**
     * Sanitizes URLs inside a {@link CharSequence}, returning the original instance unchanged
     * when no tracking parameters were removed.
     */
    private static CharSequence sanitizeCharSequence(CharSequence input) {
        String original = input.toString();
        String sanitized = sanitizeText(original);
        return sanitized.equals(original) ? input : sanitized;
    }

    /**
     * Finds every HTTP(S) URL inside {@code text} and strips known tracking query parameters.
     * Never throws; falls back to the original text on any unexpected input.
     */
    static String sanitizeText(String text) {
        if (text == null || text.indexOf('?') < 0 || !text.contains("://")) {
            return text;
        }

        try {
            Matcher matcher = URL_PATTERN.matcher(text);
            StringBuffer output = null;
            while (matcher.find()) {
                String rawMatch = matcher.group();
                int trimEnd = trimTrailingPunctuationIndex(rawMatch);
                String rawUrl = rawMatch.substring(0, trimEnd);
                String trailing = rawMatch.substring(trimEnd);
                String cleanedUrl = sanitizeUrl(rawUrl);

                if (!cleanedUrl.equals(rawUrl)) {
                    if (output == null) {
                        output = new StringBuffer(text.length());
                    }
                    matcher.appendReplacement(output, Matcher.quoteReplacement(cleanedUrl + trailing));
                }
            }
            if (output == null) {
                return text;
            }
            matcher.appendTail(output);
            return output.toString();
        } catch (Throwable ignored) {
            return text;
        }
    }

    /**
     * Removes tracking query parameters from a single URL while keeping path, functional query
     * parameters, and fragment intact.
     */
    private static String sanitizeUrl(String url) {
        int queryStart = url.indexOf('?');
        if (queryStart < 0) {
            return url;
        }

        int fragmentStart = url.indexOf('#', queryStart);
        String base = url.substring(0, queryStart);
        String query = fragmentStart >= 0
            ? url.substring(queryStart + 1, fragmentStart)
            : url.substring(queryStart + 1);
        String fragment = fragmentStart >= 0 ? url.substring(fragmentStart) : "";

        if (query.isEmpty()) {
            return base + fragment;
        }

        StringBuilder keptQuery = new StringBuilder(query.length());
        boolean removedAny = false;
        String[] pairs = query.split("&", -1);
        for (String pair : pairs) {
            if (pair.isEmpty() || isTrackingParameter(pair)) {
                removedAny = true;
                continue;
            }
            if (keptQuery.length() > 0) {
                keptQuery.append('&');
            }
            keptQuery.append(pair);
        }

        if (!removedAny) {
            return url;
        }
        if (keptQuery.length() == 0) {
            return base + fragment;
        }
        return base + "?" + keptQuery + fragment;
    }

    /**
     * Checks whether a single {@code key=value} query segment matches a known tracking parameter.
     */
    private static boolean isTrackingParameter(String queryPair) {
        int equalsIndex = queryPair.indexOf('=');
        String rawKey = equalsIndex >= 0 ? queryPair.substring(0, equalsIndex) : queryPair;
        String normalizedKey = rawKey.toLowerCase(Locale.ROOT);

        if (TRACKING_PARAM_NAMES.contains(normalizedKey)) {
            return true;
        }
        for (String prefix : TRACKING_PARAM_PREFIXES) {
            if (normalizedKey.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Computes the end index of a matched URL excluding trailing sentence punctuation.
     */
    private static int trimTrailingPunctuationIndex(String candidate) {
        int end = candidate.length();
        while (end > 0 && TRAILING_PUNCTUATION.indexOf(candidate.charAt(end - 1)) >= 0) {
            end--;
        }
        return end;
    }
}
