package com.liskovsoft.sharedutils.okhttp;

import java.util.Locale;

/** Applied only to requests from the SmartTube HTTP client. No VPN or DNS changes. */
public final class TvAdFilter {
    private static volatile boolean enabled = true;
    private static final String[] AD_HOSTS = {
        "doubleclick.net", "googleadservices.com", "googlesyndication.com",
        "googletagservices.com", "adservice.google.com", "ads.youtube.com"
    };

    private TvAdFilter() {}
    public static boolean isEnabled() { return enabled; }
    public static void setEnabled(boolean value) { enabled = value; }

    public static boolean blocks(String host, String path) {
        if (!enabled || host == null || path == null) return false;
        String name = host.toLowerCase(Locale.ROOT);
        if (name.endsWith(".")) name = name.substring(0, name.length() - 1);
        for (String domain : AD_HOSTS) {
            if (name.equals(domain) || name.endsWith("." + domain)) return true;
        }
        if (!(name.equals("youtube.com") || name.endsWith(".youtube.com") ||
              name.equals("youtubei.googleapis.com"))) return false;
        return path.equals("/pagead") || path.startsWith("/pagead/") ||
               path.equals("/api/stats/ads") || path.startsWith("/api/stats/ads/") ||
               path.equals("/get_midroll_info") || path.startsWith("/youtubei/v1/player/ad_break/") ||
               path.equals("/youtubei/v1/player/ad_break");
    }
}
