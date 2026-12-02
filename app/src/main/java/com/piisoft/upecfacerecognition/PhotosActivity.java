package com.piisoft.upecfacerecognition;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

public class PhotosActivity extends AppCompatActivity {
    private RecyclerView list;

    @Override protected void onCreate(Bundle b) {
        EdgeToEdge.enable(this);
        super.onCreate(b);
        setContentView(R.layout.activity_photos);
        Ui.toolbar(this, R.string.photos);
        MaterialToolbar t = findViewById(R.id.toolbar);
        t.getMenu().add(Menu.NONE, 1, Menu.NONE, R.string.delete_all);
        t.setOnMenuItemClickListener(i -> {
            new MaterialAlertDialogBuilder(this).setMessage(R.string.delete_all_q)
                    .setPositiveButton(R.string.delete, (d, w) -> { Db.get(this).deleteAll(); load(); })
                    .setNegativeButton(R.string.cancel, null).show();
            return true;
        });
        list = findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(this));
        load();
    }

    static Bitmap thumb(String file, int max) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true; BitmapFactory.decodeFile(file, o);
        int s = 1; while (o.outWidth / s > max * 2) s *= 2;
        o = new BitmapFactory.Options(); o.inSampleSize = s;
        return BitmapFactory.decodeFile(file, o);
    }

    private void load() {
        List<Db.Capture> items = Db.get(this).list(null);
        findViewById(R.id.empty).setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        list.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @NonNull @Override public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup p, int t) {
                return new RecyclerView.ViewHolder(LayoutInflater.from(p.getContext()).inflate(R.layout.item_photo, p, false)) { };
            }
            @Override public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int i) {
                Db.Capture x = items.get(i);
                View v = h.itemView;
                ImageView img = v.findViewById(R.id.image);
                if (x.file != null) img.setImageBitmap(thumb(x.file, 400)); else img.setImageResource(R.drawable.ic_stat);
                ((TextView) v.findViewById(R.id.title)).setText(DateUtils.formatDateTime(PhotosActivity.this, x.time,
                        DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_SHOW_WEEKDAY));
                int st = Db.SENT.equals(x.status) ? R.string.st_sent : Db.PENDING.equals(x.status) ? R.string.st_pending
                        : Db.FAILED.equals(x.status) ? R.string.st_failed : R.string.st_local;
                String line = (x.attempts > 0 ? getResources().getQuantityString(R.plurals.wrong, x.attempts, x.attempts) : getString(R.string.test_photo))
                        + " · " + getString(st)
                        + (x.face == null ? "" : "\n" + ("?".equals(x.face) ? getString(R.string.face_unknown) : getString(R.string.face_known, x.face)));
                ((TextView) v.findViewById(R.id.line1)).setText(line);
                TextView loc = v.findViewById(R.id.location);
                loc.setVisibility(x.hasLocation() ? View.VISIBLE : View.GONE);
                loc.setOnClickListener(z -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(x.mapLink()))));
                v.setOnClickListener(z -> {
                    if (x.file == null) return;
                    ImageView big = new ImageView(PhotosActivity.this);
                    big.setAdjustViewBounds(true);
                    big.setImageBitmap(thumb(x.file, 1200));
                    new MaterialAlertDialogBuilder(PhotosActivity.this).setView(big)
                            .setPositiveButton(android.R.string.ok, null)
                            .setNegativeButton(R.string.delete, (d, w) -> { Db.get(PhotosActivity.this).delete(x); load(); }).show();
                });
            }
            @Override public int getItemCount() { return items.size(); }
        });
    }
}
