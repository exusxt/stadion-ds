package io.github.exusxt.recompatest;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.InputStream;
import java.security.MessageDigest;

// Picks ROMs, then opens Stadion DS with the extras of recompa-sdk's protocol 1, as Recompa does.
public class SendRom extends Activity {
    private static final String SDK = "io.github.kalasyan.recompa.sdk.";
    private static final String PORT = "io.github.exusxt.stadionds";
    private static final String[] IDS = { "rom", "restored-content-japan", "restored-content-english" };
    private static final String[] LABELS = { "Spiel-ROM", "Optional: japanische ROM", "Optional: englische ROM" };

    private final Bundle assets = new Bundle();
    private final Button[] picks = new Button[IDS.length];
    private TextView status;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(48, 32, 48, 32);
        status = new TextView(this);
        status.setText("Wähle eine oder mehrere ROMs und öffne dann Stadion DS.");
        column.addView(status);
        for (int i = 0; i < IDS.length; i++) {
            final int request = i;
            picks[i] = new Button(this);
            picks[i].setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), request));
            column.addView(picks[i]);
        }
        Button clear = new Button(this);
        clear.setText("Auswahl leeren");
        clear.setOnClickListener(v -> { assets.clear(); showPicks(); });
        column.addView(clear);
        Button open = new Button(this);
        open.setText("Stadion DS öffnen");
        open.setOnClickListener(v -> open());
        column.addView(open);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(column);
        setContentView(scroll);
        showPicks();
    }

    private void showPicks() {
        for (int i = 0; i < IDS.length; i++) {
            Bundle file = assets.getBundle(IDS[i]);
            picks[i].setText(LABELS[i] + ": " + (file == null ? "auswählen" : file.getString("name")));
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        Uri uri = data == null ? null : data.getData();
        if (result != RESULT_OK || uri == null) return;
        status.setText("Prüfsumme wird berechnet …");
        new Thread(() -> {
            Bundle file = describe(uri);
            runOnUiThread(() -> {
                if (file == null) { status.setText("Datei konnte nicht gelesen werden."); return; }
                assets.putBundle(IDS[request], file);
                status.setText("SHA-1: " + file.getString("sha1"));
                showPicks();
            });
        }).start();
    }

    private Bundle describe(Uri uri) {
        Bundle file = new Bundle();
        String name = "test.z64";
        long size = 0;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] buffer = new byte[1 << 16];
            for (int n; (n = in.read(buffer)) > 0; size += n) digest.update(buffer, 0, n);
            StringBuilder sha1 = new StringBuilder();
            for (byte b : digest.digest()) sha1.append(String.format("%02x", b));
            file.putString("sha1", sha1.toString());
            try (Cursor c = getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
                if (c != null && c.moveToFirst() && !c.isNull(0)) name = c.getString(0);
            }
        } catch (Exception e) {
            return null;
        }
        file.putParcelable("uri", uri);
        file.putString("name", name);
        file.putLong("size", size);
        return file;
    }

    private void open() {
        Intent open = getPackageManager().getLaunchIntentForPackage(PORT);
        if (open == null) { status.setText("Stadion DS ist nicht installiert."); return; }
        open.putExtra(SDK + "extra.PROTOCOL", 1)
                .putExtra(SDK + "extra.PORT_ID", "stadion-ds-test")
                .putExtra(SDK + "extra.RECOMPA_VERSION", "test")
                .putExtra(SDK + "extra.ASSETS", new Bundle(assets))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        ClipData clip = null;
        for (String id : assets.keySet()) {
            Uri uri = assets.getBundle(id).getParcelable("uri");
            if (clip == null) clip = ClipData.newRawUri(id, uri);
            else clip.addItem(new ClipData.Item(uri));
        }
        open.setClipData(clip);
        startActivity(open);
    }
}
