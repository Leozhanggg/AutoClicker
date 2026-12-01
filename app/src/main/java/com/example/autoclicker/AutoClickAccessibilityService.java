package com.example.autoclicker;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.SharedPreferences;
import android.app.AlertDialog;
import org.json.JSONArray;
import org.json.JSONObject;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ArrayAdapter;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

public class AutoClickAccessibilityService extends AccessibilityService {
    private static final int MAX_TARGETS = 10;
    private static final String PREFS = "clicker_config";
    private static AutoClickAccessibilityService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Target> targets = new ArrayList<>();
    private WindowManager windows;
    private View panelView;
    private WindowManager.LayoutParams panelParams;
    private EditText intervalInput;
    private EditText roundsInput;
    private Button startButton;
    private Button lockButton;
    private Button addButton;
    private Button removeButton;
    private Button collapseButton;
    private TextView statusView;
    private LinearLayout detailsView;
    private Button profileButton;
    private String currentProfile = "";
    private AlertDialog profileDialog;
    private boolean running;
    private boolean locked;
    private boolean collapsed;
    private long intervalMs = 500;
    private int requestedRounds;
    private int currentTarget;
    private int completedRounds;
    private int runGeneration;

    private static class Target {
        final TextView view;
        final WindowManager.LayoutParams params;
        Target(TextView view, WindowManager.LayoutParams params) { this.view = view; this.params = params; }
    }

    public static boolean isEnabled() { return instance != null; }
    public static boolean showPanel() { if (instance == null) return false; instance.showOverlays(); return true; }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        windows = (WindowManager) getSystemService(WINDOW_SERVICE);
        showOverlays();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { stopClicking(); }
    @Override public void onDestroy() { stopClicking(); removeOverlays(); instance = null; super.onDestroy(); }

    private void showOverlays() {
        if (panelView != null || windows == null) return;
        createPanel();
        restoreTargets();
        if (targets.isEmpty()) addTarget(false);
        updateControls();
    }

