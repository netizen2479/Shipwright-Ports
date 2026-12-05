package com.dishii.soh;

import android.app.Dialog;
import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** A modal view of Android controller events; never changes SDL mappings. */
final class OcarinaGamepadTester extends Dialog implements InputManager.InputDeviceListener {
    private static final int NONE = -1;
    private static final float DEFAULT_NEUTRAL_ZONE = .08f;
    private static final long REFRESH_MS = 50;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable update = this::draw;
    private final InputManager manager;
    private final Set<Integer> held = new TreeSet<>();
    private final Map<Integer, Float> axes = new TreeMap<>();
    private TextView devicesText, buttonText, axisText;
    private int activeId = NONE;
    private String lastKey;
    private boolean refreshPending;

    private OcarinaGamepadTester(MainActivity activity) {
        super(activity);
        manager = (InputManager) activity.getSystemService(Context.INPUT_SERVICE);
        setTitle("Probador de mandos");
        setCanceledOnTouchOutside(false);
    }

    static void show(MainActivity activity) {
        if (!activity.isFinishing() && !activity.isDestroyed()) {
            new OcarinaGamepadTester(activity).show();
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        final Context context = getContext();
        final int padding = dp(16);
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(padding, padding, padding, dp(8));

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout results = new LinearLayout(context);
        results.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(results);
        panel.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView help = new TextView(context);
        help.setText("Presiona botones y mueve las palancas. Suéltalas para comprobar si vuelven a su zona neutra.");
        results.addView(help);
        devicesText = addText(results);
        buttonText = addText(results);
        axisText = addText(results);

        Button close = new Button(context);
        close.setText("Cerrar");
        close.setOnClickListener(view -> dismiss());
        panel.addView(close);
        setContentView(panel);

        Window window = getWindow();
        if (window != null) {
            int width = Math.min(dp(520), context.getResources().getDisplayMetrics().widthPixels - dp(28));
            int height = Math.min(dp(460), context.getResources().getDisplayMetrics().heightPixels - dp(36));
            window.setLayout(width, height);
        }
    }

    private TextView addText(LinearLayout parent) {
        TextView text = new TextView(getContext());
        text.setPadding(0, dp(12), 0, 0);
        parent.addView(text);
        return text;
    }

    private int dp(int value) {
        return Math.round(value * getContext().getResources().getDisplayMetrics().density);
    }

    @Override protected void onStart() {
        super.onStart();
        if (manager != null) manager.registerInputDeviceListener(this, handler);
        draw();
    }

    @Override protected void onStop() {
        if (manager != null) manager.unregisterInputDeviceListener(this);
        handler.removeCallbacks(update);
        refreshPending = false;
        clearEvents();
        super.onStop();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) clearEvents();
        if (isShowing() && devicesText != null) queueDraw();
    }

    private static boolean includesSource(int sources, int source) {
        return (sources & source) == source;
    }

    private static boolean isController(InputDevice device) {
        if (device == null || device.isVirtual()) return false;
        int sources = device.getSources();
        return includesSource(sources, InputDevice.SOURCE_GAMEPAD)
                || includesSource(sources, InputDevice.SOURCE_JOYSTICK);
    }

    private void use(int id) {
        if (id == activeId) return;
        activeId = id;
        clearEvents();
    }

