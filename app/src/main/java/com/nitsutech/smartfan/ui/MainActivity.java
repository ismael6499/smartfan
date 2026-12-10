package com.nitsutech.smartfan.ui;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.nitsutech.smartfan.R;
import com.nitsutech.smartfan.ble.BleBeaconTransmitter;
import com.nitsutech.smartfan.ble.ISoundTekProtocol;
import com.nitsutech.smartfan.data.FanDevice;
import com.nitsutech.smartfan.data.ScheduleRule;
import com.nitsutech.smartfan.data.SmartFanPrefs;
import com.nitsutech.smartfan.engine.CommandDispatcher;
import com.nitsutech.smartfan.engine.FanScheduler;
import com.nitsutech.smartfan.engine.NotificationHelper;
import com.nitsutech.smartfan.shortcut.ShortcutHelper;
import com.nitsutech.smartfan.wear.WearDataLayerManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Main Phone UI with Dark Theme default, Light/System selector, real-time BLE status,
 * persisted state sync across Widget/Shortcuts/Wear OS, and full Back-stack navigation.
 */
public class MainActivity extends AppCompatActivity {

    private static final int SCREEN_REMOTE = 0;
    private static final int SCREEN_DEVICES = 1;
    private static final int SCREEN_SHORTCUTS = 2;
    private static final int SCREEN_SETTINGS = 3;
    private static final int SCREEN_RGB = 4;
    private static final int SCREEN_SCHEDULES = 5;

    private SmartFanPrefs prefs;
    private final Deque<Integer> backStack = new ArrayDeque<>();
    private int currentScreen = SCREEN_REMOTE;
    private boolean isBindingUi = false;

    // Top bar & screen containers
    private ImageButton btnTopLeft;
    private ImageButton btnTopSchedules;
    private ImageButton btnTopShortcuts;
    private ImageButton btnTopSettings;
    private TextView tvTopTitle;
    private TextView tvTopSubtitle;
    private View screenRemote;
    private View screenDevices;
    private View screenShortcuts;
    private View screenSettings;
    private View screenSchedules;
    private View screenRgb;

    // Remote views
    private View cardBleWarning;
    private View cardExactAlarmWarningRemote;
    private TextView tvBleWarning;
    private Button btnFixBle;
    private ImageView ivFanHero;
    private TextView tvHeroStatus;
    private TextView tvBleTxStatus;
    private View btnHeroAux;
    private ImageView ivHeroAux;
    private View cardFan;
    private Button btnFanOn;
    private Button btnFanOff;
    private View rowFanRestart;
    private ImageView ivFanRestartIcon;
    private TextView tvFanRestartLabel;
    private TextView tvFanRestartAction;
    private SeekBar seekSpeed;
    private TextView tvSpeedVal;
    private Button btnModeShake;
    private Button btnModeReversal;
    private Button btnModeNormal;
    private Button btnModeNatural;
    private Button btnModeSleeping;
    private View rowFanTimer;
    private ImageView ivTimerIcon;
    private TextView tvTimerVal;
    private Button btnTimerCancel;
    private Button btnLightOn;
    private Button btnLightOff;
    private SeekBar seekColorTemp;
    private TextView tvCtVal;
    private Button btnPresetYellow;
    private Button btnPresetNeutral;
    private Button btnPresetWhite;
    private Button btnPresetNight;
    private SeekBar seekBrightness;
    private TextView tvBrightnessVal;
    private View rowLightTimer;
    private SeekBar seekLightTimer;
    private TextView tvLightTimerVal;
    private View cardRgbEntry;

    // RGB views
    private ColorWheelView colorWheelView;
    private TextView tvRgbHex;
    private Button btnRgbAutoColor;
    private Button btnRgbMeteor;
    private Button btnRgbAux;

    // Devices / Shortcuts / Schedules / Settings containers
    private LinearLayout llDevicesContainer;
    private LinearLayout llShortcutsContainer;
    private SwitchMaterial swShortcutOpenApp;
    private View cardExactAlarmWarning;
    private TextView tvSchedulesEmpty;
    private LinearLayout llSchedulesContainer;
    private EditText etSettingName;
    private EditText etSettingLocation;
    private EditText etSettingAdvAddr;
    private RecyclerView rvTimerPresets;
    private TimerPresetAdapter presetAdapter;
    private ItemTouchHelper presetTouchHelper;
    private SwitchMaterial swVisReversal;
    private SwitchMaterial swVisTimer;
    private SwitchMaterial swVisShake;
    private SwitchMaterial swVisRgb;
    private SwitchMaterial swVisAux;
    private SwitchMaterial swNotifyRestart;
    private SwitchMaterial swNotifySchedule;
    private Button btnThemeDark;
    private Button btnThemeLight;
    private Button btnThemeSystem;
    private Button btnDur600;
    private Button btnDur900;
    private Button btnDur1200;
    private Button btnDur2000;

    // Fan spin animator & restart countdown ticker
    private ObjectAnimator fanAnimator;
    private boolean animSpinning = false;
    private int animSpeed = -1;
    private boolean animReversal = false;
    private final Handler restartTickerHandler = new Handler(Looper.getMainLooper());
    private boolean restartTickerRunning = false;
    private final Runnable restartTickerRunnable = new Runnable() {
        @Override
        public void run() {
            FanDevice active = prefs.getActiveDevice();
            if (!active.restarting) {
                restartTickerRunning = false;
                return;
            }
            if (System.currentTimeMillis() >= active.restartResumeAtMs) {
                restartTickerRunning = false;
                CommandDispatcher.completeFanRestart(MainActivity.this, active.id);
                return;
            }
            if (currentScreen == SCREEN_REMOTE) {
                bindRemote(active);
            }
            restartTickerHandler.postDelayed(this, 500L);
        }
    };
    private final Handler timerTickerHandler = new Handler(Looper.getMainLooper());
    private boolean timerTickerRunning = false;
    private final Handler txStatusHandler = new Handler(Looper.getMainLooper());
    private final Runnable txStatusHideRunnable = () -> {
        if (tvBleTxStatus != null) {
            tvBleTxStatus.setVisibility(View.GONE);
        }
    };
    private final Runnable timerTickerRunnable = new Runnable() {
        @Override
        public void run() {
            long endAt = prefs.getTimerEndAtMs();
            if (endAt <= 0L) {
                timerTickerRunning = false;
                return;
            }
            if (System.currentTimeMillis() >= endAt) {
                timerTickerRunning = false;
                CommandDispatcher.executeTimerTrigger(MainActivity.this);
                bindTimerRow();
                return;
            }
            if (currentScreen == SCREEN_REMOTE) {
                bindTimerRow();
            }
            timerTickerHandler.postDelayed(this, 1000L);
        }
    };

