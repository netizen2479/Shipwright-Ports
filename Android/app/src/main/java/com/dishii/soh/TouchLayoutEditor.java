package com.dishii.soh;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.constraintlayout.widget.ConstraintLayout;
import java.util.LinkedHashMap;
import java.util.Map;

/** Keeps factory layout anchors separate from user-defined hit targets. */
final class TouchLayoutEditor {
    private final MainActivity activity;
    private final SharedPreferences prefs;
    private final ViewGroup group;
    private final Button gear;
    private final View[] controls;
    private final String[] labels;
    private final Map<View, View> faceAnchors = new LinkedHashMap<>();
    private final View shield;
    private View selected;
    private float downX, downY, startX, startY;
    private boolean dragged;
    boolean editing;

    TouchLayoutEditor(MainActivity activity, SharedPreferences prefs, ViewGroup group,
                      Button gear, View[] controls, String[] labels) {
        this.activity = activity;
        this.prefs = prefs;
        active = prefs.getString(ACTIVE, ORIGINAL);
        this.group = group;
        this.gear = gear;
        this.controls = controls;
        this.labels = labels;

        // The fixed stick needs to receive touches even on the camera side.
        View stick = controls[0];
        ViewGroup.LayoutParams stickParams = stick.getLayoutParams();
        group.removeView(stick);
        group.addView(stick, group.indexOfChild(group.findViewById(R.id.right_screen_area)) + 1, stickParams);

        FrameLayout cluster = group.findViewById(R.id.action_button_cluster);
        for (int i = cluster.getChildCount() - 1; i >= 0; i--) {
            View button = cluster.getChildAt(i);
            View anchor = new View(activity);
            ViewGroup.LayoutParams params = button.getLayoutParams();
            cluster.removeView(button);
            cluster.addView(anchor, i, params);
            faceAnchors.put(button, anchor);
            ConstraintLayout.LayoutParams target = new ConstraintLayout.LayoutParams(params.width, params.height);
            target.leftToLeft = 0;
            target.topToTop = 0;
            group.addView(button, target);
        }
        shield = new View(activity);
        shield.setElevation(1000 * activity.getResources().getDisplayMetrics().density);
        shield.setOnTouchListener((v, e) -> editGesture(e));
        group.addView(shield, new ConstraintLayout.LayoutParams(-1, -1));
        shield.setVisibility(View.GONE);
        group.getViewTreeObserver().addOnGlobalLayoutListener(this::refresh);
    }

    View anchor(View button) { return faceAnchors.get(button); }

    private static final String ACTIVE = "touch.profile.active";
    private static final String NAMES = "touch.profile.names";
    private static final String ORIGINAL = "Principal";
    private String active;

    String profileKey(String key) {
        return prefix(active) + key;
    }

    private String prefix(String name) {
        return ORIGINAL.equals(name) ? "" : "touch.profile." + name.length() + "." + name + ".";
    }

    private String key(View view, String setting) {
        return profileKey("ocarina.v04." + view.getResources().getResourceEntryName(view.getId()) + "." + setting);
    }

    private int percent(View view, String setting) {
        int fallback = 100;
        if (faceAnchors.containsKey(view)) {
            fallback = prefs.getInt(profileKey(setting.equals("size") ? "ocarinaActionSize" : "ocarinaActionOpacity"), 100);
        }
        return prefs.getInt(key(view, setting), fallback);
    }

    float scale(View view) {
        if (!faceAnchors.containsKey(view) && view.getParent() != group) return 1f;
        return percent(view, "size") / 100f;
    }

    void refresh() {
        for (View view : controls) {
            View anchor = faceAnchors.get(view);
            if (anchor != null) {
                ViewGroup.LayoutParams p = view.getLayoutParams();
                if (p.width != anchor.getLayoutParams().width || p.height != anchor.getLayoutParams().height) {
                    p.width = anchor.getLayoutParams().width;
                    p.height = anchor.getLayoutParams().height;
                    view.setLayoutParams(p);
                }
            }
            if (!view.isPressed()) {
                view.setScaleX(scale(view));
                view.setScaleY(scale(view));
            }
            view.setAlpha(percent(view, "opacity") / 100f);
            if (view == controls[0] && !editing && prefs.getBoolean("touchLeftStickFloating", false)) continue;
            if (!(dragged && selected == view)) position(view);
        }
    }

