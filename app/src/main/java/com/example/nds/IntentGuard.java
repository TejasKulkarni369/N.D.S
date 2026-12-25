package com.example.nds;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.security.MessageDigest;
import java.security.SecureRandom;

/**
 * MainActivity can be opened by any app. The "start Focus" request must carry a secret that only
 * N.D.S's own widget and notifications know, so another app cannot trigger it.
 */
public class IntentGuard {

    private static String token = null;

    public static synchronized String token(Context c) {
        if (token == null) {
            SharedPreferences p = c.getApplicationContext()
                    .getSharedPreferences("intent_guard", Context.MODE_PRIVATE);
            token = p.getString("tok", null);
            if (token == null) {
                byte[] b = new byte[16];
                new SecureRandom().nextBytes(b);
                StringBuilder sb = new StringBuilder();
                for (byte x : b) sb.append(String.format("%02x", x));
                token = sb.toString();
                p.edit().putString("tok", token).apply();
            }
        }
        return token;
    }

    // true only if the intent carries our secret
    public static boolean valid(Context c, Intent i) {
        if (i == null) return false;
        String t = i.getStringExtra("tok");
        if (t == null) return false;
        return MessageDigest.isEqual(t.getBytes(), token(c).getBytes());   // constant time
    }
}
