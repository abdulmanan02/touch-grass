package dev.touchgrass.test;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Java on purpose: it runs in the test package's own process, which has no Kotlin runtime. */
public class FakeSocialActivity extends Activity {
    private int taps;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView view = new TextView(this);
        view.setTextSize(30);
        view.setPadding(60, 300, 60, 60);
        view.setText("taps=0");
        view.setOnClickListener(v -> view.setText("taps=" + ++taps));
        setContentView(view);
    }
}
