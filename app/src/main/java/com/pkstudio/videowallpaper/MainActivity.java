// Path: app/src/main/java/com/pkstudio/videowallpaper/MainActivity.java
package com.pkstudio.videowallpaper;

import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

public class MainActivity extends ComponentActivity {

    static final String PREFS = "wallpaper_prefs";
    static final String KEY_URI = "video_uri";
    static final String KEY_PLAYED = "intro_played";

    private TextView status;

    private final ActivityResultLauncher<String[]> videoPicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onVideoPicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(dp(32), dp(32), dp(32), dp(32));

        TextView title = text(getString(R.string.app_name), 24);
        TextView subtitle = text(getString(R.string.subtitle), 15);
        status = text("", 14);

        Button select = button(R.string.select_video,
                v -> videoPicker.launch(new String[]{"video/*"}));
        Button apply = button(R.string.apply_wallpaper, v -> applyWallpaper());

        root.addView(title, params(0));
        root.addView(subtitle, params(8));
        root.addView(select, params(32));
        root.addView(apply, params(12));
        root.addView(status, params(24));

        setContentView(root);
        updateStatus();
    }

    private void onVideoPicked(Uri uri) {
        if (uri == null) return; // user cancelled

        try {
            getContentResolver().takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException e) {
            toast(R.string.permission_failed);
            return;
        }

        releaseOldPermissions(uri);

        prefs().edit()
                .putString(KEY_URI, uri.toString())
                .putBoolean(KEY_PLAYED, false)
                .apply();
        updateStatus();
    }

    private void releaseOldPermissions(Uri keep) {
        for (UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
            if (!permission.getUri().equals(keep) && permission.isReadPermission()) {
                getContentResolver().releasePersistableUriPermission(
                        permission.getUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
        }
    }

    private void applyWallpaper() {
        if (prefs().getString(KEY_URI, null) == null) {
            toast(R.string.select_first);
            return;
        }

        // Let the newly applied wallpaper play its video once
        prefs().edit().putBoolean(KEY_PLAYED, false).apply();

        Intent intent = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
        intent.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                new ComponentName(this, VideoWallpaperService.class));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            try {
                startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER));
            } catch (ActivityNotFoundException e2) {
                toast(R.string.not_supported);
            }
        }
    }

    private SharedPreferences prefs() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private void updateStatus() {
        boolean selected = prefs().getString(KEY_URI, null) != null;
        status.setText(selected ? R.string.video_selected : R.string.no_video);
    }

    private TextView text(String value, int sizeSp) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private Button button(int labelRes, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(labelRes);
        button.setAllCaps(false);
        button.setMinHeight(dp(56));
        button.setOnClickListener(listener);
        return button;
    }

    private LinearLayout.LayoutParams params(int topMarginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMarginDp);
        return lp;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(int messageRes) {
        Toast.makeText(this, messageRes, Toast.LENGTH_LONG).show();
    }
}
