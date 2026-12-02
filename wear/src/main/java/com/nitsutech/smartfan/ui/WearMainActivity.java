package com.nitsutech.smartfan.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.InputDeviceCompat;
import androidx.wear.tiles.TileService;
import androidx.wear.widget.SwipeDismissFrameLayout;

import com.google.gson.Gson;
import com.nitsutech.smartfan.R;
import com.nitsutech.smartfan.service.WatchWearListenerService;
import com.nitsutech.smartfan.tile.SmartFanTileService;
import com.nitsutech.smartfan.wear.WatchDataClient;
import com.nitsutech.smartfan.wear.WatchPrefsManager;
import com.nitsutech.smartfan.wear.WearProtocol;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Locale;
import java.util.UUID;

/**
 * Native Galaxy Watch / Wear OS controller with physical rotating bezel scrolling,
 * swipe-right & back-button navigation stack, and live Wearable Data Layer sync.
 */
public class WearMainActivity extends AppCompatActivity {

    private static final int SCREEN_MAIN = 0;
    private static final int SCREEN_LIGHT = 1;
    private static final int SCREEN_MODES = 2;
    private static final int SCREEN_DEVICES = 3;
    private static final int SCREEN_SCHEDULES = 4;
    private static final int SCREEN_SCHEDULE_ADD = 5;

    private static final Gson GSON = new Gson();
    private static final String[] SCHED_ACTIONS = new String[] {
            "fan_on", "fan_off", "light_on", "light_off", "all_off"
    };
    private static final int[] SCHED_REPEAT_MASKS = new int[] { 127, 62, 0 };

    private WatchPrefsManager prefs;
    private WearProtocol.WatchStatePayload state;

    private SwipeDismissFrameLayout swipeRoot;
    private ScrollView mainScroll;
    private View screenMain;
    private View screenLight;
    private View screenModes;
    private View screenDevices;
    private View screenSchedules;
    private View screenScheduleAdd;

    private TextView tvDeviceName;
    private TextView tvSummary;
    private Button btnFanToggle;
    private Button btnFanRestart;
    private TextView tvSpeed;
    private Button btnLightToggle;

    private Button btnLightY;
    private Button btnLightN;
    private Button btnLightW;
    private Button btnLightNight;
    private TextView tvBrightness;

    private Button btnModeNormal;
    private Button btnModeNatural;
    private Button btnModeSleeping;
    private Button btnModeReversal;

    private LinearLayout llDevicesList;
    private LinearLayout llSchedulesList;

    private TextView tvSchedHour;
    private TextView tvSchedMin;
    private Button btnSchedAction;
    private Button btnSchedSpeed;
    private Button btnSchedRepeat;

    private int draftHour = 22;
    private int draftMin = 0;
    private int draftActionIdx = 0;
    private int draftSpeed = 0;
    private int draftRepeatIdx = 0;

    private final Handler restartTickerHandler = new Handler(Looper.getMainLooper());
    private boolean restartTickerRunning = false;
    private final Runnable restartTickerRunnable = new Runnable() {
        @Override
        public void run() {
            if (!state.restarting) {
                restartTickerRunning = false;
                return;
            }
            if (System.currentTimeMillis() >= state.restartResumeAtMs) {
                restartTickerRunning = false;
                state.restarting = false;
                state.restartResumeAtMs = 0L;
                state.fanOn = true;
                state.speed = Math.max(1, Math.min(6, state.restartTargetSpeed));
                prefs.saveState(state);
                WatchDataClient.requestSync(WearMainActivity.this);
                renderScreen();
                return;
            }
            renderScreen();
            restartTickerHandler.postDelayed(this, 500L);
        }
    };

    private final Deque<Integer> backStack = new ArrayDeque<>();
    private int currentScreen = SCREEN_MAIN;
    private GestureDetector swipeBackDetector;

