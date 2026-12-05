package com.dishii.soh;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;
import android.widget.Toast;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Device-specific touch presentation without remapping or intercepting SDL inputs. */
final class OcarinaInputProfiles implements InputManager.InputDeviceListener {
    private static final String MODE_PREFIX = "touch.binding.mode.";
    private static final String PAD_PREFIX = "touch.binding.pad.";
    private static final String HIDE_PREFIX = "touch.pad.visibility.";
    private static final String AUTO_HIDE = "touch.pad.autoHide";
    private static final String PREFERRED = "touch.pad.preferred";
    private static final int INHERIT = 0, HIDE = 1, SHOW = 2;

    private final MainActivity activity;
    private final SharedPreferences prefs;
    private final TouchLayoutEditor editor;
    private final InputManager input;
    private final Runnable changed;
    private boolean listening;
    private String connectedKey;

    OcarinaInputProfiles(MainActivity activity, SharedPreferences prefs, TouchLayoutEditor editor, Runnable changed) {
        this.activity = activity;
        this.prefs = prefs;
        this.editor = editor;
        this.changed = changed;
        this.input = (InputManager)activity.getSystemService(Context.INPUT_SERVICE);
    }

    void start() {
        if (!listening && input != null) {
            input.registerInputDeviceListener(this, new Handler(Looper.getMainLooper()));
            listening = true;
        }
        refresh();
    }

    void stop() {
        if (listening) {
            input.unregisterInputDeviceListener(this);
            listening = false;
        }
    }

    @Override public void onInputDeviceAdded(int id) { if (listening) refresh(); }
    @Override public void onInputDeviceRemoved(int id) { if (listening) refresh(); }
    @Override public void onInputDeviceChanged(int id) { if (listening) refresh(); }

