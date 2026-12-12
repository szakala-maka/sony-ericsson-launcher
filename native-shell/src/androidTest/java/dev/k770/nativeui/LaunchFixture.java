package dev.k770.nativeui;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Installed only with the instrumented test package. No input, network or storage. */
public final class LaunchFixture extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView label=new TextView(this);
        label.setGravity(Gravity.CENTER);
        label.setText("K770 app launch fixture");
        label.setContentDescription("K770 app launch fixture");
        setContentView(label);
    }
}
