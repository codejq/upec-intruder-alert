package com.piisoft.upecfacerecognition;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.Rect;

import androidx.exifinterface.media.ExifInterface;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.List;

/**
 * On-device face recognition: ML Kit finds the face, MobileFaceNet (Apache-2.0,
 * sirius-ai/MobileFaceNet_TF) turns it into a numeric template. Nothing leaves the phone.
 * Call from a background thread.
 */
public final class FaceEngine {
    public static final float MATCH = 0.55f;   // cosine similarity needed to accept a face
    private static final int SIZE = 112;
    private static FaceEngine instance;

    private final Interpreter net;
    private final FaceDetector detector;
    private final int dim;

    public static synchronized FaceEngine get(Context c) throws Exception {
        if (instance == null) instance = new FaceEngine(c.getApplicationContext());
        return instance;
    }

    private FaceEngine(Context c) throws Exception {
        AssetFileDescriptor fd = c.getAssets().openFd("mobilefacenet.tflite");
        try (FileInputStream in = new FileInputStream(fd.getFileDescriptor())) {
            MappedByteBuffer model = in.getChannel().map(FileChannel.MapMode.READ_ONLY, fd.getStartOffset(), fd.getDeclaredLength());
            net = new Interpreter(model, new Interpreter.Options().setNumThreads(2));
        }
        dim = net.getOutputTensor(0).shape()[1];
        detector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setMinFaceSize(0.12f).build());
    }

    /** Loads a JPEG with the right orientation, scaled to about maxSide pixels. */
    public static Bitmap load(String file, int maxSide) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true; BitmapFactory.decodeFile(file, o);
        int s = 1; while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2;
        o = new BitmapFactory.Options(); o.inSampleSize = s;
        Bitmap b = BitmapFactory.decodeFile(file, o);
        int rot = new ExifInterface(file).getRotationDegrees();
        if (rot == 0 || b == null) return b;
        Matrix m = new Matrix(); m.postRotate(rot);
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }

    /** Template of the largest face in the picture, or null if there is no face. */
    public float[] embed(Bitmap picture) throws Exception {
        List<Face> faces = Tasks.await(detector.process(InputImage.fromBitmap(picture, 0)));
        Face best = null;
        for (Face f : faces) if (best == null || area(f.getBoundingBox()) > area(best.getBoundingBox())) best = f;
        if (best == null) return null;
        Rect r = best.getBoundingBox();
        int pad = (int) (Math.max(r.width(), r.height()) * 0.12f);
        int cx = r.centerX(), cy = r.centerY(), half = Math.max(r.width(), r.height()) / 2 + pad;
        int left = Math.max(0, cx - half), top = Math.max(0, cy - half);
        int right = Math.min(picture.getWidth(), cx + half), bottom = Math.min(picture.getHeight(), cy + half);
        if (right - left < 24 || bottom - top < 24) return null;
        Bitmap crop = Bitmap.createScaledBitmap(Bitmap.createBitmap(picture, left, top, right - left, bottom - top), SIZE, SIZE, true);

        ByteBuffer in = ByteBuffer.allocateDirect(SIZE * SIZE * 3 * 4).order(ByteOrder.nativeOrder());
        int[] px = new int[SIZE * SIZE];
        crop.getPixels(px, 0, SIZE, 0, 0, SIZE, SIZE);
        for (int p : px) {
            in.putFloat((((p >> 16) & 0xFF) - 127.5f) / 128f);
            in.putFloat((((p >> 8) & 0xFF) - 127.5f) / 128f);
            in.putFloat(((p & 0xFF) - 127.5f) / 128f);
        }
        float[][] out = new float[1][dim];
        synchronized (net) { net.run(in, out); }
        return normalize(out[0]);
    }

    private static int area(Rect r) { return r.width() * r.height(); }

    private static float[] normalize(float[] v) {
        double n = 0; for (float x : v) n += x * x;
        float k = (float) (1 / Math.sqrt(Math.max(n, 1e-12)));
        for (int i = 0; i < v.length; i++) v[i] *= k;
        return v;
    }

    public static float similarity(float[] a, float[] b) {
        float s = 0; for (int i = 0; i < Math.min(a.length, b.length); i++) s += a[i] * b[i];
        return s;
    }

    /** Best enrolled match: {name, similarity} or null when no one is enrolled. */
    public static Object[] match(Context c, float[] e) {
        String bestName = null; float best = -1;
        for (Db.FaceTemplate t : Db.get(c).faces()) {
            float s = similarity(e, t.embedding);
            if (s > best) { best = s; bestName = t.person; }
        }
        return bestName == null ? null : new Object[]{bestName, best};
    }
}
