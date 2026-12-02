package com.piisoft.upecfacerecognition;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Registers a person's face: a few photos become numeric templates; the photos are not kept. */
public class EnrollActivity extends AppCompatActivity {
    static final String EXTRA_NAME = "name";
    private static final int NEEDED = 5;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<float[]> templates = new ArrayList<>();
    private ImageCapture capture;
    private MaterialButton shoot;
    private TextView status;
    private String name;

    @Override protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_enroll);
        name = getIntent().getStringExtra(EXTRA_NAME);
        Ui.toolbar(this, R.string.enroll_title);
        status = findViewById(R.id.status);
        shoot = findViewById(R.id.shoot);
        shoot.setOnClickListener(v -> take());
        update();
        PreviewView view = findViewById(R.id.preview);
        ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try {
                ProcessCameraProvider p = f.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(view.getSurfaceProvider());
                capture = new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
                p.unbindAll();
                p.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, capture);
            } catch (Exception e) { Toast.makeText(this, R.string.camera_error, Toast.LENGTH_LONG).show(); finish(); }
        }, ContextCompat.getMainExecutor(this));
    }

    private void update() {
        status.setText(getString(R.string.enroll_progress, name, templates.size(), NEEDED));
    }

    private void take() {
        if (capture == null) return;
        shoot.setEnabled(false);
        capture.takePicture(io, new ImageCapture.OnImageCapturedCallback() {
            @Override public void onCaptureSuccess(@NonNull ImageProxy img) {
                Bitmap bmp = img.toBitmap();
                int rot = img.getImageInfo().getRotationDegrees();
                img.close();
                if (rot != 0) { Matrix m = new Matrix(); m.postRotate(rot); bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true); }
                float[] e = null;
                try { e = FaceEngine.get(EnrollActivity.this).embed(bmp); } catch (Exception ignored) { }
                float[] fe = e;
                main.post(() -> {
                    shoot.setEnabled(true);
                    if (fe == null) { Toast.makeText(EnrollActivity.this, R.string.no_face, Toast.LENGTH_SHORT).show(); return; }
                    templates.add(fe);
                    update();
                    if (templates.size() >= NEEDED) {
                        for (float[] t : templates) Db.get(EnrollActivity.this).addFace(name, t);
                        Toast.makeText(EnrollActivity.this, getString(R.string.enroll_done, name), Toast.LENGTH_LONG).show();
                        finish();
                    }
                });
            }
            @Override public void onError(@NonNull ImageCaptureException e) { main.post(() -> shoot.setEnabled(true)); }
        });
    }
}
