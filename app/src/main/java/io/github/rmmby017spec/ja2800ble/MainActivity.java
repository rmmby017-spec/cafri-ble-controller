package io.github.rmmby017spec.ja2800ble;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothGattCharacteristic;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MainActivity extends Activity implements BleClient.Listener {
    private static final int REQUEST_PERMISSIONS = 2800;
    private static final String COMMAND_TARGET = "0xFFF1";
    private static final String STATUS_WRITE_TARGET = "0xFFF4";
    private static final String FALLBACK_STATUS_WRITE_TARGET = "0xFFF1";
    private static final String STATUS_TARGET = "0xFFF4";
    private static final long AUTO_CONNECT_DISCOVERY_WINDOW_MS = 2000;

    private final List<BleClient.WriteTarget> writeTargets = new ArrayList<>();
    private final List<BleClient.ScanDevice> scanDevices = new ArrayList<>();
    private final List<String> scanLabels = new ArrayList<>();
    private final Map<String, BleClient.ScanDevice> ja2800Candidates = new LinkedHashMap<>();
    private final StringBuilder logBuffer = new StringBuilder();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.JAPAN);
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private BleClient ble;
    private TextView statusText;
    private TextView powerValueText;
    private TextView currentTempText;
    private TextView setTempText;
    private TextView modeValueText;
    private TextView voltageValueText;
    private TextView lastUpdateText;
    private int selectedSetTempC = 5;
    private ArrayAdapter<String> scanAdapter;
    private int statusRequestGeneration;
    private int statusResponseGeneration;
    private boolean statusPolling;
    private boolean autoConnectDecisionPending;
    private boolean autoConnectSuppressed;

    private final Runnable autoConnectDecision = this::evaluateAutoConnect;

    private final Runnable statusPoller = new Runnable() {
        @Override
        public void run() {
            if (!statusPolling) {
                return;
            }
            requestStatus(false);
            uiHandler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getActionBar() != null) {
            getActionBar().hide();
        }
        ble = new BleClient(this, this);
        buildUi();

        if (!ble.hasBluetooth()) {
            setStatus("この端末は Bluetooth LE に対応していません");
        } else if (!ble.isBluetoothEnabled()) {
            setStatus("Bluetooth を有効にしてください");
        } else {
            setStatus("準備完了。Wayman接続を押してください");
        }
    }

    @Override
    protected void onDestroy() {
        cancelAutoConnectDecision();
        stopStatusPolling();
        ble.close();
        super.onDestroy();
    }

    @Override
    public void onDeviceFound(BleClient.ScanDevice device) {
        appendLog("scan " + device.label());
        if (device.looksLikeJa2800Candidate()) {
            boolean firstSighting = !ja2800Candidates.containsKey(device.address);
            ja2800Candidates.put(device.address, device);
            if (firstSighting) {
                onJa2800CandidateCountChanged();
            }
        }
        for (int i = 0; i < scanDevices.size(); i++) {
            if (scanDevices.get(i).address.equals(device.address)) {
                scanDevices.set(i, device);
                scanLabels.set(i, device.label());
                scanAdapter.notifyDataSetChanged();
                return;
            }
        }
        scanDevices.add(device);
        scanLabels.add(device.label());
        scanAdapter.notifyDataSetChanged();
    }

    @Override
    public void onStatus(String text) {
        setStatus(text);
    }

    @Override
    public void onLog(String text) {
        appendLog(text);
    }

    @Override
    public void onWriteTargetsChanged(List<BleClient.WriteTarget> targets) {
        writeTargets.clear();
        writeTargets.addAll(targets);
        appendLog("write target count: " + targets.size());
        if (findWriteTargetIndex(STATUS_WRITE_TARGET) >= 0 || findWriteTargetIndex(COMMAND_TARGET) >= 0) {
            setStatus("接続完了。操作できます");
            startStatusPolling();
            uiHandler.postDelayed(() -> requestStatus(true), 700);
        } else if (targets.isEmpty()) {
            stopStatusPolling();
            resetDisplayForDisconnect();
        }
    }

    @Override
    public void onOfficialStatus(Ja2800Protocol.Status status) {
        statusResponseGeneration = statusRequestGeneration;
        powerValueText.setText(status.powerOn ? "ON" : "OFF");
        currentTempText.setText(formatTemp(status.currentTempC));
        selectedSetTempC = clampTemp(status.setTempC);
        setTempText.setText(formatTemp(selectedSetTempC));
        modeValueText.setText(energyLabel(status.energyState));
        voltageValueText.setText(voltageLabel(status.batteryState));
        lastUpdateText.setText("最終更新 " + timeFormat.format(new Date()));
        setStatus("状態を更新しました");
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(14), dp(16), dp(18));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("JA2800 BLE Controller 0.1.2");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title, matchWrap());

        statusText = new TextView(this);
        statusText.setTextSize(15);
        statusText.setPadding(0, dp(8), 0, dp(10));
        root.addView(statusText, matchWrap());

        LinearLayout connectRow = row();
        Button scan = button("機器をスキャン");
        scan.setOnClickListener(v -> startDeviceScan());
        Button disconnect = button("切断");
        disconnect.setOnClickListener(v -> ble.disconnect());
        connectRow.addView(scan, weightWrap());
        connectRow.addView(disconnect, weightWrap());
        root.addView(connectRow, matchWrap());

        scanAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, scanLabels);
        ListView deviceList = new ListView(this);
        deviceList.setAdapter(scanAdapter);
        deviceList.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < scanDevices.size()) {
                cancelAutoConnectDecision();
                ble.connect(scanDevices.get(position).device);
            }
        });
        root.addView(deviceList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(180)));

        section(root, "状態");
        powerValueText = valueText("--");
        currentTempText = valueText("-- ℃");
        setTempText = valueText(formatTemp(selectedSetTempC));
        modeValueText = valueText("--");
        voltageValueText = valueText("--");
        lastUpdateText = new TextView(this);
        lastUpdateText.setText("最終更新 未取得");
        lastUpdateText.setTextSize(13);
        lastUpdateText.setPadding(0, dp(4), 0, dp(8));

        infoRow(root, "電源", powerValueText);
        infoRow(root, "現在温度", currentTempText);
        infoRow(root, "設定温度", setTempText);
        infoRow(root, "ECO/MAX", modeValueText);
        infoRow(root, "電圧保護", voltageValueText);
        root.addView(lastUpdateText, matchWrap());

        section(root, "電源");
        LinearLayout powerRow = row();
        powerRow.addView(commandButton("電源ON", Ja2800Protocol.POWER_ON, () -> showPower(true)), weightWrap());
        powerRow.addView(commandButton("電源OFF", Ja2800Protocol.POWER_OFF, () -> showPower(false)), weightWrap());
        root.addView(powerRow, matchWrap());

        section(root, "設定温度");
        LinearLayout tempRow = row();
        Button minus = button("-1 ℃");
        minus.setOnClickListener(v -> changeTemp(-1));
        Button plus = button("+1 ℃");
        plus.setOnClickListener(v -> changeTemp(1));
        tempRow.addView(minus, weightWrap());
        tempRow.addView(plus, weightWrap());
        root.addView(tempRow, matchWrap());

        TextView tempRange = new TextView(this);
        tempRange.setText("-25 ℃ から +20 ℃ まで");
        tempRange.setTextSize(13);
        tempRange.setPadding(0, dp(4), 0, 0);
        root.addView(tempRange, matchWrap());

        section(root, "ECO/MAX");
        LinearLayout modeRow = row();
        modeRow.addView(commandButton("MAX", Ja2800Protocol.ENERGY_MAX, () -> showEnergy(0)), weightWrap());
        modeRow.addView(commandButton("ECO", Ja2800Protocol.ENERGY_ECO, () -> showEnergy(1)), weightWrap());
        root.addView(modeRow, matchWrap());

        section(root, "電圧保護");
        LinearLayout voltageRow = row();
        voltageRow.addView(commandButton("L", Ja2800Protocol.BATTERY_L, () -> showVoltage(0)), weightWrap());
        voltageRow.addView(commandButton("M", Ja2800Protocol.BATTERY_M, () -> showVoltage(1)), weightWrap());
        voltageRow.addView(commandButton("H", Ja2800Protocol.BATTERY_H, () -> showVoltage(2)), weightWrap());
        root.addView(voltageRow, matchWrap());

        setContentView(scroll);
    }

    private void startDeviceScan() {
        if (!ensureBleReady()) {
            return;
        }
        scanDevices.clear();
        scanLabels.clear();
        ja2800Candidates.clear();
        cancelAutoConnectDecision();
        autoConnectSuppressed = false;
        scanAdapter.notifyDataSetChanged();
        setStatus("スキャン中。対象機器を一覧から選んでください");
        ble.startScan();
    }

    private void onJa2800CandidateCountChanged() {
        int count = ja2800Candidates.size();
        if (count > 1) {
            autoConnectSuppressed = true;
            cancelAutoConnectDecision();
            setStatus("JA2800候補が複数あります。一覧から選んでください");
            return;
        }
        if (count == 1 && !autoConnectSuppressed && !autoConnectDecisionPending) {
            autoConnectDecisionPending = true;
            setStatus("JA2800候補を確認中...");
            uiHandler.postDelayed(autoConnectDecision, AUTO_CONNECT_DISCOVERY_WINDOW_MS);
        }
    }

    private void evaluateAutoConnect() {
        autoConnectDecisionPending = false;
        if (!Ja2800Discovery.shouldAutoConnect(
                ja2800Candidates.size(), autoConnectSuppressed)) {
            return;
        }
        BleClient.ScanDevice device = ja2800Candidates.values().iterator().next();
        setStatus("JA2800候補が1台のため自動接続します: " + device.name);
        appendLog("auto connect candidate " + device.name
                + (device.advertisesKnownService ? " advertised-service=FFF0" : ""));
        ble.stopScan();
        ble.connect(device.device);
    }

    private void cancelAutoConnectDecision() {
        uiHandler.removeCallbacks(autoConnectDecision);
        autoConnectDecisionPending = false;
    }

    private Button commandButton(String label, String hex, Runnable optimisticUpdate) {
        Button button = button(label);
        button.setOnClickListener(v -> {
            if (sendOfficialCommand(label, hex, true)) {
                if (optimisticUpdate != null) {
                    optimisticUpdate.run();
                }
                markOperationDone(label);
            }
        });
        return button;
    }

    private void requestStatus(boolean visible) {
        statusRequestGeneration++;
        int generation = statusRequestGeneration;
        if (visible) {
            setStatus("状態更新中...");
            lastUpdateText.setText("更新中...");
        }
        if (sendHexToTarget("状態更新", STATUS_WRITE_TARGET, Ja2800Protocol.GET_STATUS, true, false)) {
            if (visible) {
                uiHandler.postDelayed(() -> showStatusTimeoutIfNeeded(generation, true), 2600);
            }
        }
    }

    private boolean sendOfficialCommand(String label, String hex, boolean refreshAfter) {
        return sendHexToTarget(label, COMMAND_TARGET, hex, true, refreshAfter);
    }

    private void changeTemp(int delta) {
        int next = clampTemp(selectedSetTempC + delta);
        if (next == selectedSetTempC
                && (next == Ja2800Protocol.MIN_TEMP_C || next == Ja2800Protocol.MAX_TEMP_C)) {
            Toast.makeText(this, "設定温度は " + Ja2800Protocol.MIN_TEMP_C + " ℃ ～ "
                    + Ja2800Protocol.MAX_TEMP_C + " ℃ です", Toast.LENGTH_SHORT).show();
            return;
        }
        selectedSetTempC = next;
        setTempText.setText(formatTemp(selectedSetTempC));
        if (sendOfficialCommand("設定温度 " + selectedSetTempC + "C", buildSetTempCommand(selectedSetTempC), true)) {
            markOperationDone("設定温度 " + selectedSetTempC + "C");
        }
    }

    private boolean sendHexToTarget(
            String label,
            String shortUuid,
            String hex,
            boolean writeWithResponse,
            boolean refreshAfter) {
        int index = findWriteTargetIndex(shortUuid);
        String actualUuid = shortUuid;
        if (index < 0 && STATUS_WRITE_TARGET.equals(shortUuid)) {
            index = findWriteTargetIndex(FALLBACK_STATUS_WRITE_TARGET);
            actualUuid = FALLBACK_STATUS_WRITE_TARGET;
        }
        if (index < 0) {
            setStatus("まだ接続準備中です。Wayman接続後、少し待ってから操作してください");
            Toast.makeText(this, shortUuid + " が見つかっていません", Toast.LENGTH_SHORT).show();
            appendLog("send skipped: target missing " + shortUuid + " " + hex);
            return false;
        }
        try {
            byte[] data = Hex.decode(hex);
            BluetoothGattCharacteristic characteristic = writeTargets.get(index).characteristic;
            appendLog("send " + label + " -> " + actualUuid + "  " + Hex.encode(data));
            ble.write(characteristic, data, writeWithResponse);
            if (refreshAfter) {
                uiHandler.postDelayed(() -> requestStatus(false), 900);
            }
            return true;
        } catch (IllegalArgumentException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_SHORT).show();
            return false;
        }
    }

    private int findWriteTargetIndex(String shortUuid) {
        for (int i = 0; i < writeTargets.size(); i++) {
            if (writeTargets.get(i).label.contains(shortUuid)) {
                return i;
            }
        }
        return -1;
    }

    private void readStatusFallback(int generation) {
        if (statusResponseGeneration >= generation) {
            return;
        }
        int index = findWriteTargetIndex(STATUS_TARGET);
        if (index < 0) {
            appendLog("status fallback skipped: target missing " + STATUS_TARGET);
            return;
        }
        appendLog("status fallback read -> " + STATUS_TARGET);
        ble.read(writeTargets.get(index).characteristic);
    }

    private void readAllStatusFallback(int generation) {
        if (statusResponseGeneration >= generation) {
            return;
        }
        appendLog("status fallback read all");
        ble.readAllReadable();
    }

    private void sendStatusFallback(int generation) {
        if (statusResponseGeneration >= generation) {
            return;
        }
        if (STATUS_WRITE_TARGET.equals(FALLBACK_STATUS_WRITE_TARGET)) {
            return;
        }
        if (findWriteTargetIndex(FALLBACK_STATUS_WRITE_TARGET) < 0) {
            return;
        }
        appendLog("status fallback write -> " + FALLBACK_STATUS_WRITE_TARGET);
        sendHexToTarget("状態更新 fallback", FALLBACK_STATUS_WRITE_TARGET, Ja2800Protocol.GET_STATUS, true, false);
    }

    private void showStatusTimeoutIfNeeded(int generation, boolean visible) {
        if (statusResponseGeneration >= generation) {
            return;
        }
        if (visible) {
            setStatus("状態取得の応答待ちです。変わらない場合は再接続してください");
            lastUpdateText.setText("最終更新 未取得");
        }
    }

    private void startStatusPolling() {
        if (statusPolling) {
            return;
        }
        statusPolling = true;
        uiHandler.postDelayed(statusPoller, 2000);
    }

    private void stopStatusPolling() {
        statusPolling = false;
        uiHandler.removeCallbacks(statusPoller);
    }

    private void resetDisplayForDisconnect() {
        powerValueText.setText("--");
        currentTempText.setText("-- ℃");
        modeValueText.setText("--");
        voltageValueText.setText("--");
        lastUpdateText.setText("最終更新 未取得");
    }

    private void markOperationDone(String label) {
        setStatus("送信しました: " + label);
        lastUpdateText.setText("最終操作 " + timeFormat.format(new Date()));
    }

    private void showPower(boolean on) {
        powerValueText.setText(on ? "ON" : "OFF");
    }

    private void showEnergy(int state) {
        modeValueText.setText(energyLabel(state));
    }

    private void showVoltage(int state) {
        voltageValueText.setText(voltageLabel(state));
    }

    private String buildSetTempCommand(int tempC) {
        return Ja2800Protocol.setTemperature(tempC);
    }

    private int clampTemp(int tempC) {
        if (tempC < Ja2800Protocol.MIN_TEMP_C) {
            return Ja2800Protocol.MIN_TEMP_C;
        }
        if (tempC > Ja2800Protocol.MAX_TEMP_C) {
            return Ja2800Protocol.MAX_TEMP_C;
        }
        return tempC;
    }

    private boolean ensureBleReady() {
        if (!ensurePermissions()) {
            return false;
        }
        if (!ble.hasBluetooth()) {
            setStatus("この端末は Bluetooth LE に対応していません");
            return false;
        }
        if (!ble.isBluetoothEnabled()) {
            setStatus("Bluetooth を有効にしてください");
            return false;
        }
        return true;
    }

    private boolean ensurePermissions() {
        List<String> missing = new ArrayList<>();
        for (String permission : requiredPermissions()) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                missing.add(permission);
            }
        }
        if (!missing.isEmpty()) {
            requestPermissions(missing.toArray(new String[0]), REQUEST_PERMISSIONS);
            return false;
        }
        return true;
    }

    private List<String> requiredPermissions() {
        List<String> permissions = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_SCAN);
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT);
        } else {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        return permissions;
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_PERMISSIONS) {
            return;
        }
        for (int result : grantResults) {
            if (result != PackageManager.PERMISSION_GRANTED) {
                setStatus("権限が許可されませんでした");
                return;
            }
        }
        setStatus("権限OK。もう一度 Wayman接続 を押してください");
    }

    private void setStatus(String text) {
        statusText.setText(text);
    }

    private void appendLog(String text) {
        Log.d("Ja2800Ble", text);
        String line = timeFormat.format(new Date()) + "  " + text + "\n";
        logBuffer.append(line);
        int overflow = logBuffer.length() - 24000;
        if (overflow > 0) {
            logBuffer.delete(0, overflow);
        }
    }

    private void section(LinearLayout root, String text) {
        TextView title = new TextView(this);
        title.setText(text);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, dp(16), 0, dp(6));
        root.addView(title, matchWrap());
    }

    private void infoRow(LinearLayout root, String label, TextView value) {
        LinearLayout row = row();
        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextSize(15);
        labelView.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(labelView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(value, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row, matchWrap());
    }

    private TextView valueText(String text) {
        TextView value = new TextView(this);
        value.setText(text);
        value.setTextSize(20);
        value.setTypeface(Typeface.DEFAULT_BOLD);
        value.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        value.setPadding(0, dp(3), 0, dp(3));
        return value;
    }

    private String formatTemp(int tempC) {
        return tempC + " ℃";
    }

    private String energyLabel(int state) {
        if (state == 0) {
            return "MAX";
        }
        if (state == 1) {
            return "ECO";
        }
        return "--";
    }

    private String voltageLabel(int state) {
        if (state == 0) {
            return "L";
        }
        if (state == 1) {
            return "M";
        }
        if (state == 2) {
            return "H";
        }
        return "--";
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private Button button(String text) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(text);
        return button;
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams weightWrap() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f);
        params.setMargins(0, 0, dp(6), 0);
        return params;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
