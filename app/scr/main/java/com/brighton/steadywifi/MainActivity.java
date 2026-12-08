package com.brighton.steadywifi;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSuggestion;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends Activity {
    private static final int BG = 0xFF08111B;
    private static final int PANEL = 0xFF111E2A;
    private static final int PANEL_ALT = 0xFF162532;
    private static final int TEXT = 0xFFF2F7F7;
    private static final int MUTED = 0xFF9AABB5;
    private static final int MINT = 0xFF79E3CF;
    private static final int LINE = 0xFF263844;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Integer> signalHistory = new ArrayDeque<>();
    private ConnectivityManager connectivityManager;
    private WifiManager wifiManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean callbackRegistered;

    private TextView connectionState;
    private TextView qualityValue;
    private TextView signalValue;
    private TextView bandValue;
    private TextView linkRateValue;
    private TextView preferredLabel;
    private TextView suggestionMessage;
    private Button clearPreferenceButton;
    private SignalBars signalBars;
    private SignalChart signalChart;
    private EditText ssidInput;
    private EditText passwordInput;
    private CheckBox openNetworkCheck;
    private RadioGroup securityChoices;
    private RadioButton wpa3Choice;
    private int lastRssi = -127;
    private int lastFrequency;
    private int lastLinkSpeed;
    private boolean wifiConnected;

    private final Runnable pollSignal = new Runnable() {
        @Override
        public void run() {
            refreshConnection();
            handler.postDelayed(this, 2500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window window = getWindow();
        window.setStatusBarColor(BG);
        window.setNavigationBarColor(BG);
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);

        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        wifiManager = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        setContentView(buildScreen());
        refreshConnection();
        refreshPreferredLabel();
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerNetworkCallback();
        handler.removeCallbacks(pollSignal);
        handler.post(pollSignal);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(pollSignal);
        if (callbackRegistered && connectivityManager != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            } catch (IllegalArgumentException ignored) {
                // The callback may already have been removed by the system.
            }
            callbackRegistered = false;
        }
        super.onPause();
    }

    private View buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(20), dp(20), dp(30));
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        page.addView(buildHeader());
        page.addView(buildSignalCard(), marginParams(0, 24, 0, 0));
        page.addView(buildMetricsRow(), marginParams(0, 12, 0, 0));
        page.addView(buildHistoryCard(), marginParams(0, 12, 0, 0));
        page.addView(buildPreferredCard(), marginParams(0, 22, 0, 0));
        page.addView(buildSettingsButton(), marginParams(0, 14, 0, 0));

        TextView footer = label("Your Wi-Fi password is passed to Android when you save a suggestion. Steady Wi-Fi does not keep a copy.", 12, MUTED);
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(dp(3), 1f);
        page.addView(footer, marginParams(6, 14, 6, 0));

        return scroll;
    }

    private View buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_steady_wifi_foreground);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mark.setPadding(dp(3), dp(3), dp(3), dp(3));
        mark.setBackground(rounded(0xFF102630, 14, 0xFF285553));
        row.addView(mark, sizeParams(44, 44));

        LinearLayout brand = vertical(0);
        brand.setPadding(dp(12), 0, 0, 0);
        brand.addView(label("STEADY", 10, MUTED, true));
        brand.addView(label("Wi-Fi", 21, TEXT, true));
        row.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView live = label("●  LIVE", 10, MINT, true);
        live.setPadding(dp(12), dp(8), dp(12), dp(8));
        live.setBackground(rounded(0xFF112D31, 24, 0xFF214D4B));
        row.addView(live);
        return row;
    }

    private View buildSignalCard() {
        LinearLayout card = vertical(18);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable gradient = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF173D3D, 0xFF182A36, 0xFF14202D});
        gradient.setCornerRadius(dp(24));
        gradient.setStroke(dp(1), 0xFF285553);
        card.setBackground(gradient);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout titles = vertical(3);
        titles.addView(label("CURRENT CONNECTION", 10, 0xFFA9C7C4, true));
        connectionState = label("Checking Wi-Fi…", 14, TEXT, true);
        titles.addView(connectionState);
        top.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        signalBars = new SignalBars(this);
        top.addView(signalBars, sizeParams(52, 40));
        card.addView(top);

        View separator = new View(this);
        separator.setBackgroundColor(0x334AD3BD);
        card.addView(separator, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.HORIZONTAL);
        result.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = vertical(3);
        left.addView(label("SIGNAL QUALITY", 10, 0xFFA9C7C4, true));
        qualityValue = label("—", 30, TEXT, true);
        left.addView(qualityValue);
        signalValue = label("Waiting for signal", 13, 0xFFD0DEDC);
        left.addView(signalValue);
        result.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        TextView badge = label("PHONE\nREADING", 9, MINT, true);
        badge.setGravity(Gravity.CENTER);
        badge.setLineSpacing(dp(2), 1f);
        badge.setPadding(dp(12), dp(10), dp(12), dp(10));
        badge.setBackground(rounded(0x2D79E3CF, 14, 0x5579E3CF));
        result.addView(badge);
        card.addView(result);
        return card;
    }

    private View buildMetricsRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(metricCard("BAND", "—", value -> bandValue = value), new LinearLayout.LayoutParams(0, dp(92), 1));
        View gap = new View(this);
        row.addView(gap, sizeParams(10, 1));
        row.addView(metricCard("LINK RATE", "—", value -> linkRateValue = value), new LinearLayout.LayoutParams(0, dp(92), 1));
        return row;
    }

    private interface TextRef { void set(TextView view); }

    private View metricCard(String title, String initial, TextRef ref) {
        LinearLayout card = vertical(8);
        card.setPadding(dp(16), dp(14), dp(16), dp(13));
        card.setBackground(rounded(PANEL, 18, LINE));
        card.addView(label(title, 10, MUTED, true));
        TextView value = label(initial, 20, TEXT, true);
        card.addView(value);
        ref.set(value);
        return card;
    }

    private View buildHistoryCard() {
        LinearLayout card = vertical(9);
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(rounded(PANEL, 18, LINE));
        LinearLayout title = new LinearLayout(this);
        title.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading = label("SIGNAL HISTORY", 10, MUTED, true);
        title.addView(heading, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        title.addView(label("LIVE  ·  UP TO 30 SAMPLES", 9, 0xFF66817F, true));
        card.addView(title);
        signalChart = new SignalChart(this);
        card.addView(signalChart, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(74)));
        TextView help = label("A steadier line means your signal is holding up.", 11, MUTED);
        card.addView(help);
        return card;
    }

    private View buildPreferredCard() {
        LinearLayout card = vertical(12);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.setBackground(rounded(PANEL_ALT, 22, LINE));

        TextView eyebrow = label("NETWORK PREFERENCE", 10, MINT, true);
        card.addView(eyebrow);
        card.addView(label("Choose the Wi-Fi you trust", 19, TEXT, true));
        TextView description = label("Add its name and password. Android can then consider it for automatic connection.", 12, MUTED);
        description.setLineSpacing(dp(3), 1f);
        card.addView(description);

        ssidInput = input("Network name (SSID)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        card.addView(ssidInput);

        card.addView(label("SECURITY", 10, MUTED, true));
        securityChoices = new RadioGroup(this);
        securityChoices.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton wpa2Choice = radioChoice("WPA2-Personal");
        wpa2Choice.setChecked(true);
        wpa3Choice = radioChoice("WPA3-Personal");
        securityChoices.addView(wpa2Choice);
        securityChoices.addView(wpa3Choice);
        card.addView(securityChoices);

        passwordInput = input("Wi-Fi password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(passwordInput);

        openNetworkCheck = new CheckBox(this);
        openNetworkCheck.setText("This network has no password");
        openNetworkCheck.setTextColor(MUTED);
        openNetworkCheck.setTextSize(12);
        openNetworkCheck.setButtonTintList(android.content.res.ColorStateList.valueOf(MINT));
        openNetworkCheck.setPadding(0, 0, 0, 0);
        openNetworkCheck.setOnCheckedChangeListener((button, checked) -> {
            passwordInput.setEnabled(!checked);
            passwordInput.setAlpha(checked ? 0.45f : 1f);
            securityChoices.setEnabled(!checked);
            securityChoices.setAlpha(checked ? 0.45f : 1f);
            for (int i = 0; i < securityChoices.getChildCount(); i++) {
                securityChoices.getChildAt(i).setEnabled(!checked);
            }
            if (checked) passwordInput.setText("");
        });
        card.addView(openNetworkCheck);

        Button add = button("Save preferred network", MINT, 0xFF09201F);
        add.setOnClickListener(v -> savePreferredNetwork());
        card.addView(add, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));

        preferredLabel = label("No preference saved in this app yet.", 11, MUTED);
        card.addView(preferredLabel);
        clearPreferenceButton = button("Remove saved preference", PANEL, MUTED);
        clearPreferenceButton.setVisibility(View.GONE);
        clearPreferenceButton.setOnClickListener(v -> confirmClearPreference());
        card.addView(clearPreferenceButton, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));
        suggestionMessage = label("", 12, 0xFFD0DEDC);
        suggestionMessage.setLineSpacing(dp(3), 1f);
        card.addView(suggestionMessage);

        return card;
    }

    private View buildSettingsButton() {
        Button button = button("Open Android Wi-Fi controls", PANEL, TEXT);
        button.setOnClickListener(v -> openWifiSettings());
        return button;
    }

    private EditText input(String hint, int inputType) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(14);
        field.setTextColor(TEXT);
        field.setHintTextColor(0xFF71838F);
        field.setHint(hint);
        field.setInputType(inputType);
        field.setPadding(dp(14), 0, dp(14), 0);
        field.setBackground(rounded(0xFF0D1923, 14, LINE));
        field.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50)));
        return field;
    }

    private RadioButton radioChoice(String text) {
        RadioButton choice = new RadioButton(this);
        choice.setText(text);
        choice.setTextSize(11);
        choice.setTextColor(MUTED);
        choice.setButtonTintList(android.content.res.ColorStateList.valueOf(MINT));
        choice.setPadding(0, 0, dp(8), 0);
        return choice;
    }

    private void registerNetworkCallback() {
        if (connectivityManager == null || callbackRegistered) return;
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                handler.post(MainActivity.this::refreshConnection);
            }

            @Override
            public void onLost(Network network) {
                handler.post(MainActivity.this::refreshConnection);
            }

            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities capabilities) {
                handler.post(MainActivity.this::refreshConnection);
            }
        };
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback);
            callbackRegistered = true;
        } catch (RuntimeException ignored) {
            // The foreground polling still keeps the display useful on restricted devices.
        }
    }

    private void refreshConnection() {
        WifiInfo info = null;
        boolean wifiTransportConnected = false;
        if (connectivityManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                Network active = connectivityManager.getActiveNetwork();
                NetworkCapabilities capabilities = active == null ? null : connectivityManager.getNetworkCapabilities(active);
                if (capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    wifiTransportConnected = true;
                    Object transportInfo = capabilities.getTransportInfo();
                    if (transportInfo instanceof WifiInfo) info = (WifiInfo) transportInfo;
                }
            } catch (SecurityException ignored) {
                // Continue with the connection-state fallback below.
            }
        }
        if (info == null && wifiManager != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                WifiInfo legacyInfo = wifiManager.getConnectionInfo();
                if (legacyInfo != null && legacyInfo.getNetworkId() != -1) info = legacyInfo;
            } catch (SecurityException ignored) {
                // Wi-Fi is presented as unavailable if the platform blocks the legacy API.
            }
        }

        wifiConnected = wifiTransportConnected || (info != null && info.getNetworkId() != -1);
        if (wifiConnected && info != null) {
            lastRssi = info.getRssi();
            lastFrequency = info.getFrequency();
            lastLinkSpeed = info.getLinkSpeed();
            if (lastRssi > -110 && lastRssi < 0) {
                if (signalHistory.size() == 30) signalHistory.removeFirst();
                signalHistory.addLast(lastRssi);
            }
            renderSignal();
        } else {
            lastRssi = -127;
            lastFrequency = 0;
            lastLinkSpeed = 0;
            if (!wifiConnected) signalHistory.clear();
            renderSignal();
        }
    }

    private void renderSignal() {
        if (connectionState == null) return;
        if (!wifiConnected || lastRssi <= -110 || lastRssi >= 0) {
            connectionState.setText(wifiConnected ? "Wi-Fi connected · signal unavailable" : "No active Wi-Fi connection");
            qualityValue.setText(wifiConnected ? "—" : "Offline");
            qualityValue.setTextColor(TEXT);
            signalValue.setText(wifiConnected ? "Open Android Wi-Fi controls to check signal" : "Connect to a network to start monitoring");
            signalBars.setLevel(0);
            bandValue.setText("—");
            linkRateValue.setText("—");
            signalChart.setSamples(new ArrayList<>(signalHistory));
            return;
        }

        String quality;
        int color;
        int bars;
        if (lastRssi >= -55) {
            quality = "Excellent"; color = MINT; bars = 4;
        } else if (lastRssi >= -67) {
            quality = "Good"; color = 0xFF9BE8C4; bars = 3;
        } else if (lastRssi >= -75) {
            quality = "Fair"; color = 0xFFFFC56E; bars = 2;
        } else {
            quality = "Weak"; color = 0xFFFF8E7D; bars = 1;
        }
        connectionState.setText("Wi-Fi connected · live signal");
        qualityValue.setText(quality);
        qualityValue.setTextColor(color);
        signalValue.setText(lastRssi + " dBm  ·  higher is better");
        signalBars.setLevel(bars);
        bandValue.setText(frequencyLabel(lastFrequency));
        linkRateValue.setText(lastLinkSpeed > 0 ? lastLinkSpeed + " Mbps" : "—");
        signalChart.setSamples(new ArrayList<>(signalHistory));
    }

    private String frequencyLabel(int frequency) {
        if (frequency >= 5925 && frequency <= 7125) return "6 GHz";
        if (frequency >= 4900 && frequency < 5925) return "5 GHz";
        if (frequency >= 2400 && frequency < 2500) return "2.4 GHz";
        return "—";
    }

    private void savePreferredNetwork() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            suggestionMessage.setText("Automatic network suggestions need Android 10 or newer. Use Android Wi-Fi controls to select your network.");
            return;
        }
        String ssid = ssidInput.getText().toString();
        String password = passwordInput.getText().toString();
        boolean openNetwork = openNetworkCheck.isChecked();
        if (ssid.trim().isEmpty()) {
            ssidInput.setError("Enter the network name");
            return;
        }
        if (!openNetwork && (password.length() < 8 || password.length() > 63)) {
            passwordInput.setError("Use the network password (8–63 characters)");
            return;
        }

        try {
            WifiNetworkSuggestion.Builder builder = new WifiNetworkSuggestion.Builder()
                    .setSsid(ssid)
                    .setPriority(100);
            if (!openNetwork) {
                if (wpa3Choice.isChecked()) builder.setWpa3Passphrase(password);
                else builder.setWpa2Passphrase(password);
            }

            if (wifiManager == null) throw new IllegalStateException("Wi-Fi controls are unavailable on this phone.");
            int clearStatus = wifiManager.removeNetworkSuggestions(Collections.emptyList());
            if (clearStatus != WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
                suggestionMessage.setText("Android could not update the previous preference. Check the phone's Wi-Fi control permission for this app.");
                return;
            }
            getPreferences(MODE_PRIVATE).edit().remove("preferred_ssid").apply();
            refreshPreferredLabel();

            List<WifiNetworkSuggestion> suggestions = new ArrayList<>();
            suggestions.add(builder.build());
            int status = wifiManager.addNetworkSuggestions(suggestions);
            if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
                getPreferences(MODE_PRIVATE).edit().putString("preferred_ssid", ssid).apply();
                passwordInput.setText("");
                hideKeyboard();
                refreshPreferredLabel();
                suggestionMessage.setText("Android received the preference. Approve its Wi-Fi prompt if shown; your phone decides when it connects.");
            } else {
                suggestionMessage.setText(suggestionError(status));
            }
        } catch (SecurityException ex) {
            suggestionMessage.setText("Allow this app to control Wi-Fi in Android settings, then try again.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            suggestionMessage.setText(ex.getMessage() == null ? "That network could not be added. Check its name and password." : ex.getMessage());
        }
    }

    private String suggestionError(int status) {
        if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_APP_DISALLOWED) {
            return "Android has not approved Wi-Fi suggestions from this app. Enable Wi-Fi control for Steady Wi-Fi in Settings.";
        }
        if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_INVALID) {
            return "Android rejected these network details. Check the SSID and password, then try again.";
        }
        if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_RESTRICTED_BY_ADMIN) {
            return "Your phone administrator restricts Wi-Fi suggestions.";
        }
        return "Android could not save this preference (code " + status + "). Try again or choose the network in Wi-Fi settings.";
    }

    private void refreshPreferredLabel() {
        if (preferredLabel == null) return;
        String ssid = getPreferences(MODE_PRIVATE).getString("preferred_ssid", "");
        if (ssid.isEmpty()) {
            preferredLabel.setText("No preference saved in this app yet.");
            preferredLabel.setTextColor(MUTED);
            clearPreferenceButton.setVisibility(View.GONE);
        } else {
            preferredLabel.setText("Preferred network: " + ssid);
            preferredLabel.setTextColor(MINT);
            clearPreferenceButton.setVisibility(View.VISIBLE);
        }
    }

    private void confirmClearPreference() {
        new AlertDialog.Builder(this)
                .setTitle("Remove Wi-Fi preference?")
                .setMessage("This removes network suggestions created by Steady Wi-Fi. Android will choose another available connection if it was using that suggestion.")
                .setNegativeButton("Keep it", null)
                .setPositiveButton("Remove", (dialog, which) -> clearPreference())
                .show();
    }

    private void clearPreference() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || wifiManager == null) return;
        try {
            int status = wifiManager.removeNetworkSuggestions(Collections.emptyList());
            if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
                getPreferences(MODE_PRIVATE).edit().remove("preferred_ssid").apply();
                suggestionMessage.setText("The preference from this app was removed.");
                refreshPreferredLabel();
            } else {
                suggestionMessage.setText("Android could not remove the preference. Check this app's Wi-Fi control permission in Settings.");
            }
        } catch (SecurityException ex) {
            suggestionMessage.setText("Allow this app to control Wi-Fi in Android settings, then try again.");
        }
    }

    private void openWifiSettings() {
        Intent intent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            intent = new Intent(Settings.Panel.ACTION_WIFI);
        } else {
            intent = new Intent(Settings.ACTION_WIFI_SETTINGS);
        }
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException ex) {
            startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
        }
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus == null) return;
        InputMethodManager manager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (manager != null) manager.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        focus.clearFocus();
    }

    private LinearLayout vertical(int spacingDp) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        return layout;
    }

    private TextView label(String text, int size, int color) { return label(text, size, color, false); }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private Button button(String text, int fill, int foreground) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(foreground);
        button.setPadding(dp(14), 0, dp(14), 0);
        button.setBackground(rounded(fill, 16, fill == PANEL ? LINE : fill));
        return button;
    }

    private GradientDrawable rounded(int fill, int radiusDp, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        if (stroke != fill) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private GradientDrawable circle(int fill) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setShape(GradientDrawable.OVAL);
        return drawable;
    }

    private LinearLayout.LayoutParams marginParams(int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    private LinearLayout.LayoutParams sizeParams(int width, int height) {
        return new LinearLayout.LayoutParams(dp(width), dp(height));
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private class SignalBars extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int level;

        SignalBars(Context context) { super(context); }

        void setLevel(int value) { level = value; invalidate(); }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float unit = getResources().getDisplayMetrics().density;
            float barWidth = 7 * unit;
            float gap = 4 * unit;
            float total = 4 * barWidth + 3 * gap;
            float start = (getWidth() - total) / 2f;
            float bottom = getHeight() - 3 * unit;
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < 4; i++) {
                float height = (10 + i * 7) * unit;
                paint.setColor(i < level ? MINT : 0x5579E3CF);
                canvas.drawRoundRect(start + i * (barWidth + gap), bottom - height,
                        start + i * (barWidth + gap) + barWidth, bottom,
                        3 * unit, 3 * unit, paint);
            }
        }
    }

    private class SignalChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<Integer> samples = new ArrayList<>();

        SignalChart(Context context) { super(context); }

        void setSamples(List<Integer> values) { samples = values; invalidate(); }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            float pad = 4 * getResources().getDisplayMetrics().density;
            paint.setStrokeWidth(getResources().getDisplayMetrics().density);
            paint.setColor(0x332E5057);
            paint.setStyle(Paint.Style.STROKE);
            for (int i = 1; i <= 3; i++) {
                float y = pad + (height - 2 * pad) * i / 4f;
                canvas.drawLine(0, y, width, y, paint);
            }
            if (samples.isEmpty()) return;
            Path path = new Path();
            float span = Math.max(1, samples.size() - 1);
            for (int i = 0; i < samples.size(); i++) {
                float x = samples.size() == 1 ? width / 2f : width * i / span;
                float normalized = Math.max(0, Math.min(1, (samples.get(i) + 90f) / 50f));
                float y = height - pad - normalized * (height - 2 * pad);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            paint.setColor(MINT);
            paint.setStrokeWidth(2.5f * getResources().getDisplayMetrics().density);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawPath(path, paint);
            if (samples.size() == 1) {
                float y = height - pad - Math.max(0, Math.min(1, (samples.get(0) + 90f) / 50f)) * (height - 2 * pad);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(width / 2f, y, 4 * getResources().getDisplayMetrics().density, paint);
            }
        }
    }
}