    private void clearEvents() {
        held.clear();
        axes.clear();
        lastKey = null;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) dismiss();
            return true;
        }
        boolean controllerKey = includesSource(event.getSource(), InputDevice.SOURCE_GAMEPAD)
                || includesSource(event.getSource(), InputDevice.SOURCE_JOYSTICK)
                || includesSource(event.getSource(), InputDevice.SOURCE_DPAD)
                || KeyEvent.isGamepadButton(code);
        if (!controllerKey || !isController(event.getDevice())) return super.dispatchKeyEvent(event);

        use(event.getDeviceId());
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
            held.add(code);
            lastKey = buttonName(code) + " · presionado";
        } else if (event.getAction() == KeyEvent.ACTION_UP) {
            held.remove(code);
            lastKey = buttonName(code) + (event.isCanceled() ? " · cancelado" : " · liberado");
        }
        queueDraw();
        return true;
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        InputDevice device = event.getDevice();
        if (!isController(device) || !includesSource(event.getSource(), InputDevice.SOURCE_JOYSTICK)) {
            return super.dispatchGenericMotionEvent(event);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            use(event.getDeviceId());
            for (InputDevice.MotionRange range : device.getMotionRanges()) {
                if (range.getSource() == event.getSource()) {
                    float value = event.getAxisValue(range.getAxis());
                    if (Float.isFinite(value)) axes.put(range.getAxis(), value);
                }
            }
            queueDraw();
        } else if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            if (activeId == event.getDeviceId()) clearEvents();
            queueDraw();
        }
        return true;
    }

    @Override public void onInputDeviceAdded(int deviceId) { queueDraw(); }
    @Override public void onInputDeviceRemoved(int deviceId) {
        if (activeId == deviceId) use(NONE);
        queueDraw();
    }
    @Override public void onInputDeviceChanged(int deviceId) {
        if (activeId == deviceId) clearEvents();
        queueDraw();
    }

    private void queueDraw() {
        if (refreshPending) return;
        refreshPending = true;
        handler.postDelayed(update, REFRESH_MS);
    }

    private void draw() {
        refreshPending = false;
        if (devicesText == null) return;
        StringBuilder devices = new StringBuilder("Mandos conectados:");
        int count = 0;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (isController(device)) {
                devices.append('\n').append(device.getName());
                if (id == activeId) devices.append(" (en prueba)");
                count++;
            }
        }
        if (count == 0) devices.append("\nNinguno detectado.");
        devicesText.setText(devices);

        StringBuilder buttons = new StringBuilder("Último botón: ");
        buttons.append(lastKey == null ? "sin pulsaciones" : lastKey);
        buttons.append("\nPulsados: ");
        if (held.isEmpty()) buttons.append("ninguno");
        boolean comma = false;
        for (int key : held) {
            if (comma) buttons.append(", ");
            buttons.append(buttonName(key));
            comma = true;
        }
        buttonText.setText(buttons);

        StringBuilder motion = new StringBuilder("Ejes analógicos:");
        InputDevice active = InputDevice.getDevice(activeId);
        if (axes.isEmpty()) motion.append("\nMueve una palanca o gatillo para ver sus valores.");
        for (Map.Entry<Integer, Float> entry : axes.entrySet()) {
            int axis = entry.getKey();
            float value = entry.getValue();
            motion.append('\n').append(axisName(axis)).append(": ")
                    .append(String.format(Locale.ROOT, "%+.3f", value));
            InputDevice.MotionRange range = active == null ? null : active.getMotionRange(axis, InputDevice.SOURCE_JOYSTICK);
            if (range != null && isStickAxis(axis) && range.getMin() < 0f && range.getMax() > 0f) {
                float neutral = Math.max(DEFAULT_NEUTRAL_ZONE, range.getFlat());
                motion.append(Math.abs(value) > neutral ? " · fuera de la zona neutra" : " · en zona neutra");
            }
        }
        axisText.setText(motion);
    }

    private static boolean isStickAxis(int axis) {
        return axis == MotionEvent.AXIS_X || axis == MotionEvent.AXIS_Y || axis == MotionEvent.AXIS_Z
                || axis == MotionEvent.AXIS_RX || axis == MotionEvent.AXIS_RY || axis == MotionEvent.AXIS_RZ;
    }

    private static String buttonName(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: return "Cruceta ↑";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "Cruceta ↓";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "Cruceta ←";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "Cruceta →";
            case KeyEvent.KEYCODE_DPAD_CENTER: return "Centro de cruceta";
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "Palanca izquierda (clic)";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "Palanca derecha (clic)";
            case KeyEvent.KEYCODE_BUTTON_START: return "Inicio (START)";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "Selección (SELECT)";
            case KeyEvent.KEYCODE_BUTTON_MODE: return "Modo (MODE)";
            default:
                String name = KeyEvent.keyCodeToString(code);
                return name.startsWith("KEYCODE_BUTTON_") ? name.substring("KEYCODE_BUTTON_".length()) : name;
        }
    }

    private static String axisName(int axis) {
        switch (axis) {
            case MotionEvent.AXIS_X: return "Palanca izquierda X";
            case MotionEvent.AXIS_Y: return "Palanca izquierda Y";
            case MotionEvent.AXIS_LTRIGGER: return "Gatillo izquierdo";
            case MotionEvent.AXIS_RTRIGGER: return "Gatillo derecho";
            case MotionEvent.AXIS_HAT_X: return "Cruceta X";
            case MotionEvent.AXIS_HAT_Y: return "Cruceta Y";
            default:
                String name = MotionEvent.axisToString(axis);
                return name.startsWith("AXIS_") ? "Eje " + name.substring(5) : "Eje " + name;
        }
    }
}
