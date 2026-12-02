package com.piisoft.upecfacerecognition;

import android.Manifest;
import android.app.admin.DevicePolicyManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

public class MainActivity extends AppCompatActivity {
    private Prefs prefs;
    private MaterialSwitch enabled;
    private boolean binding;

    private final ActivityResultLauncher<String[]> askPerms = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), r -> refresh());

    @Override protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        prefs = new Prefs(this);
        Ui.insets(this, findViewById(R.id.header));
        CaptureActivity.channel(this);
        enabled = findViewById(R.id.enabled);
        enabled.setOnCheckedChangeListener((v, on) -> { if (!binding) { prefs.setEnabled(on); refresh(); } });

        ChipGroup th = findViewById(R.id.threshold);
        for (int n = 1; n <= 3; n++) {
            Chip c = (Chip) getLayoutInflater().inflate(R.layout.chip_choice, th, false);
            c.setId(View.generateViewId());
            c.setText(getResources().getQuantityString(R.plurals.attempts, n, n));
            int val = n;
            c.setChecked(prefs.threshold() == n);
            c.setOnClickListener(v -> prefs.setThreshold(val));
            th.addView(c);
        }
        MaterialSwitch email = findViewById(R.id.sendEmail);
        email.setChecked(prefs.sendEmail());
        email.setOnCheckedChangeListener((v, on) -> prefs.setSendEmail(on));
        ((MaterialButton) findViewById(R.id.test)).setOnClickListener(v -> {
            if (!granted(Manifest.permission.CAMERA)) { askPerms.launch(perms()); return; }
            startActivity(new Intent(this, CaptureActivity.class).putExtra(CaptureActivity.EXTRA_TEST, true));
        });
        findViewById(R.id.cardFaces).setOnClickListener(v -> {
            if (!granted(Manifest.permission.CAMERA)) { askPerms.launch(perms()); return; }
            startActivity(new Intent(this, FacesActivity.class));
        });
        findViewById(R.id.cardPhotos).setOnClickListener(v -> startActivity(new Intent(this, PhotosActivity.class)));
        findViewById(R.id.menu).setOnClickListener(v -> {
            PopupMenu m = new PopupMenu(this, v);
            m.getMenu().add(0, 1, 0, R.string.how_it_works);
            m.getMenu().add(0, 2, 0, R.string.privacy_policy);
            m.getMenu().add(0, 3, 0, R.string.turn_off_admin);
            m.setOnMenuItemClickListener(i -> {
                if (i.getItemId() == 1) disclosure(null);
                else if (i.getItemId() == 2) startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Ui.PRIVACY_URL)));
                else { getSystemService(DevicePolicyManager.class).removeActiveAdmin(AdminReceiver.component(this)); prefs.setEnabled(false); refresh(); }
                return true;
            });
            m.show();
        });
        if (!prefs.disclosureAccepted()) disclosure(() -> prefs.setDisclosureAccepted());
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void disclosure(Runnable onOk) {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.how_it_works).setMessage(R.string.disclosure)
                .setCancelable(onOk == null)
                .setPositiveButton(R.string.understand, (d, w) -> { if (onOk != null) onOk.run(); }).show();
    }

    private boolean granted(String p) { return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED; }

    private String[] perms() {
        return Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS}
                : new String[]{Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
    }

    private void refresh() {
        boolean admin = AdminReceiver.active(this), overlay = Settings.canDrawOverlays(this),
                camera = granted(Manifest.permission.CAMERA),
                location = granted(Manifest.permission.ACCESS_FINE_LOCATION) || granted(Manifest.permission.ACCESS_COARSE_LOCATION),
                mail = prefs.configured();
        boolean ready = admin && overlay && camera;
        if (!ready && prefs.enabled()) prefs.setEnabled(false);
        binding = true; enabled.setChecked(prefs.enabled()); enabled.setEnabled(ready); binding = false;
        ((TextView) findViewById(R.id.statusTitle)).setText(prefs.enabled() ? R.string.status_on : R.string.status_off);
        ((TextView) findViewById(R.id.statusText)).setText(prefs.enabled() ? getString(R.string.status_on_text, prefs.threshold())
                : ready ? getString(R.string.status_ready) : getString(R.string.status_setup));

        LinearLayout steps = findViewById(R.id.steps);
        steps.removeAllViews();
        step(steps, R.string.step_admin, R.string.step_admin_text, admin, () -> {
            Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(this))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_explanation));
            startActivity(i);
        });
        step(steps, R.string.step_overlay, R.string.step_overlay_text, overlay, () ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        step(steps, R.string.step_camera, R.string.step_camera_text, camera && location, () -> askPerms.launch(perms()));
        step(steps, R.string.step_email, mail ? 0 : R.string.step_email_text, mail, () -> startActivity(new Intent(this, AccountActivity.class)));
        if (mail) ((TextView) steps.getChildAt(steps.getChildCount() - 1).findViewById(R.id.text)).setText(getString(R.string.email_to, prefs.to()));

        java.util.Map<String, Integer> people = Db.get(this).people();
        ((TextView) findViewById(R.id.facesText)).setText(people.isEmpty() ? getString(R.string.faces_none)
                : getString(R.string.faces_summary, android.text.TextUtils.join(", ", people.keySet())));
        int n = Db.get(this).list(null).size();
        ((TextView) findViewById(R.id.photosText)).setText(getResources().getQuantityString(R.plurals.photos, n, n));
    }

    private void step(ViewGroup parent, int title, int text, boolean done, Runnable action) {
        View v = getLayoutInflater().inflate(R.layout.item_step, parent, false);
        ((TextView) v.findViewById(R.id.title)).setText(title);
        if (text != 0) ((TextView) v.findViewById(R.id.text)).setText(text);
        TextView mark = v.findViewById(R.id.mark);
        mark.setText(done ? "✓" : "!");
        mark.setBackgroundResource(done ? R.drawable.mark_ok : R.drawable.mark_todo);
        v.setOnClickListener(x -> action.run());
        parent.addView(v);
    }
}