    void position(View v) {
        if (group.getWidth() == 0 || v.getWidth() == 0) return;
        View anchor = faceAnchors.get(v);
        float x = v.getLeft(), y = v.getTop();
        if (anchor != null) {
            View parent = (View) anchor.getParent();
            float legacy = prefs.getInt(profileKey("ocarinaActionSize"), 100) / 100f;
            x = parent.getX() + parent.getWidth()/2f + legacy * (anchor.getLeft() + anchor.getWidth()/2f - parent.getWidth()/2f) - v.getWidth()/2f;
            y = parent.getY() + parent.getHeight()/2f + legacy * (anchor.getTop() + anchor.getHeight()/2f - parent.getHeight()/2f) - v.getHeight()/2f;
        }
        if (prefs.contains(key(v, "x"))) {
            x = prefs.getFloat(key(v, "x"), .5f) * group.getWidth() - v.getWidth()/2f;
            y = prefs.getFloat(key(v, "y"), .5f) * group.getHeight() - v.getHeight()/2f;
        }
        place(v, x, y);
    }

    private void place(View v, float x, float y) {
        v.setX(clamp(x, group.getWidth(), v.getWidth(), scale(v)));
        v.setY(clamp(y, group.getHeight(), v.getHeight(), scale(v)));
    }

    private static float clamp(float origin, int extent, int size, float scale) {
        float margin = (scale - 1f) * size / 2f;
        return Math.max(margin, Math.min(extent - size - margin, origin));
    }

    void open() {
        editing = true;
        gear.setText("✓");
        gear.setOnLongClickListener(v -> { profiles(); return true; });
        gear.setContentDescription("Terminar edición");
        shield.setVisibility(View.VISIBLE);
        refresh();
        android.widget.Toast.makeText(activity, "Arrastra un control o tócalo para ajustarlo. Mantén pulsado ✓ para cambiar de perfil.", android.widget.Toast.LENGTH_LONG).show();
    }

    void close() {
        gear.setOnLongClickListener(null);
        gear.setLongClickable(false);
        editing = false;
        selected = null;
        dragged = false;
        shield.setVisibility(View.GONE);
        gear.setText("⚙");
        gear.setContentDescription("Editor de controles");
    }