    private final BroadcastReceiver syncReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            state = prefs.getState();
            renderScreen();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wear_main);

        prefs = new WatchPrefsManager(this);
        state = prefs.getState();

        bindViews();
        wireEvents();
        setupNavigation();

        WatchDataClient.requestSync(this);
        renderScreen();
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter f = new IntentFilter(WatchWearListenerService.ACTION_WEAR_STATE_UPDATED);
        ContextCompat.registerReceiver(this, syncReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED);
        state = prefs.getState();
        WatchDataClient.requestSync(this);
        renderScreen();
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopRestartTicker();
        try {
            unregisterReceiver(syncReceiver);
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (swipeBackDetector != null && swipeBackDetector.onTouchEvent(ev)) {
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_SCROLL
                && event.isFromSource(InputDeviceCompat.SOURCE_ROTARY_ENCODER)) {
            float delta = -event.getAxisValue(MotionEvent.AXIS_SCROLL) * 140f;
            if (mainScroll != null) {
                mainScroll.smoothScrollBy(0, Math.round(delta));
                return true;
            }
        }
        return super.onGenericMotionEvent(event);
    }

    private void bindViews() {
        swipeRoot = findViewById(R.id.wearSwipeRoot);
        mainScroll = findViewById(R.id.wearMainScroll);
        screenMain = findViewById(R.id.wearScreenMain);
        screenLight = findViewById(R.id.wearScreenLight);
        screenModes = findViewById(R.id.wearScreenModes);
        screenDevices = findViewById(R.id.wearScreenDevices);
        screenSchedules = findViewById(R.id.wearScreenSchedules);
        screenScheduleAdd = findViewById(R.id.wearScreenScheduleAdd);

        tvDeviceName = findViewById(R.id.tvWearDeviceName);
        tvSummary = findViewById(R.id.tvWearSummary);
        btnFanToggle = findViewById(R.id.btnWearFanToggle);
        btnFanRestart = findViewById(R.id.btnWearFanRestart);
        tvSpeed = findViewById(R.id.tvWearSpeed);
        btnLightToggle = findViewById(R.id.btnWearLightToggle);

        btnLightY = findViewById(R.id.btnWearLightY);
        btnLightN = findViewById(R.id.btnWearLightN);
        btnLightW = findViewById(R.id.btnWearLightW);
        btnLightNight = findViewById(R.id.btnWearLightNight);
        tvBrightness = findViewById(R.id.tvWearBrightness);

        btnModeNormal = findViewById(R.id.btnWearModeNormal);
        btnModeNatural = findViewById(R.id.btnWearModeNatural);
        btnModeSleeping = findViewById(R.id.btnWearModeSleeping);
        btnModeReversal = findViewById(R.id.btnWearModeReversal);

        llDevicesList = findViewById(R.id.llWearDevicesList);
        llSchedulesList = findViewById(R.id.llWearSchedulesList);

        tvSchedHour = findViewById(R.id.tvWearSchedHour);
        tvSchedMin = findViewById(R.id.tvWearSchedMin);
        btnSchedAction = findViewById(R.id.btnWearSchedAction);
        btnSchedSpeed = findViewById(R.id.btnWearSchedSpeed);
        btnSchedRepeat = findViewById(R.id.btnWearSchedRepeat);
    }

    private void wireEvents() {
        btnFanToggle.setOnClickListener(v -> {
            clearOptimisticRestart();
            state.fanOn = !state.fanOn;
            if (!state.fanOn) {
                state.reversal = false;
                state.timerMinutes = 0;
            }
            send("fan_toggle", "");
        });

        findViewById(R.id.btnWearSpeedDown).setOnClickListener(v -> {
            clearOptimisticRestart();
            int next = state.fanOn ? Math.max(1, state.speed - 1) : 1;
            state.fanOn = true;
            state.speed = next;
            send("fan_speed", String.valueOf(next));
        });

        findViewById(R.id.btnWearSpeedUp).setOnClickListener(v -> {
            clearOptimisticRestart();
            int next = state.fanOn ? Math.min(6, state.speed + 1) : state.speed;
            state.fanOn = true;
            state.speed = next;
            send("fan_speed", String.valueOf(next));
        });

        btnFanRestart.setOnClickListener(v -> {
            if (state.restarting && state.restartResumeAtMs > System.currentTimeMillis()) {
                clearOptimisticRestart();
                send("fan_restart_cancel", "");
            } else {
                int targetSpeed = Math.max(1, Math.min(6, state.speed));
                state.fanOn = false;
                state.reversal = false;
                state.timerMinutes = 0;
                state.restarting = true;
                state.restartTargetSpeed = targetSpeed;
                state.restartResumeAtMs = System.currentTimeMillis() + 60_000L;
                send("fan_restart", "");
            }
        });

        btnLightToggle.setOnClickListener(v -> {
            state.lightOn = !state.lightOn;
            send("light_toggle", "");
        });

        findViewById(R.id.btnWearAllOff).setOnClickListener(v -> {
            clearOptimisticRestart();
            state.fanOn = false;
            state.lightOn = false;
            state.reversal = false;
            state.timerMinutes = 0;
            send("all_off", "");
        });

        findViewById(R.id.btnWearNavLight).setOnClickListener(v -> navigateTo(SCREEN_LIGHT));
        findViewById(R.id.btnWearNavModes).setOnClickListener(v -> navigateTo(SCREEN_MODES));
        findViewById(R.id.btnWearNavSchedules).setOnClickListener(v -> navigateTo(SCREEN_SCHEDULES));
        findViewById(R.id.btnWearNavDevices).setOnClickListener(v -> navigateTo(SCREEN_DEVICES));

        btnLightY.setOnClickListener(v -> applyPreset(0, state.brightness, 0));
        btnLightN.setOnClickListener(v -> applyPreset(1, state.brightness, 50));
        btnLightW.setOnClickListener(v -> applyPreset(2, state.brightness, 100));
        btnLightNight.setOnClickListener(v -> applyPreset(3, 10, 50));

        findViewById(R.id.btnWearBrDown).setOnClickListener(v -> {
            int next = Math.max(10, state.brightness - 20);
            state.lightOn = true;
            state.brightness = next;
            send("light_brightness", String.valueOf(next));
        });
        findViewById(R.id.btnWearBrUp).setOnClickListener(v -> {
            int next = Math.min(100, state.brightness + 20);
            state.lightOn = true;
            state.brightness = next;
            send("light_brightness", String.valueOf(next));
        });

        btnModeNormal.setOnClickListener(v -> {
            clearOptimisticRestart();
            state.fanOn = true;
            state.mode = 0;
            send("fan_mode", "0");
        });
        btnModeNatural.setOnClickListener(v -> {
            clearOptimisticRestart();
            state.fanOn = true;
            state.mode = 1;
            send("fan_mode", "1");
        });
        btnModeSleeping.setOnClickListener(v -> {
            clearOptimisticRestart();
            state.fanOn = true;
            state.mode = 2;
            send("fan_mode", "2");
        });
        btnModeReversal.setOnClickListener(v -> {
            clearOptimisticRestart();
            state.reversal = !state.reversal;
            send("fan_reversal", "");
        });

        findViewById(R.id.btnWearTimer1h).setOnClickListener(v -> {
            clearOptimisticRestart();
            state.timerMinutes = 60;
            send("fan_timer", "60");
        });
        findViewById(R.id.btnWearTimer2h).setOnClickListener(v -> {
            clearOptimisticRestart();
            state.timerMinutes = 120;
            send("fan_timer", "120");
        });
        findViewById(R.id.btnWearTimerOff).setOnClickListener(v -> {
            clearOptimisticRestart();
            state.timerMinutes = 0;
            send("fan_timer", "0");
        });

        findViewById(R.id.btnWearScheduleAdd).setOnClickListener(v -> {
            draftHour = 22;
            draftMin = 0;
            draftActionIdx = 0;
            draftSpeed = 0;
            draftRepeatIdx = 0;
            navigateTo(SCREEN_SCHEDULE_ADD);
        });
        findViewById(R.id.btnWearSchedHourDown).setOnClickListener(v -> {
            draftHour = (draftHour + 23) % 24;
            renderScheduleAdd();
        });
        findViewById(R.id.btnWearSchedHourUp).setOnClickListener(v -> {
            draftHour = (draftHour + 1) % 24;
            renderScheduleAdd();
        });
        findViewById(R.id.btnWearSchedMinDown).setOnClickListener(v -> {
            draftMin = (draftMin + 55) % 60;
            renderScheduleAdd();
        });
        findViewById(R.id.btnWearSchedMinUp).setOnClickListener(v -> {
            draftMin = (draftMin + 5) % 60;
            renderScheduleAdd();
        });
        btnSchedAction.setOnClickListener(v -> {
            draftActionIdx = (draftActionIdx + 1) % SCHED_ACTIONS.length;
            renderScheduleAdd();
        });
        btnSchedSpeed.setOnClickListener(v -> {
            draftSpeed = (draftSpeed + 1) % 7;
            renderScheduleAdd();
        });
        btnSchedRepeat.setOnClickListener(v -> {
            draftRepeatIdx = (draftRepeatIdx + 1) % SCHED_REPEAT_MASKS.length;
            renderScheduleAdd();
        });
        findViewById(R.id.btnWearSchedSave).setOnClickListener(v -> {
            WearProtocol.ScheduleSummary rule = new WearProtocol.ScheduleSummary();
            rule.id = UUID.randomUUID().toString();
            rule.deviceId = state.activeDeviceId;
            rule.deviceName = state.name;
            rule.hour = draftHour;
            rule.minute = draftMin;
            rule.action = SCHED_ACTIONS[draftActionIdx];
            rule.fanSpeed = "fan_on".equals(rule.action) ? draftSpeed : 0;
            rule.daysMask = SCHED_REPEAT_MASKS[draftRepeatIdx];
            rule.enabled = true;
            rule.notify = false;

            if (state.schedules == null) {
                state.schedules = new ArrayList<>();
            }
            state.schedules.add(rule);
            send("schedule_create", GSON.toJson(rule));
            navigateBack();
        });

        findViewById(R.id.btnWearBackFromLight).setOnClickListener(v -> navigateBack());
        findViewById(R.id.btnWearBackFromModes).setOnClickListener(v -> navigateBack());
        findViewById(R.id.btnWearBackFromDevices).setOnClickListener(v -> navigateBack());
        findViewById(R.id.btnWearBackFromSchedules).setOnClickListener(v -> navigateBack());
        findViewById(R.id.btnWearBackFromScheduleAdd).setOnClickListener(v -> navigateBack());
    }

    private void setupNavigation() {
        swipeRoot.addCallback(new SwipeDismissFrameLayout.Callback() {
            @Override
            public void onDismissed(SwipeDismissFrameLayout layout) {
                finish();
            }
        });

        swipeBackDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || e2 == null) return false;
                float dx = e2.getX() - e1.getX();
                float dy = Math.abs(e2.getY() - e1.getY());
                if (currentScreen != SCREEN_MAIN && dx > 80f && dx > dy * 1.5f) {
                    navigateBack();
                    return true;
                }
                return false;
            }
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (!navigateBack()) {
                    finish();
                }
            }
        });
    }

    private void navigateTo(int screen) {
        if (currentScreen != screen) {
            backStack.push(currentScreen);
            currentScreen = screen;
            renderScreen();
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
        }
    }

    private boolean navigateBack() {
        if (!backStack.isEmpty()) {
            currentScreen = backStack.pop();
            renderScreen();
            mainScroll.post(() -> mainScroll.scrollTo(0, 0));
            return true;
        }
        if (currentScreen != SCREEN_MAIN) {
            currentScreen = SCREEN_MAIN;
            renderScreen();
            return true;
        }
        return false;
    }

    private void applyPreset(int mode, int brightness, int ct) {
        state.lightOn = true;
        state.lightMode = mode;
        state.brightness = brightness;
        state.colorTemp = ct;
        send("light_preset", String.valueOf(mode));
    }

    private void send(String action, String value) {
        prefs.saveState(state);
        WatchDataClient.sendCommand(this, state.activeDeviceId, action, value);
        try {
            TileService.getUpdater(this).requestUpdate(SmartFanTileService.class);
        } catch (Exception ignored) {
        }
        renderScreen();
    }

    private void renderScreen() {
        screenMain.setVisibility(currentScreen == SCREEN_MAIN ? View.VISIBLE : View.GONE);
        screenLight.setVisibility(currentScreen == SCREEN_LIGHT ? View.VISIBLE : View.GONE);
        screenModes.setVisibility(currentScreen == SCREEN_MODES ? View.VISIBLE : View.GONE);
        screenDevices.setVisibility(currentScreen == SCREEN_DEVICES ? View.VISIBLE : View.GONE);
        screenSchedules.setVisibility(currentScreen == SCREEN_SCHEDULES ? View.VISIBLE : View.GONE);
        screenScheduleAdd.setVisibility(currentScreen == SCREEN_SCHEDULE_ADD ? View.VISIBLE : View.GONE);
        swipeRoot.setSwipeable(currentScreen == SCREEN_MAIN);

        tvDeviceName.setText(state.name);
        String fanS = state.fanOn ? getString(R.string.wear_state_on) : getString(R.string.wear_state_off);
        String lightS = state.lightOn ? getString(R.string.wear_state_on) : getString(R.string.wear_state_off);

        long remMs = state.restarting ? (state.restartResumeAtMs - System.currentTimeMillis()) : 0L;
        if (state.restarting && remMs > 0L) {
            int sec = (int) Math.max(1L, (remMs + 999L) / 1000L);
            tvSummary.setText(getString(R.string.wear_restarting_fmt, sec, lightS));
            btnFanRestart.setText(getString(R.string.wear_fan_restart_cancel, sec));
            tintButton(btnFanRestart, R.color.wear_amber);
            startRestartTicker();
        } else {
            tvSummary.setText(getString(R.string.wear_status_fmt, fanS, lightS));
            btnFanRestart.setText(R.string.wear_fan_restart);
            tintButton(btnFanRestart, R.color.wear_surface);
            stopRestartTicker();
            if (state.restarting) {
                state.restarting = false;
                state.restartResumeAtMs = 0L;
                WatchDataClient.requestSync(this);
            }
        }

        btnFanToggle.setText(state.fanOn ? R.string.wear_fan_on : R.string.wear_fan_off);
        tintButton(btnFanToggle, state.fanOn ? R.color.wear_accent : R.color.wear_surface);
        tvSpeed.setText(getString(R.string.wear_spd_fmt, state.speed));

        btnLightToggle.setText(state.lightOn ? R.string.wear_light_on : R.string.wear_light_off);
        tintButton(btnLightToggle, state.lightOn ? R.color.wear_amber : R.color.wear_surface);

        tintButton(btnLightY, state.lightMode == 0 ? R.color.wear_amber : R.color.wear_surface);
        tintButton(btnLightN, state.lightMode == 1 ? R.color.wear_amber : R.color.wear_surface);
        tintButton(btnLightW, state.lightMode == 2 ? R.color.wear_amber : R.color.wear_surface);
        tintButton(btnLightNight, state.lightMode == 3 ? R.color.wear_amber : R.color.wear_surface);
        tvBrightness.setText(getString(R.string.wear_br_fmt, state.brightness));

        tintButton(btnModeNormal, state.mode == 0 ? R.color.wear_accent : R.color.wear_surface);
        tintButton(btnModeNatural, state.mode == 1 ? R.color.wear_accent : R.color.wear_surface);
        tintButton(btnModeSleeping, state.mode == 2 ? R.color.wear_accent : R.color.wear_surface);
        btnModeReversal.setVisibility(state.showReversal ? View.VISIBLE : View.GONE);
        tintButton(btnModeReversal, state.reversal ? R.color.wear_accent : R.color.wear_surface);

        if (currentScreen == SCREEN_DEVICES) {
            renderDevicesList();
        } else if (currentScreen == SCREEN_SCHEDULES) {
            renderSchedulesList();
        } else if (currentScreen == SCREEN_SCHEDULE_ADD) {
            renderScheduleAdd();
        }
    }

    private void clearOptimisticRestart() {
        state.restarting = false;
        state.restartResumeAtMs = 0L;
        stopRestartTicker();
    }

    private void startRestartTicker() {
        if (!restartTickerRunning) {
            restartTickerRunning = true;
            restartTickerHandler.postDelayed(restartTickerRunnable, 500L);
        }
    }

    private void stopRestartTicker() {
        restartTickerRunning = false;
        restartTickerHandler.removeCallbacks(restartTickerRunnable);
    }

    private void renderSchedulesList() {
        llSchedulesList.removeAllViews();
        if (state.schedules == null || state.schedules.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText(R.string.wear_no_schedules);
            tv.setTextColor(ContextCompat.getColor(this, R.color.wear_sub));
            llSchedulesList.addView(tv);
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        for (WearProtocol.ScheduleSummary s : state.schedules) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = (int) (6 * density);
            row.setLayoutParams(rowLp);

            String time = String.format(Locale.US, "%02d:%02d", s.hour, s.minute);
            String act = formatWearScheduleAction(s.action, s.fanSpeed);
            String rep = formatWearRepeat(s.daysMask);
            String stateTag = s.enabled ? getString(R.string.wear_state_on) : getString(R.string.wear_state_off);

            Button toggleBtn = new Button(this);
            toggleBtn.setAllCaps(false);
            toggleBtn.setTextSize(11f);
            toggleBtn.setText(time + " • " + act + "\n" + rep + " • " + stateTag);
            tintButton(toggleBtn, s.enabled ? R.color.wear_accent : R.color.wear_surface);
            LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            toggleBtn.setOnClickListener(v -> {
                s.enabled = !s.enabled;
                send("schedule_toggle", s.id);
            });
            row.addView(toggleBtn, toggleLp);

            Button delBtn = new Button(this);
            delBtn.setAllCaps(false);
            delBtn.setTextSize(12f);
            delBtn.setText("×");
            tintButton(delBtn, R.color.wear_danger);
            LinearLayout.LayoutParams delLp = new LinearLayout.LayoutParams((int) (40 * density), LinearLayout.LayoutParams.MATCH_PARENT);
            delLp.leftMargin = (int) (4 * density);
            delBtn.setOnClickListener(v -> {
                state.schedules.remove(s);
                send("schedule_delete", s.id);
            });
            row.addView(delBtn, delLp);

            llSchedulesList.addView(row);
        }
    }

    private void renderScheduleAdd() {
        tvSchedHour.setText(getString(R.string.wear_sched_hour_fmt, draftHour));
        tvSchedMin.setText(getString(R.string.wear_sched_min_fmt, draftMin));

        String act = SCHED_ACTIONS[draftActionIdx];
        btnSchedAction.setText(formatWearScheduleAction(act, 0));

        boolean isFanOn = "fan_on".equals(act);
        btnSchedSpeed.setVisibility(isFanOn ? View.VISIBLE : View.GONE);
        if (isFanOn) {
            btnSchedSpeed.setText(draftSpeed == 0
                    ? getString(R.string.wear_sched_spd_last)
                    : getString(R.string.wear_sched_spd_num, draftSpeed));
        }
        btnSchedRepeat.setText(formatWearRepeat(SCHED_REPEAT_MASKS[draftRepeatIdx]));
    }

    private String formatWearScheduleAction(String action, int speed) {
        if ("fan_on".equals(action)) {
            return speed >= 1 && speed <= 6
                    ? getString(R.string.wear_act_fan_on_spd, speed)
                    : getString(R.string.wear_act_fan_on);
        }
        if ("fan_off".equals(action)) return getString(R.string.wear_act_fan_off);
        if ("light_on".equals(action)) return getString(R.string.wear_act_light_on);
        if ("light_off".equals(action)) return getString(R.string.wear_act_light_off);
        return getString(R.string.wear_act_all_off);
    }

    private String formatWearRepeat(int daysMask) {
        int mask = daysMask & 127;
        if (mask == 0) return getString(R.string.wear_sched_once);
        if (mask == 127) return getString(R.string.wear_sched_daily);
        if (mask == 62) return getString(R.string.wear_sched_weekdays);
        return getString(R.string.wear_sched_custom);
    }

    private void renderDevicesList() {
        llDevicesList.removeAllViews();
        if (state.devices == null || state.devices.isEmpty()) {
            TextView tv = new TextView(this);
            tv.setText(R.string.wear_no_devices);
            tv.setTextColor(ContextCompat.getColor(this, R.color.wear_sub));
            llDevicesList.addView(tv);
            return;
        }
        for (WearProtocol.DeviceSummary d : state.devices) {
            Button b = new Button(this);
            b.setAllCaps(false);
            b.setText(d.name + " • " + d.location);
            boolean active = d.id != null && d.id.equals(state.activeDeviceId);
            tintButton(b, active ? R.color.wear_accent : R.color.wear_surface);
            b.setOnClickListener(v -> {
                state.activeDeviceId = d.id;
                state.name = d.name;
                state.location = d.location;
                send("select_device", d.id);
                backStack.clear();
                currentScreen = SCREEN_MAIN;
                renderScreen();
            });
            llDevicesList.addView(b);
        }
    }

    private void tintButton(Button btn, int colorRes) {
        int bg = ContextCompat.getColor(this, colorRes);
        btn.setBackgroundTintList(ColorStateList.valueOf(bg));
        boolean brightBg = colorRes == R.color.wear_accent || colorRes == R.color.wear_amber;
        btn.setTextColor(brightBg ? 0xFF061513 : 0xFFF8FAFC);
    }
}
