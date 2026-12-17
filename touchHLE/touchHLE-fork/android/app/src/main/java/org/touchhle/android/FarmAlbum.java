/* SPDX-License-Identifier: MPL-2.0 */
package org.touchhle.android;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.FileObserver;
import android.os.Handler;
import android.os.HandlerThread;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Toast;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;

/** Publishes the completed farm PNGs that touchHLE atomically renames into its photo directory. */
final class FarmAlbum {
    static final int WRITE_PHOTOS = 0x5a46;
    private static final String ALBUM = "Pictures/ZombieFarm";
    private final Activity activity;
    private final HandlerThread thread = new HandlerThread("FarmAlbum");
    private File directory;
    private FileObserver observer;
    private Handler worker;
    private boolean askedForPermission;

    FarmAlbum(Activity activity) { this.activity = activity; }

    void start() {
        File base = activity.getExternalFilesDir(null);
        if (base == null) return;
        directory = new File(base, "ZombieFarmPhotos");
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            Log.w("FarmAlbum", "Cannot watch " + directory);
            return;
        }
        thread.start();
        worker = new Handler(thread.getLooper());
        observer = new FileObserver(directory.getPath(), FileObserver.MOVED_TO | FileObserver.CLOSE_WRITE) {
            @Override public void onEvent(int event, String name) {
                if (isPhoto(name)) worker.post(() -> export(new File(directory, name)));
            }
        };
        observer.startWatching();
        // Startup retries are silent. Only a new photo may prompt for legacy storage access.
        if (canPublish()) retryPhotos();
    }

    private static boolean isPhoto(String name) {
        return name != null && name.startsWith("ZombieFarm-") && name.endsWith(".png")
                && name.equals(new File(name).getName());
    }

    private void retryPhotos() {
        worker.post(() -> {
            File[] photos = directory.listFiles((dir, name) -> isPhoto(name));
            if (photos != null) for (File photo : photos) export(photo);
        });
    }

    private boolean canPublish() {
        return Build.VERSION.SDK_INT < 23 || Build.VERSION.SDK_INT >= 29
                || activity.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void export(File photo) {
        if (!photo.isFile()) return;
        if (!canPublish()) {
            activity.runOnUiThread(() -> {
                if (askedForPermission || activity.isFinishing() || activity.isDestroyed()) return;
                askedForPermission = true;
                activity.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, WRITE_PHOTOS);
            });
            return;
        }
        try {
            publish(activity, photo);
            say("照片已存入相册 · " + ALBUM);
        } catch (IOException | RuntimeException e) {
            Log.w("FarmAlbum", "Could not export " + photo.getName(), e);
            say("写入相册失败，原图保存在游戏文件的 ZombieFarmPhotos。下次启动游戏时会重试。");
        }
    }

    void onPermissionResult(int[] results) {
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) retryPhotos();
        else say("原图已保存在游戏文件的 ZombieFarmPhotos。授权存储权限后可写入相册。");
    }

    private void say(String message) {
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed())
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
        });
    }

    void stop() {
        if (observer != null) observer.stopWatching();
        thread.quitSafely();
    }

    static Uri publish(Context context, File photo) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        SharedPreferences receipts = context.getSharedPreferences("farm_photo_exports", Context.MODE_PRIVATE);
        String name = photo.getName();
        String previous = receipts.getString(name, null);
        Uri item = previous == null ? null : Uri.parse(previous);
        boolean alreadyPublished = false;
        if (item != null) {
            String column = Build.VERSION.SDK_INT >= 29 ? MediaStore.MediaColumns.IS_PENDING : MediaStore.MediaColumns._ID;
            try (Cursor row = resolver.query(item, new String[]{column}, null, null, null)) {
                if (row == null) throw new IOException("Could not look up saved photo");
                if (!row.moveToFirst()) item = null;
                else alreadyPublished = Build.VERSION.SDK_INT >= 29 && row.getInt(0) == 0;
            }
        }
        try (DataInputStream in = new DataInputStream(new FileInputStream(photo))) {
            // Check before reserving a public image. Re-open below to copy the unchanged PNG bytes.
            if (in.readLong() != 0x89504e470d0a1a0aL) throw new IOException("Invalid PNG signature");
        }
        if (item == null) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
            if (Build.VERSION.SDK_INT >= 29) {
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, ALBUM);
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            } else {
                File pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
                File album = new File(pictures, "ZombieFarm");
                if (!album.isDirectory() && !album.mkdirs() && !album.isDirectory()) throw new IOException("Album unavailable");
                File target = new File(album, name);
                if (target.exists()) target = new File(album, "ZombieFarm-" + java.util.UUID.randomUUID() + ".png");
                values.put(MediaStore.MediaColumns.DATA, target.getAbsolutePath());
            }
            item = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (item == null) throw new IOException("Could not create a gallery image");
            // FarmActivity exits its process when the game closes. Resume with the same row after an interruption.
            if (!receipts.edit().putString(name, item.toString()).commit()) {
                resolver.delete(item, null, null);
                throw new IOException("Could not record gallery destination");
            }
        }
        if (!alreadyPublished) {
            try {
                try (FileInputStream in = new FileInputStream(photo); OutputStream out = resolver.openOutputStream(item, "rwt")) {
                    if (out == null) throw new IOException("Could not open gallery image");
                    byte[] buffer = new byte[65536];
                    int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                }
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues ready = new ContentValues();
                    ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    if (resolver.update(item, ready, null, null) != 1) throw new IOException("Could not publish gallery image");
                }
            } catch (IOException | RuntimeException e) {
                if (resolver.delete(item, null, null) > 0) receipts.edit().remove(name).apply();
                throw e;
            }
        }
        if (!photo.delete()) throw new IOException("Could not clear published photo");
        receipts.edit().remove(name).apply();
        return item;
    }
}
