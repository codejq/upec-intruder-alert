package com.piisoft.upecfacerecognition;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.Map;

/** People whose faces are recognized (no alert for them). Templates stay on this phone. */
public class FacesActivity extends AppCompatActivity {

    @Override protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_faces);
        Ui.toolbar(this, R.string.faces);
        Prefs prefs = new Prefs(this);
        MaterialSwitch ignore = findViewById(R.id.ignoreKnown);
        ignore.setChecked(prefs.ignoreKnown());
        ignore.setOnCheckedChangeListener((v, on) -> prefs.setIgnoreKnown(on));
        findViewById(R.id.addMe).setOnClickListener(v -> enroll(getString(R.string.me)));
        findViewById(R.id.addOther).setOnClickListener(v -> askName());
    }

    @Override protected void onResume() { super.onResume(); load(); }

    private void enroll(String name) {
        startActivity(new Intent(this, EnrollActivity.class).putExtra(EnrollActivity.EXTRA_NAME, name));
    }

    private void askName() {
        EditText input = new EditText(this);
        input.setHint(R.string.person_name);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        FrameLayout box = new FrameLayout(this);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, 0, pad, 0); box.addView(input);
        new MaterialAlertDialogBuilder(this).setTitle(R.string.add_trusted).setMessage(R.string.consent)
                .setView(box)
                .setPositiveButton(R.string.continue_, (d, w) -> {
                    String n = input.getText().toString().trim();
                    if (!n.isEmpty()) enroll(n);
                })
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void load() {
        LinearLayout list = findViewById(R.id.people);
        list.removeAllViews();
        Map<String, Integer> people = Db.get(this).people();
        findViewById(R.id.empty).setVisibility(people.isEmpty() ? View.VISIBLE : View.GONE);
        for (Map.Entry<String, Integer> p : people.entrySet()) {
            View row = getLayoutInflater().inflate(R.layout.item_step, list, false);
            TextView mark = row.findViewById(R.id.mark);
            mark.setText(p.getKey().substring(0, 1).toUpperCase());
            mark.setBackgroundResource(R.drawable.mark_ok);
            ((TextView) row.findViewById(R.id.title)).setText(p.getKey());
            ((TextView) row.findViewById(R.id.text)).setText(getResources().getQuantityString(R.plurals.templates, p.getValue(), p.getValue()));
            row.setOnClickListener(v -> new MaterialAlertDialogBuilder(this).setMessage(getString(R.string.delete_person_q, p.getKey()))
                    .setPositiveButton(R.string.delete, (d, w) -> { Db.get(this).deletePerson(p.getKey()); load(); })
                    .setNegativeButton(R.string.cancel, null).show());
            list.addView(row);
        }
    }
}