    private final ActivityResultLauncher<String[]> permLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(),
            result -> updateBleWarning());

    private final ActivityResultLauncher<Intent> btEnableLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> updateBleWarning());

    private final BroadcastReceiver stateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (CommandDispatcher.ACTION_STATE_CHANGED.equals(intent.getAction())) {
                refreshActiveScreen();
            }
        }
    };

    private final BroadcastReceiver btStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            updateBleWarning();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        prefs = new SmartFanPrefs(this);
        SmartFanPrefs.applyTheme(prefs.getThemeMode());
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        wireEvents();
        setupBackNavigation();

        if (!BleBeaconTransmitter.hasAdvertisePermission(this) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permLauncher.launch(new String[] {
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT
            });
        }

        BleBeaconTransmitter.getInstance(this).setStatusListener(new BleBeaconTransmitter.StatusListener() {
            @Override
            public void onTransmitStarted(int cmd) {
                runOnUiThread(() -> showBleTxIndicator());
            }

            @Override
            public void onTransmitError(int reasonCode) {
                runOnUiThread(() -> {
                    hideBleTxIndicator();
                    showBleError(reasonCode);
                });
            }
        });

        ShortcutHelper.updateDynamicShortcuts(this, prefs.getActiveDevice());
        FanScheduler.rescheduleAllSchedules(this);
        WearDataLayerManager.syncStateAsync(this);
        showScreen(SCREEN_REMOTE, false);
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter sf = new IntentFilter(CommandDispatcher.ACTION_STATE_CHANGED);
        ContextCompat.registerReceiver(this, stateReceiver, sf, ContextCompat.RECEIVER_EXPORTED);
        IntentFilter bf = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        ContextCompat.registerReceiver(this, btStateReceiver, bf, ContextCompat.RECEIVER_EXPORTED);
        refreshActiveScreen();
        updateBleWarning();
        updateExactAlarmWarning();
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            unregisterReceiver(stateReceiver);
        } catch (Exception ignored) {
        }
        try {
            unregisterReceiver(btStateReceiver);
        } catch (Exception ignored) {
        }
        stopFanAnimation();
        stopRestartTicker();
        stopTimerTicker();
        hideBleTxIndicator();
    }

    private void bindViews() {
        btnTopLeft = findViewById(R.id.btnTopLeft);
        btnTopSchedules = findViewById(R.id.btnTopSchedules);
        btnTopShortcuts = findViewById(R.id.btnTopShortcuts);
        btnTopSettings = findViewById(R.id.btnTopSettings);
        tvTopTitle = findViewById(R.id.tvTopTitle);
        tvTopSubtitle = findViewById(R.id.tvTopSubtitle);
        screenRemote = findViewById(R.id.screenRemote);
        screenDevices = findViewById(R.id.screenDevices);
        screenShortcuts = findViewById(R.id.screenShortcuts);
        screenSettings = findViewById(R.id.screenSettings);
        screenSchedules = findViewById(R.id.screenSchedules);
        screenRgb = findViewById(R.id.screenRgb);

        cardBleWarning = findViewById(R.id.cardBleWarning);
        cardExactAlarmWarningRemote = findViewById(R.id.cardExactAlarmWarningRemote);
        tvBleWarning = findViewById(R.id.tvBleWarning);
        btnFixBle = findViewById(R.id.btnFixBle);
        ivFanHero = findViewById(R.id.ivFanHero);
        tvHeroStatus = findViewById(R.id.tvHeroStatus);
        tvBleTxStatus = findViewById(R.id.tvBleTxStatus);
        btnHeroAux = findViewById(R.id.btnHeroAux);
        ivHeroAux = findViewById(R.id.ivHeroAux);

        cardFan = findViewById(R.id.cardFan);
        btnFanOn = findViewById(R.id.btnFanOn);
        btnFanOff = findViewById(R.id.btnFanOff);
        rowFanRestart = findViewById(R.id.rowFanRestart);
        ivFanRestartIcon = findViewById(R.id.ivFanRestartIcon);
        tvFanRestartLabel = findViewById(R.id.tvFanRestartLabel);
        tvFanRestartAction = findViewById(R.id.tvFanRestartAction);
        seekSpeed = findViewById(R.id.seekSpeed);
        tvSpeedVal = findViewById(R.id.tvSpeedVal);
        btnModeShake = findViewById(R.id.btnModeShake);
        btnModeReversal = findViewById(R.id.btnModeReversal);
        btnModeNormal = findViewById(R.id.btnModeNormal);
        btnModeNatural = findViewById(R.id.btnModeNatural);
        btnModeSleeping = findViewById(R.id.btnModeSleeping);
        rowFanTimer = findViewById(R.id.rowFanTimer);
        ivTimerIcon = findViewById(R.id.ivTimerIcon);
        tvTimerVal = findViewById(R.id.tvTimerVal);
        btnTimerCancel = findViewById(R.id.btnTimerCancel);

        btnLightOn = findViewById(R.id.btnLightOn);
        btnLightOff = findViewById(R.id.btnLightOff);
        seekColorTemp = findViewById(R.id.seekColorTemp);
        tvCtVal = findViewById(R.id.tvCtVal);
        btnPresetYellow = findViewById(R.id.btnPresetYellow);
        btnPresetNeutral = findViewById(R.id.btnPresetNeutral);
        btnPresetWhite = findViewById(R.id.btnPresetWhite);
        btnPresetNight = findViewById(R.id.btnPresetNight);
        seekBrightness = findViewById(R.id.seekBrightness);
        tvBrightnessVal = findViewById(R.id.tvBrightnessVal);
        rowLightTimer = findViewById(R.id.rowLightTimer);
        seekLightTimer = findViewById(R.id.seekLightTimer);
        tvLightTimerVal = findViewById(R.id.tvLightTimerVal);
        cardRgbEntry = findViewById(R.id.cardRgbEntry);

        colorWheelView = findViewById(R.id.colorWheelView);
        tvRgbHex = findViewById(R.id.tvRgbHex);
        btnRgbAutoColor = findViewById(R.id.btnRgbAutoColor);
        btnRgbMeteor = findViewById(R.id.btnRgbMeteor);
        btnRgbAux = findViewById(R.id.btnRgbAux);

        llDevicesContainer = findViewById(R.id.llDevicesContainer);
        llShortcutsContainer = findViewById(R.id.llShortcutsContainer);
        swShortcutOpenApp = findViewById(R.id.swShortcutOpenApp);
        cardExactAlarmWarning = findViewById(R.id.cardExactAlarmWarning);
        tvSchedulesEmpty = findViewById(R.id.tvSchedulesEmpty);
        llSchedulesContainer = findViewById(R.id.llSchedulesContainer);

        etSettingName = findViewById(R.id.etSettingName);
        etSettingLocation = findViewById(R.id.etSettingLocation);
        etSettingAdvAddr = findViewById(R.id.etSettingAdvAddr);
        rvTimerPresets = findViewById(R.id.rvTimerPresets);
        rvTimerPresets.setLayoutManager(new LinearLayoutManager(this));
        presetAdapter = new TimerPresetAdapter();
        rvTimerPresets.setAdapter(presetAdapter);
        presetTouchHelper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0) {
            @Override
            public boolean isLongPressDragEnabled() {
                return true;
            }

            @Override
            public boolean isItemViewSwipeEnabled() {
                return false;
            }

            @Override
            public boolean onMove(
                    @NonNull RecyclerView recyclerView,
                    @NonNull RecyclerView.ViewHolder viewHolder,
                    @NonNull RecyclerView.ViewHolder target) {
                int from = viewHolder.getAdapterPosition();
                int to = target.getAdapterPosition();
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) {
                    return false;
                }
                presetAdapter.moveItem(from, to);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
            }

            @Override
            public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
                super.onSelectedChanged(viewHolder, actionState);
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
                    View focused = getCurrentFocus();
                    if (focused != null) {
                        focused.clearFocus();
                    }
                    viewHolder.itemView.setAlpha(0.9f);
                    viewHolder.itemView.setScaleX(1.02f);
                    viewHolder.itemView.setScaleY(1.02f);
                }
            }

            @Override
            public void clearView(
                    @NonNull RecyclerView recyclerView,
                    @NonNull RecyclerView.ViewHolder viewHolder) {
                super.clearView(recyclerView, viewHolder);
                viewHolder.itemView.setAlpha(1f);
                viewHolder.itemView.setScaleX(1f);
                viewHolder.itemView.setScaleY(1f);
                saveValidPresetsSilently();
            }
        });
        presetTouchHelper.attachToRecyclerView(rvTimerPresets);
        swVisReversal = findViewById(R.id.swVisReversal);
        swVisTimer = findViewById(R.id.swVisTimer);
        swVisShake = findViewById(R.id.swVisShake);
        swVisRgb = findViewById(R.id.swVisRgb);
        swVisAux = findViewById(R.id.swVisAux);
        swNotifyRestart = findViewById(R.id.swNotifyRestart);
        swNotifySchedule = findViewById(R.id.swNotifySchedule);
        btnThemeDark = findViewById(R.id.btnThemeDark);
        btnThemeLight = findViewById(R.id.btnThemeLight);
        btnThemeSystem = findViewById(R.id.btnThemeSystem);
        btnDur600 = findViewById(R.id.btnDur600);
        btnDur900 = findViewById(R.id.btnDur900);
        btnDur1200 = findViewById(R.id.btnDur1200);
        btnDur2000 = findViewById(R.id.btnDur2000);
    }

    private void wireEvents() {
        btnTopLeft.setOnClickListener(v -> {
            if (currentScreen == SCREEN_REMOTE) {
                navigateTo(SCREEN_DEVICES);
            } else {
                handleBackAction();
            }
        });
        btnTopSchedules.setOnClickListener(v -> {
            if (currentScreen != SCREEN_SCHEDULES) {
                navigateTo(SCREEN_SCHEDULES);
            }
        });
        btnTopShortcuts.setOnClickListener(v -> {
            if (currentScreen != SCREEN_SHORTCUTS) {
                navigateTo(SCREEN_SHORTCUTS);
            }
        });
        btnTopSettings.setOnClickListener(v -> {
            if (currentScreen != SCREEN_SETTINGS) {
                navigateTo(SCREEN_SETTINGS);
            }
        });

        btnFixBle.setOnClickListener(v -> fixBleReadiness());
        findViewById(R.id.btnPair).setOnClickListener(v -> dispatch(CommandDispatcher.CMD_PAIR, null));
        findViewById(R.id.btnPairHelp).setOnClickListener(v -> showPairHelpDialog());
        findViewById(R.id.btnUnpair).setOnClickListener(v -> dispatch(CommandDispatcher.CMD_UNPAIR, null));
        findViewById(R.id.btnMasterOff).setOnClickListener(v -> dispatch(CommandDispatcher.CMD_ALL_OFF, null));
        btnHeroAux.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_AUX_LIGHT, null));

        btnFanOn.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_FAN_ON, null));
        btnFanOff.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_FAN_OFF, null));
        rowFanRestart.setOnClickListener(v -> {
            FanDevice active = prefs.getActiveDevice();
            if (active.restarting) {
                dispatch(CommandDispatcher.CMD_FAN_RESTART_CANCEL, null);
            } else {
                dispatch(CommandDispatcher.CMD_FAN_RESTART, null);
            }
        });
        findViewById(R.id.btnSpeedDown).setOnClickListener(v -> dispatch(CommandDispatcher.CMD_FAN_SPEED_DOWN, null));
        findViewById(R.id.btnSpeedUp).setOnClickListener(v -> dispatch(CommandDispatcher.CMD_FAN_SPEED_UP, null));

        seekSpeed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                tvSpeedVal.setText(String.valueOf(progress + 1));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                if (!isBindingUi) {
                    dispatch(CommandDispatcher.CMD_FAN_SPEED, String.valueOf(bar.getProgress() + 1));
                }
            }
        });

        btnModeShake.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_FAN_SHAKE, null));
        btnModeReversal.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_FAN_REVERSAL, null));
        btnModeNormal.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_FAN_MODE, "0"));
        btnModeNatural.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_FAN_MODE, "1"));
        btnModeSleeping.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_FAN_MODE, "2"));
        rowFanTimer.setOnClickListener(v -> showTimerDialog());
        btnTimerCancel.setOnClickListener(v -> {
            dispatch(CommandDispatcher.CMD_TIMER_CANCEL, null);
            Toast.makeText(this, R.string.timer_cancelled_toast, Toast.LENGTH_SHORT).show();
        });

        btnLightOn.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_LIGHT_ON, null));
        btnLightOff.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_LIGHT_OFF, null));
        btnPresetYellow.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_LIGHT_PRESET, "0"));
        btnPresetNeutral.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_LIGHT_PRESET, "1"));
        btnPresetWhite.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_LIGHT_PRESET, "2"));
        btnPresetNight.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_LIGHT_PRESET, "3"));

        seekColorTemp.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                tvCtVal.setText(String.valueOf(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                if (!isBindingUi) {
                    dispatch(CommandDispatcher.CMD_LIGHT_CT, String.valueOf(bar.getProgress()));
                }
            }
        });

        seekBrightness.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                tvBrightnessVal.setText(String.valueOf(progress + 10));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                if (!isBindingUi) {
                    dispatch(CommandDispatcher.CMD_LIGHT_BRIGHTNESS, String.valueOf(bar.getProgress() + 10));
                }
            }
        });

        seekLightTimer.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                tvLightTimerVal.setText(progress <= 0
                        ? getString(R.string.timer_off)
                        : getString(R.string.timer_minutes_unit, progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                if (!isBindingUi) {
                    dispatch(CommandDispatcher.CMD_FAN_TIMER, String.valueOf(bar.getProgress()));
                }
            }
        });

        cardRgbEntry.setOnClickListener(v -> navigateTo(SCREEN_RGB));
        colorWheelView.setOnColorSelectedListener((hexRgb, isFinal) -> {
            tvRgbHex.setText(getString(R.string.rgb_hex_label, hexRgb.toUpperCase(Locale.US)));
            if (isFinal) {
                dispatch(CommandDispatcher.CMD_RGB, hexRgb);
            }
        });
        btnRgbAutoColor.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_AUTO_COLOR, null));
        btnRgbMeteor.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_METEOR, null));
        btnRgbAux.setOnClickListener(v -> dispatch(CommandDispatcher.CMD_AUX_LIGHT, null));

        findViewById(R.id.btnAddDevice).setOnClickListener(v -> showAddOrEditDeviceDialog(null));
        findViewById(R.id.btnCopyAdvAddr).setOnClickListener(v -> {
            String hex = etSettingAdvAddr.getText().toString().trim();
            copyToClipboard("Beacon ID", hex);
            Toast.makeText(this, R.string.settings_id_copied, Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.btnSaveDeviceSettings).setOnClickListener(v -> saveActiveDeviceSettings());
        findViewById(R.id.btnAddTimerPreset).setOnClickListener(v -> {
            int newPos = presetAdapter.addEmptyItem();
            rvTimerPresets.post(() -> {
                RecyclerView.ViewHolder vh = rvTimerPresets.findViewHolderForAdapterPosition(newPos);
                if (vh instanceof TimerPresetAdapter.VH) {
                    ((TimerPresetAdapter.VH) vh).etMinutes.requestFocus();
                }
            });
        });
        findViewById(R.id.btnSaveTimerPresets).setOnClickListener(v -> saveTimerPresetsFromUi());

        View.OnClickListener visToggleListener = v -> saveVisibilityToggles();
        swVisReversal.setOnClickListener(visToggleListener);
        swVisTimer.setOnClickListener(visToggleListener);
        swVisShake.setOnClickListener(visToggleListener);
        swVisRgb.setOnClickListener(visToggleListener);
        swVisAux.setOnClickListener(visToggleListener);

        swNotifyRestart.setOnClickListener(v -> {
            boolean enabled = swNotifyRestart.isChecked();
            prefs.setNotifyRestartEnabled(enabled);
            if (enabled) requestNotificationPermissionIfNeeded();
        });
        swNotifySchedule.setOnClickListener(v -> {
            boolean enabled = swNotifySchedule.isChecked();
            prefs.setNotifyScheduleEnabled(enabled);
            if (enabled) requestNotificationPermissionIfNeeded();
        });

        findViewById(R.id.btnGrantExactAlarm).setOnClickListener(v ->
                startActivity(FanScheduler.buildExactAlarmSettingsIntent(this)));
        findViewById(R.id.btnGrantExactAlarmRemote).setOnClickListener(v ->
                startActivity(FanScheduler.buildExactAlarmSettingsIntent(this)));
        findViewById(R.id.btnAddSchedule).setOnClickListener(v -> showAddOrEditScheduleDialog(null));

        btnThemeDark.setOnClickListener(v -> {
            prefs.setThemeMode(SmartFanPrefs.THEME_DARK);
            recreate();
        });
        btnThemeLight.setOnClickListener(v -> {
            prefs.setThemeMode(SmartFanPrefs.THEME_LIGHT);
            recreate();
        });
        btnThemeSystem.setOnClickListener(v -> {
            prefs.setThemeMode(SmartFanPrefs.THEME_SYSTEM);
            recreate();
        });

        btnDur600.setOnClickListener(v -> setBurstDuration(600));
        btnDur900.setOnClickListener(v -> setBurstDuration(900));
        btnDur1200.setOnClickListener(v -> setBurstDuration(1200));
        btnDur2000.setOnClickListener(v -> setBurstDuration(2000));

        findViewById(R.id.btnExportBackup).setOnClickListener(v -> showExportBackupDialog());
        findViewById(R.id.btnImportBackup).setOnClickListener(v -> showImportBackupDialog());
        findViewById(R.id.btnApiDocs).setOnClickListener(v -> showApiDocsDialog());
    }

    private void setupBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackAction();
            }
        });
    }

    private void handleBackAction() {
        if (!backStack.isEmpty()) {
            int prev = backStack.pop();
            showScreen(prev, false);
        } else if (currentScreen != SCREEN_REMOTE) {
            showScreen(SCREEN_REMOTE, false);
        } else {
            finish();
        }
    }

    private void navigateTo(int targetScreen) {
        if (targetScreen == currentScreen) {
            return;
        }
        backStack.push(currentScreen);
        showScreen(targetScreen, false);
    }

    private void showScreen(int screen, boolean clearStack) {
        if (clearStack) {
            backStack.clear();
        }
        currentScreen = screen;
        screenRemote.setVisibility(screen == SCREEN_REMOTE ? View.VISIBLE : View.GONE);
        screenDevices.setVisibility(screen == SCREEN_DEVICES ? View.VISIBLE : View.GONE);
        screenShortcuts.setVisibility(screen == SCREEN_SHORTCUTS ? View.VISIBLE : View.GONE);
        screenSettings.setVisibility(screen == SCREEN_SETTINGS ? View.VISIBLE : View.GONE);
        screenSchedules.setVisibility(screen == SCREEN_SCHEDULES ? View.VISIBLE : View.GONE);
        screenRgb.setVisibility(screen == SCREEN_RGB ? View.VISIBLE : View.GONE);

        btnTopLeft.setImageResource(screen == SCREEN_REMOTE ? R.drawable.ic_devices : R.drawable.ic_back);
        btnTopLeft.setContentDescription(getString(screen == SCREEN_REMOTE ? R.string.cd_devices : R.string.cd_back));
        refreshActiveScreen();
    }

    private void refreshActiveScreen() {
        FanDevice active = prefs.getActiveDevice();
        if (currentScreen == SCREEN_REMOTE) {
            tvTopTitle.setText(active.name);
            tvTopSubtitle.setText(active.location);
            tvTopSubtitle.setVisibility(View.VISIBLE);
            bindRemote(active);
        } else if (currentScreen == SCREEN_DEVICES) {
            tvTopTitle.setText(R.string.title_devices);
            tvTopSubtitle.setVisibility(View.GONE);
            bindDevicesList(active);
        } else if (currentScreen == SCREEN_SHORTCUTS) {
            tvTopTitle.setText(R.string.title_shortcuts);
            tvTopSubtitle.setText(active.name);
            tvTopSubtitle.setVisibility(View.VISIBLE);
            bindShortcutsList(active);
        } else if (currentScreen == SCREEN_SCHEDULES) {
            tvTopTitle.setText(R.string.title_schedules);
            tvTopSubtitle.setText(active.name);
            tvTopSubtitle.setVisibility(View.VISIBLE);
            bindSchedules(active);
        } else if (currentScreen == SCREEN_SETTINGS) {
            tvTopTitle.setText(R.string.title_settings);
            tvTopSubtitle.setText(active.name);
            tvTopSubtitle.setVisibility(View.VISIBLE);
            bindSettings(active);
        } else if (currentScreen == SCREEN_RGB) {
            tvTopTitle.setText(R.string.title_rgb);
            tvTopSubtitle.setText(active.name);
            tvTopSubtitle.setVisibility(View.VISIBLE);
            bindRgb(active);
        }
    }

    private void bindRemote(FanDevice d) {
        isBindingUi = true;
        try {
            String lightState = d.lightOn ? (d.brightness + "%") : getString(R.string.hero_state_off);
            long remMs = d.restarting ? (d.restartResumeAtMs - System.currentTimeMillis()) : 0L;
            if (d.restarting && remMs > 0L) {
                int sec = (int) Math.max(1L, (remMs + 999L) / 1000L);
                tvHeroStatus.setText(getString(R.string.hero_restarting_fmt, sec, lightState));
                tvFanRestartLabel.setText(getString(R.string.fan_restarting_fmt, sec, d.restartTargetSpeed));
                tvFanRestartAction.setText(R.string.fan_restart_cancel_btn);
                tvFanRestartAction.setTextColor(ContextCompat.getColor(this, R.color.sf_danger));
                ivFanRestartIcon.setColorFilter(ContextCompat.getColor(this, R.color.sf_danger));
                startRestartTicker();
            } else {
                String fanState = d.fanOn ? getString(R.string.hero_fan_on_spd, d.speed) : getString(R.string.hero_state_off);
                tvHeroStatus.setText(getString(R.string.hero_status_fmt, fanState, lightState));
                tvFanRestartLabel.setText(R.string.btn_fan_restart);
                tvFanRestartAction.setText(R.string.fan_restart_hint);
                tvFanRestartAction.setTextColor(ContextCompat.getColor(this, R.color.sf_accent));
                ivFanRestartIcon.setColorFilter(ContextCompat.getColor(this, R.color.sf_accent));
                stopRestartTicker();
                if (d.restarting) {
                    final String devId = d.id;
                    restartTickerHandler.post(() -> CommandDispatcher.completeFanRestart(MainActivity.this, devId));
                }
            }

            ivFanHero.setColorFilter(ContextCompat.getColor(
                    this, d.fanOn ? R.color.sf_fan_blade_on : R.color.sf_fan_blade_off));
            updateFanAnimation(d.fanOn, d.speed, d.reversal);

            btnHeroAux.setVisibility(d.showAuxLight ? View.VISIBLE : View.GONE);
            ivHeroAux.setColorFilter(ContextCompat.getColor(
                    this, d.auxLightOn ? R.color.sf_accent : R.color.sf_text_secondary));

            boolean lightOnly = d.isLightOnly();
            cardFan.setVisibility(lightOnly ? View.GONE : View.VISIBLE);
            rowLightTimer.setVisibility(lightOnly ? View.VISIBLE : View.GONE);
            cardRgbEntry.setVisibility(d.showRgb ? View.VISIBLE : View.GONE);

            styleTogglePair(btnFanOn, btnFanOff, d.fanOn);
            seekSpeed.setProgress(ISoundTekProtocol.clamp(d.speed, 1, 6) - 1);
            tvSpeedVal.setText(String.valueOf(d.speed));

            btnModeShake.setVisibility(d.showShake ? View.VISIBLE : View.GONE);
            btnModeReversal.setVisibility(d.showReversal ? View.VISIBLE : View.GONE);
            rowFanTimer.setVisibility(d.showTimer ? View.VISIBLE : View.GONE);

            stylePillButton(btnModeShake, d.shake);
            stylePillButton(btnModeReversal, d.reversal);
            stylePillButton(btnModeNormal, d.mode == FanDevice.MODE_NORMAL);
            stylePillButton(btnModeNatural, d.mode == FanDevice.MODE_NATURAL);
            stylePillButton(btnModeSleeping, d.mode == FanDevice.MODE_SLEEPING);

            bindTimerRow();

            styleTogglePair(btnLightOn, btnLightOff, d.lightOn);
            seekColorTemp.setProgress(ISoundTekProtocol.clamp(d.colorTemp, 0, 100));
            tvCtVal.setText(String.valueOf(d.colorTemp));

            stylePillButton(btnPresetYellow, d.lightMode == FanDevice.LIGHT_MODE_YELLOW);
            stylePillButton(btnPresetNeutral, d.lightMode == FanDevice.LIGHT_MODE_NEUTRAL);
            stylePillButton(btnPresetWhite, d.lightMode == FanDevice.LIGHT_MODE_WHITE);
            stylePillButton(btnPresetNight, d.lightMode == FanDevice.LIGHT_MODE_NIGHT);

            seekBrightness.setProgress(ISoundTekProtocol.clamp(d.brightness, 10, 100) - 10);
            tvBrightnessVal.setText(String.valueOf(d.brightness));

            seekLightTimer.setProgress(ISoundTekProtocol.clamp(d.timerMinutes, 0, 60));
            tvLightTimerVal.setText(d.timerMinutes <= 0
                    ? getString(R.string.timer_off)
                    : getString(R.string.timer_minutes_unit, d.timerMinutes));
        } finally {
            isBindingUi = false;
        }
    }

    private void bindRgb(FanDevice d) {
        colorWheelView.setHexColor(d.rgbHex);
        tvRgbHex.setText(getString(R.string.rgb_hex_label, d.rgbHex.toUpperCase(Locale.US)));
        stylePillButton(btnRgbAutoColor, d.autoColor);
        stylePillButton(btnRgbMeteor, d.meteor);
        stylePillButton(btnRgbAux, d.auxLightOn);
    }

    private void bindDevicesList(FanDevice active) {
        llDevicesContainer.removeAllViews();
        List<FanDevice> devices = prefs.getDevices();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (FanDevice d : devices) {
            View card = inflater.inflate(R.layout.item_device_card, llDevicesContainer, false);
            TextView tvName = card.findViewById(R.id.tvDeviceItemName);
            TextView tvActive = card.findViewById(R.id.tvDeviceItemActive);
            TextView tvMeta = card.findViewById(R.id.tvDeviceItemMeta);
            TextView tvState = card.findViewById(R.id.tvDeviceItemState);
            Button btnEdit = card.findViewById(R.id.btnDeviceItemEdit);
            Button btnDelete = card.findViewById(R.id.btnDeviceItemDelete);

            tvName.setText(d.name);
            tvActive.setVisibility(d.id.equals(active.id) ? View.VISIBLE : View.GONE);
            tvMeta.setText(d.location + " • " + getString(R.string.device_id_label, d.advAddr.toUpperCase(Locale.US)));

            String fanTxt = d.fanOn ? getString(R.string.hero_fan_on_spd, d.speed) : getString(R.string.hero_state_off);
            String lightTxt = d.lightOn ? (d.brightness + "%") : getString(R.string.hero_state_off);
            tvState.setText(getString(R.string.hero_status_fmt, fanTxt, lightTxt));

            card.setOnClickListener(v -> {
                CommandDispatcher.execute(this, d.id, CommandDispatcher.CMD_SELECT_DEVICE, d.id);
                ShortcutHelper.updateDynamicShortcuts(this, prefs.getActiveDevice());
                showScreen(SCREEN_REMOTE, true);
            });
            btnEdit.setOnClickListener(v -> showAddOrEditDeviceDialog(d));
            btnDelete.setVisibility(devices.size() > 1 ? View.VISIBLE : View.GONE);
            btnDelete.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setMessage(getString(R.string.device_delete_confirm, d.name))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.device_delete, (dlg, which) -> {
                        prefs.deleteDevice(d.id);
                        CommandDispatcher.notifyStateChanged(this, prefs.getActiveDevice());
                        refreshActiveScreen();
                    })
                    .show());

            llDevicesContainer.addView(card);
        }
    }

    private void bindShortcutsList(FanDevice active) {
        llShortcutsContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (ShortcutHelper.ShortcutPreset p : ShortcutHelper.getAvailablePresets()) {
            View row = inflater.inflate(R.layout.item_shortcut_card, llShortcutsContainer, false);
            ImageView iv = row.findViewById(R.id.ivShortcutItemIcon);
            TextView tv = row.findViewById(R.id.tvShortcutItemTitle);
            Button btnPin = row.findViewById(R.id.btnShortcutItemPin);

            iv.setImageResource(p.iconRes);
            tv.setText(p.titleRes);
            View.OnClickListener pinAction = v -> ShortcutHelper.pinShortcut(
                    this, active, p, swShortcutOpenApp != null && swShortcutOpenApp.isChecked());
            row.setOnClickListener(pinAction);
            btnPin.setOnClickListener(pinAction);
            llShortcutsContainer.addView(row);
        }
    }

    private void bindTimerRow() {
        if (tvTimerVal == null) return;
        long endAt = prefs.getTimerEndAtMs();
        long remMs = endAt - System.currentTimeMillis();
        if (endAt > 0L && remMs > 0L) {
            String formatted = formatCountdown(remMs);
            String triggerTime = formatTriggerAtMs(endAt);
            boolean isOn = "on".equals(prefs.getTimerAction());
            tvTimerVal.setText(getString(
                    isOn ? R.string.timer_status_on_fmt : R.string.timer_status_off_fmt,
                    formatted, triggerTime));
            tvTimerVal.setTextColor(ContextCompat.getColor(this, isOn ? R.color.sf_accent : R.color.sf_amber));
            ivTimerIcon.setColorFilter(ContextCompat.getColor(this, isOn ? R.color.sf_accent : R.color.sf_amber));
            btnTimerCancel.setVisibility(View.VISIBLE);
            startTimerTicker();
        } else {
            tvTimerVal.setText(R.string.timer_off);
            tvTimerVal.setTextColor(ContextCompat.getColor(this, R.color.sf_text_secondary));
            ivTimerIcon.setColorFilter(ContextCompat.getColor(this, R.color.sf_text_secondary));
            btnTimerCancel.setVisibility(View.GONE);
            stopTimerTicker();
            if (endAt > 0L) {
                timerTickerHandler.post(() -> CommandDispatcher.executeTimerTrigger(MainActivity.this));
            }
        }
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

    private static String formatTriggerAtFromNow(int minutes) {
        return formatTriggerAtMs(System.currentTimeMillis() + minutes * 60_000L);
    }

    private static String formatTriggerAtMs(long epochMs) {
        return java.time.Instant.ofEpochMilli(epochMs)
                .atZone(java.time.ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
    }

    private void bindSettings(FanDevice d) {
        isBindingUi = true;
        try {
            etSettingName.setText(d.name);
            etSettingLocation.setText(d.location);
            etSettingAdvAddr.setText(d.advAddr);

            presetAdapter.setPresets(prefs.getTimerPresets());

            swVisReversal.setChecked(d.showReversal);
            swVisTimer.setChecked(d.showTimer);
            swVisShake.setChecked(d.showShake);
            swVisRgb.setChecked(d.showRgb);
            swVisAux.setChecked(d.showAuxLight);
            swNotifyRestart.setChecked(prefs.isNotifyRestartEnabled());
            swNotifySchedule.setChecked(prefs.isNotifyScheduleEnabled());

            int theme = prefs.getThemeMode();
            stylePillButton(btnThemeDark, theme == SmartFanPrefs.THEME_DARK);
            stylePillButton(btnThemeLight, theme == SmartFanPrefs.THEME_LIGHT);
            stylePillButton(btnThemeSystem, theme == SmartFanPrefs.THEME_SYSTEM);

            int dur = prefs.getAdvDurationMs();
            stylePillButton(btnDur600, dur == 600);
            stylePillButton(btnDur900, dur == 900);
            stylePillButton(btnDur1200, dur == 1200);
            stylePillButton(btnDur2000, dur == 2000);
        } finally {
            isBindingUi = false;
        }
    }

    private void dispatch(String action, String value) {
        FanDevice active = prefs.getActiveDevice();
        CommandDispatcher.execute(this, active.id, action, value);
    }

    private void saveActiveDeviceSettings() {
        FanDevice d = prefs.getActiveDevice();
        String name = etSettingName.getText().toString().trim();
        String location = etSettingLocation.getText().toString().trim();
        String addr = etSettingAdvAddr.getText().toString().trim().toLowerCase(Locale.US);
        if (!ISoundTekProtocol.isValidAdvAddr(addr)) {
            Toast.makeText(this, R.string.settings_invalid_id, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!TextUtils.isEmpty(name)) {
            d.name = name;
        }
        if (!TextUtils.isEmpty(location)) {
            d.location = location;
        }
        d.advAddr = addr;
        prefs.updateDevice(d);
        CommandDispatcher.notifyStateChanged(this, d);
        ShortcutHelper.updateDynamicShortcuts(this, d);
        Toast.makeText(this, R.string.settings_device_saved, Toast.LENGTH_SHORT).show();
        refreshActiveScreen();
    }

    private void saveVisibilityToggles() {
        if (isBindingUi) {
            return;
        }
        FanDevice d = prefs.getActiveDevice();
        d.showReversal = swVisReversal.isChecked();
        d.showTimer = swVisTimer.isChecked();
        d.showShake = swVisShake.isChecked();
        d.showRgb = swVisRgb.isChecked();
        d.showAuxLight = swVisAux.isChecked();
        prefs.updateDevice(d);
        CommandDispatcher.notifyStateChanged(this, d);
    }

    private void setBurstDuration(int ms) {
        prefs.setAdvDurationMs(ms);
        refreshActiveScreen();
    }

    private void saveValidPresetsSilently() {
        if (presetAdapter == null) {
            return;
        }
        List<Integer> values = new ArrayList<>();
        for (PresetItem item : presetAdapter.getItems()) {
            int mins = parseMinutesString(item.text);
            if (mins < 1) {
                return;
            }
            values.add(mins);
        }
        if (!values.isEmpty()) {
            prefs.setTimerPresets(values);
            WearDataLayerManager.syncStateAsync(this);
        }
    }

    private void saveTimerPresetsFromUi() {
        List<PresetItem> items = presetAdapter.getItems();
        List<Integer> values = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            int mins = parseMinutesString(items.get(i).text);
            if (mins < 1) {
                RecyclerView.ViewHolder vh = rvTimerPresets.findViewHolderForAdapterPosition(i);
                if (vh instanceof TimerPresetAdapter.VH) {
                    ((TimerPresetAdapter.VH) vh).etMinutes.requestFocus();
                }
                Toast.makeText(this, R.string.timer_custom_invalid, Toast.LENGTH_SHORT).show();
                return;
            }
            values.add(mins);
        }
        if (values.isEmpty()) {
            Toast.makeText(this, R.string.settings_timer_presets_min_one, Toast.LENGTH_SHORT).show();
            return;
        }
        prefs.setTimerPresets(values);
        WearDataLayerManager.syncStateAsync(this);
        Toast.makeText(this, R.string.settings_presets_saved, Toast.LENGTH_SHORT).show();
        bindSettings(prefs.getActiveDevice());
    }

    private int parseMinutesField(EditText field) {
        if (field == null) return -1;
        return parseMinutesString(field.getText().toString());
    }

    private static int parseMinutesString(String raw) {
        if (raw == null) return -1;
        try {
            int val = Integer.parseInt(raw.trim());
            return (val >= 1 && val <= 1440) ? val : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    private void showTimerDialog() {
        FanDevice active = prefs.getActiveDevice();
        float dp = getResources().getDisplayMetrics().density;
        int pad16 = (int) (16 * dp);
        int pad12 = (int) (12 * dp);
        int pad8 = (int) (8 * dp);

        final String[] selectedAction = {
                prefs.isTimerActive() ? prefs.getTimerAction() : (active.fanOn ? "off" : "on")
        };

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad16, pad12, pad16, pad8);
        scroll.addView(root);

        TextView tvActionLabel = new TextView(this);
        tvActionLabel.setText(R.string.timer_action_label);
        tvActionLabel.setTextColor(ContextCompat.getColor(this, R.color.sf_text_secondary));
        tvActionLabel.setTextSize(13f);
        root.addView(tvActionLabel);

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionRowLp.setMargins(0, pad8, 0, pad12);
        actionRow.setLayoutParams(actionRowLp);

        Button btnActOff = new Button(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnActOff.setText(R.string.timer_action_off);
        LinearLayout.LayoutParams btnOffLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        btnOffLp.setMarginEnd(pad8 / 2);
        btnActOff.setLayoutParams(btnOffLp);

        Button btnActOn = new Button(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnActOn.setText(R.string.timer_action_on);
        LinearLayout.LayoutParams btnOnLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        btnOnLp.setMarginStart(pad8 / 2);
        btnActOn.setLayoutParams(btnOnLp);

        Runnable refreshActionButtons = () -> {
            boolean isOff = "off".equals(selectedAction[0]);
            styleDialogPillButton(btnActOff, isOff);
            styleDialogPillButton(btnActOn, !isOff);
        };
        refreshActionButtons.run();

        btnActOff.setOnClickListener(v -> {
            selectedAction[0] = "off";
            refreshActionButtons.run();
        });
        btnActOn.setOnClickListener(v -> {
            selectedAction[0] = "on";
            refreshActionButtons.run();
        });

        actionRow.addView(btnActOff);
        actionRow.addView(btnActOn);
        root.addView(actionRow);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.timer_dialog_title)
                .setView(scroll)
                .setNegativeButton(R.string.cancel, null);

        if (prefs.isTimerActive()) {
            builder.setNeutralButton(R.string.timer_cancel, (d, w) -> {
                dispatch(CommandDispatcher.CMD_TIMER_CANCEL, null);
                Toast.makeText(this, R.string.timer_cancelled_toast, Toast.LENGTH_SHORT).show();
            });
        }

        final AlertDialog dialog = builder.create();

        int[] presetMins = prefs.getTimerPresets();
        Button[] presetButtons = new Button[presetMins.length];
        int cols = 3;
        for (int rowStart = 0; rowStart < presetMins.length; rowStart += cols) {
            LinearLayout presetsRow = new LinearLayout(this);
            presetsRow.setOrientation(LinearLayout.HORIZONTAL);
            presetsRow.setWeightSum(cols);
            LinearLayout.LayoutParams presetsRowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            presetsRowLp.setMargins(0, 0, 0, rowStart + cols >= presetMins.length ? pad12 : pad8 / 2);
            presetsRow.setLayoutParams(presetsRowLp);

            int rowEnd = Math.min(presetMins.length, rowStart + cols);
            for (int i = rowStart; i < rowEnd; i++) {
                final int mins = presetMins[i];
                Button btn = new Button(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
                btn.setText(getString(R.string.timer_preset_fmt, mins, formatTriggerAtFromNow(mins)));
                btn.setTextSize(12f);
                btn.setMaxLines(2);
                btn.setGravity(Gravity.CENTER);
                btn.setPadding(pad8 / 2, pad8, pad8 / 2, pad8);
                styleDialogPillButton(btn, false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < rowEnd - 1) {
                    lp.setMarginEnd(pad8 / 2);
                }
                btn.setLayoutParams(lp);
                btn.setOnClickListener(v -> {
                    dialog.dismiss();
                    startCountdownTimer(selectedAction[0], mins, false);
                });
                presetButtons[i] = btn;
                presetsRow.addView(btn);
            }
            root.addView(presetsRow);
        }

        TextView tvCustomLabel = new TextView(this);
        tvCustomLabel.setText(R.string.timer_custom);
        tvCustomLabel.setTextColor(ContextCompat.getColor(this, R.color.sf_text_secondary));
        tvCustomLabel.setTextSize(13f);
        root.addView(tvCustomLabel);

        LinearLayout customRow = new LinearLayout(this);
        customRow.setOrientation(LinearLayout.HORIZONTAL);
        customRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams customRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        customRowLp.setMargins(0, pad8 / 2, 0, 0);
        customRow.setLayoutParams(customRowLp);

        EditText etMinutes = new EditText(this);
        etMinutes.setInputType(InputType.TYPE_CLASS_NUMBER);
        etMinutes.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        etMinutes.setHint(R.string.timer_custom_hint);
        etMinutes.setText(String.valueOf(prefs.getTimerCustomMinutes()));
        etMinutes.setSelection(etMinutes.getText().length());
        etMinutes.setSelectAllOnFocus(true);
        etMinutes.setImeOptions(EditorInfo.IME_ACTION_DONE);
        etMinutes.setTextColor(ContextCompat.getColor(this, R.color.sf_text_primary));
        etMinutes.setHintTextColor(ContextCompat.getColor(this, R.color.sf_text_secondary));
        etMinutes.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        customRow.addView(etMinutes);

        Button btnStartCustom = new Button(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnStartCustom.setText(R.string.timer_custom_start);
        styleDialogPillButton(btnStartCustom, true);
        LinearLayout.LayoutParams startLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        startLp.setMarginStart(pad8);
        btnStartCustom.setLayoutParams(startLp);
        customRow.addView(btnStartCustom);
        root.addView(customRow);

        TextView tvPreview = new TextView(this);
        tvPreview.setPadding(0, pad8 / 2, 0, 0);
        tvPreview.setTextSize(12f);
        root.addView(tvPreview);

        Runnable updatePreview = () -> {
            int mins = parseMinutesField(etMinutes);
            if (mins >= 1) {
                tvPreview.setText(getString(R.string.timer_custom_preview_fmt, formatTriggerAtFromNow(mins)));
                tvPreview.setTextColor(ContextCompat.getColor(this, R.color.sf_accent));
                btnStartCustom.setAlpha(1f);
            } else {
                tvPreview.setText(R.string.timer_custom_invalid);
                tvPreview.setTextColor(ContextCompat.getColor(this, R.color.sf_danger));
                btnStartCustom.setAlpha(0.55f);
            }
        };
        updatePreview.run();

        etMinutes.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updatePreview.run();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        Runnable submitCustom = () -> {
            int mins = parseMinutesField(etMinutes);
            if (mins < 1) {
                Toast.makeText(this, R.string.timer_custom_invalid, Toast.LENGTH_SHORT).show();
                return;
            }
            prefs.setTimerCustomMinutes(mins);
            dialog.dismiss();
            startCountdownTimer(selectedAction[0], mins, true);
        };
        btnStartCustom.setOnClickListener(v -> submitCustom.run());
        etMinutes.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitCustom.run();
                return true;
            }
            return false;
        });

        final Runnable refreshPresetTimes = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing()) return;
                for (int i = 0; i < presetMins.length; i++) {
                    presetButtons[i].setText(getString(R.string.timer_preset_fmt, presetMins[i], formatTriggerAtFromNow(presetMins[i])));
                }
                updatePreview.run();
                timerTickerHandler.postDelayed(this, 5000L);
            }
        };
        dialog.setOnDismissListener(d -> timerTickerHandler.removeCallbacks(refreshPresetTimes));

        dialog.show();
        timerTickerHandler.postDelayed(refreshPresetTimes, 5000L);
    }

    private void startCountdownTimer(String action, int minutes, boolean isCustom) {
        String payload = action + ":" + minutes + (isCustom ? ":custom" : "");
        dispatch(CommandDispatcher.CMD_TIMER_SET, payload);
        String label = ("on".equals(action) ? getString(R.string.timer_action_on) : getString(R.string.timer_action_off))
                + " • " + minutes + "m (" + formatTriggerAtFromNow(minutes) + ")";
        Toast.makeText(this, getString(R.string.timer_started_toast, label), Toast.LENGTH_SHORT).show();
    }

    private void styleDialogPillButton(Button btn, boolean active) {
        int activeBg = ContextCompat.getColor(this, R.color.sf_accent_soft);
        int idleBg = ContextCompat.getColor(this, R.color.sf_surface_alt);
        int activeTxt = ContextCompat.getColor(this, R.color.sf_accent);
        int idleTxt = ContextCompat.getColor(this, R.color.sf_text_secondary);

        btn.setBackgroundTintList(ColorStateList.valueOf(active ? activeBg : idleBg));
        btn.setTextColor(active ? activeTxt : idleTxt);
    }

    private void showPairHelpDialog() {
        String msg = getString(R.string.help_pair_title) + "\n"
                + getString(R.string.help_pair_desc) + "\n\n"
                + getString(R.string.help_unpair_title) + "\n"
                + getString(R.string.help_unpair_desc);
        new AlertDialog.Builder(this)
                .setTitle(R.string.help_title)
                .setMessage(msg)
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void showAddOrEditDeviceDialog(FanDevice existing) {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint(R.string.device_name_hint);
        if (existing != null) etName.setText(existing.name);
        container.addView(etName);

        EditText etLoc = new EditText(this);
        etLoc.setHint(R.string.device_location_hint);
        if (existing != null) etLoc.setText(existing.location);
        container.addView(etLoc);

        EditText etAddr = new EditText(this);
        etAddr.setHint(R.string.device_addr_hint);
        if (existing != null) etAddr.setText(existing.advAddr);
        container.addView(etAddr);

        RadioGroup rgType = new RadioGroup(this);
        rgType.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton rbFanLight = new RadioButton(this);
        rbFanLight.setText(R.string.device_type_fanlight);
        RadioButton rbLight = new RadioButton(this);
        rbLight.setText(R.string.device_type_light);
        rgType.addView(rbFanLight);
        rgType.addView(rbLight);
        if (existing != null && existing.isLightOnly()) {
            rbLight.setChecked(true);
        } else {
            rbFanLight.setChecked(true);
        }
        container.addView(rgType);

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? R.string.devices_add : R.string.device_edit)
                .setView(container)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dlg, which) -> {
                    String name = etName.getText().toString().trim();
                    String loc = etLoc.getText().toString().trim();
                    String addr = etAddr.getText().toString().trim().toLowerCase(Locale.US);
                    String type = rbLight.isChecked() ? FanDevice.TYPE_LIGHT : FanDevice.TYPE_FAN_LIGHT;

                    if (TextUtils.isEmpty(name)) {
                        name = getString(R.string.default_device_name);
                    }
                    if (TextUtils.isEmpty(loc)) {
                        loc = getString(R.string.default_device_location);
                    }
                    if (!TextUtils.isEmpty(addr) && !ISoundTekProtocol.isValidAdvAddr(addr)) {
                        Toast.makeText(this, R.string.settings_invalid_id, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (existing == null) {
                        FanDevice created = FanDevice.createDefault(name, loc, type, addr);
                        prefs.addDevice(created, true);
                        CommandDispatcher.notifyStateChanged(this, created);
                        showScreen(SCREEN_REMOTE, true);
                    } else {
                        existing.name = name;
                        existing.location = loc;
                        existing.productType = type;
                        if (!TextUtils.isEmpty(addr)) {
                            existing.advAddr = addr;
                        }
                        prefs.updateDevice(existing);
                        CommandDispatcher.notifyStateChanged(this, prefs.getActiveDevice());
                        refreshActiveScreen();
                    }
                })
                .show();
    }

    private void showExportBackupDialog() {
        String json = prefs.exportBackupJson();
        copyToClipboard("SmartFan Backup", json);
        Toast.makeText(this, R.string.backup_copied, Toast.LENGTH_SHORT).show();
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_export_backup)
                .setMessage(json)
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private void showImportBackupDialog() {
        EditText et = new EditText(this);
        et.setHint(R.string.backup_import_hint);
        et.setMinLines(4);
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_import_backup)
                .setView(et)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    boolean ok = prefs.importBackupJson(et.getText().toString().trim());
                    Toast.makeText(this, ok ? R.string.backup_import_ok : R.string.backup_import_fail, Toast.LENGTH_SHORT).show();
                    if (ok) {
                        CommandDispatcher.notifyStateChanged(this, prefs.getActiveDevice());
                        recreate();
                    }
                })
                .show();
    }

    private void showApiDocsDialog() {
        String docs = getString(R.string.api_docs_body);
        new AlertDialog.Builder(this)
                .setTitle(R.string.btn_api_docs)
                .setMessage(docs)
                .setNeutralButton(R.string.btn_copy, (d, w) -> {
                    copyToClipboard("SmartFan API", docs);
                    Toast.makeText(this, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton(R.string.close, null)
                .show();
    }

    private void updateExactAlarmWarning() {
        int vis = FanScheduler.canScheduleExactAlarms(this) ? View.GONE : View.VISIBLE;
        if (cardExactAlarmWarningRemote != null) {
            cardExactAlarmWarningRemote.setVisibility(vis);
        }
        if (cardExactAlarmWarning != null) {
            cardExactAlarmWarning.setVisibility(vis);
        }
    }

    private void updateBleWarning() {
        int ready = BleBeaconTransmitter.getInstance(this).checkReadiness();
        if (ready == BleBeaconTransmitter.ERR_PERMISSION_DENIED) {
            cardBleWarning.setVisibility(View.VISIBLE);
            tvBleWarning.setText(R.string.ble_warning_permission);
        } else if (ready == BleBeaconTransmitter.ERR_BLUETOOTH_OFF) {
            cardBleWarning.setVisibility(View.VISIBLE);
            tvBleWarning.setText(R.string.ble_warning_bt_off);
        } else {
            cardBleWarning.setVisibility(View.GONE);
        }
    }

    private void fixBleReadiness() {
        int ready = BleBeaconTransmitter.getInstance(this).checkReadiness();
        if (ready == BleBeaconTransmitter.ERR_PERMISSION_DENIED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permLauncher.launch(new String[] {
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT
            });
        } else if (ready == BleBeaconTransmitter.ERR_BLUETOOTH_OFF) {
            btEnableLauncher.launch(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
        }
    }

    private void showBleTxIndicator() {
        if (tvBleTxStatus == null || isDestroyed() || isFinishing()) {
            return;
        }
        int dur = prefs.getAdvDurationMs();
        txStatusHandler.removeCallbacks(txStatusHideRunnable);
        tvBleTxStatus.setText(getString(R.string.ble_tx_sending, dur));
        tvBleTxStatus.setVisibility(View.VISIBLE);
        txStatusHandler.postDelayed(txStatusHideRunnable, dur);
    }

    private void hideBleTxIndicator() {
        txStatusHandler.removeCallbacks(txStatusHideRunnable);
        if (tvBleTxStatus != null) {
            tvBleTxStatus.setVisibility(View.GONE);
        }
    }

    private void showBleError(int reasonCode) {
        updateBleWarning();
        if (reasonCode == BleBeaconTransmitter.ERR_BLUETOOTH_OFF) {
            Toast.makeText(this, R.string.err_bluetooth_off, Toast.LENGTH_SHORT).show();
        } else if (reasonCode == BleBeaconTransmitter.ERR_PERMISSION_DENIED) {
            Toast.makeText(this, R.string.err_permission_denied, Toast.LENGTH_SHORT).show();
        } else if (reasonCode == BleBeaconTransmitter.ERR_ADVERTISE_FAILED) {
            Toast.makeText(this, R.string.err_advertise_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void styleTogglePair(Button onBtn, Button offBtn, boolean isOn) {
        int accentBg = ContextCompat.getColor(this, R.color.sf_accent_soft);
        int dangerBg = ContextCompat.getColor(this, R.color.sf_danger_soft);
        onBtn.setBackgroundColor(isOn ? accentBg : 0x00000000);
        offBtn.setBackgroundColor(!isOn ? dangerBg : 0x00000000);
    }

    private void stylePillButton(Button btn, boolean active) {
        int bg = ContextCompat.getColor(this, active ? R.color.sf_accent : R.color.sf_surface_alt);
        int fg = ContextCompat.getColor(this, active ? R.color.sf_on_accent : R.color.sf_text_primary);
        btn.setBackgroundColor(bg);
        btn.setTextColor(fg);
    }

    private void updateFanAnimation(boolean fanOn, int speed, boolean reversal) {
        if (!fanOn) {
            stopFanAnimation();
            return;
        }
        if (animSpinning && animSpeed == speed && animReversal == reversal) {
            return;
        }
        stopFanAnimation();
        float start = ivFanHero.getRotation();
        float end = reversal ? start - 360f : start + 360f;
        long durationMs = Math.max(420L, 2600L - (speed * 350L));

        fanAnimator = ObjectAnimator.ofFloat(ivFanHero, View.ROTATION, start, end);
        fanAnimator.setDuration(durationMs);
        fanAnimator.setRepeatCount(ValueAnimator.INFINITE);
        fanAnimator.setInterpolator(new LinearInterpolator());
        fanAnimator.start();

        animSpinning = true;
        animSpeed = speed;
        animReversal = reversal;
    }

    private void stopFanAnimation() {
        if (fanAnimator != null) {
            fanAnimator.cancel();
            fanAnimator = null;
        }
        animSpinning = false;
    }

    private void copyToClipboard(String label, String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
        }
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

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !NotificationHelper.hasNotificationPermission(this)) {
            permLauncher.launch(new String[] { Manifest.permission.POST_NOTIFICATIONS });
        }
    }

    private void bindSchedules(FanDevice active) {
        cardExactAlarmWarning.setVisibility(FanScheduler.canScheduleExactAlarms(this) ? View.GONE : View.VISIBLE);
        llSchedulesContainer.removeAllViews();
        List<ScheduleRule> schedules = prefs.getSchedules();
        tvSchedulesEmpty.setVisibility(schedules.isEmpty() ? View.VISIBLE : View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);

        for (ScheduleRule rule : schedules) {
            View card = inflater.inflate(R.layout.item_schedule_card, llSchedulesContainer, false);
            TextView tvTime = card.findViewById(R.id.tvScheduleTime);
            TextView tvAction = card.findViewById(R.id.tvScheduleAction);
            TextView tvMeta = card.findViewById(R.id.tvScheduleMeta);
            SwitchMaterial swEnabled = card.findViewById(R.id.swScheduleEnabled);
            ImageButton btnDelete = card.findViewById(R.id.btnScheduleDelete);

            FanDevice dev = prefs.findDeviceByIdOrName(rule.deviceId);
            String actionLabel = CommandDispatcher.formatScheduleActionLabel(this, rule);
            tvTime.setText(rule.formatTime());
            tvAction.setText(actionLabel);

            String meta = dev.name + " • " + formatDaysSummary(rule);
            if (rule.notify) {
                meta += " • " + getString(R.string.notif_badge);
            }
            tvMeta.setText(meta);

            swEnabled.setChecked(rule.enabled);
            swEnabled.setOnClickListener(v -> {
                rule.enabled = swEnabled.isChecked();
                prefs.upsertSchedule(rule);
                FanScheduler.scheduleRule(this, rule);
                CommandDispatcher.notifyStateChanged(this, active);
            });

            card.setOnClickListener(v -> showAddOrEditScheduleDialog(rule));
            btnDelete.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setMessage(getString(R.string.schedule_delete_confirm, rule.formatTime()))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.device_delete, (dlg, which) -> {
                        prefs.deleteSchedule(rule.id);
                        FanScheduler.cancelScheduleAlarm(this, rule.id);
                        CommandDispatcher.notifyStateChanged(this, prefs.getActiveDevice());
                        refreshActiveScreen();
                    })
                    .show());

            llSchedulesContainer.addView(card);
        }
    }

    private String formatDaysSummary(ScheduleRule rule) {
        int mask = rule.daysMask & ScheduleRule.DAYS_EVERY_DAY;
        if (mask == ScheduleRule.DAYS_ONCE) return getString(R.string.schedule_once);
        if (mask == ScheduleRule.DAYS_EVERY_DAY) return getString(R.string.schedule_every_day);
        if (mask == ScheduleRule.DAYS_WEEKDAYS) return getString(R.string.schedule_weekdays);

        int[] dayRes = new int[] {
                R.string.day_sun, R.string.day_mon, R.string.day_tue,
                R.string.day_wed, R.string.day_thu, R.string.day_fri, R.string.day_sat
        };
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((mask & (1 << i)) != 0) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(getString(dayRes[i]));
            }
        }
        return sb.toString();
    }

    private void showAddOrEditScheduleDialog(ScheduleRule existing) {
        float density = getResources().getDisplayMetrics().density;
        int pad = (int) (18 * density);

        ScrollView scroll = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, pad / 2);
        scroll.addView(container);

        TimePicker picker = new TimePicker(this);
        picker.setIs24HourView(true);
        picker.setHour(existing != null ? existing.hour : 22);
        picker.setMinute(existing != null ? existing.minute : 0);
        container.addView(picker);

        List<FanDevice> devices = prefs.getDevices();
        FanDevice active = prefs.getActiveDevice();
        Spinner spDevice = new Spinner(this);
        List<String> deviceLabels = new ArrayList<>();
        int selectedDevIdx = 0;
        String targetDevId = existing != null ? existing.deviceId : active.id;
        for (int i = 0; i < devices.size(); i++) {
            FanDevice d = devices.get(i);
            deviceLabels.add(d.name + " (" + d.location + ")");
            if (d.id.equals(targetDevId)) {
                selectedDevIdx = i;
            }
        }
        spDevice.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, deviceLabels));
        spDevice.setSelection(selectedDevIdx);
        if (devices.size() > 1) {
            TextView tvDevLabel = new TextView(this);
            tvDevLabel.setText(R.string.schedule_device_label);
            tvDevLabel.setPadding(0, (int) (8 * density), 0, (int) (4 * density));
            container.addView(tvDevLabel);
            container.addView(spDevice);
        }

        final String[] actionValues = new String[] {
                ScheduleRule.ACTION_FAN_ON,
                ScheduleRule.ACTION_FAN_OFF,
                ScheduleRule.ACTION_LIGHT_ON,
                ScheduleRule.ACTION_LIGHT_OFF,
                ScheduleRule.ACTION_ALL_OFF
        };
        String[] actionLabels = new String[] {
                getString(R.string.action_fan_on),
                getString(R.string.action_fan_off),
                getString(R.string.action_light_on),
                getString(R.string.action_light_off),
                getString(R.string.action_all_off)
        };
        TextView tvActLabel = new TextView(this);
        tvActLabel.setText(R.string.schedule_action_label);
        tvActLabel.setPadding(0, (int) (10 * density), 0, (int) (4 * density));
        container.addView(tvActLabel);

        Spinner spAction = new Spinner(this);
        spAction.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, actionLabels));
        int actIdx = 0;
        if (existing != null) {
            for (int i = 0; i < actionValues.length; i++) {
                if (actionValues[i].equals(existing.action)) {
                    actIdx = i;
                    break;
                }
            }
        }
        spAction.setSelection(actIdx);
        container.addView(spAction);

        LinearLayout speedBox = new LinearLayout(this);
        speedBox.setOrientation(LinearLayout.VERTICAL);
        TextView tvSpeedLbl = new TextView(this);
        tvSpeedLbl.setText(R.string.schedule_speed_label);
        tvSpeedLbl.setPadding(0, (int) (10 * density), 0, (int) (4 * density));
        speedBox.addView(tvSpeedLbl);

        String[] speedLabels = new String[] {
                getString(R.string.schedule_speed_last),
                getString(R.string.schedule_speed_num, 1),
                getString(R.string.schedule_speed_num, 2),
                getString(R.string.schedule_speed_num, 3),
                getString(R.string.schedule_speed_num, 4),
                getString(R.string.schedule_speed_num, 5),
                getString(R.string.schedule_speed_num, 6)
        };
        Spinner spSpeed = new Spinner(this);
        spSpeed.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, speedLabels));
        spSpeed.setSelection(existing != null ? Math.max(0, Math.min(6, existing.fanSpeed)) : 0);
        speedBox.addView(spSpeed);
        container.addView(speedBox);

        speedBox.setVisibility(ScheduleRule.ACTION_FAN_ON.equals(actionValues[actIdx]) ? View.VISIBLE : View.GONE);
        spAction.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                speedBox.setVisibility(ScheduleRule.ACTION_FAN_ON.equals(actionValues[pos]) ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        TextView tvRepLabel = new TextView(this);
        tvRepLabel.setText(R.string.schedule_repeat_label);
        tvRepLabel.setPadding(0, (int) (12 * density), 0, (int) (6 * density));
        container.addView(tvRepLabel);

        int initialMask = existing != null ? existing.daysMask : ScheduleRule.DAYS_EVERY_DAY;
        final CheckBox[] dayChecks = new CheckBox[7];
        int[] dayRes = new int[] {
                R.string.day_sun, R.string.day_mon, R.string.day_tue,
                R.string.day_wed, R.string.day_thu, R.string.day_fri, R.string.day_sat
        };

        LinearLayout presetRow = new LinearLayout(this);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnOnce = new Button(this);
        btnOnce.setText(R.string.schedule_once);
        btnOnce.setAllCaps(false);
        btnOnce.setTextSize(12f);
        stylePillButton(btnOnce, false);
        Button btnDaily = new Button(this);
        btnDaily.setText(R.string.schedule_every_day);
        btnDaily.setAllCaps(false);
        btnDaily.setTextSize(12f);
        stylePillButton(btnDaily, false);
        Button btnWeekdays = new Button(this);
        btnWeekdays.setText(R.string.schedule_weekdays);
        btnWeekdays.setAllCaps(false);
        btnWeekdays.setTextSize(12f);
        stylePillButton(btnWeekdays, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins((int) (2 * density), 0, (int) (2 * density), 0);
        presetRow.addView(btnOnce, lp);
        presetRow.addView(btnDaily, lp);
        presetRow.addView(btnWeekdays, lp);
        container.addView(presetRow);

        LinearLayout daysRow1 = new LinearLayout(this);
        daysRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout daysRow2 = new LinearLayout(this);
        daysRow2.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 7; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(dayRes[i]);
            cb.setChecked((initialMask & (1 << i)) != 0);
            dayChecks[i] = cb;
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 4) daysRow1.addView(cb, dLp);
            else daysRow2.addView(cb, dLp);
        }
        container.addView(daysRow1);
        container.addView(daysRow2);

        btnOnce.setOnClickListener(v -> applyMaskToChecks(dayChecks, ScheduleRule.DAYS_ONCE));
        btnDaily.setOnClickListener(v -> applyMaskToChecks(dayChecks, ScheduleRule.DAYS_EVERY_DAY));
        btnWeekdays.setOnClickListener(v -> applyMaskToChecks(dayChecks, ScheduleRule.DAYS_WEEKDAYS));

        SwitchMaterial swNotify = new SwitchMaterial(this);
        swNotify.setText(R.string.schedule_notify_opt);
        swNotify.setChecked(existing != null && existing.notify);
        swNotify.setPadding(0, (int) (10 * density), 0, 0);
        swNotify.setOnClickListener(v -> {
            if (swNotify.isChecked()) requestNotificationPermissionIfNeeded();
        });
        container.addView(swNotify);

        new AlertDialog.Builder(this)
                .setTitle(existing == null ? R.string.schedule_add : R.string.schedule_edit)
                .setView(scroll)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, (dlg, which) -> {
                    ScheduleRule rule = existing != null ? existing : new ScheduleRule();
                    if (TextUtils.isEmpty(rule.id)) {
                        rule.id = java.util.UUID.randomUUID().toString();
                    }
                    rule.deviceId = devices.get(spDevice.getSelectedItemPosition()).id;
                    rule.hour = picker.getHour();
                    rule.minute = picker.getMinute();
                    rule.action = actionValues[spAction.getSelectedItemPosition()];
                    rule.fanSpeed = ScheduleRule.ACTION_FAN_ON.equals(rule.action)
                            ? spSpeed.getSelectedItemPosition()
                            : 0;
                    int mask = 0;
                    for (int i = 0; i < 7; i++) {
                        if (dayChecks[i].isChecked()) {
                            mask |= (1 << i);
                        }
                    }
                    rule.daysMask = mask;
                    rule.enabled = true;
                    rule.notify = swNotify.isChecked();

                    prefs.upsertSchedule(rule);
                    FanScheduler.scheduleRule(this, rule);
                    CommandDispatcher.notifyStateChanged(this, prefs.getActiveDevice());
                    refreshActiveScreen();
                })
                .show();
    }

    private void applyMaskToChecks(CheckBox[] checks, int mask) {
        for (int i = 0; i < checks.length; i++) {
            checks[i].setChecked((mask & (1 << i)) != 0);
        }
    }

    private static final class PresetItem {
        String text;

        PresetItem(String text) {
            this.text = text;
        }
    }

    private final class TimerPresetAdapter extends RecyclerView.Adapter<TimerPresetAdapter.VH> {

        private final List<PresetItem> items = new ArrayList<>();

        void setPresets(int[] presets) {
            items.clear();
            if (presets != null) {
                for (int p : presets) {
                    items.add(new PresetItem(String.valueOf(p)));
                }
            }
            notifyDataSetChanged();
        }

        int addEmptyItem() {
            items.add(new PresetItem(""));
            int pos = items.size() - 1;
            notifyItemInserted(pos);
            return pos;
        }

        void moveItem(int from, int to) {
            Collections.swap(items, from, to);
            notifyItemMoved(from, to);
        }

        List<PresetItem> getItems() {
            return items;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_timer_preset, parent, false);
            return new VH(v);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            PresetItem item = items.get(position);
            if (holder.watcher != null) {
                holder.etMinutes.removeTextChangedListener(holder.watcher);
            }
            holder.etMinutes.setText(item.text);
            holder.watcher = new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    item.text = s.toString();
                }

                @Override
                public void afterTextChanged(Editable s) {
                }
            };
            holder.etMinutes.addTextChangedListener(holder.watcher);

            holder.ivDrag.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN && presetTouchHelper != null) {
                    presetTouchHelper.startDrag(holder);
                }
                return false;
            });

            holder.btnRemove.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) {
                    return;
                }
                if (items.size() <= 1) {
                    Toast.makeText(MainActivity.this, R.string.settings_timer_presets_min_one, Toast.LENGTH_SHORT).show();
                    return;
                }
                items.remove(pos);
                notifyItemRemoved(pos);
                saveValidPresetsSilently();
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        final class VH extends RecyclerView.ViewHolder {
            final ImageView ivDrag;
            final EditText etMinutes;
            final ImageButton btnRemove;
            TextWatcher watcher;

            VH(@NonNull View itemView) {
                super(itemView);
                ivDrag = itemView.findViewById(R.id.ivPresetDragHandle);
                etMinutes = itemView.findViewById(R.id.etPresetMinutes);
                btnRemove = itemView.findViewById(R.id.btnPresetRemove);
            }
        }
    }
}
