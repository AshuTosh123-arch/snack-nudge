package com.snacknudge.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

final class Photos {
    private Photos() {}

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "photos");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    static File newFile(Context c) {
        return new File(dir(c), "meal_" + System.currentTimeMillis() + ".jpg");
    }

    static void copy(Context c, Uri from, File to) throws IOException {
        try (InputStream in = c.getContentResolver().openInputStream(from);
             OutputStream out = new FileOutputStream(to)) {
            if (in == null) throw new IOException("Couldn't open the picture");
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
    }

    /** Rotates upright and shrinks to at most 1568px, so it's light to store and send. */
    static void normalize(File f) throws IOException {
        int rotation = 0;
        try {
            int o = new ExifInterface(f.getAbsolutePath()).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            if (o == ExifInterface.ORIENTATION_ROTATE_90) rotation = 90;
            else if (o == ExifInterface.ORIENTATION_ROTATE_180) rotation = 180;
            else if (o == ExifInterface.ORIENTATION_ROTATE_270) rotation = 270;
        } catch (IOException ignored) {}

        Bitmap b = decode(f, 1568);
        if (b == null) throw new IOException("That file isn't a picture");
        float scale = Math.min(1f, 1568f / Math.max(b.getWidth(), b.getHeight()));
        Matrix m = new Matrix();
        m.postScale(scale, scale);
        m.postRotate(rotation);
        Bitmap out = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        try (FileOutputStream os = new FileOutputStream(f)) {
            out.compress(Bitmap.CompressFormat.JPEG, 85, os);
        }
    }

    /** Decodes with sampling so the longer side is roughly >= reqPx. */
    static Bitmap decode(File f, int reqPx) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int longest = Math.max(o.outWidth, o.outHeight);
        if (longest <= 0) return null;
        int sample = 1;
        while (longest / (sample * 2) >= reqPx) sample *= 2;
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
    }
}