    private boolean editGesture(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                downY = y;
                selected = null;
                dragged = false;
                for (int i = group.getChildCount()-1; i >= 0 && selected == null; i--) {
                    View child = group.getChildAt(i);
                    for (View v : controls) {
                        if (child != v) continue;
                        float dx = x - v.getX() - v.getWidth()/2f;
                        float dy = y - v.getY() - v.getHeight()/2f;
                        if (Math.abs(dx) <= v.getWidth()*scale(v)/2 && Math.abs(dy) <= v.getHeight()*scale(v)/2) {
                            selected = v;
                            startX = v.getX();
                            startY = v.getY();
                        }
                    }
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(x-downX, y-downY) > ViewConfiguration.get(activity).getScaledTouchSlop()) dragged = true;
                if (dragged && selected != null) place(selected, startX+x-downX, startY+y-downY);
                break;
            case MotionEvent.ACTION_UP:
                if (dragged && selected != null) {
                    View v = selected;
                    prefs.edit().putFloat(key(v,"x"), (v.getX()+v.getWidth()/2f)/group.getWidth())
                            .putFloat(key(v,"y"), (v.getY()+v.getHeight()/2f)/group.getHeight()).apply();
                } else if (!dragged) {
                    if (selected == null) choose(); else settings(selected);
                }
                // Fall through to clear the gesture.
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                boolean interrupted = e.getActionMasked() != MotionEvent.ACTION_UP;
                selected = null;
                dragged = interrupted;
                refresh();
                break;
        }
        return true;
    }

    private void profiles() {
        java.util.TreeSet<String> names = new java.util.TreeSet<>(
                prefs.getStringSet(NAMES, java.util.Collections.singleton(ORIGINAL)));
        String[] items = names.toArray(new String[0]);
        new AlertDialog.Builder(activity).setTitle("Perfil de controles")
                .setSingleChoiceItems(items, java.util.Arrays.asList(items).indexOf(active), (dialog, i) -> {
                    active = items[i];
                    prefs.edit().putString(ACTIVE, active).apply();
                    dialog.dismiss();
                    refresh();
                })
                .setPositiveButton("Crear copia", (dialog, which) -> copyProfile(names))
                .setNegativeButton("Cerrar", null).show();
    }

    private void copyProfile(java.util.Set<String> names) {
        android.widget.EditText input = new android.widget.EditText(activity);
        input.setSingleLine(true);
        input.setHint("Nombre del perfil");
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Copiar " + active)
                .setView(input).setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty() || names.contains(name)) {
                input.setError("Escribe un nombre nuevo");
                return;
            }
            SharedPreferences.Editor edit = prefs.edit();
            String source = prefix(active);
            String target = prefix(name);
            for (Map.Entry<String, ?> item : prefs.getAll().entrySet()) {
                if (!item.getKey().startsWith(source)) continue;
                String key = item.getKey().substring(source.length());
                if (!key.startsWith("ocarina.v04.") && !key.equals("ocarinaActionSize")
                        && !key.equals("ocarinaActionOpacity")) continue;
                Object value = item.getValue();
                if (value instanceof Float) edit.putFloat(target + key, (Float)value);
                if (value instanceof Integer) edit.putInt(target + key, (Integer)value);
            }
            names.add(name);
            edit.putStringSet(NAMES, names).putString(ACTIVE, name).apply();
            active = name;
            dialog.dismiss();
            refresh();
        });
    }

    private void choose() {
        String[] choices = java.util.Arrays.copyOf(labels, labels.length + 2);
        choices[labels.length] = "Ajustar grupo ABXY";
        choices[labels.length + 1] = "Perfiles · " + active;
        new AlertDialog.Builder(activity).setTitle("Controles táctiles").setItems(choices, (d,i) -> {
                    if (i == controls.length) activity.showOcarinaTouchSettings();
                    else if (i == controls.length + 1) profiles();
                    else settings(controls[i]);
                })
                .setPositiveButton("Cerrar", null).setNeutralButton("Restaurar todo", (d,i) -> {
                    new AlertDialog.Builder(activity).setMessage("¿Restaurar todos los controles a sus valores originales?")
                            .setNegativeButton("Cancelar", null).setPositiveButton("Restaurar", (dialog,which) -> {
                                SharedPreferences.Editor edit = prefs.edit();
                                for (View v : controls) clear(edit, v);
                                edit.remove(profileKey("ocarinaActionSize")).remove(profileKey("ocarinaActionOpacity")).apply();
                                refresh();
                            }).show();
                }).show();
    }

    private void clear(SharedPreferences.Editor edit, View v) {
        for (String suffix : new String[]{"x","y","size","opacity"}) edit.remove(key(v,suffix));
    }

    private void settings(View v) {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(16 * activity.getResources().getDisplayMetrics().density);
        panel.setPadding(pad,pad,pad,pad);
        panel.setBackgroundColor(0xff163c30);
        slider(panel,v,"Tamaño","size",50,150);
        slider(panel,v,"Opacidad","opacity",20,100);
        String name = labels[java.util.Arrays.asList(controls).indexOf(v)];
        new AlertDialog.Builder(activity).setTitle(name).setView(panel).setPositiveButton("Listo",null)
                .setNeutralButton("Restaurar", (d,i) -> {
                    SharedPreferences.Editor edit = prefs.edit();
                    clear(edit,v);
                    edit.apply();
                    refresh();
                }).show();
    }

    private void slider(LinearLayout panel, View v, String title, String setting, int min, int max) {
        TextView label = new TextView(activity);
        label.setTextColor(0xfff6e8bc);
        label.setText(title + " " + percent(v,setting) + "%");
        panel.addView(label);
        SeekBar bar = new SeekBar(activity);
        bar.setMax(max-min);
        bar.setProgress(percent(v,setting)-min);
        panel.addView(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int p, boolean user) {
                if (!user) return;
                prefs.edit().putInt(key(v,setting), p+min).apply();
                label.setText(title + " " + (p+min) + "%");
                refresh();
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
    }
}
