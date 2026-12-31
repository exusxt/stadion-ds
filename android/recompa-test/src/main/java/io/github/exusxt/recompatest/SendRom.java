package io.github.exusxt.recompatest;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

// Asks for a ROM, then opens Stadion DS with the extras of recompa-sdk's protocol 1, as Recompa does.
public class SendRom extends Activity {
    private static final String SDK = "io.github.kalasyan.recompa.sdk.";
    private static final String PORT = "io.github.exusxt.stadionds";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) return;
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        Uri uri = data == null ? null : data.getData();
        Intent open = getPackageManager().getLaunchIntentForPackage(PORT);
        if (result != RESULT_OK || uri == null || open == null) {
            if (open == null) Toast.makeText(this, "Stadion DS is not installed", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        Bundle rom = new Bundle();
        rom.putParcelable("uri", uri);
        rom.putString("name", "test.z64");
        Bundle assets = new Bundle();
        assets.putBundle("rom", rom);
        open.putExtra(SDK + "extra.PROTOCOL", 1)
                .putExtra(SDK + "extra.PORT_ID", "stadion-ds-test")
                .putExtra(SDK + "extra.RECOMPA_VERSION", "test")
                .putExtra(SDK + "extra.ASSETS", assets)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        open.setClipData(ClipData.newRawUri("rom", uri));
        startActivity(open);
        finish();
    }
}
