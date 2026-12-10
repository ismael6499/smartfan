package com.nitsutech.smartfan.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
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
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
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
    private static final int SCREEN_TIMER = 6;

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
    private View screenTimer;

    private TextView tvDeviceName;
    private TextView tvSummary;
    private Button btnFanToggle;
    private Button btnFanRestart;
    private TextView tvSpeed;
    private Button btnLightToggle;
    private Button btnNavTimer;

    // Timer screen views
    private TextView tvTimerStatus;
    private Button btnTimerAction;
    private LinearLayout llTimerPresets;
    private int[] renderedTimerPresets = null;
    private final List<Button> renderedPresetButtons = new ArrayList<>();
    private TextView tvTimerCustom;
    private Button btnTimerStartCustom;
    private Button btnTimerCancel;
    private String draftTimerAction = "off";
    private int draftCustomMinutes = 45;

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

    private final Handler timerTickerHandler = new Handler(Looper.getMainLooper());
    private boolean timerTickerRunning = false;
    private final Runnable timerTickerRunnable = new Runnable() {
        @Override
        public void run() {
            boolean hasActiveTimer = state.timerEndAtMs > 0L;
            if (!hasActiveTimer && currentScreen != SCREEN_TIMER) {
                timerTickerRunning = false;
                return;
            }
            if (hasActiveTimer && System.currentTimeMillis() >= state.timerEndAtMs) {
                timerTickerRunning = false;
                state.fanOn = "on".equals(state.timerAction);
                state.timerEndAtMs = 0L;
                state.timerAction = "";
                prefs.saveState(state);
                WatchDataClient.requestSync(WearMainActivity.this);
                renderScreen();
                return;
            }
            renderScreen();
            timerTickerHandler.postDelayed(this, 1000L);
        }
    };

    private final Deque<Integer> backStack = new ArrayDeque<>();
    private int currentScreen = SCREEN_MAIN;
    private GestureDetector swipeBackDetector;

    private final BroadcastReceiver syncReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            state = prefs.getState();
            syncCustomTimerFromState();
            renderScreen();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_wear_main);

        prefs = new WatchPrefsManager(this);
        state = prefs.getState();
        draftCustomMinutes = prefs.getCustomTimerMinutes();
        syncCustomTimerFromState();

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
        syncCustomTimerFromState();
        WatchDataClient.requestSync(this);
        renderScreen();
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopRestartTicker();
        stopTimerTicker();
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
        screenTimer = findViewById(R.id.wearScreenTimer);

        tvDeviceName = findViewById(R.id.tvWearDeviceName);
        tvSummary = findViewById(R.id.tvWearSummary);
        btnFanToggle = findViewById(R.id.btnWearFanToggle);
        btnFanRestart = findViewById(R.id.btnWearFanRestart);
        tvSpeed = findViewById(R.id.tvWearSpeed);
        btnLightToggle = findViewById(R.id.btnWearLightToggle);
        btnNavTimer = findViewById(R.id.btnWearNavTimer);

        tvTimerStatus = findViewById(R.id.tvWearTimerStatus);
        btnTimerAction = findViewById(R.id.btnWearTimerAction);
        llTimerPresets = findViewById(R.id.llWearTimerPresets);
        tvTimerCustom = findViewById(R.id.tvWearTimerCustom);
        btnTimerStartCustom = findViewById(R.id.btnWearTimerStartCustom);
        btnTimerCancel = findViewById(R.id.btnWearTimerCancel);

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

        btnNavTimer.setOnClickListener(v -> {
            if (state.timerEndAtMs > System.currentTimeMillis()) {
                draftTimerAction = "on".equals(state.timerAction) ? "on" : "off";
            } else {
                draftTimerAction = state.fanOn ? "off" : "on";
            }
            navigateTo(SCREEN_TIMER);
        });
        findViewById(R.id.btnWearNavLight).setOnClickListener(v -> navigateTo(SCREEN_LIGHT));
        findViewById(R.id.btnWearNavModes).setOnClickListener(v -> navigateTo(SCREEN_MODES));
        findViewById(R.id.btnWearNavSchedules).setOnClickListener(v -> navigateTo(SCREEN_SCHEDULES));
        findViewById(R.id.btnWearNavDevices).setOnClickListener(v -> navigateTo(SCREEN_DEVICES));

        btnTimerAction.setOnClickListener(v -> {
            draftTimerAction = "off".equals(draftTimerAction) ? "on" : "off";
            renderTimerScreen();
        });
        findViewById(R.id.btnWearCustomMinus5).setOnClickListener(v -> adjustCustomMinutes(-5));
        findViewById(R.id.btnWearCustomMinus1).setOnClickListener(v -> adjustCustomMinutes(-1));
        findViewById(R.id.btnWearCustomPlus1).setOnClickListener(v -> adjustCustomMinutes(1));
        findViewById(R.id.btnWearCustomPlus5).setOnClickListener(v -> adjustCustomMinutes(5));
        btnTimerStartCustom.setOnClickListener(v -> startTimer(draftCustomMinutes, true));
        btnTimerCancel.setOnClickListener(v -> {
            state.timerEndAtMs = 0L;
            state.timerAction = "";
            stopTimerTicker();
            send("timer_cancel", "");
        });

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
        findViewById(R.id.btnWearBackFromTimer).setOnClickListener(v -> navigateBack());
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
        screenTimer.setVisibility(currentScreen == SCREEN_TIMER ? View.VISIBLE : View.GONE);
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

        btnNavTimer.setVisibility(!state.isLightOnly && state.showTimer ? View.VISIBLE : View.GONE);
        long timerRemMs = state.timerEndAtMs - System.currentTimeMillis();
        if (state.timerEndAtMs > 0L && timerRemMs > 0L) {
            String fmt = formatCountdown(timerRemMs);
            String triggerAt = formatTriggerAtMs(state.timerEndAtMs);
            boolean isOn = "on".equals(state.timerAction);
            btnNavTimer.setText(getString(
                    isOn ? R.string.wear_nav_timer_on_fmt : R.string.wear_nav_timer_off_fmt, fmt, triggerAt));
            tintButton(btnNavTimer, isOn ? R.color.wear_accent : R.color.wear_amber);
            startTimerTicker();
        } else {
            btnNavTimer.setText(R.string.wear_nav_timer);
            tintButton(btnNavTimer, R.color.wear_surface);
            if (currentScreen != SCREEN_TIMER) {
                stopTimerTicker();
            } else {
                startTimerTicker();
            }
            if (state.timerEndAtMs > 0L) {
                state.timerEndAtMs = 0L;
                state.timerAction = "";
                WatchDataClient.requestSync(this);
            }
        }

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
        } else if (currentScreen == SCREEN_TIMER) {
            renderTimerScreen();
        }
    }

    private void syncCustomTimerFromState() {
        if (state != null && state.timerCustomMinutes >= 1 && state.timerCustomMinutes <= 1440) {
            int lastSynced = prefs.getLastSyncedCustomTimerMinutes();
            if (state.timerCustomMinutes != lastSynced) {
                prefs.setLastSyncedCustomTimerMinutes(state.timerCustomMinutes);
                prefs.setCustomTimerMinutes(state.timerCustomMinutes);
                draftCustomMinutes = state.timerCustomMinutes;
            }
        }
    }

    private int[] getTimerPresets() {
        int[] defaults = new int[]{30, 60, 90};
        if (state == null || state.timerPresets == null || state.timerPresets.length == 0) {
            return defaults;
        }
        List<Integer> valid = new ArrayList<>();
        for (int val : state.timerPresets) {
            if (val >= 1 && val <= 1440) {
                valid.add(val);
            }
        }
        if (valid.isEmpty()) {
            return defaults;
        }
        int[] res = new int[valid.size()];
        for (int i = 0; i < valid.size(); i++) {
            res[i] = valid.get(i);
        }
        return res;
    }

    private void adjustCustomMinutes(int delta) {
        draftCustomMinutes = WatchPrefsManager.clampTimerMinutes(draftCustomMinutes + delta);
        prefs.setCustomTimerMinutes(draftCustomMinutes);
        renderTimerScreen();
    }

    private void startTimer(int minutes, boolean isCustom) {
        int clamped = WatchPrefsManager.clampTimerMinutes(minutes);
        if (isCustom) {
            prefs.setCustomTimerMinutes(clamped);
            prefs.setLastSyncedCustomTimerMinutes(clamped);
            state.timerCustomMinutes = clamped;
        }
        state.timerEndAtMs = System.currentTimeMillis() + clamped * 60_000L;
        state.timerAction = draftTimerAction;
        send("timer_set", draftTimerAction + ":" + clamped + (isCustom ? ":custom" : ""));
    }

    private void renderTimerScreen() {
        long remMs = state.timerEndAtMs - System.currentTimeMillis();
        boolean active = state.timerEndAtMs > 0L && remMs > 0L;
        if (active) {
            boolean isOn = "on".equals(state.timerAction);
            tvTimerStatus.setText(getString(
                    isOn ? R.string.wear_timer_running_on_fmt : R.string.wear_timer_running_off_fmt,
                    formatCountdown(remMs),
                    formatTriggerAtMs(state.timerEndAtMs)));
            tvTimerStatus.setTextColor(ContextCompat.getColor(this, isOn ? R.color.wear_accent : R.color.wear_amber));
            btnTimerCancel.setVisibility(View.VISIBLE);
        } else {
            tvTimerStatus.setText(R.string.wear_timer_none);
            tvTimerStatus.setTextColor(ContextCompat.getColor(this, R.color.wear_sub));
            btnTimerCancel.setVisibility(View.GONE);
        }

        boolean draftOn = "on".equals(draftTimerAction);
        btnTimerAction.setText(draftOn ? R.string.wear_timer_act_on : R.string.wear_timer_act_off);
        tintButton(btnTimerAction, draftOn ? R.color.wear_accent : R.color.wear_amber);

        int[] presets = getTimerPresets();
        if (!Arrays.equals(renderedTimerPresets, presets)) {
            renderedTimerPresets = presets.clone();
            renderedPresetButtons.clear();
            llTimerPresets.removeAllViews();
            float density = getResources().getDisplayMetrics().density;
            int cols = 3;
            for (int rowStart = 0; rowStart < presets.length; rowStart += cols) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setWeightSum(cols);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (rowStart > 0) {
                    rowLp.topMargin = (int) (4 * density);
                }
                row.setLayoutParams(rowLp);

                int rowEnd = Math.min(presets.length, rowStart + cols);
                for (int i = rowStart; i < rowEnd; i++) {
                    final int mins = presets[i];
                    Button btn = new Button(this);
                    btn.setAllCaps(false);
                    btn.setMaxLines(2);
                    btn.setTextSize(11f);
                    btn.setPadding((int) (2 * density), 0, (int) (2 * density), 0);
                    tintButton(btn, R.color.wear_surface);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            0, (int) (48 * density), 1f);
                    if (i < rowEnd - 1) {
                        lp.setMarginEnd((int) (3 * density));
                    }
                    btn.setLayoutParams(lp);
                    btn.setOnClickListener(v -> startTimer(mins, false));
                    renderedPresetButtons.add(btn);
                    row.addView(btn);
                }
                llTimerPresets.addView(row);
            }
        }
        for (int i = 0; i < presets.length && i < renderedPresetButtons.size(); i++) {
            renderedPresetButtons.get(i).setText(
                    getString(R.string.wear_timer_preset_fmt, presets[i], formatTriggerAtFromNow(presets[i])));
        }

        String customTriggerAt = formatTriggerAtFromNow(draftCustomMinutes);
        tvTimerCustom.setText(getString(R.string.wear_timer_custom_fmt, draftCustomMinutes, customTriggerAt));
        btnTimerStartCustom.setText(getString(R.string.wear_timer_start_custom, draftCustomMinutes, customTriggerAt));
        tintButton(btnTimerStartCustom, R.color.wear_accent);
    }

    private static String formatTriggerAtFromNow(int minutes) {
        return formatTriggerAtMs(System.currentTimeMillis() + minutes * 60_000L);
    }

    private static String formatTriggerAtMs(long epochMs) {
        return java.time.Instant.ofEpochMilli(epochMs)
                .atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
    }

    private void startTimerTicker() {
        if (!timerTickerRunning) {
            timerTickerRunning = true;
            timerTickerHandler.postDelayed(timerTickerRunnable, 1000L);
        }
    }

    private void stopTimerTicker() {
        timerTickerRunning = false;
        timerTickerHandler.removeCallbacks(timerTickerRunnable);
    }

    private static String formatCountdown(long remMs) {
        long totalSec = Math.max(1L, (remMs + 999L) / 1000L);
        long hrs = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hrs > 0L) {
            return String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs);
        }
        return String.format(Locale.US, "%02d:%02d", mins, secs);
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
