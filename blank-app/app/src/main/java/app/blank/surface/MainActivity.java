package app.blank.surface;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.Window;

public final class MainActivity extends Activity {
    private View surface;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        surface = new View(this);
        applySystemColor();
        setContentView(surface);
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        applySystemColor();
    }

    private void applySystemColor() {
        TypedValue value = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.colorBackground, value, true);
        int color = value.data;
        surface.setBackgroundColor(color);
        Window window = getWindow();
        window.setStatusBarColor(color);
        window.setNavigationBarColor(color);
    }
}
