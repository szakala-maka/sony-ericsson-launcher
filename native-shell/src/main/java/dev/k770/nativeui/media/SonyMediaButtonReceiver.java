package dev.k770.nativeui.media;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.KeyEvent;

/** A headset can control an existing session; it never starts cold playback. */
public final class SonyMediaButtonReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(Intent.ACTION_MEDIA_BUTTON.equals(intent.getAction())){
            KeyEvent key=intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);SonyPlaybackService.mediaButton(key);
        }
    }
}