    static boolean isGamepad(InputDevice device) {
        if (device == null || device.isVirtual()) return false;
        int sources = device.getSources();
        return (sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    private List<InputDevice> controllers() {
        List<InputDevice> list = new ArrayList<>();
        if (input == null) return list;
        int[] ids = input.getInputDeviceIds();
        Arrays.sort(ids);
        for (int id : ids) {
            InputDevice device = input.getInputDevice(id);
            if (isGamepad(device)) list.add(device);
        }
        return list;
    }

    private static String deviceKey(InputDevice d) {
        String descriptor = d.getDescriptor();
        if (descriptor == null || descriptor.isEmpty()) descriptor = d.getName();
        String identity = d.getVendorId() + ":" + d.getProductId() + ":" + descriptor;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(digest, android.util.Base64.NO_WRAP | android.util.Base64.URL_SAFE);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    void refresh() {
        String preferred = prefs.getString(PREFERRED, "");
        String first = null, chosen = null;
        for (InputDevice device : controllers()) {
            String key = deviceKey(device);
            if (first == null) first = key;
            if (key.equals(preferred)) { chosen = key; break; }
            if (key.equals(connectedKey)) chosen = key;
        }
        connectedKey = chosen != null ? chosen : first;
        changed.run();
    }

    String contextKey(int mode) {
        return mode + ":" + (connectedKey == null ? "-" : connectedKey);
    }

    int visibilityOverride() {
        if (connectedKey == null) return INHERIT;
        int setting = prefs.getInt(HIDE_PREFIX + connectedKey, INHERIT);
        if (setting == HIDE || setting == SHOW) return setting;
        return prefs.getBoolean(AUTO_HIDE, false) ? HIDE : INHERIT;
    }

    boolean hasAutomaticVisibility() { return visibilityOverride() != INHERIT; }

    boolean hidden(boolean manualHidden) {
        int override = visibilityOverride();
        return override == INHERIT ? manualHidden : override == HIDE;
    }

    String preferredProfile(int mode) {
        String forDevice = connectedKey == null ? null : prefs.getString(PAD_PREFIX + connectedKey, null);
        if (editor.hasProfile(forDevice)) return forDevice;
        if (mode != 1 && mode != 2) return null;
        String forMode = prefs.getString(MODE_PREFIX + mode, null);
        return editor.hasProfile(forMode) ? forMode : null;
    }

    static void updateProfileReferences(SharedPreferences prefs, SharedPreferences.Editor edit, String from, String to) {
        for (Map.Entry<String, ?> entry : prefs.getAll().entrySet()) {
            String key = entry.getKey();
            if ((key.startsWith(MODE_PREFIX) || key.startsWith(PAD_PREFIX)) && from.equals(entry.getValue())) {
                if (to == null) edit.remove(key);
                else edit.putString(key, to);
            }
        }
    }

    void show() {
        boolean auto = prefs.getBoolean(AUTO_HIDE, false);
        String[] choices = {"Perfil para partida normal", "Perfil para Randomizer", "Configurar mandos conectados",
                auto ? "Ocultar controles al conectar: sí" : "Ocultar controles al conectar: no", "Probar botones y ejes"};
        new AlertDialog.Builder(activity).setTitle("Perfiles y mandos")
                .setItems(choices, (dialog, i) -> {
                    if (i == 0 || i == 1) chooseProfile(choices[i], MODE_PREFIX + (i + 1));
                    else if (i == 2) showControllers();
                    else if (i == 3) {
                        prefs.edit().putBoolean(AUTO_HIDE, !auto).apply();
                        activity.onOcarinaAutomationSettingsChanged();
                        show();
                    } else {
                        OcarinaGamepadTester.show(activity);
                    }
                }).setNegativeButton("Cerrar", null).show();
    }

    private void chooseProfile(String title, String key) {
        List<String> names = new ArrayList<>(editor.profileNames());
        List<String> labels = new ArrayList<>();
        labels.add("Sin asignar (mantener la selección)");
        labels.addAll(names);
        String current = prefs.getString(key, null);
        new AlertDialog.Builder(activity).setTitle(title)
                .setSingleChoiceItems(labels.toArray(new String[0]), names.indexOf(current) + 1, (dialog, i) -> {
                    SharedPreferences.Editor edit = prefs.edit();
                    if (i == 0) edit.remove(key);
                    else edit.putString(key, names.get(i - 1));
                    edit.apply();
                    activity.onOcarinaAutomationSettingsChanged();
                    dialog.dismiss();
                }).setNegativeButton("Cerrar", null).show();
    }

    private void showControllers() {
        List<InputDevice> devices = controllers();
        if (devices.isEmpty()) {
            Toast.makeText(activity, "No hay mandos conectados. Conecta uno desde Android.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[devices.size()];
        for (int i = 0; i < devices.size(); i++) {
            InputDevice d = devices.get(i);
            labels[i] = (deviceKey(d).equals(connectedKey) ? "● " : "") + d.getName();
        }
        new AlertDialog.Builder(activity).setTitle("Mandos conectados")
                .setItems(labels, (dialog, i) -> showDevice(devices.get(i)))
                .setNegativeButton("Volver", (dialog, i) -> show()).show();
    }

    private void showDevice(InputDevice device) {
        String key = deviceKey(device);
        boolean preferred = key.equals(prefs.getString(PREFERRED, ""));
        String[] controls = {"Perfil táctil de este mando", "Visibilidad de los controles táctiles",
                preferred ? "Quitar como mando preferido" : "Usar como mando preferido"};
        new AlertDialog.Builder(activity).setTitle(device.getName())
                .setItems(controls, (d, i) -> {
                    if (i == 0) chooseProfile(device.getName(), PAD_PREFIX + key);
                    else if (i == 1) chooseVisibility(device.getName(), key);
                    else {
                        SharedPreferences.Editor edit = prefs.edit();
                        if (preferred) edit.remove(PREFERRED);
                        else edit.putString(PREFERRED, key);
                        edit.apply();
                        activity.onOcarinaAutomationSettingsChanged();
                    }
                }).setNegativeButton("Volver", (d, i) -> showControllers()).show();
    }

    private void chooseVisibility(String title, String key) {
        String setting = HIDE_PREFIX + key;
        String[] choices = {"Usar ajuste general", "Ocultar con este mando", "Mostrar con este mando"};
        new AlertDialog.Builder(activity).setTitle(title)
                .setSingleChoiceItems(choices, prefs.getInt(setting, INHERIT), (d, i) -> {
                    prefs.edit().putInt(setting, i).apply();
                    activity.onOcarinaAutomationSettingsChanged();
                    d.dismiss();
                }).setNegativeButton("Cerrar", null).show();
    }
}
