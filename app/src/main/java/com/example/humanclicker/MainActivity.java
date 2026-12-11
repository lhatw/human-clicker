package com.example.humanclicker;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private EditText pointsEt;
    private EditText intervalEt;
    private EditText jitterEt;
    private EditText radiusEt;
    private EditText holdEt;
    private EditText tremorEt;
    private EditText pauseEt;

    private CheckBox curveCb;
    private CheckBox driftCb;
    private CheckBox shuffleCb;
    private CheckBox fatigueCb;
    private CheckBox wheelCb;
    private CheckBox effectCb;

    private TextView statusTv;
    private TextView intervalHintTv;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private final TextWatcher rateWatcher = new TextWatcher() {
        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(Editable s) {
            updateRateHint();
        }
    };

    private final Runnable statusPoller = new Runnable() {
        @Override
        public void run() {
            String service = HumanClickerService.isConnected() ? "已连接" : "未开启（请先在系统设置中打开）";
            String state = HumanClickerService.isRunning() ? "运行中" : "已停止";
            String overlay = OverlayHelper.canDraw(MainActivity.this) ? "已授权" : "未授权";
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            statusTv.setText("无障碍服务：" + service
                    + "\n运行状态：" + state
                    + "\n悬浮窗权限：" + overlay
                    + "\n累计点击：" + HumanClickerService.getClickCount()
                    + "\n手势：完成 " + HumanClickerService.getGestureCompleted()
                    + " / 取消 " + HumanClickerService.getGestureCancelled()
                    + " / 拒绝 " + HumanClickerService.getGestureRejected()
                    + "\n上次点击像素：" + Math.round(HumanClickerService.getLastClickX())
                    + "," + Math.round(HumanClickerService.getLastClickY())
                    + "（屏幕 " + dm.widthPixels + "x" + dm.heightPixels + "）"
                    + "\n试点击结果：" + HumanClickerService.getLastGestureResult());
            String livePoints = HumanClickerService.currentPoints();
            if (livePoints != null && !pointsEt.hasFocus()
                    && !livePoints.equals(pointsEt.getText().toString())) {
                pointsEt.setText(livePoints);
            }
            uiHandler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
        loadIntoUi();
        updateRateHint();
    }

    @Override
    protected void onResume() {
        super.onResume();
        uiHandler.removeCallbacks(statusPoller);
        uiHandler.post(statusPoller);
    }

    @Override
    protected void onPause() {
        super.onPause();
        uiHandler.removeCallbacks(statusPoller);
    }

    // ---------------------------------------------------------------------
    // UI
    // ---------------------------------------------------------------------

    private View buildUi() {
        int pad = dp(20);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#F5F6F8"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, dp(40));
        scroll.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = new TextView(this);
        title.setText("拟人化连点器");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        title.setTextColor(Color.parseColor("#1B1B1F"));
        title.setPadding(0, 0, 0, dp(6));
        root.addView(title);

        TextView note = new TextView(this);
        note.setText("v1.3.0 · 仅用于自有应用测试、演示或辅助操作。请在遵守目标应用条款与当地法规的前提下使用。");
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setTextColor(Color.parseColor("#7A7F87"));
        note.setPadding(0, 0, 0, dp(14));
        root.addView(note);

        statusTv = new TextView(this);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        statusTv.setTextColor(Color.parseColor("#2E7D32"));
        statusTv.setBackgroundColor(Color.parseColor("#EAF3EB"));
        statusTv.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(statusTv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(spacer(dp(14)));

        pointsEt = addField(root, "点击坐标（dp，格式 x,y; x,y）", "540,1200; 720,1600", false);
        intervalEt = addField(root, "基础间隔（毫秒）", "800", true);
        jitterEt = addField(root, "时间抖动强度 0~1（越大越不规律）", "0.35", true);

        intervalHintTv = new TextView(this);
        intervalHintTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        intervalHintTv.setTextColor(Color.parseColor("#2E7D32"));
        intervalHintTv.setPadding(dp(2), 0, 0, dp(10));
        root.addView(intervalHintTv);
        intervalEt.addTextChangedListener(rateWatcher);
        jitterEt.addTextChangedListener(rateWatcher);

        radiusEt = addField(root, "落点抖动半径（dp）", "3", true);
        holdEt = addField(root, "按压时长（毫秒）", "90", true);
        tremorEt = addField(root, "按压微颤幅度（dp）", "0.5", true);
        pauseEt = addField(root, "随机长停顿概率 0~1", "0.08", true);

        curveCb = addCheck(root, "按压轨迹微颤（可能造成直播点赞判定失败，默认关闭）", false);
        driftCb = addCheck(root, "慢漂移（位置随时间轻微游走）", true);
        shuffleCb = addCheck(root, "多点乱序轮转（避免固定周期）", true);
        fatigueCb = addCheck(root, "节奏漂移与长尾停顿", true);
        wheelCb = addCheck(root, "悬浮轮盘（拖中心设坐标，拖外环调半径）", true);
        effectCb = addCheck(root, "显示点击波纹特效", true);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Button permissionBtn = new Button(this);
        permissionBtn.setText("无障碍");
        Button overlayBtn = new Button(this);
        overlayBtn.setText("悬浮权限");
        Button saveBtn = new Button(this);
        saveBtn.setText("保存");
        Button startBtn = new Button(this);
        startBtn.setText("开始");
        Button stopBtn = new Button(this);
        stopBtn.setText("停止");

        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btnParams.setMargins(0, dp(16), dp(4), 0);
        permissionBtn.setLayoutParams(new LinearLayout.LayoutParams(btnParams));
        overlayBtn.setLayoutParams(new LinearLayout.LayoutParams(btnParams));
        saveBtn.setLayoutParams(new LinearLayout.LayoutParams(btnParams));
        startBtn.setLayoutParams(new LinearLayout.LayoutParams(btnParams));
        stopBtn.setLayoutParams(new LinearLayout.LayoutParams(btnParams));
        row.addView(permissionBtn);
        row.addView(overlayBtn);
        row.addView(saveBtn);
        row.addView(startBtn);
        row.addView(stopBtn);

        permissionBtn.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        overlayBtn.setOnClickListener(v -> {
            OverlayHelper.request(this);
            toast("请在系统设置中允许显示悬浮窗");
        });

        saveBtn.setOnClickListener(v -> {
            ClickConfig config = collectConfig();
            config.save(this);
            HumanClickerService.applyConfig(config);
            toast("配置已保存并同步到悬浮窗");
        });

        startBtn.setOnClickListener(v -> {
            if (!accessibilityEnabled()) {
                toast("请先开启无障碍权限");
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                return;
            }
            ClickConfig config = collectConfig();
            if ((config.useWheel || config.showClickEffect)
                    && !OverlayHelper.canDraw(this)) {
                toast("请先开启悬浮窗权限");
                OverlayHelper.request(this);
                return;
            }
            config.save(this);
            if (HumanClickerService.start(config)) {
                toast("已启动，请切换到目标应用；点击将延迟 0.6~1.1 秒开始");
            } else {
                toast("服务尚未连接，请确认无障碍开关已打开");
            }
        });

        stopBtn.setOnClickListener(v -> {
            HumanClickerService.stop();
            toast("已停止");
        });

        Button testBtn = new Button(this);
        testBtn.setText("试点击一次（诊断）");
        testBtn.setOnClickListener(v -> {
            if (!HumanClickerService.isConnected()) {
                toast("无障碍服务未连接，无法试点击");
                return;
            }
            ClickConfig config = collectConfig();
            config.save(this);
            HumanClickerService.applyConfig(config);
            HumanClickerService.testClick();
            toast("已发送一次试点击，请查看上方“试点击结果”");
        });
        root.addView(testBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView hint = new TextView(this);
        hint.setText("提示：推荐直接用悬浮轮盘拖到目标位置，最不容易对错坐标。手动输入时坐标单位是 dp；开发者选项里读到的是像素，需要除以 density。\n诊断：点“试点击一次”后看上方结果；如果显示成功但应用无反应，说明手势已注入，问题在坐标或目标控件。\n紧急停止：700ms 内连续按两次音量键（音量加或减均可）。");
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        hint.setTextColor(Color.parseColor("#7A7F87"));
        hint.setPadding(0, dp(18), 0, 0);
        root.addView(hint);

        return scroll;
    }

    private EditText addField(LinearLayout root, String label, String def, boolean numeric) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(Color.parseColor("#4A4F57"));
        root.addView(tv);

        EditText et = new EditText(this);
        et.setText(def);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        et.setTextColor(Color.parseColor("#1B1B1F"));
        et.setBackgroundResource(android.R.drawable.edit_text);
        et.setPadding(dp(10), dp(10), dp(10), dp(10));
        if (numeric) {
            et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                    | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        }
        root.addView(et, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(spacer(dp(10)));
        return et;
    }

    private CheckBox addCheck(LinearLayout root, String label, boolean checked) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setChecked(checked);
        cb.setTextColor(Color.parseColor("#33373D"));
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        root.addView(cb);
        return cb;
    }

    private View spacer(int height) {
        View v = new View(this);
        v.setLayoutParams(new ViewGroup.LayoutParams(1, height));
        return v;
    }

    private int dp(int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------------
    // 配置读写
    // ---------------------------------------------------------------------

    private void loadIntoUi() {
        ClickConfig c = ClickConfig.load(this);
        pointsEt.setText(c.points);
        intervalEt.setText(String.valueOf(c.baseIntervalMs));
        jitterEt.setText(String.valueOf(c.timingJitter));
        radiusEt.setText(String.valueOf(c.radiusDp));
        holdEt.setText(String.valueOf(c.holdMs));
        tremorEt.setText(String.valueOf(c.tremorDp));
        pauseEt.setText(String.valueOf(c.pauseChance));
        curveCb.setChecked(c.curvedStroke);
        driftCb.setChecked(c.slowDrift);
        shuffleCb.setChecked(c.shufflePoints);
        fatigueCb.setChecked(c.fatigue);
        wheelCb.setChecked(c.useWheel);
        effectCb.setChecked(c.showClickEffect);
    }

    private ClickConfig collectConfig() {
        ClickConfig c = new ClickConfig();
        c.points = text(pointsEt, c.points);
        c.baseIntervalMs = clampLong(parseLong(text(intervalEt, "800"), 800), 80, 60000);
        c.timingJitter = clampFloat(parseFloat(text(jitterEt, "0.35"), 0.35f), 0f, 1.2f);
        c.radiusDp = clampFloat(parseFloat(text(radiusEt, "8"), 8f), 0f, 200f);
        c.holdMs = clampLong(parseLong(text(holdEt, "90"), 90), 35, 500);
        c.tremorDp = clampFloat(parseFloat(text(tremorEt, "2.5"), 2.5f), 0f, 30f);
        c.pauseChance = clampFloat(parseFloat(text(pauseEt, "0.08"), 0.08f), 0f, 0.8f);
        c.curvedStroke = curveCb.isChecked();
        c.slowDrift = driftCb.isChecked();
        c.shufflePoints = shuffleCb.isChecked();
        c.fatigue = fatigueCb.isChecked();
        c.useWheel = wheelCb.isChecked();
        c.showClickEffect = effectCb.isChecked();
        return c;
    }

    private void updateRateHint() {
        if (intervalHintTv == null || intervalEt == null || jitterEt == null) return;
        double base = clampLong(parseLong(text(intervalEt, "800"), 800), 80, 60000);
        double sigma = clampFloat(parseFloat(text(jitterEt, "0.35"), 0.35f), 0f, 1.2f);
        double spread = Math.min(1.5, sigma * 2.0);
        double slow = Math.max(base * 0.35, base * Math.exp(-spread));
        double fast = Math.min(base * 3.0, base * Math.exp(spread));
        double centerRate = 1000.0 / base;
        double lowRate = 1000.0 / fast;
        double highRate = 1000.0 / slow;
        intervalHintTv.setText(String.format(
                "≈ %.2f 次/秒；受抖动影响约 %.2f ~ %.2f 次/秒",
                centerRate, lowRate, highRate));
    }

    private static String text(EditText et, String fallback) {
        String s = et.getText() == null ? "" : et.getText().toString().trim();
        return s.isEmpty() ? fallback : s;
    }

    private static long parseLong(String s, long fallback) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static float parseFloat(String s, float fallback) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long clampLong(long v, long lo, long hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float clampFloat(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ---------------------------------------------------------------------
    // 权限检测
    // ---------------------------------------------------------------------

    private boolean accessibilityEnabled() {
        try {
            int enabled = Settings.Secure.getInt(
                    getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED);
            if (enabled == 0) return false;

            String setting = Settings.Secure.getString(
                    getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (TextUtils.isEmpty(setting)) return false;

            String target = getPackageName() + "/" + HumanClickerService.class.getName();
            TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
            splitter.setString(setting);
            while (splitter.hasNext()) {
                if (splitter.next().equalsIgnoreCase(target)) return true;
            }
        } catch (Settings.SettingNotFoundException e) {
            return false;
        }
        // 部分厂商会把组件名写成短类名，做一次宽松匹配
        String fallback = getPackageName() + "/.HumanClickerService";
        String setting = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return setting != null && setting.contains(fallback);
    }
}
