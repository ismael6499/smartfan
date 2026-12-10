package com.nitsutech.smartfan.shortcut;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import com.nitsutech.smartfan.R;
import com.nitsutech.smartfan.ble.BleBeaconTransmitter;
import com.nitsutech.smartfan.data.FanDevice;
import com.nitsutech.smartfan.data.SmartFanPrefs;
import com.nitsutech.smartfan.engine.CommandDispatcher;
import com.nitsutech.smartfan.ui.MainActivity;

import java.util.Locale;

/**
 * Lightweight translucent activity invoked by pinned Home Screen shortcuts and dynamic launcher shortcuts.
 */
public class ShortcutActionActivity extends Activity {

    public static final String EXTRA_LABEL = "label";
    public static final String EXTRA_OPEN_APP = "open_app";

    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        String device = intent != null ? intent.getStringExtra(CommandDispatcher.EXTRA_DEVICE) : null;
        String action = intent != null ? intent.getStringExtra(CommandDispatcher.EXTRA_ACTION) : null;
        String value = intent != null ? intent.getStringExtra(CommandDispatcher.EXTRA_VALUE) : null;
        String label = intent != null ? intent.getStringExtra(EXTRA_LABEL) : null;
        boolean openApp = intent != null && intent.getBooleanExtra(EXTRA_OPEN_APP, false);

        if (!TextUtils.isEmpty(action)) {
            int ready = BleBeaconTransmitter.getInstance(this).checkReadiness();
            FanDevice result = CommandDispatcher.execute(this, device, action, value);
            if (ready == BleBeaconTransmitter.ERR_BLUETOOTH_OFF) {
                Toast.makeText(this, R.string.err_bluetooth_off, Toast.LENGTH_SHORT).show();
            } else if (ready == BleBeaconTransmitter.ERR_PERMISSION_DENIED) {
                Toast.makeText(this, R.string.err_permission_denied, Toast.LENGTH_SHORT).show();
            } else {
                String feedback = buildFeedbackMessage(result, action, label);
                if (!TextUtils.isEmpty(feedback)) {
                    Toast.makeText(this, feedback, Toast.LENGTH_SHORT).show();
                }
            }
        }
        if (openApp) {
            Intent main = new Intent(this, MainActivity.class);
            main.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(main);
        }
        finish();
        overridePendingTransition(0, 0);
    }

    private String buildFeedbackMessage(FanDevice result, String action, String fallbackLabel) {
        if (result == null || TextUtils.isEmpty(action)) {
            return fallbackLabel;
        }
        String act = action.trim().toLowerCase(Locale.US);
        String name = !TextUtils.isEmpty(result.name) ? result.name : getString(R.string.app_name);
        switch (act) {
            case CommandDispatcher.CMD_FAN_TOGGLE:
            case CommandDispatcher.CMD_FAN_ON:
            case CommandDispatcher.CMD_FAN_OFF:
            case CommandDispatcher.CMD_FAN_SPEED:
            case CommandDispatcher.CMD_FAN_SPEED_UP:
            case CommandDispatcher.CMD_FAN_SPEED_DOWN:
                return result.fanOn
                        ? getString(R.string.sc_feedback_fan_on, name, result.speed)
                        : getString(R.string.sc_feedback_fan_off, name);

            case CommandDispatcher.CMD_FAN_MODE: {
                int modeRes = result.mode == FanDevice.MODE_NATURAL
                        ? R.string.mode_natural
                        : (result.mode == FanDevice.MODE_SLEEPING ? R.string.mode_sleeping : R.string.mode_normal);
                return getString(R.string.sc_feedback_fan_mode, name, getString(modeRes), result.speed);
            }

            case CommandDispatcher.CMD_FAN_SHAKE:
                return getString(result.shake ? R.string.sc_feedback_shake_on : R.string.sc_feedback_shake_off, name);

            case CommandDispatcher.CMD_FAN_REVERSAL:
                return getString(result.reversal ? R.string.sc_feedback_reversal_on : R.string.sc_feedback_reversal_off, name);

            case CommandDispatcher.CMD_FAN_RESTART:
                return getString(R.string.sc_feedback_restart, name, result.restartTargetSpeed);

            case CommandDispatcher.CMD_FAN_TIMER:
                return result.timerMinutes > 0
                        ? getString(R.string.sc_feedback_timer_mins, name, result.timerMinutes)
                        : getString(R.string.sc_feedback_timer_off, name);

            case CommandDispatcher.CMD_TIMER_SET: {
                SmartFanPrefs prefs = new SmartFanPrefs(this);
                if (prefs.isTimerActive()) {
                    long endAt = prefs.getTimerEndAtMs();
                    long mins = Math.max(1L, (endAt - System.currentTimeMillis() + 59_999L) / 60_000L);
                    String actLabel = "on".equals(prefs.getTimerAction())
                            ? getString(R.string.timer_action_on)
                            : getString(R.string.timer_action_off);
                    String triggerAt = java.time.Instant.ofEpochMilli(endAt)
                            .atZone(java.time.ZoneId.systemDefault())
                            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
                    return getString(R.string.timer_started_toast, actLabel + " • " + mins + "m (" + triggerAt + ")");
                }
                return getString(R.string.timer_cancelled_toast);
            }

            case CommandDispatcher.CMD_TIMER_CANCEL:
                return getString(R.string.timer_cancelled_toast);

            case CommandDispatcher.CMD_LIGHT_TOGGLE:
            case CommandDispatcher.CMD_LIGHT_ON:
            case CommandDispatcher.CMD_LIGHT_OFF:
            case CommandDispatcher.CMD_LIGHT_BRIGHTNESS:
            case CommandDispatcher.CMD_LIGHT_BRIGHTNESS_UP:
            case CommandDispatcher.CMD_LIGHT_BRIGHTNESS_DOWN:
            case CommandDispatcher.CMD_LIGHT_CT:
            case CommandDispatcher.CMD_LIGHT_PRESET:
                return result.lightOn
                        ? getString(R.string.sc_feedback_light_on, name, result.brightness)
                        : getString(R.string.sc_feedback_light_off, name);

            case CommandDispatcher.CMD_NIGHT_LIGHT:
                return getString(R.string.sc_feedback_night_light, name, result.brightness);

            case CommandDispatcher.CMD_AUX_LIGHT:
                return getString(result.auxLightOn ? R.string.sc_feedback_aux_on : R.string.sc_feedback_aux_off, name);

            case CommandDispatcher.CMD_ALL_OFF:
                return getString(R.string.sc_feedback_all_off, name);

            default:
                return fallbackLabel;
        }
    }
}
