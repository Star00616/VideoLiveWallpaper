// Path: app/src/main/java/com/pkstudio/videowallpaper/VideoWallpaperService.java
package com.pkstudio.videowallpaper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.service.wallpaper.WallpaperService;
import android.util.Log;
import android.view.SurfaceHolder;

public class VideoWallpaperService extends WallpaperService {

    private static final String TAG = "VideoWallpaper";

    @Override
    public Engine onCreateEngine() {
        return new VideoEngine();
    }

    private class VideoEngine extends Engine {

        private MediaPlayer player;
        private boolean prepared;
        private boolean playing;
        private boolean playWhenReady;
        private SharedPreferences prefs;

        // Replay ONLY when the user unlocks the phone
        private final BroadcastReceiver unlockReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_USER_PRESENT.equals(intent.getAction())) {
                    playFromStart();
                }
            }
        };

        // Reload when the user picks a different video
        private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
                (changed, key) -> {
                    if (MainActivity.KEY_URI.equals(key) && getSurfaceHolder().getSurface().isValid()) {
                        openPlayer(getSurfaceHolder());
                    }
                };

        @Override
        public void onCreate(SurfaceHolder surfaceHolder) {
            super.onCreate(surfaceHolder);

            prefs = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE);
            prefs.registerOnSharedPreferenceChangeListener(prefsListener);

            IntentFilter filter = new IntentFilter(Intent.ACTION_USER_PRESENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(unlockReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(unlockReceiver, filter);
            }
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            openPlayer(holder);
        }

        @Override
        public void onVisibilityChanged(boolean visible) {
            super.onVisibilityChanged(visible);
            // Never replay here. Only redraw the still frame, in case the device dropped it.
            if (visible && prepared && !playing) {
                showLastFrame();
            }
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            releasePlayer();
            super.onSurfaceDestroyed(holder);
        }

        @Override
        public void onDestroy() {
            unregisterReceiver(unlockReceiver);
            prefs.unregisterOnSharedPreferenceChangeListener(prefsListener);
            releasePlayer();
            super.onDestroy();
        }

        private void openPlayer(SurfaceHolder holder) {
            releasePlayer();

            String uri = prefs.getString(MainActivity.KEY_URI, null);
            if (uri == null) return;

            try {
                player = new MediaPlayer();
                player.setDataSource(getApplicationContext(), Uri.parse(uri));
                // setSurface, not setDisplay: wallpaper holders reject setDisplay
                player.setSurface(holder.getSurface());
                player.setLooping(false);
                player.setVolume(0f, 0f);

                player.setOnPreparedListener(mp -> {
                    prepared = true;
                    mp.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING);

                    boolean firstTime = isPreview()
                            || !prefs.getBoolean(MainActivity.KEY_PLAYED, false);
                    if (firstTime || playWhenReady) {
                        playWhenReady = false;
                        playFromStart();
                        if (!isPreview()) {
                            prefs.edit().putBoolean(MainActivity.KEY_PLAYED, true).apply();
                        }
                    } else {
                        showLastFrame();
                    }
                });

                // The player keeps the last frame on screen after completion
                player.setOnCompletionListener(mp -> playing = false);

                player.setOnErrorListener((mp, what, extra) -> {
                    Log.e(TAG, "MediaPlayer error " + what + " / " + extra);
                    releasePlayer();
                    return true;
                });

                player.prepareAsync();
            } catch (Exception e) {
                // Video deleted or permission lost
                Log.e(TAG, "Could not open video", e);
                releasePlayer();
            }
        }

        private void playFromStart() {
            if (player == null || !prepared) {
                playWhenReady = true;
                return;
            }
            playing = true;
            seek(0);
            player.start();
        }

        private void showLastFrame() {
            if (player == null || !prepared) return;
            seek(Math.max(0, player.getDuration() - 1));
        }

        private void seek(int positionMs) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                player.seekTo(positionMs, MediaPlayer.SEEK_CLOSEST);
            } else {
                player.seekTo(positionMs);
            }
        }

        private void releasePlayer() {
            prepared = false;
            playing = false;
            if (player != null) {
                player.release();
                player = null;
            }
        }
    }
}
