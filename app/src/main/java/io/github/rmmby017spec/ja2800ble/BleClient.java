package io.github.rmmby017spec.ja2800ble;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;

final class BleClient {
    private static final UUID CLIENT_CHARACTERISTIC_CONFIG =
            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    interface Listener {
        void onDeviceFound(ScanDevice device);

        void onStatus(String text);

        void onLog(String text);

        void onWriteTargetsChanged(List<WriteTarget> targets);

        void onOfficialStatus(Ja2800Protocol.Status status);
    }

    static final class ScanDevice {
        final BluetoothDevice device;
        final String name;
        final String address;
        final int rssi;
        final boolean advertisesKnownService;

        ScanDevice(
                BluetoothDevice device,
                String name,
                String address,
                int rssi,
                boolean advertisesKnownService) {
            this.device = device;
            this.name = name;
            this.address = address;
            this.rssi = rssi;
            this.advertisesKnownService = advertisesKnownService;
        }

        boolean looksLikeJa2800Candidate() {
            return Ja2800Discovery.matchesCandidateName(name);
        }

        String label() {
            String marker = looksLikeJa2800Candidate() ? "★ " : "";
            String serviceHint = advertisesKnownService ? "  FFF0" : "";
            return marker + name + "\n" + address + "  RSSI " + rssi + serviceHint;
        }
    }

    static final class WriteTarget {
        final BluetoothGattCharacteristic characteristic;
        final String label;

        WriteTarget(BluetoothGattCharacteristic characteristic, String label) {
            this.characteristic = characteristic;
            this.label = label;
        }
    }

    private interface GattOperation {
        boolean run();
    }

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Queue<GattOperation> operations = new ArrayDeque<>();

    private BluetoothAdapter adapter;
    private BluetoothLeScanner scanner;
    private ScanCallback scanCallback;
    private BluetoothGatt gatt;
    private boolean operationInFlight;
    private int discoverRetryCount;
    private final Map<String, String> lastScanRecords = new HashMap<>();

    BleClient(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        BluetoothManager manager = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = manager == null ? null : manager.getAdapter();
    }

    boolean hasBluetooth() {
        return adapter != null;
    }

    boolean isBluetoothEnabled() {
        return adapter != null && adapter.isEnabled();
    }

    @SuppressLint("MissingPermission")
    void startScan() {
        if (adapter == null || !adapter.isEnabled()) {
            status("Bluetooth が無効です");
            return;
        }
        stopScan();
        lastScanRecords.clear();

        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) {
            status("BLE スキャナを開始できません");
            return;
        }

        scanCallback = new ScanCallback() {
            @Override
            public void onScanResult(int callbackType, ScanResult result) {
                String scanName = result.getScanRecord() == null ? null : result.getScanRecord().getDeviceName();
                String name = scanName;
                if (name == null || name.length() == 0) {
                    name = safeDeviceName(result.getDevice());
                }
                if (name == null || name.length() == 0) {
                    name = "名前なし";
                }
                List<String> serviceUuids = new ArrayList<>();
                if (result.getScanRecord() != null
                        && result.getScanRecord().getServiceUuids() != null) {
                    for (ParcelUuid serviceUuid : result.getScanRecord().getServiceUuids()) {
                        serviceUuids.add(serviceUuid.getUuid().toString());
                    }
                }
                ScanDevice scanDevice = new ScanDevice(
                        result.getDevice(),
                        name,
                        result.getDevice().getAddress(),
                        result.getRssi(),
                        Ja2800Discovery.advertisesKnownService(serviceUuids));
                listener.onDeviceFound(scanDevice);
                logScanRecordIfUseful(scanDevice, result);
            }

            @Override
            public void onScanFailed(int errorCode) {
                status("スキャン失敗: " + errorCode);
            }
        };

