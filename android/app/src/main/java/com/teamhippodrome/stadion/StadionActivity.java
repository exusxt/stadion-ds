package com.teamhippodrome.stadion;

import android.content.Intent;
import android.database.Cursor;
import android.widget.RelativeLayout;
import android.widget.Toast;
import java.io.OutputStream;
import java.io.IOException;
import android.net.Uri;
import android.provider.OpenableColumns;

import io.github.kalasyan.recompa.sdk.RecompaAsset;
import io.github.kalasyan.recompa.sdk.RecompaLaunch;
import io.github.kalasyan.recompa.sdk.RecompaPick;
import io.github.kalasyan.recompa.sdk.RecompaProtocol;
import io.github.kalasyan.recompa.sdk.RecompaSdk;
import org.libsdl.app.SDLActivity;

// The game is libmain.so (the repository's CMakeLists.txt); SDL itself is libSDL3.so.
public class StadionActivity extends SDLActivity {
    private final BattlePanel.Displays displays = new BattlePanel.Displays(this);
    public void checkDsRelease(boolean automatic) { ReleaseCheck.start(getApplicationContext(), automatic); }

    // For the launcher's setup assistant
    public boolean dsSecondScreen() {
        return BattlePanel.Displays.second(this, getSystemService(android.hardware.display.DisplayManager.class)) != null;
    }

    // Back to the launcher. The game cannot start twice in one process, so RestartActivity, in a process of its own, ends
    // this one and opens the app again. Called from main.cpp when the game has ended.
    public void dsRestart() {
        startActivity(new Intent(this, RestartActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(RestartActivity.PID, android.os.Process.myPid()));
        finish();
    }

    // Queried from the native diagnostics worker only after sustained slowdown.
    public int dsThermalStatus() {
        android.os.PowerManager power = getSystemService(android.os.PowerManager.class);
        return power == null ? -1 : power.getCurrentThermalStatus();
    }

    private static native void dsLifecycle(boolean resumed, float refreshHz);

    private void recordDisplay(boolean resumed) {
        if (!mBrokenLibraries) {
            dsLifecycle(resumed, getWindowManager().getDefaultDisplay().getRefreshRate());
        }
    }

    // The ROMs through the Recompa app (recompa-sdk), by their asset ids in recompa.json, the game's own first: the
    // others depend on it. The launcher imports them (ApplyRecompa in launcher.cpp) and checks the SHA-1 itself.
    private static final String[] RECOMPA_ASSETS = { "rom", "restored-content-japan", "restored-content-english" };
    private static final int PICK_RECOMPA = 0x5D17;
    private static native void dsRecompaInstalled(boolean installed);
    private static native void dsRecompaFile(String asset, String uri, String sha1, boolean asked);
    private String recompaAsked; // the asset the launcher's button asked for

    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        if (state == null) receiveFromRecompa(getIntent());
        else recompaAsked = state.getString("recompaAsked");
    }

    @Override protected void onSaveInstanceState(android.os.Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("recompaAsked", recompaAsked);
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        receiveFromRecompa(intent);
    }

    private void receiveFromRecompa(Intent intent) {
        if (mBrokenLibraries) return;
        try {
            RecompaLaunch launch = RecompaSdk.launch(intent);
            if (launch == null) return;
            for (String id : RECOMPA_ASSETS) {
                RecompaAsset rom = launch.asset(id);
                if (isContent(rom)) dsRecompaFile(id, rom.getUri().toString(), rom.getSha1(), false);
            }
        } catch (RuntimeException e) { // extras another app made up
            android.util.Log.w("stadion", "Recompa launch ignored", e);
        }
    }

    private static boolean isContent(RecompaAsset asset) {
        return asset != null && "content".equals(asset.getUri().getScheme());
    }

    // The launcher's buttons, from the game's thread
    public void requestRecompa(String asset) {
        runOnUiThread(() -> {
            recompaAsked = asset;
            if (!RecompaSdk.requestAsset(this, asset, PICK_RECOMPA)) dsRecompaFile(asset, null, null, true);
        });
    }

    private void recompaPicked(int result, Intent data) {
        if (recompaAsked == null) return;
        RecompaPick pick = RecompaSdk.pickResult(result, data);
        RecompaAsset rom = pick.getAsset();
        if (isContent(rom)) dsRecompaFile(recompaAsked, rom.getUri().toString(), rom.getSha1(), true);
        else if (!RecompaProtocol.ERROR_CANCELLED.equals(pick.getError())) dsRecompaFile(recompaAsked, null, null, true);
    }

    @Override protected void onResume() {
        recordDisplay(true);
        super.onResume();
        if (!mBrokenLibraries) {
            dsRecompaInstalled(RecompaSdk.isRecompaInstalled(this));
            displays.start();
            if (door == null && mLayout != null) mLayout.addView(door = new ExitDoor(this), door.place());
            if (door != null) door.start();
        }
    }

    @Override protected void onPause() {
        recordDisplay(false);
        displays.stop();
        if (door != null) door.stop();
        super.onPause();
    }

