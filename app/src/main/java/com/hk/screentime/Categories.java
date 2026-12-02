package com.hk.screentime;

import java.util.HashMap;
import java.util.Map;

/** Default category for each app. The user can change any of them inside the app. */
public class Categories {
    private static final Map<String, String> KNOWN = new HashMap<>();

    private static void put(String category, String... packages) {
        for (String p : packages) KNOWN.put(p, category);
    }

    static {
        put("Social Media", "com.whatsapp", "com.instagram.android", "com.instagram.barcelona",
                "com.facebook.katana", "com.facebook.lite", "com.facebook.orca", "com.snapchat.android",
                "com.twitter.android", "org.telegram.messenger", "com.reddit.frontpage",
                "com.linkedin.android", "in.mohalla.sharechat", "com.pinterest", "com.discord");
        put("Entertainment", "com.google.android.youtube", "com.google.android.apps.youtube.music",
                "com.netflix.mediaclient", "com.amazon.avod.thirdpartyclient", "in.startv.hotstar",
                "com.jio.media.ondemand", "com.jio.media.jiobeats", "com.spotify.music",
                "com.sonyliv", "com.graymatrix.did", "com.mxtech.videoplayer.ad", "in.mohalla.video");
        put("Study", "com.google.android.apps.classroom", "com.duolingo", "org.khanacademy.android",
                "com.byjus.thelearningapp", "com.unacademyapp", "xyz.penpencil.physicswala",
                "org.coursera.android", "com.udemy.android", "in.gov.diksha.app", "org.wikipedia");
        put("Work", "com.whatsapp.w4b", "com.google.android.gm", "com.microsoft.office.outlook",
                "com.google.android.apps.docs", "com.google.android.apps.docs.editors.docs",
                "com.google.android.apps.docs.editors.sheets", "com.google.android.apps.docs.editors.slides",
                "com.microsoft.teams", "us.zoom.videomeetings", "com.Slack",
                "com.google.android.apps.tachyon", "com.google.android.calendar",
                "com.microsoft.office.officehubrow", "notion.id", "com.indiamart.m",
                "com.vaibhavkalpe.android.khatabook", "in.okcredit.merchant");
        put("Shopping", "in.amazon.mShop.android.shopping", "com.flipkart.android", "com.meesho.supply",
                "com.myntra.android", "in.swiggy.android", "com.application.zomato");
        put("Finance", "net.one97.paytm", "com.phonepe.app",
                "com.google.android.apps.nbu.paisa.user", "in.org.npci.upiapp");
        put("Utilities", "com.android.chrome", "com.google.android.apps.maps",
                "com.google.android.googlequicksearchbox", "com.android.settings",
                "com.google.android.apps.photos", "com.google.android.dialer",
                "com.google.android.apps.messaging");
    }

    /** @param systemCategory ApplicationInfo.category declared by the app (-1 if none). */
    public static String of(String pkg, int systemCategory) {
        String known = KNOWN.get(pkg);
        if (known != null) return known;
        switch (systemCategory) {
            case 0: return "Games";
            case 1: case 2: return "Entertainment";   // audio, video
            case 4: return "Social Media";
            case 5: return "Entertainment";           // news
            case 3: case 6: return "Utilities";       // image, maps
            case 7: return "Work";                    // productivity
            default: return "Other";
        }
    }
}
