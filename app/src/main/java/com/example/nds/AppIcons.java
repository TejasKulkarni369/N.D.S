package com.example.nds;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Collection;
import java.util.List;

/**
 * Two-tier app icon cache:
 * - L1: Byte-capped in-memory LruCache (4 MB max) of compact rasterized Bitmaps
 * - L2: Disk WebP/PNG files in noBackupFilesDir (~0.5ms read, skips adaptive-icon XML decode)
 */
public class AppIcons {

    private static final int MAX_CACHE_BYTES = 4 * 1024 * 1024;
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : value.getAllocationByteCount();
        }
    };
    private static volatile File cacheDir = null;

    public static void clearMemory() {
        CACHE.evictAll();
    }

    public static int count() {
        return CACHE.size();
    }

    private static File dir(Context c) {
        File d = cacheDir;
        if (d == null) {
            d = new File(c.getApplicationContext().getNoBackupFilesDir(), "icon_cache");
            if (!d.exists()) d.mkdirs();
            cacheDir = d;
        }
        return d;
    }

    private static File fileFor(Context c, String pkg) {
        // Safe filename from package name
        String safe = pkg.replaceAll("[^a-zA-Z0-9._-]", "_");
        return new File(dir(c), safe + ".img");
    }

    public static Drawable get(Context c, String pkg) {
        if (pkg == null) return null;
        Bitmap bmp = getBitmap(c, pkg);
        return bmp == null ? null : new BitmapDrawable(c.getResources(), bmp);
    }

    private static Bitmap getBitmap(Context c, String pkg) {
        Bitmap cached = CACHE.get(pkg);
        if (cached != null && !cached.isRecycled()) return cached;

        // L2 disk check (fast binary bitmap decode)
        File f = fileFor(c, pkg);
        if (f.exists()) {
            Bitmap disk = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (disk != null) {
                CACHE.put(pkg, disk);
                return disk;
            }
        }

        // L3 fallback: decode from PackageManager once, rasterize compactly (<=112px), persist to L2 disk
        try {
            Drawable d = c.getPackageManager().getApplicationIcon(pkg);
            int size = Math.min(112, Math.max(48, Math.round(44 * c.getResources().getDisplayMetrics().density)));
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            d.setBounds(0, 0, size, size);
            d.draw(canvas);
            CACHE.put(pkg, bmp);
            writeDisk(f, bmp);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private static void writeDisk(File f, Bitmap bmp) {
        try (FileOutputStream out = new FileOutputStream(f)) {
            Bitmap.CompressFormat fmt = Build.VERSION.SDK_INT >= 30
                    ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.PNG;
            bmp.compress(fmt, 85, out);
        } catch (Exception ignored) {
        }
    }

    /** Instant UI-thread icon bind: hits L1 RAM immediately or loads L2 disk/PM off the main thread. */
    public static void bind(ImageView iv, String pkg) {
        if (iv == null || pkg == null) return;
        iv.setTag(R.id.iconPkgTag, pkg);
        Bitmap cached = CACHE.get(pkg);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageDrawable(new BitmapDrawable(iv.getResources(), cached));
            return;
        }
        iv.setImageDrawable(null);
        final Context app = iv.getContext().getApplicationContext();
        Io.run(() -> {
            Bitmap bmp = getBitmap(app, pkg);
            if (bmp == null) return;
            iv.post(() -> {
                if (pkg.equals(iv.getTag(R.id.iconPkgTag))) {
                    iv.setImageDrawable(new BitmapDrawable(iv.getResources(), bmp));
                }
            });
        });
    }

    /** Pre-warms only the specified packages (e.g. visible Home apps) instead of all installed apps. */
    public static void preloadPackages(Context c, Collection<String> pkgs) {
        if (pkgs == null || pkgs.isEmpty()) return;
        for (String pkg : pkgs) {
            if (pkg != null && CACHE.get(pkg) == null) getBitmap(c, pkg);
        }
    }

    /** Pre-warms L1 & L2 icon caches on a background thread for all listed apps. */
    public static void preloadAll(Context c, List<AppList.Item> items) {
        if (items == null) return;
        for (int i = 0; i < items.size(); i++) {
            String pkg = items.get(i).pkg;
            if (CACHE.get(pkg) == null) getBitmap(c, pkg);
        }
    }
}
