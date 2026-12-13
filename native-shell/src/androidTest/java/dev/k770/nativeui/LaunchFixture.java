package dev.k770.nativeui;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Installed only with the instrumented test package. No input, network or storage. */
public final class LaunchFixture extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String action=getIntent().getAction();
        String text="K770 app launch fixture";
        if ("dev.k770.launcher.test.NEW_NOTE".equals(action)) {
            text="K770 new note fixture";
        } else if ("dev.k770.launcher.test.MY_NOTES".equals(action)) {
            text="K770 my notes fixture";
        }
        TextView label=new TextView(this);
        label.setGravity(Gravity.CENTER);
        label.setText(text);
        label.setContentDescription(text);
        setContentView(label);
    }
}
