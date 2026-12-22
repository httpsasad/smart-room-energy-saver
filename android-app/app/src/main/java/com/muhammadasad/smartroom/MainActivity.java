package com.muhammadasad.smartroom;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Native, dependency-free Android controller for the ESP32 Smart Room
 * Energy Saver. Demo mode is the default and is always labelled as
 * simulated. Device mode talks directly to the ESP32 on the local network;
 * there is no account, cloud service, or remote relay.
 */
public class MainActivity extends Activity {
    private static final String PREFS = "smart_room_prefs";
    private static final String PREF_MODE = "mode";
    private static final String PREF_ADDRESS = "device_address";
    private static final int COLOR_BG = Color.rgb(7, 17, 31);
    private static final int COLOR_CARD = Color.rgb(13, 29, 49);
    private static final int COLOR_CARD_2 = Color.rgb(16, 38, 63);
    private static final int COLOR_BORDER = Color.rgb(30, 58, 86);
    private static final int COLOR_TEXT = Color.rgb(238, 246, 255);
    private static final int COLOR_MUTED = Color.rgb(157, 180, 204);
    private static final int COLOR_TEAL = Color.rgb(24, 200, 185);
    private static final int COLOR_AMBER = Color.rgb(255, 200, 87);
    private static final int COLOR_RED = Color.rgb(255, 107, 107);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;

    private boolean demoMode = true;
    private boolean requestInFlight = false;
    private int pollCount = 0;
    private Status status = Status.demoDefault();
    private final List<String> eventLines = new ArrayList<>();

    private Button demoButton;
    private Button deviceButton;
    private TextView connectionText;
    private LinearLayout devicePanel;
    private LinearLayout demoPanel;
    private EditText addressInput;

    private TextView lightStateText;
    private TextView lightModeText;
    private TextView fanStateText;
    private TextView fanModeText;
    private Button lightOnButton;
    private Button lightOffButton;
    private Button lightAutoButton;
    private Button fanOnButton;
    private Button fanOffButton;
    private Button fanAutoButton;

    private TextView occupancyText;
    private TextView brightnessText;
    private TextView temperatureText;
    private TextView energyText;
    private TextView deviceInfoText;
    private TextView eventsText;

    private SeekBar brightnessSeek;
    private SeekBar temperatureSeek;
    private TextView brightnessSeekLabel;
    private TextView temperatureSeekLabel;

    private EditText thresholdInput;
    private EditText hysteresisInput;
    private EditText timeoutInput;
    private EditText fanTempInput;
    private EditText overrideInput;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (demoMode) {
                tickDemo();
                render();
            } else {
                pollDevice();
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        demoMode = !"device".equals(prefs.getString(PREF_MODE, "demo"));
        buildUi();
        addressInput.setText(prefs.getString(PREF_ADDRESS, "192.168.4.1"));
        addDemoEvent("Demo mode started — simulated data");
        applyModeUi();
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        network.shutdownNow();
        super.onDestroy();
    }

    // ---------------------------------------------------------------------
    // UI construction
    // ---------------------------------------------------------------------

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(COLOR_BG);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = text("Smart Room", 34, COLOR_TEXT, true);
        root.addView(title);
        TextView subtitle = text("Energy Saver", 34, COLOR_TEAL, true);
        subtitle.setPadding(0, 0, 0, dp(6));
        root.addView(subtitle);
        root.addView(text(
                "Control the light and fan from your phone. Demo mode uses simulated data; Device mode connects directly to your ESP32 on the same Wi-Fi.",
                16, COLOR_MUTED, false));

        LinearLayout modeRow = row();
        modeRow.setPadding(0, dp(18), 0, dp(10));
        demoButton = button("DEMO", v -> setMode(true));
        deviceButton = button("DEVICE", v -> setMode(false));
        modeRow.addView(demoButton, weighted());
        modeRow.addView(spacer(10));
        modeRow.addView(deviceButton, weighted());
        root.addView(modeRow);

        connectionText = text("", 15, COLOR_TEAL, true);
        connectionText.setGravity(Gravity.CENTER);
        connectionText.setPadding(dp(12), dp(10), dp(12), dp(10));
        connectionText.setBackground(cardBackground(COLOR_CARD, COLOR_BORDER));
        root.addView(connectionText, matchWrap());