    private void createPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(10), dp(8), dp(10), dp(8));
        panel.setBackground(shape(Color.rgb(30, 33, 38), false));

        LinearLayout header = row();
        TextView title = label("\u8fde\u70b9\u5668", 14, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        header.addView(title, weighted());
        collapseButton = button("_");
        collapseButton.setOnClickListener(v -> toggleCollapsed());
        header.addView(collapseButton, fixed(dp(32), dp(30)));
        Button close = button("X");
        close.setOnClickListener(v -> { stopClicking(); removeOverlays(); });
        header.addView(close, fixed(dp(32), dp(30)));
        panel.addView(header, full(dp(30)));

        detailsView = new LinearLayout(this);
        detailsView.setOrientation(LinearLayout.VERTICAL);
        profileButton = button("\u65b9\u6848");
        profileButton.setSingleLine(true);
        profileButton.setEllipsize(android.text.TextUtils.TruncateAt.END);
        profileButton.setOnClickListener(v -> showProfiles());
        detailsView.addView(profileButton, full(dp(32)));

        LinearLayout inputs = row();
        inputs.addView(fieldColumn("\u95f4\u9694 ms", intervalInput = input("500")), weighted());
        inputs.addView(fieldColumn("\u8f6e\u6570 0=\u65e0\u9650", roundsInput = input("0")), weighted());
        detailsView.addView(inputs, full(dp(52)));

        LinearLayout targetActions = row();
        addButton = button("+");
        addButton.setOnClickListener(v -> addTarget(true));
        targetActions.addView(addButton, weighted());
        removeButton = button("-");
        removeButton.setOnClickListener(v -> removeTarget());
        targetActions.addView(removeButton, weighted());
        detailsView.addView(targetActions, full(dp(34)));
        Button saveButton = button("\u5b58");
        saveButton.setContentDescription("\u4fdd\u5b58\u70b9\u4f4d\u548c\u53c2\u6570");
        saveButton.setOnClickListener(v -> {
            if (currentProfile.isEmpty()) nameProfile(() -> {});
            else saveProfile();
        });
        targetActions.addView(saveButton, weighted());

        statusView = label("", 11, Color.LTGRAY);
        statusView.setGravity(Gravity.CENTER);
        detailsView.addView(statusView, full(dp(24)));
        panel.addView(detailsView, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout runActions = row();
        lockButton = button("\u9501");
        lockButton.setOnClickListener(v -> { locked = !locked; saveConfig(); updateControls(); });
        runActions.addView(lockButton, weighted());
        startButton = button("\u5f00\u59cb");
        startButton.setOnClickListener(v -> toggleClicking());
        runActions.addView(startButton, weighted());
        panel.addView(runActions, full(dp(36)));

        panelView = panel;
        panelParams = overlay(dp(176), WindowManager.LayoutParams.WRAP_CONTENT, dp(10), dp(120));
        panel.setOnTouchListener(new DragListener(panelParams, false));
        windows.addView(panelView, panelParams);
    }

    private EditText input(String value) {
        EditText input = new EditText(this);
        input.setText(value);
        input.setTextColor(Color.WHITE);
        input.setTextSize(13);
        input.setGravity(Gravity.CENTER);
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) enableKeyboardInput(input);
            return false;
        });
        return input;
    }

    private LinearLayout fieldColumn(String caption, EditText input) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        TextView label = label(caption, 11, Color.LTGRAY);
        label.setGravity(Gravity.CENTER);
        column.addView(label, full(dp(18)));
        column.addView(input, full(dp(34)));
        return column;
    }

    private void restoreTargets() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        currentProfile = prefs.getString("current_profile", "");
        locked = prefs.getBoolean("locked", false);
        collapsed = prefs.getBoolean("collapsed", false);
        JSONArray savedNames = profiles().names();
        if (savedNames != null && savedNames.length() > 0) {
            loadProfile(savedNames.optString(0));
            return;
        }
        intervalMs = prefs.getLong("interval", 500);
        requestedRounds = prefs.getInt("rounds", 0);
        intervalInput.setText(String.valueOf(intervalMs));
        roundsInput.setText(String.valueOf(requestedRounds));
        int count = Math.max(1, Math.min(MAX_TARGETS, prefs.getInt("count", 1)));
        for (int i = 0; i < count; i++) {
            int x = prefs.getInt("x_" + i, dp(170 + i * 54));
            int y = prefs.getInt("y_" + i, dp(350));
            createTarget(x, y);
        }
    }

    private void addTarget(boolean save) {
        if (running || targets.size() >= MAX_TARGETS) {
            if (targets.size() >= MAX_TARGETS) Toast.makeText(this, "\u6700\u591a 10 \u4e2a\u76ee\u6807", Toast.LENGTH_SHORT).show();
            return;
        }
        int index = targets.size();
        createTarget(dp(170 + (index % 4) * 54), dp(350 + (index / 4) * 60));
        if (save) saveConfig();
        updateControls();
    }

    private void createTarget(int x, int y) {
        TextView view = new TextView(this);
        view.setText(String.valueOf(targets.size() + 1));
        view.setTextColor(Color.WHITE);
        view.setTextSize(18);
        view.setGravity(Gravity.CENTER);
        view.setBackground(shape(targetColor(targets.size()), true));
        WindowManager.LayoutParams params = overlay(dp(36), dp(36), x, y);
        view.setOnTouchListener(new DragListener(params, true));
        windows.addView(view, params);
        targets.add(new Target(view, params));
    }

    private void removeTarget() {
        if (running || targets.size() <= 1) return;
        Target target = targets.remove(targets.size() - 1);
        if (target.view.isAttachedToWindow()) windows.removeView(target.view);
        saveConfig();
        updateControls();
    }

    private void toggleClicking() {
        if (running) { stopClicking(); return; }
        disableKeyboardInput();
        intervalMs = parseLong(intervalInput, 500, 50, 60000);
        requestedRounds = (int) parseLong(roundsInput, 0, 0, 100000);
        intervalInput.setText(String.valueOf(intervalMs));
        roundsInput.setText(String.valueOf(requestedRounds));
        currentTarget = 0;
        completedRounds = 0;
        running = true;
        runGeneration++;
        setTargetsTouchable(false);
        saveConfig();
        updateControls();
        scheduleTap(0);
    }

    private void scheduleTap(long delay) { handler.postDelayed(() -> { if (running) performTap(); }, delay); }

    private void performTap() {
        if (targets.isEmpty()) { stopClicking(); return; }
        Target target = targets.get(currentTarget);
        Path path = new Path();
        path.moveTo(target.params.x + dp(18), target.params.y + dp(18));
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 40)).build();
        final int generation = runGeneration;
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription gestureDescription) { if (generation == runGeneration) advance(); }
            @Override public void onCancelled(GestureDescription gestureDescription) { if (generation == runGeneration) stopClicking(); }
        }, handler);
        if (!accepted) stopClicking();
    }

    private void advance() {
        if (!running) return;
        currentTarget++;
        if (currentTarget >= targets.size()) {
            currentTarget = 0;
            completedRounds++;
            if (requestedRounds > 0 && completedRounds >= requestedRounds) { stopClicking(); return; }
        }
        updateStatus();
        if (profileButton != null) profileButton.setText(currentProfile.isEmpty() ? "\u65b9\u6848\uff1a\u672a\u547d\u540d" : currentProfile);
        scheduleTap(intervalMs);
    }

    private void stopClicking() {
        running = false;
        runGeneration++;
        handler.removeCallbacksAndMessages(null);
        disableKeyboardInput();
        setTargetsTouchable(!locked);
        updateControls();
    }

    private void setTargetsTouchable(boolean touchable) {
        for (Target target : targets) {
            if (touchable) target.params.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            else target.params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            if (target.view.isAttachedToWindow()) windows.updateViewLayout(target.view, target.params);
        }
    }

    private void updateControls() {
        if (startButton == null) return;
        if (profileButton != null) {
            profileButton.setText(currentProfile.isEmpty() ? "\u65b9\u6848\uff1a\u672a\u547d\u540d" : currentProfile);
            profileButton.setContentDescription(currentProfile.isEmpty() ? "\u65b9\u6848" : currentProfile);
        }
        startButton.setText(running ? "\u505c\u6b62" : "\u5f00\u59cb");
        lockButton.setText(locked ? "\u79fb" : "\u9501");
        collapseButton.setText(collapsed ? "+" : "_");
        if (detailsView != null) detailsView.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        if (panelParams != null && panelView != null) {
            int width = dp(collapsed ? 126 : 176);
            if (panelParams.width != width) {
                panelParams.width = width;
                windows.updateViewLayout(panelView, panelParams);
            }
        }
        lockButton.setEnabled(!running);
        addButton.setEnabled(!running && targets.size() < MAX_TARGETS);
        removeButton.setEnabled(!running && targets.size() > 1);
        intervalInput.setEnabled(!running);
        roundsInput.setEnabled(!running);
        if (!running) setTargetsTouchable(!locked);
        updateStatus();
    }

    private void updateStatus() {
        if (statusView == null) return;
        if (running) {
            String round = requestedRounds == 0 ? "\u221e" : String.valueOf(requestedRounds);
            statusView.setText("\u8fd0\u884c  " + (currentTarget + 1) + "/" + targets.size() + "   \u8f6e " + (completedRounds + 1) + "/" + round);
            statusView.setTextColor(Color.rgb(95, 220, 135));
        } else {
            statusView.setText(targets.size() + " \u4e2a\u76ee\u6807  " + (locked ? "\u5df2\u9501\u5b9a" : "\u53ef\u62d6\u52a8"));
            statusView.setTextColor(Color.LTGRAY);
        }
    }

    private void saveConfig() {
        if (panelView == null || targets.isEmpty()) return;
        intervalMs = parseLong(intervalInput, intervalMs, 50, 60000);
        requestedRounds = (int) parseLong(roundsInput, requestedRounds, 0, 100000);
        SharedPreferences.Editor editor = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
        editor.putBoolean("locked", locked).putBoolean("collapsed", collapsed).putLong("interval", intervalMs)
                .putInt("rounds", requestedRounds).putInt("count", targets.size());
        editor.putString("current_profile", currentProfile);
        for (int i = 0; i < targets.size(); i++) {
            editor.putInt("x_" + i, targets.get(i).params.x);
            editor.putInt("y_" + i, targets.get(i).params.y);
        }
        editor.apply();
    }

    private long parseLong(EditText input, long fallback, long min, long max) {
        long value;
        try { value = Long.parseLong(input.getText().toString()); }
        catch (NumberFormatException ignored) { value = fallback; }
        return Math.max(min, Math.min(max, value));
    }

    private void toggleCollapsed() {
        collapsed = !collapsed;
        disableKeyboardInput();
        saveConfig();
        updateControls();
    }

    private void enableKeyboardInput(EditText input) {
        if (panelView == null || panelParams == null || running) return;
        panelParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        panelParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        windows.updateViewLayout(panelView, panelParams);
        input.post(() -> {
            input.requestFocus();
            InputMethodManager keyboard = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    private void disableKeyboardInput() {
        EditText focused = intervalInput != null && intervalInput.hasFocus() ? intervalInput : roundsInput;
        if (focused != null) {
            InputMethodManager keyboard = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(focused.getWindowToken(), 0);
            focused.clearFocus();
        }
        if (panelView != null && panelParams != null
                && (panelParams.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0) {
            panelParams.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
            windows.updateViewLayout(panelView, panelParams);
        }
    }

    private void removeOverlays() {
        if (windows == null) return;
        if (profileDialog != null) profileDialog.dismiss();
        saveConfig();
        if (panelView != null && panelView.isAttachedToWindow()) windows.removeView(panelView);
        panelView = null;
        for (Target target : targets) if (target.view.isAttachedToWindow()) windows.removeView(target.view);
        targets.clear();
    }

    private JSONObject profiles() {
        try { return new JSONObject(getSharedPreferences(PREFS, MODE_PRIVATE).getString("profiles", "{}")); }
        catch (org.json.JSONException e) { return new JSONObject(); }
    }

    private JSONObject snapshot() {
        saveConfig();
        JSONObject data = new JSONObject();
        JSONArray points = new JSONArray();
        try {
            data.put("interval", intervalMs).put("rounds", requestedRounds).put("locked", locked);
            for (Target target : targets) {
                points.put(new JSONObject().put("x", target.params.x).put("y", target.params.y));
            }
            data.put("points", points);
        } catch (org.json.JSONException e) { throw new IllegalStateException(e); }
        return data;
    }

    private void saveProfile() {
        try {
            JSONObject all = profiles();
            all.put(currentProfile, snapshot());
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("profiles", all.toString()).apply();
            updateControls();
            Toast.makeText(this, "\u65b9\u6848\u5df2\u4fdd\u5b58", Toast.LENGTH_SHORT).show();
        } catch (org.json.JSONException e) { throw new IllegalStateException(e); }
    }

    private void showDialog(AlertDialog dialog) {
        profileDialog = dialog;
        dialog.getWindow().setType(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY);
        dialog.show();
        int available = getResources().getDisplayMetrics().widthPixels;
        int panelWidth = panelParams == null ? dp(176) : panelParams.width;
        dialog.getWindow().setLayout(Math.min(panelWidth, available), WindowManager.LayoutParams.WRAP_CONTENT);
        dialog.getWindow().setBackgroundDrawable(shape(Color.WHITE, false));
        WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
        params.dimAmount = 0.15f;
        params.gravity = Gravity.TOP | Gravity.LEFT;
        params.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        params.x = panelParams == null ? 0 : panelParams.x;
        params.y = panelParams == null ? 0 : panelParams.y;
        dialog.getWindow().setAttributes(params);
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) message.setTextSize(13);
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
            Button action = dialog.getButton(which);
            if (action != null) { action.setTextSize(12); action.setMinWidth(0); action.setMinimumWidth(0); }
        }
        if (dialog.getListView() != null) {
            int count = dialog.getListView().getCount();
            ViewGroup.LayoutParams layout = dialog.getListView().getLayoutParams();
            int maxHeight = Math.min(dp(200), getResources().getDisplayMetrics().heightPixels / 3);
            layout.height = Math.min(count * dp(40), maxHeight);
            dialog.getListView().setLayoutParams(layout);
        }
        View decor = dialog.getWindow().getDecorView();
        decor.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                positionDialog(dialog));
        decor.post(() -> positionDialog(dialog));
    }

    private void positionDialog(AlertDialog dialog) {
        if (!dialog.isShowing() || panelView == null || !panelView.isAttachedToWindow()) return;
        View decor = dialog.getWindow().getDecorView();
        if (decor.getHeight() == 0) return;
        int[] anchor = new int[2];
        panelView.getLocationOnScreen(anchor);
        Rect bounds = new Rect();
        decor.getWindowVisibleDisplayFrame(bounds);
        if (bounds.isEmpty()) bounds.set(0, 0, getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels);
        WindowManager.LayoutParams params = dialog.getWindow().getAttributes();
        int x = Math.max(bounds.left, Math.min(anchor[0], bounds.right - params.width));
        int preferredY = anchor[1] - decor.getHeight() - dp(4);
        int y = Math.max(bounds.top, Math.min(preferredY, Math.max(bounds.top, bounds.bottom - decor.getHeight())));
        if (params.x != x || params.y != y) {
            params.x = x; params.y = y;
            dialog.getWindow().setAttributes(params);
        }
    }

    private AlertDialog.Builder compactDialog(String title) {
        TextView heading = label(title, 15, Color.rgb(35, 38, 42));
        heading.setPadding(dp(16), dp(12), dp(16), dp(8));
        return new AlertDialog.Builder(this).setCustomTitle(heading);
    }

    private ArrayAdapter<String> compactItems(String[] items) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                TextView item = (TextView) super.getView(position, convertView, parent);
                item.setTextSize(14);
                item.setTextColor(Color.rgb(35, 38, 42));
                item.setSingleLine(true);
                item.setEllipsize(android.text.TextUtils.TruncateAt.END);
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setPadding(dp(16), 0, dp(16), 0);
                item.setMinHeight(dp(40));
                item.setLayoutParams(new android.widget.AbsListView.LayoutParams(-1, dp(40)));
                return item;
            }
        };
    }

    private void showProfiles() {
        stopClicking();
        String[] actions = {"\u5207\u6362", "\u65b0\u5efa", "\u5220\u9664"};
        showDialog(compactDialog("\u65b9\u6848")
                .setAdapter(compactItems(actions), (dialog, which) -> {
                    if (which == 0) chooseProfile();
                    else if (which == 1) confirmChanges(() -> {
                        clearTargets(); currentProfile = ""; intervalInput.setText("500"); roundsInput.setText("0");
                        locked = false; addTarget(false); saveConfig(); updateControls(); nameProfile(() -> {});
                    });
                    else if (which == 2) {
                        if (!currentProfile.isEmpty()) deleteProfile();
                        else Toast.makeText(this, "\u8bf7\u5148\u5207\u6362\u5230\u8981\u5220\u9664\u7684\u65b9\u6848", Toast.LENGTH_SHORT).show();
                    }
                }).create());
    }

    private void chooseProfile() {
        JSONArray names = profiles().names();
        if (names == null || names.length() == 0) {
            Toast.makeText(this, "\u8bf7\u5148\u4fdd\u5b58\u65b9\u6848", Toast.LENGTH_SHORT).show(); return;
        }
        String[] items = new String[names.length()];
        for (int i = 0; i < items.length; i++) items[i] = names.optString(i);
        showDialog(compactDialog("\u5207\u6362\u65b9\u6848")
                .setAdapter(compactItems(items), (dialog, which) -> {
                    if (!items[which].equals(currentProfile)) confirmChanges(() -> loadProfile(items[which]));
                })
                .setNegativeButton("\u53d6\u6d88", null).create());
    }

    private void confirmChanges(Runnable next) {
        JSONObject saved = profiles().optJSONObject(currentProfile);
        if (saved != null && saved.toString().equals(snapshot().toString())) { next.run(); return; }
        showDialog(compactDialog("\u6709\u672a\u4fdd\u5b58\u7684\u4fee\u6539")
                .setMessage("\u5207\u6362\u524d\u4fdd\u5b58\u5f53\u524d\u70b9\u4f4d\uff1f")
                .setPositiveButton("\u4fdd\u5b58", (d, w) -> {
                    if (currentProfile.isEmpty()) nameProfile(next);
                    else { saveProfile(); next.run(); }
                }).setNegativeButton("\u4e0d\u4fdd\u5b58", (d, w) -> next.run())
                .setNeutralButton("\u53d6\u6d88", null).create());
    }

    private void nameProfile(Runnable next) {
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        name.setTextSize(14);
        name.setPadding(dp(16), dp(8), dp(16), dp(8));
        AlertDialog dialog = compactDialog("\u65b0\u5efa\u65b9\u6848")
                .setView(name).setPositiveButton("\u4fdd\u5b58", null).setNegativeButton("\u53d6\u6d88", null).create();
        showDialog(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = name.getText().toString().trim();
            if (value.isEmpty()) { name.setError("\u8bf7\u8f93\u5165\u540d\u79f0"); return; }
            JSONObject all = profiles();
            if (all.has(value)) {
                name.setError("\u540d\u79f0\u5df2\u5b58\u5728"); return;
            }
            try { all.put(value, snapshot()); }
            catch (org.json.JSONException e) { throw new IllegalStateException(e); }
            currentProfile = value;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("profiles", all.toString())
                    .putString("current_profile", value).apply();
            updateControls(); dialog.dismiss(); next.run();
        });
        name.requestFocus();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }

    private void loadProfile(String name) {
        JSONObject data = profiles().optJSONObject(name);
        if (data == null) return;
        stopClicking(); clearTargets();
        currentProfile = name;
        locked = data.optBoolean("locked", false);
        intervalInput.setText(String.valueOf(data.optLong("interval", 500)));
        roundsInput.setText(String.valueOf(data.optInt("rounds", 0)));
        JSONArray points = data.optJSONArray("points");
        if (points != null) for (int i = 0; i < Math.min(MAX_TARGETS, points.length()); i++) {
            JSONObject point = points.optJSONObject(i);
            if (point != null) createTarget(point.optInt("x", dp(170)), point.optInt("y", dp(350)));
        }
        if (targets.isEmpty()) addTarget(false);
        saveConfig(); updateControls();
    }

    private void clearTargets() {
        for (Target target : targets) if (target.view.isAttachedToWindow()) windows.removeView(target.view);
        targets.clear();
    }

    private void deleteProfile() {
        showDialog(compactDialog("\u5220\u9664\u65b9\u6848\uff1f")
                .setMessage(currentProfile).setPositiveButton("\u5220\u9664", (d, w) -> {
                    JSONObject all = profiles(); all.remove(currentProfile);
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("profiles", all.toString()).apply();
                    currentProfile = ""; saveConfig(); updateControls();
                }).setNegativeButton("\u53d6\u6d88", null).create());
    }

    private WindowManager.LayoutParams overlay(int width, int height, int x, int y) {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(width, height,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = x;
        params.y = y;
        return params;
    }

    private GradientDrawable shape(int color, boolean circle) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        if (circle) { drawable.setShape(GradientDrawable.OVAL); drawable.setStroke(dp(2), Color.WHITE); }
        else drawable.setCornerRadius(dp(8));
        return drawable;
    }

    private int targetColor(int index) {
        int[] colors = {0xFFE33B45, 0xFF1976D2, 0xFF2E7D32, 0xFFF57C00, 0xFF7B1FA2,
                0xFF00838F, 0xFFC2185B, 0xFF5D4037, 0xFF455A64, 0xFF558B2F};
        return colors[index % colors.length];
    }

    private LinearLayout row() { LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL); return row; }
    private LinearLayout.LayoutParams weighted() { return new LinearLayout.LayoutParams(0, -1, 1f); }
    private LinearLayout.LayoutParams full(int height) { return new LinearLayout.LayoutParams(-1, height); }
    private LinearLayout.LayoutParams fixed(int width, int height) { return new LinearLayout.LayoutParams(width, height); }
    private TextView label(String text, int size, int color) { TextView view = new TextView(this); view.setText(text); view.setTextSize(size); view.setTextColor(color); return view; }
    private Button button(String text) { Button button = new Button(this); button.setText(text); button.setTextSize(12); button.setMinWidth(0); button.setMinimumWidth(0); button.setMinHeight(0); button.setMinimumHeight(0); button.setPadding(0, 0, 0, 0); button.setAllCaps(false); return button; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private class DragListener implements View.OnTouchListener {
        private final WindowManager.LayoutParams params;
        private final boolean target;
        private int startX, startY;
        private float downX, downY;
        DragListener(WindowManager.LayoutParams params, boolean target) { this.params = params; this.target = target; }
        @Override public boolean onTouch(View view, MotionEvent event) {
            if (running || (target && locked)) return false;
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                startX = params.x; startY = params.y; downX = event.getRawX(); downY = event.getRawY(); return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                int maxX = Math.max(0, windows.getDefaultDisplay().getWidth() - view.getWidth());
                int maxY = Math.max(0, windows.getDefaultDisplay().getHeight() - view.getHeight());
                params.x = Math.max(0, Math.min(maxX, startX + Math.round(event.getRawX() - downX)));
                params.y = Math.max(0, Math.min(maxY, startY + Math.round(event.getRawY() - downY)));
                windows.updateViewLayout(view, params);
                return true;
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                if (event.getActionMasked() == MotionEvent.ACTION_UP) view.performClick();
                if (target) saveConfig();
                return true;
            }
            return false;
        }
    }
}
