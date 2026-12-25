package com.example.nds;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;

public class SystemApps {

    // system screens that must keep working during Focus (calls, status bar, permission pop-ups)
    public static final String[] ALWAYS_ALLOWED = {
            "android",
            "com.android.systemui",
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.incallui",
            "com.google.android.dialer",
            "com.samsung.android.incallui",
            "com.samsung.android.dialer",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.android.keyguard",
            "com.samsung.android.biometrics.app.setting",
            "com.samsung.android.applock",
            "com.vivo.fingerprintui"
    };

    // OEM security/app-lock hosts allowed ONLY during an active emergency app launch/unlock
    private static final String[] SECURITY_HOSTS = {
            "com.oplus.safecenter",
            "com.oplus.securitypermission",
            "com.oplus.biometrics",
            "com.coloros.safecenter",
            "com.coloros.securitypermission",
            "com.vivo.appfilter",
            "com.vivo.permissionmanager",
            "com.vivo.abe",
            "com.iqoo.secure",
            "com.miui.securitycenter",
            "com.miui.guardprovider",
            "com.xiaomi.biometric",
            "com.huawei.systemmanager",
            "com.hihonor.systemmanager",
            "com.samsung.android.lool",
            "com.google.android.gms",
            "com.android.settings"
    };

    private static final String[] AUTH_KEYWORDS = {
            "biometric", "fingerprint", "facelock", "faceunlock", "face_unlock",
            "applock", "app_lock", "keyguard", "confirmdevicecredential", "confirm_lock",
            "verifycredential", "passcode", "password", "pattern", "pincheck",
            "securityverify", "authprompt", "authenticat", "lockscreen", "privacylock",
            "applockactivity", "safecenter"
    };

    /** True when the foreground package or activity class is a fingerprint / face / app-lock prompt. */
    public static boolean isBiometricOrAppLock(String pkg, String cls, boolean inEmergencyLaunch) {
        if (pkg != null) {
            String p = pkg.toLowerCase(java.util.Locale.ROOT);
            if (p.contains("biometric") || p.contains("fingerprint") || p.contains("applock")
                    || p.contains("app_lock") || p.contains("keyguard") || p.contains("facelock")
                    || p.contains("appfilter") || p.contains("privacylock")) {
                return true;
            }
        }
        if (cls != null) {
            String c = cls.toLowerCase(java.util.Locale.ROOT);
            for (String kw : AUTH_KEYWORDS) {
                if (c.contains(kw)) return true;
            }
        }
        if (inEmergencyLaunch && pkg != null) {
            for (String host : SECURITY_HOSTS) {
                if (host.equals(pkg)) return true;
            }
        }
        return false;
    }

    public static String dialer(Context c) {
        try {
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            if (tm != null) {
                String p = tm.getDefaultDialerPackage();
                if (p != null) return p;
            }
        } catch (Exception ignored) {
        }
        return resolve(c, new Intent(Intent.ACTION_DIAL));
    }

    public static String contacts(Context c) {
        String p = resolve(c, Intent.makeMainSelectorActivity(
                Intent.ACTION_MAIN, Intent.CATEGORY_APP_CONTACTS));
        if (p != null) return p;
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setData(ContactsContract.Contacts.CONTENT_URI);
        return resolve(c, i);
    }

    public static String home(Context c) {
        return resolve(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
    }

    @SuppressWarnings("deprecation")
    private static String resolve(Context c, Intent i) {
        ResolveInfo ri = c.getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        if (ri == null || ri.activityInfo == null) return null;
        String p = ri.activityInfo.packageName;
        return "android".equals(p) ? null : p;
    }
}