    private ExitDoor door; // to the launcher, where the panel has none
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (door != null) door.touched(e, split);
        return super.dispatchTouchEvent(e);
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        return door != null && door.key(e) || super.dispatchKeyEvent(e);
    }

    // The panel and the controller around the game (one screen)
    PanelLayout addPanel() {
        PanelLayout panel = new PanelLayout(this, true);
        int fill = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
        mLayout.addView(panel, new RelativeLayout.LayoutParams(fill, fill));
        // Android paints a black strip over the lowest buttons while the navigation bar is there, even an empty one.
        // (Without this flag, which the app's old theme does not set, the strip is black whatever its color.)
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        getWindow().setNavigationBarContrastEnforced(false);
        split = true;
        hideBars();
        return panel;
    }

    private boolean split; // one screen for the game and the panel
    private void hideBars() {
        if (!split || android.os.Build.VERSION.SDK_INT < 30) return;
        android.view.WindowInsetsController bars = getWindow().getInsetsController();
        if (bars == null) return;
        bars.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(android.view.WindowInsets.Type.systemBars());
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideBars();
    }

    // SDL follows the surface's new size by itself.
    void placeGame(int[] at) {
        if (mSurface == null) return;
        RelativeLayout.LayoutParams game = new RelativeLayout.LayoutParams(at[2] - at[0], at[3] - at[1]);
        game.leftMargin = at[0];
        game.topMargin = at[1];
        mSurface.setLayoutParams(game);
    }

    @Override
    public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        // SDL requests FULL_USER for a resizable window without an orientation hint.
        // Keep the manifest's sensorLandscape so the launcher and game can rotate to either landscape side.
    }

    @Override
    protected String[] getLibraries() {
        return new String[] { "SDL3", "main" };
    }

    // main.cpp defines a plain main() (it does not include SDL_main.h, which would rename it to SDL_main)
    @Override
    protected String getMainFunction() {
        return "main";
    }

    private static final int SAVE_REPORT=0x5D16;
    private boolean exporting;
    private byte[] reportBytes;
    private String savedMessage, failureMessage;

    // The picker pauses the Activity and dismisses its Presentation. Keep the
    // snapshot on the Activity so the result survives the display reconnect.
    void exportDiagnostics(String saved,String failed) {
        if (exporting) return;
        exporting=true;
        savedMessage=saved;
        failureMessage=failed;
        PanelTools.worker.execute(()->{
            byte[] data=PanelTools.report();
            runOnUiThread(()->{
                if (isFinishing() || isDestroyed()) return;
                if (data==null || data.length==0) { finishExport(false); return; }
                reportBytes=data;
                String stamp=new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss",java.util.Locale.US)
                        .format(new java.util.Date());
                Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"Stadion-DS-Diagnostics_"+stamp+".txt");
                try { startActivityForResult(save,SAVE_REPORT); }
                catch (android.content.ActivityNotFoundException | SecurityException e) { finishExport(false); }
            });
        });
    }

    private void finishExport(boolean ok) {
        reportBytes=null;
        exporting=false;
        if (!isDestroyed()) Toast.makeText(this,ok?savedMessage:failureMessage,Toast.LENGTH_SHORT).show();
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        if (request==PICK_RECOMPA) { if (!mBrokenLibraries) recompaPicked(result,data); return; }
        if (request!=SAVE_REPORT) { super.onActivityResult(request,result,data); return; }
        if (result!=RESULT_OK) { exporting=false; reportBytes=null; return; }
        Uri uri=data==null?null:data.getData();
        byte[] report=reportBytes;
        if (uri==null || report==null) { finishExport(false); return; }
        PanelTools.worker.execute(()->{
            try (OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                if (out==null) throw new IOException("No output stream");
                out.write(report);
            } catch (IOException | RuntimeException e) {
                runOnUiThread(()->finishExport(false));
                return;
            }
            runOnUiThread(()->finishExport(true));
        });
    }

    // The Pokédex favorites and its Auto cry switch (Pokedex.java) as "star25,star150,autoCry". Called from launcher.cpp
    // for the backup of settings and saves: with null it only reads, otherwise it stores the given ones first.
    public String dexFavorites(String set) {
        android.content.SharedPreferences prefs = getSharedPreferences("ds-dex", MODE_PRIVATE);
        if (set != null) {
            android.content.SharedPreferences.Editor edit = prefs.edit().clear();
            for (String key : set.split(",")) {
                if (key.matches("star[0-9]{1,3}|autoCry")) edit.putBoolean(key, true);
            }
            edit.commit(); // (the app ends right after)
        }
        StringBuilder all = new StringBuilder();
        for (java.util.Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            if (!Boolean.TRUE.equals(entry.getValue())) continue;
            if (all.length() > 0) all.append(',');
            all.append(entry.getKey());
        }
        return all.toString();
    }

    // The file name of a content:// link from the file picker, or null. Called from launcher.cpp (ImportPicked): links
    // such as the Downloads folder's end in a number (".../document/msf:1000025301"), not the file's name.
    public String displayName(String uri) {
        try (Cursor c = getContentResolver().query(Uri.parse(uri), new String[] { OpenableColumns.DISPLAY_NAME },
                                                   null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) {
                return c.getString(0);
            }
        } catch (Exception e) {
            // fall back to the link's last part
        }
        return null;
    }
}
