package com.piisoft.upecfacerecognition;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.concurrent.Executors;

/** Simple email setup: pick a provider, enter address + app password, test, save. */
public class AccountActivity extends AppCompatActivity {

    private static final class Provider {
        final String id, host, security, link; final int port, label, hint, linkLabel;
        Provider(String id, int label, String host, int port, String security, int hint, String link, int linkLabel) {
            this.id = id; this.label = label; this.host = host; this.port = port; this.security = security;
            this.hint = hint; this.link = link; this.linkLabel = linkLabel;
        }
    }

    private static final Provider[] PROVIDERS = {
        new Provider("gmail", R.string.p_gmail, "smtp.gmail.com", 465, Prefs.SEC_SSL, R.string.hint_gmail,
                "https://myaccount.google.com/apppasswords", R.string.link_gmail),
        new Provider("outlook", R.string.p_outlook, "smtp-mail.outlook.com", 587, Prefs.SEC_STARTTLS, R.string.hint_outlook,
                "https://account.microsoft.com/security", R.string.link_outlook),
        new Provider("yahoo", R.string.p_yahoo, "smtp.mail.yahoo.com", 465, Prefs.SEC_SSL, R.string.hint_yahoo,
                "https://login.yahoo.com/account/security", R.string.link_yahoo),
        new Provider("zoho", R.string.p_zoho, "smtp.zoho.com", 465, Prefs.SEC_SSL, R.string.hint_zoho,
                "https://accounts.zoho.com/home#security/security_pwd", R.string.link_zoho),
        new Provider("other", R.string.p_other, "", 587, Prefs.SEC_STARTTLS, R.string.hint_other, null, 0),
    };
    private static final String[] SECURITY = {Prefs.SEC_SSL, Prefs.SEC_STARTTLS, Prefs.SEC_NONE};
    private static final int[] SECURITY_LABEL = {R.string.sec_ssl, R.string.sec_starttls, R.string.sec_none};

    private Prefs prefs;
    private Provider current;
    private TextInputEditText user, pass, to, host, port;
    private ChipGroup security;

    @Override protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_account);
        Ui.toolbar(this, R.string.email_account);
        prefs = new Prefs(this);
        user = findViewById(R.id.user); pass = findViewById(R.id.pass); to = findViewById(R.id.to);
        host = findViewById(R.id.host); port = findViewById(R.id.port); security = findViewById(R.id.security);

        for (int i = 0; i < SECURITY.length; i++) {
            Chip c = (Chip) getLayoutInflater().inflate(R.layout.chip_choice, security, false);
            c.setId(View.generateViewId()); c.setText(SECURITY_LABEL[i]); c.setTag(SECURITY[i]); c.setCheckable(true);
            security.addView(c);
        }
        ChipGroup providers = findViewById(R.id.providers);
        for (Provider p : PROVIDERS) {
            Chip c = (Chip) getLayoutInflater().inflate(R.layout.chip_choice, providers, false);
            c.setId(View.generateViewId()); c.setText(p.label); c.setTag(p); c.setCheckable(true);
            c.setOnClickListener(v -> select(p, true));
            providers.addView(c);
            if (p.id.equals(prefs.provider())) c.setChecked(true);
        }

        Provider saved = find(prefs.provider());
        select(saved, prefs.host().isEmpty());
        if (!prefs.host().isEmpty()) {
            host.setText(prefs.host()); port.setText(String.valueOf(prefs.port())); checkSecurity(prefs.security());
        }
        user.setText(prefs.user()); to.setText(prefs.to());
        if (!prefs.password().isEmpty()) ((TextInputLayout) findViewById(R.id.passBox)).setHelperText(getString(R.string.password_keep));

        View adv = findViewById(R.id.advanced);
        findViewById(R.id.advancedToggle).setOnClickListener(v -> adv.setVisibility(adv.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        findViewById(R.id.save).setOnClickListener(v -> testAndSave());
    }

    private static Provider find(String id) {
        for (Provider p : PROVIDERS) if (p.id.equals(id)) return p;
        return PROVIDERS[0];
    }

    private void select(Provider p, boolean applyServer) {
        current = p;
        ((TextView) findViewById(R.id.hint)).setText(getText(p.hint));
        MaterialButton link = findViewById(R.id.hintLink);
        if (p.link == null) link.setVisibility(View.GONE);
        else {
            link.setVisibility(View.VISIBLE); link.setText(p.linkLabel);
            link.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(p.link))));
        }
        if (applyServer) { host.setText(p.host); port.setText(String.valueOf(p.port)); checkSecurity(p.security); }
        if ("other".equals(p.id)) findViewById(R.id.advanced).setVisibility(View.VISIBLE);
    }

    private void checkSecurity(String s) {
        for (int i = 0; i < security.getChildCount(); i++) {
            Chip c = (Chip) security.getChildAt(i);
            c.setChecked(s.equals(c.getTag()));
        }
    }

    private String selectedSecurity() {
        for (int i = 0; i < security.getChildCount(); i++) {
            Chip c = (Chip) security.getChildAt(i);
            if (c.isChecked()) return (String) c.getTag();
        }
        return Prefs.SEC_SSL;
    }

    private static String txt(TextInputEditText e) { return e.getText() == null ? "" : e.getText().toString().trim(); }

    private boolean require(TextInputEditText e) {
        if (!TextUtils.isEmpty(txt(e))) return true;
        e.setError(getString(R.string.fill_required)); e.requestFocus();
        return false;
    }

    private void testAndSave() {
        if (!require(user)) return;
        String password = txt(pass);
        if (password.isEmpty() && prefs.password().isEmpty()) { require(pass); return; }
        if (txt(to).isEmpty()) to.setText(txt(user));
        if (txt(host).isEmpty()) { findViewById(R.id.advanced).setVisibility(View.VISIBLE); require(host); return; }
        String h = txt(host), u = txt(user), t = txt(to), sec = selectedSecurity();
        int pt;
        try { pt = Integer.parseInt(txt(port)); } catch (NumberFormatException e) { pt = 465; }
        String pw = password.isEmpty() ? prefs.password() : password.replace(" ", "");
        final int portF = pt;

        View progress = findViewById(R.id.progress), save = findViewById(R.id.save);
        progress.setVisibility(View.VISIBLE); save.setEnabled(false);
        Handler main = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            String error = null;
            try { Mailer.send(h, portF, sec, u, pw, t, getString(R.string.test_subject), getString(R.string.test_body)); }
            catch (Exception e) { error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage(); }
            String err = error;
            main.post(() -> {
                progress.setVisibility(View.GONE); save.setEnabled(true);
                Runnable store = () -> {
                    prefs.saveAccount(current.id, h, portF, sec, u, password.isEmpty() ? null : pw, t);
                    SendWorker.enqueue(this);
                };
                if (err == null) {
                    store.run();
                    new MaterialAlertDialogBuilder(this).setMessage(getString(R.string.test_ok, t))
                            .setPositiveButton(android.R.string.ok, (d, w) -> finish()).setCancelable(false).show();
                } else {
                    new MaterialAlertDialogBuilder(this).setMessage(getString(R.string.test_failed, err))
                            .setPositiveButton(android.R.string.ok, null)
                            .setNeutralButton(R.string.save_anyway, (d, w) -> { store.run(); finish(); }).show();
                }
            });
        });
    }
}
