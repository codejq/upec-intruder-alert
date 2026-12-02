package com.piisoft.upecfacerecognition;

import android.app.Activity;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.MaterialToolbar;

final class Ui {
    static final String PRIVACY_URL = "https://codejq.github.io/upec-intruder-alert/privacy.html";

    private Ui() { }

    /** Edge-to-edge: the header/toolbar extends under the status bar, content stays above the nav bar. */
    static void insets(Activity a, View top) {
        View root = a.findViewById(R.id.root);
        int topPad = top.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, w) -> {
            Insets s = w.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            top.setPadding(top.getPaddingLeft(), topPad + s.top, top.getPaddingRight(), top.getPaddingBottom());
            v.setPadding(s.left, 0, s.right, s.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
    }

    static void toolbar(AppCompatActivity a, int title) {
        MaterialToolbar t = a.findViewById(R.id.toolbar);
        t.setTitle(title);
        t.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        t.setNavigationOnClickListener(v -> a.finish());
        insets(a, t);
    }
}
