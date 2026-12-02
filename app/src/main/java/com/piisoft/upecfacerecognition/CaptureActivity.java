package com.piisoft.upecfacerecognition;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.util.concurrent.Executors;

/**
 * Opens briefly over the lock screen after wrong unlock attempts (or from "Test"),
 * takes one front-camera photo, reads the current location, saves it, shows a
 * notification and queues the email to the owner.
 */
public class CaptureActivity extends AppCompatActivity {
    static final String EXTRA_ATTEMPTS = "attempts", EXTRA_TEST = "test";
    static final String CHANNEL = "intruder";

    private final Handler main = new Handler(Looper.getMainLooper());
    private File photo;
    private Location location;
    private boolean photoDone, locationDone, finished;
    private int attempts;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setContentView(R.layout.activity_capture);
        attempts = getIntent().getIntExtra(EXTRA_ATTEMPTS, 0);
        Log.i("Intruder", "capture screen opened, attempts=" + attempts);
        main.postDelayed(this::complete, 12000); // hard limit
        startLocation();
        startCamera();
    }

    private boolean granted(String p) { return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED; }

    private void startCamera() {
        if (!granted(Manifest.permission.CAMERA)) { photoDone = true; maybeComplete(); return; }
        ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try {
                ProcessCameraProvider provider = f.get();
                ImageCapture capture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
                CameraSelector sel = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                        ? CameraSelector.DEFAULT_FRONT_CAMERA : CameraSelector.DEFAULT_BACK_CAMERA;
                provider.unbindAll();
                provider.bindToLifecycle(this, sel, capture);
                File dir = new File(getFilesDir(), "photos");
                dir.mkdirs();
                File out = new File(dir, "intruder_" + System.currentTimeMillis() + ".jpg");
                // Small delay so auto-exposure settles.
                main.postDelayed(() -> capture.takePicture(new ImageCapture.OutputFileOptions.Builder(out).build(),
                        Executors.newSingleThreadExecutor(), new ImageCapture.OnImageSavedCallback() {
                            @Override public void onImageSaved(@NonNull ImageCapture.OutputFileResults r) {
                                main.post(() -> { photo = out; photoDone = true; provider.unbindAll(); maybeComplete(); });
                            }
                            @Override public void onError(@NonNull ImageCaptureException e) {
                                main.post(() -> { photoDone = true; provider.unbindAll(); maybeComplete(); });
                            }
                        }), 900);
            } catch (Exception e) { photoDone = true; maybeComplete(); }
        }, ContextCompat.getMainExecutor(this));
    }

    @SuppressLint("MissingPermission")
    private void startLocation() {
        boolean fine = granted(Manifest.permission.ACCESS_FINE_LOCATION), coarse = granted(Manifest.permission.ACCESS_COARSE_LOCATION);
        LocationManager lm = getSystemService(LocationManager.class);
        if ((!fine && !coarse) || lm == null) { locationDone = true; return; }
        String provider = fine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER
                : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : null;
        for (String p : lm.getProviders(true)) {
            Location l = lm.getLastKnownLocation(p);
            if (l != null && (location == null || l.getTime() > location.getTime())) location = l;
        }
        if (provider == null || Build.VERSION.SDK_INT < 30) { locationDone = true; return; }
        lm.getCurrentLocation(provider, new CancellationSignal(), getMainExecutor(), l -> {
            if (l != null) location = l;
            locationDone = true; maybeComplete();
        });
        main.postDelayed(() -> { locationDone = true; maybeComplete(); }, 9000);
    }

    private void maybeComplete() { if (photoDone && locationDone) complete(); }

    private void complete() {
        if (finished) return;
        finished = true;
        Context c = getApplicationContext();
        File p = photo; Location loc = location;
        boolean test = getIntent().getBooleanExtra(EXTRA_TEST, false);
        int tries = attempts;
        finish();
        overridePendingTransition(0, 0);
        if (p == null && loc == null) return;
        // Face recognition runs on the phone, after the capture screen has closed.
        Executors.newSingleThreadExecutor().execute(() -> record(c, p, loc, tries, test));
    }

    /** Saves the capture; known (enrolled) faces don't raise an alert. */
    static void record(Context c, File p, Location loc, int attempts, boolean test) {
        Prefs prefs = new Prefs(c);
        String face = null;          // person's name, "?" = unknown face, null = no face / not checked
        boolean known = false;
        if (p != null && !Db.get(c).faces().isEmpty()) {
            try {
                float[] e = FaceEngine.get(c).embed(FaceEngine.load(p.getAbsolutePath(), 960));
                if (e != null) {
                    Object[] m = FaceEngine.match(c, e);
                    known = m != null && (Float) m[1] >= FaceEngine.MATCH;
                    face = known ? (String) m[0] : "?";
                }
            } catch (Exception ignored) { }
        }
        boolean alert = !(known && prefs.ignoreKnown()) || test;
        Log.i("Intruder", "recorded photo=" + (p != null) + " location=" + (loc != null) + " face=" + face + " alert=" + alert);
        boolean mail = alert && prefs.sendEmail() && prefs.configured();
        Db.get(c).add(System.currentTimeMillis(), p == null ? null : p.getAbsolutePath(),
                loc == null ? 0 : loc.getLatitude(), loc == null ? 0 : loc.getLongitude(),
                loc == null ? 0 : loc.getAccuracy(), attempts, mail ? Db.PENDING : Db.LOCAL, face);
        if (mail) SendWorker.enqueue(c);
        notify(c, attempts, test, known ? face : null, alert);
    }

    static void channel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, c.getString(R.string.channel), NotificationManager.IMPORTANCE_HIGH);
            c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
    }

    @SuppressLint("MissingPermission")
    private static void notify(Context c, int attempts, boolean test, String knownName, boolean alert) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        channel(c);
        PendingIntent pi = PendingIntent.getActivity(c, 2, new Intent(c, PhotosActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        NotificationCompat.Builder n = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(c.getString(test ? R.string.notif_test : alert ? R.string.notif_title : R.string.notif_known_title))
                .setContentText(test ? (knownName != null ? c.getString(R.string.notif_test_known, knownName) : c.getString(R.string.notif_test_text))
                        : alert ? c.getString(R.string.notif_text, attempts) : c.getString(R.string.notif_known_text, knownName))
                .setPriority(alert ? NotificationCompat.PRIORITY_HIGH : NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(pi).setAutoCancel(true);
        NotificationManagerCompat.from(c).notify((int) (System.currentTimeMillis() % 100000), n.build());
    }
}
