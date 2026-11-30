package com.example.autoclicker;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView statusView;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int padding = dp(24);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(padding, padding, padding, padding);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.rgb(247, 248, 250));

        TextView title = text("\u8fde\u70b9\u5668", 30, Color.BLACK);
        title.setGravity(Gravity.CENTER);
        root.addView(title, params(0, dp(24)));
        TextView help = text("\u5f00\u542f\u65e0\u969c\u788d\u670d\u52a1\u540e\uff0c\u53ef\u6dfb\u52a0 1-10 \u4e2a\u76ee\u6807\u70b9\u3002\u7a0b\u5e8f\u6309\u7f16\u53f7\u987a\u5e8f\u70b9\u51fb\uff0c\u652f\u6301\u8bbe\u7f6e\u95f4\u9694\u3001\u8f6e\u6570\u548c\u9501\u5b9a\u4f4d\u7f6e\u3002", 17, Color.DKGRAY);
        help.setLineSpacing(0, 1.25f);
        root.addView(help, params(0, dp(28)));
        statusView = text("", 17, Color.DKGRAY);
        root.addView(statusView, params(0, dp(20)));

        Button accessibility = button("\u6253\u5f00\u65e0\u969c\u788d\u8bbe\u7f6e");
        accessibility.setOnClickListener(v -> open(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        root.addView(accessibility, params(0, dp(12)));
        Button panel = button("\u663e\u793a\u60ac\u6d6e\u9762\u677f");
        panel.setOnClickListener(v -> { if (!AutoClickAccessibilityService.showPanel()) open(Settings.ACTION_ACCESSIBILITY_SETTINGS); });
        root.addView(panel, params(0, dp(12)));
        Button battery = button("\u6253\u5f00\u7535\u6c60\u4f18\u5316\u8bbe\u7f6e");
        battery.setOnClickListener(v -> open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        root.addView(battery, params(0, dp(20)));
        root.addView(text("HyperOS \u4e0a\u5efa\u8bae\u5141\u8bb8\u540e\u53f0\u8fd0\u884c\u3001\u5173\u95ed\u7535\u6c60\u4f18\u5316\uff0c\u5e76\u5728\u6700\u8fd1\u4efb\u52a1\u4e2d\u9501\u5b9a\u5e94\u7528\u3002\u8bf7\u9075\u5b88\u6e38\u620f\u89c4\u5219\u3002", 14, Color.GRAY), params(0, 0));
        setContentView(root);
    }

    @Override protected void onResume() {
        super.onResume();
        boolean enabled = AutoClickAccessibilityService.isEnabled();
        statusView.setText(enabled ? "\u670d\u52a1\u72b6\u6001\uff1a\u5df2\u5f00\u542f" : "\u670d\u52a1\u72b6\u6001\uff1a\u672a\u5f00\u542f");
        statusView.setTextColor(enabled ? Color.rgb(25, 135, 70) : Color.rgb(180, 45, 45));
    }

    private void open(String action) {
        try { startActivity(new Intent(action)); }
        catch (Exception ignored) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }
    private Button button(String label) { Button b = new Button(this); b.setText(label); b.setTextSize(17); b.setAllCaps(false); return b; }
    private TextView text(String value, int sp, int color) { TextView v = new TextView(this); v.setText(value); v.setTextSize(sp); v.setTextColor(color); return v; }
    private LinearLayout.LayoutParams params(int top, int bottom) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(0, top, 0, bottom); return p; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
