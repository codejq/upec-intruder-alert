package com.piisoft.upecfacerecognition;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.io.File;
import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.TimeUnit;

/** Emails captured photos to the owner when online; retries with back-off. */
public class SendWorker extends Worker {
    private static final int MAX_TRIES = 10;

    public SendWorker(@NonNull Context c, @NonNull WorkerParameters p) { super(c, p); }

    public static void enqueue(Context c) {
        OneTimeWorkRequest req = new OneTimeWorkRequest.Builder(SendWorker.class)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build();
        WorkManager.getInstance(c).enqueueUniqueWork("send", ExistingWorkPolicy.APPEND_OR_REPLACE, req);
    }

    @NonNull @Override public Result doWork() {
        Context c = getApplicationContext();
        Prefs prefs = new Prefs(c);
        if (!prefs.configured()) return Result.success();
        boolean retry = false;
        for (Db.Capture x : Db.get(c).list(Db.PENDING)) {
            try {
                String when = DateFormat.getDateTimeInstance().format(new Date(x.time));
                StringBuilder body = new StringBuilder(c.getString(R.string.mail_body, when, x.attempts));
                body.append("\n\n").append(c.getString("?".equals(x.face) ? R.string.mail_face_unknown
                        : x.face == null ? R.string.mail_face_none : R.string.mail_face_known, x.face == null ? "" : x.face));
                if (x.hasLocation()) body.append("\n\n").append(c.getString(R.string.mail_location, x.mapLink(), (int) x.acc));
                body.append("\n\n— ").append(c.getString(R.string.app_name));
                File f = x.file == null ? null : new File(x.file);
                Mailer.send(prefs, prefs.to(), c.getString(R.string.mail_subject, when), body.toString(), f != null && f.exists() ? f : null);
                Db.get(c).setStatus(x.id, Db.SENT, null);
            } catch (Exception e) {
                boolean last = x.tries + 1 >= MAX_TRIES;
                Db.get(c).setStatus(x.id, last ? Db.FAILED : Db.PENDING, e.getMessage());
                if (!last) retry = true;
            }
        }
        return retry ? Result.retry() : Result.success();
    }
}