        ScanSettings settings = new ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build();
        scanner.startScan(Collections.emptyList(), settings, scanCallback);
        status("スキャン中");
    }

    private void logScanRecordIfUseful(ScanDevice device, ScanResult result) {
        if (!device.looksLikeJa2800Candidate() || result.getScanRecord() == null) {
            return;
        }

        String record = Hex.encode(result.getScanRecord().getBytes());
        String key = device.address;
        String previous = lastScanRecords.get(key);
        if (record.equals(previous)) {
            return;
        }
        lastScanRecords.put(key, record);
        log("scan " + device.name + " rssi=" + device.rssi + " adv " + record);
    }

    @SuppressLint("MissingPermission")
    void stopScan() {
        if (scanner != null && scanCallback != null) {
            scanner.stopScan(scanCallback);
        }
        scanCallback = null;
    }

    @SuppressLint("MissingPermission")
    void connect(BluetoothDevice device) {
        connect(device, false);
    }

    @SuppressLint("MissingPermission")
    private void connect(BluetoothDevice device, boolean autoConnect) {
        stopScan();
        closeGatt();
        clearQueue();
        discoverRetryCount = 0;

        String name = safeDeviceName(device);
        status((autoConnect ? "待受接続中: " : "接続中: ")
                + (name == null ? device.getAddress() : name));
        log("connect " + device.getAddress() + " auto=" + autoConnect);
        gatt = device.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE);
    }

    @SuppressLint("MissingPermission")
    void connectAddress(String address) {
        if (adapter == null || address == null || address.trim().length() == 0) {
            status("直接接続できません");
            return;
        }
        try {
            connect(adapter.getRemoteDevice(address.trim()));
        } catch (IllegalArgumentException e) {
            status("MACアドレスが不正です: " + address);
        }
    }

    @SuppressLint("MissingPermission")
    void connectAddressAuto(String address) {
        if (adapter == null || address == null || address.trim().length() == 0) {
            status("待受接続できません");
            return;
        }
        try {
            connect(adapter.getRemoteDevice(address.trim()), true);
        } catch (IllegalArgumentException e) {
            status("MACアドレスが不正です: " + address);
        }
    }

    @SuppressLint("MissingPermission")
    void rediscoverServices() {
        BluetoothGatt current = gatt;
        if (current == null) {
            status("未接続です");
            return;
        }
        discoverRetryCount = 0;
        status("サービス確認を再実行中");
        scheduleServiceDiscovery(0);
    }

    @SuppressLint("MissingPermission")
    void disconnect() {
        if (gatt != null) {
            status("切断中");
            gatt.disconnect();
        }
    }

    @SuppressLint("MissingPermission")
    void close() {
        stopScan();
        closeGatt();
        clearQueue();
    }

    @SuppressLint("MissingPermission")
    void readAllReadable() {
        if (!hasGattPermission()) {
            status("Bluetooth接続権限がありません");
            return;
        }
        BluetoothGatt current = gatt;
        if (current == null) {
            status("未接続です");
            return;
        }
        for (BluetoothGattService service : current.getServices()) {
            for (BluetoothGattCharacteristic characteristic : service.getCharacteristics()) {
                if (hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_READ)) {
                    enqueue(() -> {
                        log("read -> " + shortUuid(characteristic.getUuid()));
                        return gatt != null && gatt.readCharacteristic(characteristic);
                    });
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    void read(BluetoothGattCharacteristic characteristic) {
        if (!hasGattPermission()) {
            status("Bluetooth接続権限がありません");
            return;
        }
        if (characteristic == null) {
            status("Read 先がありません");
            return;
        }
        if (!hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_READ)) {
            status("この項目はReadできません");
            return;
        }
        enqueue(() -> {
            BluetoothGatt current = gatt;
            if (current == null) {
                return false;
            }
            log("read -> " + shortUuid(characteristic.getUuid()));
            return current.readCharacteristic(characteristic);
        });
    }

    @SuppressLint("MissingPermission")
    void write(BluetoothGattCharacteristic characteristic, byte[] data, boolean writeWithResponse) {
        if (!hasGattPermission()) {
            status("Bluetooth接続権限がありません");
            return;
        }
        if (characteristic == null) {
            status("Write 先を選んでください");
            return;
        }
        if (data == null || data.length == 0) {
            status("送信データが空です");
            return;
        }
        byte[] copy = data.clone();
        enqueue(() -> {
            BluetoothGatt current = gatt;
            if (current == null) {
                return false;
            }
            int writeType;
            String writeTypeName;
            if (writeWithResponse && hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_WRITE)) {
                writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
                writeTypeName = "DEFAULT";
            } else if (hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) {
                writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
                writeTypeName = "NO_RESPONSE";
            } else {
                writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
                writeTypeName = "DEFAULT";
            }
            log("write(" + writeTypeName + ") -> "
                    + shortUuid(characteristic.getUuid()) + "  " + Hex.encode(copy));
            boolean noResponse = writeType == BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
            boolean started;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                started = current.writeCharacteristic(characteristic, copy, writeType)
                        == BluetoothStatusCodes.SUCCESS;
            } else {
                characteristic.setWriteType(writeType);
                characteristic.setValue(copy);
                started = current.writeCharacteristic(characteristic);
            }
            if (started && noResponse) {
                handler.postDelayed(() -> {
                    log("write no-response assumed done " + shortUuid(characteristic.getUuid()));
                    finishOperation();
                }, 300);
            }
            return started;
        });
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
            log("connection status=" + status + " state=" + newState);
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                status("接続しました。サービス確認中");
                log("mtu request skipped");
                discoverRetryCount = 0;
                scheduleServiceDiscovery(700);
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                status("切断されました");
                handler.post(() -> listener.onWriteTargetsChanged(Collections.emptyList()));
                clearQueue();
                discoverRetryCount = 0;
                closeGatt();
            }
        }

        @Override
        public void onMtuChanged(BluetoothGatt gatt, int mtu, int status) {
            log("mtu status=" + status + " mtu=" + mtu);
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt gatt, int status) {
            log("services discovered status=" + status);
            if (status != BluetoothGatt.GATT_SUCCESS) {
                status("サービス確認に失敗しました: " + status);
                return;
            }
            List<WriteTarget> writeTargets = new ArrayList<>();
            for (BluetoothGattService service : gatt.getServices()) {
                log("service " + service.getUuid());
                for (BluetoothGattCharacteristic characteristic : service.getCharacteristics()) {
                    log("  char " + characteristic.getUuid() + "  " + properties(characteristic));
                    if (isWritable(characteristic)) {
                        writeTargets.add(new WriteTarget(characteristic, targetLabel(service, characteristic)));
                    }
                    if (isNotifiable(characteristic)) {
                        enableNotification(characteristic);
                    }
                }
            }
            handler.post(() -> listener.onWriteTargetsChanged(writeTargets));
            status("サービス確認完了。Write 候補 " + writeTargets.size() + " 件");
        }

        @Override
        public void onCharacteristicRead(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic, int status) {
            byte[] value = characteristic.getValue();
            handleRead(characteristic, value, status);
        }

        @Override
        public void onCharacteristicRead(
                BluetoothGatt gatt,
                BluetoothGattCharacteristic characteristic,
                byte[] value,
                int status) {
            handleRead(characteristic, value, status);
        }

        @Override
        public void onCharacteristicWrite(
                BluetoothGatt gatt,
                BluetoothGattCharacteristic characteristic,
                int status) {
            log("write done status=" + status + " " + statusName(status)
                    + " " + shortUuid(characteristic.getUuid()));
            finishOperation();
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic) {
            handleChanged(characteristic, characteristic.getValue());
        }

        @Override
        public void onCharacteristicChanged(
                BluetoothGatt gatt,
                BluetoothGattCharacteristic characteristic,
                byte[] value) {
            handleChanged(characteristic, value);
        }

        @Override
        public void onDescriptorWrite(
                BluetoothGatt gatt,
                BluetoothGattDescriptor descriptor,
                int status) {
            log("descriptor write status=" + status + " " + shortUuid(descriptor.getCharacteristic().getUuid()));
            finishOperation();
        }
    };

    private void handleRead(BluetoothGattCharacteristic characteristic, byte[] value, int status) {
        String shortUuid = shortUuid(characteristic.getUuid());
        log("read <- status=" + status
                + " " + shortUuid
                + "  " + Hex.encode(value)
                + asciiSuffix(value));
        if (status == BluetoothGatt.GATT_SUCCESS) {
            if ("0xFD02".equals(shortUuid)) {
                logFd02Response(value);
            }
            logOfficialResponse(value);
        }
        finishOperation();
    }

    private void handleChanged(BluetoothGattCharacteristic characteristic, byte[] value) {
        String shortUuid = shortUuid(characteristic.getUuid());
        log("notify <- " + shortUuid
                + "  " + Hex.encode(value)
                + asciiSuffix(value));
        if ("0xFD02".equals(shortUuid)) {
            logFd02Response(value);
        }
        logOfficialResponse(value);
    }

    private void logFd02Response(byte[] value) {
        if (value == null || value.length == 0) {
            log("FD02 response: empty");
            return;
        }
        if ((value[0] & 0xFF) == 0x80 && value.length >= 2) {
            StringBuilder message = new StringBuilder();
            message.append("FD02 response: head=80 cmd=")
                    .append(String.format(Locale.US, "%02X", value[1] & 0xFF));
            if (value.length >= 3) {
                message.append(" result=")
                        .append(String.format(Locale.US, "%02X", value[2] & 0xFF));
            }
            log(message.toString());
        } else {
            log("FD02 response: raw " + Hex.encode(value));
        }
    }

    private void logOfficialResponse(byte[] value) {
        if (value == null || value.length < 4) {
            return;
        }
        if ((value[0] & 0xFF) != 0xAA || (value[1] & 0xFF) != 0xC0) {
            return;
        }
        String command = String.format(Locale.US, "%02X", value[2] & 0xFF);
        StringBuilder message = new StringBuilder();
        message.append("official response: cmd=").append(command);
        Ja2800Protocol.Status status = Ja2800Protocol.parseStatus(value);
        if (status != null) {
            message.append(" power=")
                    .append(status.powerOn ? "ON" : "OFF");
            message.append(" current=")
                    .append(status.currentTempC)
                    .append("C set=")
                    .append(status.setTempC)
                    .append("C mode=")
                    .append(energyLabel(status.energyState))
                    .append(" voltage=")
                    .append(batteryLabel(status.batteryState));
            message.append(" fields=")
                    .append(String.format(Locale.US,
                            "%02X %02X %02X %02X %02X %02X %02X %02X %02X %02X %02X",
                            value[4] & 0xFF,
                            value[5] & 0xFF,
                            value[6] & 0xFF,
                            value[7] & 0xFF,
                            value[8] & 0xFF,
                            value[9] & 0xFF,
                            value[10] & 0xFF,
                            value[11] & 0xFF,
                            value[12] & 0xFF,
                            value[13] & 0xFF,
                            value[14] & 0xFF));
            handler.post(() -> listener.onOfficialStatus(status));
        } else if ((value[2] & 0xFF) == 0xF2) {
            message.append(" invalid status frame");
        }
        log(message.toString());
    }

    private String energyLabel(int state) {
        if (state == 0) {
            return "MAX";
        }
        if (state == 1) {
            return "ECO";
        }
        return String.format(Locale.US, "%02X", state);
    }

    private String batteryLabel(int state) {
        if (state == 0) {
            return "L";
        }
        if (state == 1) {
            return "M";
        }
        if (state == 2) {
            return "H";
        }
        return String.format(Locale.US, "%02X", state);
    }

    @SuppressLint("MissingPermission")
    private void enableNotification(BluetoothGattCharacteristic characteristic) {
        enqueue(() -> {
            if (!hasGattPermission()) {
                status("Bluetooth接続権限がありません");
                return false;
            }
            BluetoothGatt current = gatt;
            if (current == null) {
                return false;
            }
            BluetoothGattDescriptor descriptor = characteristic.getDescriptor(CLIENT_CHARACTERISTIC_CONFIG);
            if (descriptor == null) {
                log("notify skip: CCCDなし " + shortUuid(characteristic.getUuid()));
                return false;
            }

            boolean indication = hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_INDICATE);
            byte[] value = indication
                    ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                    : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
            boolean enabled = current.setCharacteristicNotification(characteristic, true);
            if (!enabled) {
                log("notify set failed " + shortUuid(characteristic.getUuid()));
                return false;
            }
            log("notify enable -> " + shortUuid(characteristic.getUuid()));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return current.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS;
            }
            descriptor.setValue(value);
            return current.writeDescriptor(descriptor);
        });
    }

    @SuppressLint("MissingPermission")
    private void scheduleServiceDiscovery(long delayMillis) {
        handler.postDelayed(() -> {
            BluetoothGatt current = gatt;
            if (current == null) {
                return;
            }
            discoverRetryCount++;
            log("discover services try=" + discoverRetryCount);
            boolean started = current.discoverServices();
            log("discover services started=" + started);
            if (!started && discoverRetryCount < 5) {
                scheduleServiceDiscovery(1200);
            }
        }, delayMillis);
    }

    @SuppressLint("MissingPermission")
    private void closeGatt() {
        if (gatt != null) {
            gatt.close();
            gatt = null;
        }
    }

    private void enqueue(GattOperation operation) {
        synchronized (operations) {
            operations.add(operation);
        }
        drainQueue();
    }

    private void drainQueue() {
        handler.post(() -> {
            GattOperation operation;
            synchronized (operations) {
                if (operationInFlight) {
                    return;
                }
                operation = operations.poll();
                if (operation == null) {
                    return;
                }
                operationInFlight = true;
            }

            boolean started;
            try {
                started = operation.run();
            } catch (RuntimeException e) {
                log("operation error: " + e.getMessage());
                started = false;
            }
            if (!started) {
                finishOperation();
            }
        });
    }

    private void finishOperation() {
        synchronized (operations) {
            operationInFlight = false;
        }
        handler.postDelayed(this::drainQueue, 120);
    }

    private void clearQueue() {
        synchronized (operations) {
            operations.clear();
            operationInFlight = false;
        }
    }

    private void status(String text) {
        handler.post(() -> listener.onStatus(text));
    }

    private void log(String text) {
        handler.post(() -> listener.onLog(text));
    }

    private boolean isWritable(BluetoothGattCharacteristic characteristic) {
        return hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_WRITE)
                || hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE);
    }

    private boolean isNotifiable(BluetoothGattCharacteristic characteristic) {
        return hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_NOTIFY)
                || hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_INDICATE);
    }

    private boolean hasProperty(BluetoothGattCharacteristic characteristic, int property) {
        return (characteristic.getProperties() & property) == property;
    }

    private boolean hasGattPermission() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    private String properties(BluetoothGattCharacteristic characteristic) {
        List<String> names = new ArrayList<>();
        if (hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_READ)) {
            names.add("READ");
        }
        if (hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_WRITE)) {
            names.add("WRITE");
        }
        if (hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) {
            names.add("WRITE_NO_RESPONSE");
        }
        if (hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_NOTIFY)) {
            names.add("NOTIFY");
        }
        if (hasProperty(characteristic, BluetoothGattCharacteristic.PROPERTY_INDICATE)) {
            names.add("INDICATE");
        }
        if (names.isEmpty()) {
            return "props=" + characteristic.getProperties();
        }

        StringBuilder joined = new StringBuilder();
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) {
                joined.append(',');
            }
            joined.append(names.get(i));
        }
        return joined.toString();
    }

    private String targetLabel(BluetoothGattService service, BluetoothGattCharacteristic characteristic) {
        return shortUuid(service.getUuid()) + " / " + shortUuid(characteristic.getUuid())
                + "  " + properties(characteristic);
    }

    private String shortUuid(UUID uuid) {
        String text = uuid.toString();
        if (text.endsWith("-0000-1000-8000-00805f9b34fb")) {
            return "0x" + text.substring(4, 8).toUpperCase(Locale.US);
        }
        return text;
    }

    private String asciiSuffix(byte[] value) {
        String ascii = Hex.asciiPreview(value);
        return ascii.length() == 0 ? "" : "  \"" + ascii + "\"";
    }

    private String statusName(int status) {
        if (status == BluetoothGatt.GATT_SUCCESS) {
            return "(OK)";
        }
        if (status == BluetoothGatt.GATT_FAILURE) {
            return "(GATT_FAILURE)";
        }
        if (status == 133) {
            return "(GATT_ERROR_133)";
        }
        return "";
    }

    @SuppressLint("MissingPermission")
    private String safeDeviceName(BluetoothDevice device) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        try {
            return device.getName();
        } catch (SecurityException ignored) {
            return null;
        }
    }
}