        devicePanel = card(root);
        devicePanel.addView(sectionTitle("ESP32 device"));
        devicePanel.addView(text(
                "Enter the ESP32 IP address or hostname. Examples: 192.168.4.1 or smartroom.local",
                14, COLOR_MUTED, false));
        addressInput = input("192.168.4.1", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        devicePanel.addView(addressInput, matchWrapTop(10));
        Button connect = primaryButton("Save & connect", v -> {
            String address = normalizedAddress(addressInput.getText().toString());
            if (address.isEmpty()) {
                toast("Enter the ESP32 address first");
                return;
            }
            addressInput.setText(address);
            prefs.edit().putString(PREF_ADDRESS, address).apply();
            connectionText.setText("Connecting to " + address + " …");
            connectionText.setTextColor(COLOR_AMBER);
            pollDevice(true);
        });
        devicePanel.addView(connect, matchWrapTop(10));
        deviceInfoText = text("No device data yet.", 14, COLOR_MUTED, false);
        deviceInfoText.setPadding(0, dp(10), 0, 0);
        devicePanel.addView(deviceInfoText);

        LinearLayout cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        root.addView(cards);

        LinearLayout lightCard = card(cards);
        lightCard.addView(sectionTitle("💡  Light"));
        lightStateText = text("OFF", 44, COLOR_MUTED, true);
        lightCard.addView(lightStateText);
        lightModeText = text("Mode: AUTO", 15, COLOR_MUTED, false);
        lightCard.addView(lightModeText);
        LinearLayout lightButtons = row();
        lightButtons.setPadding(0, dp(14), 0, 0);
        lightOnButton = button("ON", v -> setDeviceMode("light", "on"));
        lightOffButton = button("OFF", v -> setDeviceMode("light", "off"));
        lightAutoButton = button("AUTO", v -> setDeviceMode("light", "auto"));
        lightButtons.addView(lightOnButton, weighted());
        lightButtons.addView(spacer(8));
        lightButtons.addView(lightOffButton, weighted());
        lightButtons.addView(spacer(8));
        lightButtons.addView(lightAutoButton, weighted());
        lightCard.addView(lightButtons);

        LinearLayout fanCard = card(cards);
        fanCard.addView(sectionTitle("🌀  Fan"));
        fanStateText = text("OFF", 44, COLOR_MUTED, true);
        fanCard.addView(fanStateText);
        fanModeText = text("Mode: AUTO", 15, COLOR_MUTED, false);
        fanCard.addView(fanModeText);
        LinearLayout fanButtons = row();
        fanButtons.setPadding(0, dp(14), 0, 0);
        fanOnButton = button("ON", v -> setDeviceMode("fan", "on"));
        fanOffButton = button("OFF", v -> setDeviceMode("fan", "off"));
        fanAutoButton = button("AUTO", v -> setDeviceMode("fan", "auto"));
        fanButtons.addView(fanOnButton, weighted());
        fanButtons.addView(spacer(8));
        fanButtons.addView(fanOffButton, weighted());
        fanButtons.addView(spacer(8));
        fanButtons.addView(fanAutoButton, weighted());
        fanCard.addView(fanButtons);

        LinearLayout statusCard = card(root);
        statusCard.addView(sectionTitle("Room status"));
        occupancyText = statusLine(statusCard, "Occupancy", "—");
        brightnessText = statusLine(statusCard, "Brightness", "—");
        temperatureText = statusLine(statusCard, "Temperature", "—");
        energyText = statusLine(statusCard, "Estimated energy", "—");

        demoPanel = card(root);
        demoPanel.addView(sectionTitle("Demo scenarios"));
        demoPanel.addView(text(
                "Presentation controls. These change simulated values only; no hardware is being controlled.",
                14, COLOR_MUTED, false));
        LinearLayout scenario1 = row();
        scenario1.setPadding(0, dp(12), 0, 0);
        scenario1.addView(button("Enter dim room", v -> scenarioEnterDim()), weighted());
        scenario1.addView(spacer(8));
        scenario1.addView(button("Daylight sufficient", v -> scenarioDaylight()), weighted());
        demoPanel.addView(scenario1);
        LinearLayout scenario2 = row();
        scenario2.setPadding(0, dp(8), 0, 0);
        scenario2.addView(button("Person leaves", v -> scenarioPersonLeaves()), weighted());
        scenario2.addView(spacer(8));
        scenario2.addView(button("Empty bright", v -> scenarioEmptyBright()), weighted());
        demoPanel.addView(scenario2);

        brightnessSeekLabel = text("Demo brightness: 18%", 15, COLOR_TEXT, true);
        brightnessSeekLabel.setPadding(0, dp(18), 0, 0);
        demoPanel.addView(brightnessSeekLabel);
        brightnessSeek = new SeekBar(this);
        brightnessSeek.setMax(100);
        brightnessSeek.setProgress(18);
        brightnessSeek.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                brightnessSeekLabel.setText("Demo brightness: " + progress + "%");
                if (fromUser && demoMode) {
                    status.brightnessPct = progress;
                    status.ldrRawAdc = (int) Math.round(300 + progress * 30.0);
                    updateDemoOutputs("Brightness changed in demo");
                    render();
                }
            }
        });
        demoPanel.addView(brightnessSeek, matchWrap());

        temperatureSeekLabel = text("Demo temperature: 29.5 °C", 15, COLOR_TEXT, true);
        temperatureSeekLabel.setPadding(0, dp(10), 0, 0);
        demoPanel.addView(temperatureSeekLabel);
        temperatureSeek = new SeekBar(this);
        temperatureSeek.setMax(44); // 18.0 to 40.0 C in 0.5 C steps
        temperatureSeek.setProgress(23); // 29.5 C
        temperatureSeek.setOnSeekBarChangeListener(new SimpleSeekListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                double temp = 18.0 + progress * 0.5;
                temperatureSeekLabel.setText(String.format(Locale.US,
                        "Demo temperature: %.1f °C", temp));
                if (fromUser && demoMode) {
                    status.temperatureC = temp;
                    status.humidityPct = 48.0;
                    updateDemoOutputs("Temperature changed in demo");
                    render();
                }
            }
        });
        demoPanel.addView(temperatureSeek, matchWrap());

        LinearLayout settingsCard = card(root);
        settingsCard.addView(sectionTitle("Settings"));
        settingsCard.addView(text(
                "Saved to the ESP32 in Device mode. In Demo mode they update the simulation.",
                14, COLOR_MUTED, false));
        thresholdInput = labelledInput(settingsCard, "Brightness threshold (%)",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        hysteresisInput = labelledInput(settingsCard, "Hysteresis (%)",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        timeoutInput = labelledInput(settingsCard, "No-motion timeout (seconds)",
                InputType.TYPE_CLASS_NUMBER);
        fanTempInput = labelledInput(settingsCard, "Fan temperature (°C)",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        overrideInput = labelledInput(settingsCard, "Manual override (minutes)",
                InputType.TYPE_CLASS_NUMBER);
        Button saveSettings = primaryButton("Save settings", v -> saveSettings());
        settingsCard.addView(saveSettings, matchWrapTop(14));

        LinearLayout eventsCard = card(root);
        eventsCard.addView(sectionTitle("Recent events"));
        eventsText = text("No events yet.", 15, COLOR_MUTED, false);
        eventsText.setLineSpacing(dp(4), 1.0f);
        eventsCard.addView(eventsText);

        TextView footer = text(
                "Low-voltage prototype only. Do not connect household mains to the ESP32, breadboard, LED circuit, or fan driver.",
                13, COLOR_MUTED, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(8), dp(18), dp(8), 0);
        root.addView(footer);

        setContentView(scroll);
    }

    private TextView statusLine(LinearLayout parent, String label, String value) {
        LinearLayout line = row();
        line.setPadding(0, dp(8), 0, 0);
        TextView labelView = text(label, 15, COLOR_MUTED, false);
        TextView valueView = text(value, 16, COLOR_TEXT, true);
        valueView.setGravity(Gravity.END);
        line.addView(labelView, weighted());
        line.addView(valueView, weighted());
        parent.addView(line);
        return valueView;
    }

    private EditText labelledInput(LinearLayout parent, String label, int inputType) {
        TextView labelView = text(label, 14, COLOR_MUTED, true);
        labelView.setPadding(0, dp(12), 0, dp(4));
        parent.addView(labelView);
        EditText edit = input("", inputType);
        parent.addView(edit, matchWrap());
        return edit;
    }

    private void setMode(boolean demo) {
        demoMode = demo;
        prefs.edit().putString(PREF_MODE, demo ? "demo" : "device").apply();
        applyModeUi();
        if (demo) {
            status = Status.demoDefault();
            syncDemoSliders();
            addDemoEvent("Demo mode selected — simulated data");
            render();
        } else {
            connectionText.setText("Device mode — connecting …");
            connectionText.setTextColor(COLOR_AMBER);
            pollDevice(true);
        }
    }

    private void applyModeUi() {
        styleModeButton(demoButton, demoMode);
        styleModeButton(deviceButton, !demoMode);
        devicePanel.setVisibility(demoMode ? View.GONE : View.VISIBLE);
        demoPanel.setVisibility(demoMode ? View.VISIBLE : View.GONE);
        if (demoMode) {
            connectionText.setText("● DEMO MODE — simulated data, no hardware connected");
            connectionText.setTextColor(COLOR_AMBER);
            deviceInfoText.setText("Demo mode is active.");
        }
    }

    private void styleModeButton(Button button, boolean selected) {
        button.setTextColor(selected ? Color.rgb(4, 32, 29) : COLOR_TEXT);
        button.setBackground(cardBackground(selected ? COLOR_TEAL : COLOR_CARD,
                selected ? COLOR_TEAL : COLOR_BORDER));
    }

    // ---------------------------------------------------------------------
    // Demo simulation
    // ---------------------------------------------------------------------

    private void tickDemo() {
        status.uptimeSec++;
        if (status.motion) {
            status.lastMotionAgoSec = 0;
            status.occupied = true;
        } else if (status.lastMotionAgoSec != null) {
            status.lastMotionAgoSec++;
            status.occupied = status.lastMotionAgoSec <= status.settings.timeout;
        }
        expireDemoOverrides();
        updateDemoOutputs(null);
        if (status.light) status.lightOnSeconds++;
        if (status.fan) status.fanOnSeconds++;
        status.estimatedEnergyWh =
                (status.lightOnSeconds * 9.0 + status.fanOnSeconds * 5.0) / 3600.0;
    }

    private void expireDemoOverrides() {
        long now = System.currentTimeMillis();
        if (!"auto".equals(status.lightMode) && now >= status.lightOverrideUntilMs) {
            status.lightMode = "auto";
            addDemoEvent("Light manual override expired — back to AUTO");
        }
        if (!"auto".equals(status.fanMode) && now >= status.fanOverrideUntilMs) {
            status.fanMode = "auto";
            addDemoEvent("Fan manual override expired — back to AUTO");
        }
        status.lightOverrideRemainingSec = remainingSeconds(status.lightOverrideUntilMs);
        status.fanOverrideRemainingSec = remainingSeconds(status.fanOverrideUntilMs);
    }

    private int remainingSeconds(long untilMs) {
        if (untilMs <= 0) return 0;
        long remaining = (untilMs - System.currentTimeMillis() + 999) / 1000;
        return (int) Math.max(0, remaining);
    }

    private void updateDemoOutputs(String reason) {
        boolean oldLight = status.light;
        boolean oldFan = status.fan;

        if ("on".equals(status.lightMode)) {
            status.light = true;
        } else if ("off".equals(status.lightMode)) {
            status.light = false;
        } else if (!status.occupied) {
            status.light = false;
        } else if (status.brightnessPct <
                status.settings.threshold - status.settings.hysteresis) {
            status.light = true;
        } else if (status.brightnessPct >
                status.settings.threshold + status.settings.hysteresis) {
            status.light = false;
        }
        // Inside the hysteresis band, retain the previous light state.

        if ("on".equals(status.fanMode)) {
            status.fan = true;
        } else if ("off".equals(status.fanMode)) {
            status.fan = false;
        } else if (!status.occupied) {
            status.fan = false;
        } else if (status.temperatureC == null) {
            status.fan = true;
        } else if (status.temperatureC >= status.settings.fanTemp) {
            status.fan = true;
        } else if (status.temperatureC <= status.settings.fanTemp - 1.0) {
            status.fan = false;
        }

        if (oldLight != status.light) {
            addDemoEvent("Light turned " + (status.light ? "ON" : "OFF")
                    + (reason == null ? "" : " — " + reason));
        }
        if (oldFan != status.fan) {
            addDemoEvent("Fan turned " + (status.fan ? "ON" : "OFF")
                    + (reason == null ? "" : " — " + reason));
        }
    }

    private void scenarioEnterDim() {
        status.motion = true;
        status.occupied = true;
        status.lastMotionAgoSec = 0;
        status.brightnessPct = 18;
        status.ldrRawAdc = 840;
        status.temperatureC = 29.5;
        status.humidityPct = 48.0;
        status.lightMode = "auto";
        status.fanMode = "auto";
        syncDemoSliders();
        addDemoEvent("Scenario: person entered a dim, warm room");
        updateDemoOutputs("occupied and dim");
        render();
    }

    private void scenarioDaylight() {
        status.motion = true;
        status.occupied = true;
        status.lastMotionAgoSec = 0;
        status.brightnessPct = 72;
        status.ldrRawAdc = 2460;
        status.temperatureC = 26.0;
        status.humidityPct = 45.0;
        status.lightMode = "auto";
        status.fanMode = "auto";
        syncDemoSliders();
        addDemoEvent("Scenario: daylight is sufficient");
        updateDemoOutputs("daylight sufficient");
        render();
    }

    private void scenarioPersonLeaves() {
        status.motion = false;
        status.occupied = true;
        status.lastMotionAgoSec = Math.max(0, status.settings.timeout - 5);
        status.brightnessPct = 18;
        status.ldrRawAdc = 840;
        status.temperatureC = 29.5;
        status.humidityPct = 48.0;
        status.lightMode = "auto";
        status.fanMode = "auto";
        syncDemoSliders();
        addDemoEvent("Scenario: person left — outputs switch off after timeout");
        updateDemoOutputs(null);
        render();
        toast("Watch the timeout: outputs will switch off in about 5 seconds");
    }

    private void scenarioEmptyBright() {
        status.motion = false;
        status.occupied = false;
        status.lastMotionAgoSec = status.settings.timeout + 30;
        status.brightnessPct = 78;
        status.ldrRawAdc = 2640;
        status.temperatureC = 25.0;
        status.humidityPct = 44.0;
        status.lightMode = "auto";
        status.fanMode = "auto";
        syncDemoSliders();
        addDemoEvent("Scenario: empty, bright room");
        updateDemoOutputs("room empty");
        render();
    }

    private void syncDemoSliders() {
        if (brightnessSeek != null) {
            brightnessSeek.setProgress((int) Math.round(status.brightnessPct));
            brightnessSeekLabel.setText("Demo brightness: "
                    + Math.round(status.brightnessPct) + "%");
        }
        if (temperatureSeek != null && status.temperatureC != null) {
            int progress = (int) Math.round((status.temperatureC - 18.0) * 2.0);
            temperatureSeek.setProgress(Math.max(0, Math.min(44, progress)));
            temperatureSeekLabel.setText(String.format(Locale.US,
                    "Demo temperature: %.1f °C", status.temperatureC));
        }
    }

    private void addDemoEvent(String message) {
        eventLines.add(0, formatUptime(status == null ? 0 : status.uptimeSec)
                + "  •  " + message);
        trimEvents();
    }

    private void trimEvents() {
        while (eventLines.size() > 12) {
            eventLines.remove(eventLines.size() - 1);
        }
    }

    // ---------------------------------------------------------------------
    // Controls and settings
    // ---------------------------------------------------------------------

    private void setDeviceMode(String device, String mode) {
        if (demoMode) {
            long until = System.currentTimeMillis()
                    + status.settings.overrideMinutes * 60_000L;
            if ("light".equals(device)) {
                status.lightMode = mode;
                status.lightOverrideUntilMs = "auto".equals(mode) ? 0 : until;
            } else {
                status.fanMode = mode;
                status.fanOverrideUntilMs = "auto".equals(mode) ? 0 : until;
            }
            addDemoEvent(capitalize(device) + " mode set to " + mode.toUpperCase(Locale.US)
                    + " in demo");
            expireDemoOverrides();
            updateDemoOutputs("manual demo control");
            render();
            return;
        }

        String address = currentAddress();
        if (address.isEmpty()) {
            toast("Enter the ESP32 address first");
            return;
        }
        String body = "device=" + encode(device) + "&mode=" + encode(mode);
        postForm(address, "/api/control", body, "Control sent");
    }

    private void saveSettings() {
        try {
            Settings parsed = new Settings();
            parsed.threshold = clamp(parseDouble(thresholdInput, "brightness threshold"), 5, 90);
            parsed.hysteresis = clamp(parseDouble(hysteresisInput, "hysteresis"), 0, 20);
            parsed.timeout = (int) clamp(parseDouble(timeoutInput, "timeout"), 10, 1800);
            parsed.fanTemp = clamp(parseDouble(fanTempInput, "fan temperature"), 18, 40);
            parsed.overrideMinutes =
                    (int) clamp(parseDouble(overrideInput, "override minutes"), 1, 120);

            if (demoMode) {
                status.settings = parsed;
                addDemoEvent("Demo settings updated");
                updateDemoOutputs("settings changed");
                render();
                toast("Demo settings saved");
                return;
            }

            String address = currentAddress();
            if (address.isEmpty()) {
                toast("Enter the ESP32 address first");
                return;
            }
            String body = "threshold=" + encode(number(parsed.threshold))
                    + "&hysteresis=" + encode(number(parsed.hysteresis))
                    + "&timeout=" + parsed.timeout
                    + "&fanTemp=" + encode(number(parsed.fanTemp))
                    + "&overrideMinutes=" + parsed.overrideMinutes;
            postForm(address, "/api/settings", body, "Settings saved to ESP32");
        } catch (IllegalArgumentException e) {
            toast(e.getMessage());
        }
    }

    private double parseDouble(EditText input, String label) {
        String value = input.getText().toString().trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Enter " + label);
        }
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid " + label);
        }
    }

    // ---------------------------------------------------------------------
    // ESP32 device networking
    // ---------------------------------------------------------------------

    private void pollDevice() {
        pollDevice(false);
    }

    private void pollDevice(boolean force) {
        if (demoMode || (requestInFlight && !force)) return;
        String address = currentAddress();
        if (address.isEmpty()) {
            connectionText.setText("● Enter the ESP32 address to connect");
            connectionText.setTextColor(COLOR_RED);
            return;
        }
        requestInFlight = true;
        pollCount++;
        final boolean fetchEvents = force || pollCount % 5 == 0;
        network.execute(() -> {
            try {
                String json = httpGet(address, "/api/status");
                Status parsed = Status.fromJson(new JSONObject(json));
                List<String> parsedEvents = null;
                if (fetchEvents) {
                    try {
                        parsedEvents = parseEvents(httpGet(address, "/api/events"));
                    } catch (Exception ignored) {
                        // Status is the important part; events can retry next cycle.
                    }
                }
                final List<String> finalEvents = parsedEvents;
                runOnUiThread(() -> {
                    requestInFlight = false;
                    if (demoMode) return;
                    status = parsed;
                    if (finalEvents != null) {
                        eventLines.clear();
                        eventLines.addAll(finalEvents);
                        trimEvents();
                    }
                    connectionText.setText("● Connected to ESP32 at " + address);
                    connectionText.setTextColor(COLOR_TEAL);
                    render();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    requestInFlight = false;
                    if (demoMode) return;
                    connectionText.setText("● Cannot reach ESP32 at " + address
                            + " — check same Wi-Fi, address, and power");
                    connectionText.setTextColor(COLOR_RED);
                    deviceInfoText.setText("Connection error: " + friendlyError(e));
                });
            }
        });
    }

    private void postForm(String address, String path, String body, String successMessage) {
        requestInFlight = true;
        connectionText.setText("Sending to ESP32 …");
        connectionText.setTextColor(COLOR_AMBER);
        network.execute(() -> {
            try {
                String json = httpPostForm(address, path, body);
                Status parsed = Status.fromJson(new JSONObject(json));
                runOnUiThread(() -> {
                    requestInFlight = false;
                    if (demoMode) return;
                    status = parsed;
                    connectionText.setText("● Connected to ESP32 at " + address);
                    connectionText.setTextColor(COLOR_TEAL);
                    render();
                    toast(successMessage);
                    pollDevice(true);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    requestInFlight = false;
                    if (demoMode) return;
                    connectionText.setText("● Command failed — ESP32 not reachable");
                    connectionText.setTextColor(COLOR_RED);
                    deviceInfoText.setText("Connection error: " + friendlyError(e));
                    toast("Could not reach ESP32");
                });
            }
        });
    }

    private String httpGet(String address, String path) throws Exception {
        HttpURLConnection connection = open(address, path);
        connection.setRequestMethod("GET");
        return readResponse(connection);
    }

    private String httpPostForm(String address, String path, String body) throws Exception {
        HttpURLConnection connection = open(address, path);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type",
                "application/x-www-form-urlencoded; charset=UTF-8");
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(bytes.length);
        try (OutputStream out = connection.getOutputStream()) {
            out.write(bytes);
        }
        return readResponse(connection);
    }

    private HttpURLConnection open(String address, String path) throws Exception {
        URL url = new URL("http://" + address + path);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(2500);
        connection.setReadTimeout(3500);
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept", "application/json");
        return connection;
    }

    private String readResponse(HttpURLConnection connection) throws Exception {
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        StringBuilder result = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    result.append(line);
                }
            }
        }
        connection.disconnect();
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code
                    + (result.length() == 0 ? "" : ": " + result));
        }
        return result.toString();
    }

    private List<String> parseEvents(String json) throws Exception {
        JSONArray array = new JSONArray(json);
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject event = array.getJSONObject(i);
            lines.add(formatUptime(event.optLong("uptimeSec", 0))
                    + "  •  " + event.optString("message", "Event"));
        }
        return lines;
    }

    private String currentAddress() {
        String address = normalizedAddress(addressInput.getText().toString());
        if (!address.isEmpty()) {
            prefs.edit().putString(PREF_ADDRESS, address).apply();
        }
        return address;
    }

    private String normalizedAddress(String raw) {
        if (raw == null) return "";
        String address = raw.trim();
        String lower = address.toLowerCase(Locale.US);
        if (lower.startsWith("http://")) address = address.substring(7);
        if (lower.startsWith("https://")) address = address.substring(8);
        int slash = address.indexOf('/');
        if (slash >= 0) address = address.substring(0, slash);
        address = address.trim();
        if (address.contains(" ") || address.contains("@")) return "";
        return address;
    }

    private String friendlyError(Exception e) {
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return e.getClass().getSimpleName();
        }
        return message;
    }

    // ---------------------------------------------------------------------
    // Rendering
    // ---------------------------------------------------------------------

    private void render() {
        lightStateText.setText(status.light ? "ON" : "OFF");
        lightStateText.setTextColor(status.light ? COLOR_AMBER : COLOR_MUTED);
        lightModeText.setText(modeDescription("light", status.lightMode,
                status.lightOverrideRemainingSec));
        fanStateText.setText(status.fan ? "ON" : "OFF");
        fanStateText.setTextColor(status.fan ? COLOR_TEAL : COLOR_MUTED);
        fanModeText.setText(modeDescription("fan", status.fanMode,
                status.fanOverrideRemainingSec));

        styleControlButton(lightOnButton, "on".equals(status.lightMode), COLOR_AMBER);
        styleControlButton(lightOffButton, "off".equals(status.lightMode), COLOR_RED);
        styleControlButton(lightAutoButton, "auto".equals(status.lightMode), COLOR_TEAL);
        styleControlButton(fanOnButton, "on".equals(status.fanMode), COLOR_TEAL);
        styleControlButton(fanOffButton, "off".equals(status.fanMode), COLOR_RED);
        styleControlButton(fanAutoButton, "auto".equals(status.fanMode), COLOR_TEAL);

        String occupancy;
        if (status.warmingUp) {
            occupancy = "PIR warming up";
        } else if (status.occupied) {
            occupancy = status.motion ? "Occupied • motion" : "Occupied • no motion";
        } else {
            occupancy = "Empty";
        }
        if (status.lastMotionAgoSec != null && !status.motion) {
            occupancy += " • last motion " + status.lastMotionAgoSec + "s ago";
        }
        occupancyText.setText(occupancy);
        brightnessText.setText(String.format(Locale.US, "%.0f%%  •  LDR %d",
                status.brightnessPct, status.ldrRawAdc));
        if (status.temperatureC == null) {
            temperatureText.setText("Sensor not enabled");
        } else {
            temperatureText.setText(String.format(Locale.US, "%.1f °C  •  %.0f%% RH",
                    status.temperatureC,
                    status.humidityPct == null ? 0 : status.humidityPct));
        }
        energyText.setText(String.format(Locale.US, "%.3f Wh", status.estimatedEnergyWh));

        if (!demoMode) {
            deviceInfoText.setText(String.format(Locale.US,
                    "IP %s  •  Wi-Fi %s  •  RSSI %d dBm  •  Uptime %s",
                    status.ip.isEmpty() ? "—" : status.ip,
                    status.wifiConnected ? "connected" : "setup AP",
                    status.rssi,
                    formatUptime(status.uptimeSec)));
        }

        populateSettingsIfNotEditing();
        if (eventLines.isEmpty()) {
            eventsText.setText("No events yet.");
        } else {
            StringBuilder builder = new StringBuilder();
            for (String line : eventLines) {
                if (builder.length() > 0) builder.append("\n");
                builder.append(line);
            }
            eventsText.setText(builder.toString());
        }
    }

    private String modeDescription(String device, String mode, int overrideRemainingSec) {
        String result = "Mode: " + mode.toUpperCase(Locale.US);
        if (!"auto".equals(mode) && overrideRemainingSec > 0) {
            result += " • returns to AUTO in " + formatDuration(overrideRemainingSec);
        }
        if (demoMode) result += " • simulated";
        return result;
    }

    private void styleControlButton(Button button, boolean selected, int accent) {
        button.setTextColor(selected ? Color.rgb(4, 32, 29) : COLOR_TEXT);
        button.setBackground(cardBackground(selected ? accent : COLOR_CARD_2,
                selected ? accent : COLOR_BORDER));
    }

    private void populateSettingsIfNotEditing() {
        if (!thresholdInput.hasFocus()) {
            thresholdInput.setText(number(status.settings.threshold));
        }
        if (!hysteresisInput.hasFocus()) {
            hysteresisInput.setText(number(status.settings.hysteresis));
        }
        if (!timeoutInput.hasFocus()) {
            timeoutInput.setText(String.valueOf(status.settings.timeout));
        }
        if (!fanTempInput.hasFocus()) {
            fanTempInput.setText(number(status.settings.fanTemp));
        }
        if (!overrideInput.hasFocus()) {
            overrideInput.setText(String.valueOf(status.settings.overrideMinutes));
        }
    }

    // ---------------------------------------------------------------------
    // Small UI helpers
    // ---------------------------------------------------------------------

    private LinearLayout card(LinearLayout parent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.setBackground(cardBackground(COLOR_CARD, COLOR_BORDER));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(16);
        parent.addView(card, params);
        return card;
    }

    private GradientDrawable cardBackground(int fill, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(20));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private TextView sectionTitle(String value) {
        TextView view = text(value, 21, COLOR_TEXT, true);
        view.setPadding(0, 0, 0, dp(8));
        return view;
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        view.setLineSpacing(dp(3), 1.0f);
        return view;
    }

    private Button button(String label, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(COLOR_TEXT);
        button.setAllCaps(false);
        button.setMinHeight(dp(54));
        button.setPadding(dp(8), dp(8), dp(8), dp(8));
        button.setBackground(cardBackground(COLOR_CARD_2, COLOR_BORDER));
        button.setOnClickListener(listener);
        return button;
    }

    private Button primaryButton(String label, View.OnClickListener listener) {
        Button button = button(label, listener);
        button.setTextColor(Color.rgb(4, 32, 29));
        button.setBackground(cardBackground(COLOR_TEAL, COLOR_TEAL));
        return button;
    }

    private EditText input(String hint, int inputType) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setHintTextColor(COLOR_MUTED);
        edit.setTextColor(COLOR_TEXT);
        edit.setTextSize(17);
        edit.setInputType(inputType);
        edit.setSingleLine(true);
        edit.setMinHeight(dp(54));
        edit.setPadding(dp(14), dp(8), dp(14), dp(8));
        edit.setBackground(cardBackground(Color.rgb(7, 17, 31), COLOR_BORDER));
        return edit;
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams matchWrapTop(int topDp) {
        LinearLayout.LayoutParams params = matchWrap();
        params.topMargin = dp(topDp);
        return params;
    }

    private View spacer(int widthDp) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), 1));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }

    private String number(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.001) {
            return String.valueOf((long) Math.rint(value));
        }
        return String.format(Locale.US, "%.1f", value);
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private String capitalize(String value) {
        if (value == null || value.isEmpty()) return "";
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    private String formatUptime(long seconds) {
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long secs = seconds % 60;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs);
        }
        return String.format(Locale.US, "%02d:%02d", minutes, secs);
    }

    private String formatDuration(int seconds) {
        if (seconds < 60) return seconds + "s";
        return (seconds / 60) + "m " + (seconds % 60) + "s";
    }

    private abstract static class SimpleSeekListener
            implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
        }
    }

    // ---------------------------------------------------------------------
    // Status model
    // ---------------------------------------------------------------------

    private static class Settings {
        double threshold = 35;
        double hysteresis = 5;
        int timeout = 120;
        double fanTemp = 28;
        int overrideMinutes = 15;
    }

    private static class Status {
        boolean warmingUp;
        boolean motion;
        boolean occupied;
        double brightnessPct;
        int ldrRawAdc;
        boolean light;
        boolean fan;
        String lightMode = "auto";
        String fanMode = "auto";
        int lightOverrideRemainingSec;
        int fanOverrideRemainingSec;
        Integer lastMotionAgoSec;
        Double temperatureC;
        Double humidityPct;
        boolean wifiConnected;
        String ip = "";
        int rssi;
        long uptimeSec;
        long lightOnSeconds;
        long fanOnSeconds;
        double estimatedEnergyWh;
        Settings settings = new Settings();
        long lightOverrideUntilMs;
        long fanOverrideUntilMs;

        static Status demoDefault() {
            Status status = new Status();
            status.motion = true;
            status.occupied = true;
            status.brightnessPct = 18;
            status.ldrRawAdc = 840;
            status.temperatureC = 29.5;
            status.humidityPct = 48.0;
            status.lastMotionAgoSec = 0;
            status.light = true;
            status.fan = true;
            return status;
        }

        static Status fromJson(JSONObject json) {
            Status status = new Status();
            status.warmingUp = json.optBoolean("warmingUp", false);
            status.motion = json.optBoolean("motion", false);
            status.occupied = json.optBoolean("occupied", false);
            status.brightnessPct = json.optDouble("brightnessPct", 0);
            status.ldrRawAdc = json.optInt("ldrRawAdc", 0);
            status.light = json.optBoolean("light", false);
            status.fan = json.optBoolean("fan", false);
            status.lightMode = json.optString("lightMode", "auto");
            status.fanMode = json.optString("fanMode", "auto");
            status.lightOverrideRemainingSec =
                    json.optInt("lightOverrideRemainingSec", 0);
            status.fanOverrideRemainingSec =
                    json.optInt("fanOverrideRemainingSec", 0);
            status.lastMotionAgoSec = json.isNull("lastMotionAgoSec")
                    ? null : json.optInt("lastMotionAgoSec", 0);
            status.temperatureC = json.isNull("temperatureC")
                    ? null : json.optDouble("temperatureC", 0);
            status.humidityPct = json.isNull("humidityPct")
                    ? null : json.optDouble("humidityPct", 0);
            status.wifiConnected = json.optBoolean("wifiConnected", false);
            status.ip = json.optString("ip", "");
            status.rssi = json.optInt("rssi", 0);
            status.uptimeSec = json.optLong("uptimeSec", 0);
            status.lightOnSeconds = json.optLong("lightOnSeconds", 0);
            status.fanOnSeconds = json.optLong("fanOnSeconds", 0);
            status.estimatedEnergyWh = json.optDouble("estimatedEnergyWh", 0);

            JSONObject settingsJson = json.optJSONObject("settings");
            if (settingsJson != null) {
                status.settings.threshold = settingsJson.optDouble("threshold", 35);
                status.settings.hysteresis = settingsJson.optDouble("hysteresis", 5);
                status.settings.timeout = settingsJson.optInt("timeout", 120);
                status.settings.fanTemp = settingsJson.optDouble("fanTemp", 28);
                status.settings.overrideMinutes =
                        settingsJson.optInt("overrideMinutes", 15);
            }
            return status;
        }
    }
}
