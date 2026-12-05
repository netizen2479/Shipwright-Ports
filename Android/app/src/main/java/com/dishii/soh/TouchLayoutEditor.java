package com.dishii.soh;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.Intent;
import android.os.Bundle;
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
    private boolean gridEnabled;
    private static final String GRID = "touch.editor.grid";
    boolean editing;

    TouchLayoutEditor(MainActivity activity, SharedPreferences prefs, ViewGroup group,
                      Button gear, View[] controls, String[] labels) {
        this.activity = activity;
        this.prefs = prefs;
        active = prefs.getString(ACTIVE, ORIGINAL);
        if (!names().contains(active)) active = ORIGINAL;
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
        gridEnabled = prefs.getBoolean(GRID, false);
        shield = new View(activity) {
            private final android.graphics.Paint lines = new android.graphics.Paint();
            @Override protected void onDraw(android.graphics.Canvas canvas) {
                super.onDraw(canvas);
                if (!gridEnabled) return;
                lines.setColor(0x48F6E8BC);
                for (int i = 1; i < 20; i++) {
                    float x = getWidth() * i / 20f, y = getHeight() * i / 20f;
                    canvas.drawLine(x, 0, x, getHeight(), lines);
                    canvas.drawLine(0, y, getWidth(), y, lines);
                }
            }
        };
        shield.setWillNotDraw(false);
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
    private static final String FAVORITES = "touch.profile.favorites";
    private static final String PENDING_EXPORT = "touch.profile.pendingExport";
    private static final int EXPORT_PROFILE = 7831, IMPORT_PROFILE = 7832;
    private final Map<String, java.util.ArrayDeque<Map<String, Object>>> undo = new LinkedHashMap<>();
    private String active, pendingExport;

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
        gear.setOnLongClickListener(v -> { activity.showOcarinaInputProfiles(); return true; });
        editing = false;
        selected = null;
        dragged = false;
        shield.setVisibility(View.GONE);
        gear.setText("⚙");
        gear.setContentDescription("Editor de controles. Mantén pulsado para perfiles y mandos.");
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
                if (dragged && selected != null) {
                    float nextX = startX + x - downX, nextY = startY + y - downY;
                    if (gridEnabled) {
                        nextX = snap(nextX, group.getWidth(), selected.getWidth());
                        nextY = snap(nextY, group.getHeight(), selected.getHeight());
                    }
                    place(selected, nextX, nextY);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (dragged && selected != null) {
                    View v = selected;
                    storePosition(v);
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

    private static float snap(float start, int extent, int size) {
        if (extent <= 0) return start;
        float step = extent / 20f;
        return Math.round((start + size / 2f) / step) * step - size / 2f;
    }

    private void storePosition(View v) {
        if (group.getWidth() <= 0 || group.getHeight() <= 0) return;
        Map<String, Object> before = snapshot();
        prefs.edit().putFloat(key(v,"x"), unit((v.getX()+v.getWidth()/2f)/group.getWidth()))
                .putFloat(key(v,"y"), unit((v.getY()+v.getHeight()/2f)/group.getHeight())).apply();
        remember(before);
    }

    private static float unit(float v) { return Math.max(0f, Math.min(1f, v)); }

    private void moveOneStep(View control, int dx, int dy) {
        if (group.getWidth() <= 0 || group.getHeight() <= 0) return;
        float step = 2 * activity.getResources().getDisplayMetrics().density;
        place(control, control.getX() + step * dx, control.getY() + step * dy);
        storePosition(control);
        refresh();
    }

    java.util.Set<String> profileNames() { return names(); }

    boolean hasProfile(String name) { return name != null && names().contains(name); }

    void applyAutomaticProfile(String preferred) {
        if (editing) return;
        String selected = hasProfile(preferred) ? preferred : prefs.getString(ACTIVE, ORIGINAL);
        if (!hasProfile(selected)) selected = ORIGINAL;
        if (!selected.equals(active)) {
            active = selected;
            refresh();
        }
    }

    private java.util.Set<String> names() {
        java.util.TreeSet<String> result = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER.thenComparing(java.util.Comparator.naturalOrder()));
        result.add(ORIGINAL);
        result.addAll(prefs.getStringSet(NAMES, java.util.Collections.singleton(ORIGINAL)));
        return result;
    }

    private java.util.Set<String> settingsKeys() {
        java.util.Set<String> keys = new java.util.LinkedHashSet<>();
        keys.add("ocarinaActionSize");
        keys.add("ocarinaActionOpacity");
        for (View control : controls) {
            for (String suffix : new String[]{"x", "y", "size", "opacity"}) {
                keys.add("ocarina.v04." + control.getResources().getResourceEntryName(control.getId()) + "." + suffix);
            }
        }
        return keys;
    }

    Map<String, Object> snapshot() {
        String source = prefix(active);
        Map<String, ?> all = prefs.getAll();
        Map<String, Object> values = new LinkedHashMap<>();
        for (String key : settingsKeys()) {
            Object value = all.get(source + key);
            if (value instanceof Float || value instanceof Integer) values.put(key, value);
        }
        return values;
    }

    private void assign(SharedPreferences.Editor edit, String name, Map<String, Object> data) {
        String dest = prefix(name);
        for (String key : settingsKeys()) {
            Object value = data.get(key);
            if (value instanceof Float) edit.putFloat(dest + key, (Float)value);
            else if (value instanceof Integer) edit.putInt(dest + key, (Integer)value);
            else edit.remove(dest + key);
        }
    }

    void remember(Map<String, Object> before) {
        if (before == null || before.equals(snapshot())) return;
        java.util.ArrayDeque<Map<String, Object>> stack = undo.computeIfAbsent(active, k -> new java.util.ArrayDeque<>());
        if (stack.size() == 20) stack.removeFirst();
        stack.addLast(before);
    }

    private void undoLast() {
        java.util.ArrayDeque<Map<String, Object>> stack = undo.get(active);
        if (stack == null || stack.isEmpty()) {
            notice("No hay ajustes para deshacer en este perfil.");
            return;
        }
        SharedPreferences.Editor edit = prefs.edit();
        assign(edit, active, stack.removeLast());
        edit.apply();
        refresh();
        notice("Último ajuste deshecho.");
    }

    private void notice(String message) {
        android.widget.Toast.makeText(activity, message, android.widget.Toast.LENGTH_SHORT).show();
    }

    private void profiles() {
        java.util.Set<String> favorites = prefs.getStringSet(FAVORITES, java.util.Collections.emptySet());
        String[] choices = names().toArray(new String[0]);
        java.util.Arrays.sort(choices, (a,b) -> {
            int cmp = Boolean.compare(favorites.contains(b), favorites.contains(a));
            return cmp != 0 ? cmp : String.CASE_INSENSITIVE_ORDER.compare(a,b);
        });
        String[] labels = new String[choices.length];
        for (int i = 0; i < choices.length; i++) labels[i] = (favorites.contains(choices[i]) ? "★ " : "") + choices[i];
        new AlertDialog.Builder(activity).setTitle("Perfil de controles")
                .setSingleChoiceItems(labels, java.util.Arrays.asList(choices).indexOf(active), (dialog, i) -> {
                    active = choices[i];
                    prefs.edit().putString(ACTIVE, active).apply();
                    activity.onOcarinaManualProfileSelected();
                    dialog.dismiss();
                    refresh();
                })
                .setPositiveButton("Opciones", (dialog, which) -> profileOptions())
                .setNegativeButton("Cerrar", null).show();
    }

    private void profileOptions() {
        java.util.Set<String> favorites = new java.util.HashSet<>(prefs.getStringSet(FAVORITES, java.util.Collections.emptySet()));
        String[] options = {"Crear copia", "Renombrar", favorites.contains(active) ? "Quitar de favoritos" : "Marcar favorito",
                "Eliminar", "Exportar a un archivo", "Importar desde un archivo", "Deshacer último ajuste"};
        new AlertDialog.Builder(activity).setTitle("Perfil · " + active)
                .setItems(options, (dialog, i) -> {
                    if (i == 0) nameDialog("Copiar " + active, "", null, snapshot(), false);
                    if (i == 1) {
                        if (ORIGINAL.equals(active)) notice("El perfil Principal no se puede renombrar.");
                        else nameDialog("Renombrar perfil", active, active, snapshot(), true);
                    }
                    if (i == 2) {
                        if (!favorites.add(active)) favorites.remove(active);
                        prefs.edit().putStringSet(FAVORITES, favorites).apply();
                        profiles();
                    }
                    if (i == 3) deleteProfile();
                    if (i == 4) openDocument(true);
                    if (i == 5) openDocument(false);
                    if (i == 6) undoLast();
                }).setNegativeButton("Volver", (dialog, i) -> profiles()).show();
    }

    private void nameDialog(String title, String initial, String previous, Map<String, Object> values, boolean rename) {
        android.widget.EditText input = new android.widget.EditText(activity);
        input.setSingleLine(true);
        input.setHint("Nombre del perfil");
        input.setText(initial);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(title)
                .setView(input).setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String name = input.getText().toString().trim();
            java.util.Set<String> names = names();
            if (rename) names.remove(previous);
            boolean duplicate = names.stream().anyMatch(existing -> existing.equalsIgnoreCase(name));
            if (!TouchProfileCodec.validName(name) || duplicate) {
                input.setError("Usa un nombre nuevo de 1 a 40 caracteres.");
                return;
            }
            if (rename && name.equals(previous)) { dialog.dismiss(); return; }
            SharedPreferences.Editor edit = prefs.edit();
            if (rename) {
                assign(edit, previous, java.util.Collections.emptyMap());
                java.util.Set<String> favorites = new java.util.HashSet<>(prefs.getStringSet(FAVORITES, java.util.Collections.emptySet()));
                if (favorites.remove(previous)) favorites.add(name);
                edit.putStringSet(FAVORITES, favorites);
                OcarinaInputProfiles.updateProfileReferences(prefs, edit, previous, name);
            }
            assign(edit, name, values);
            names.add(name);
            edit.putStringSet(NAMES, new java.util.HashSet<>(names)).putString(ACTIVE, name).apply();
            if (rename) {
                java.util.ArrayDeque<Map<String, Object>> stack = undo.remove(previous);
                if (stack != null) undo.put(name, stack);
            }
            active = name;
            activity.onOcarinaManualProfileSelected();
            dialog.dismiss();
            refresh();
        });
    }

    private void deleteProfile() {
        if (ORIGINAL.equals(active)) { notice("El perfil Principal no se puede eliminar."); return; }
        final String target = active;
        new AlertDialog.Builder(activity).setTitle("Eliminar " + target)
                .setMessage("Esto solo elimina sus ajustes táctiles. Tus partidas no se modifican.")
                .setNegativeButton("Cancelar", null).setPositiveButton("Eliminar", (d, i) -> {
                    java.util.Set<String> names = names();
                    names.remove(target);
                    java.util.Set<String> favorites = new java.util.HashSet<>(prefs.getStringSet(FAVORITES, java.util.Collections.emptySet()));
                    favorites.remove(target);
                    SharedPreferences.Editor edit = prefs.edit();
                    assign(edit, target, java.util.Collections.emptyMap());
                    OcarinaInputProfiles.updateProfileReferences(prefs, edit, target, null);
                    String manual = prefs.getString(ACTIVE, ORIGINAL);
                    if (target.equals(manual) || !names.contains(manual)) manual = ORIGINAL;
                    edit.putStringSet(NAMES, new java.util.HashSet<>(names)).putStringSet(FAVORITES, favorites)
                            .putString(ACTIVE, manual).apply();
                    undo.remove(target);
                    active = manual;
                    activity.onOcarinaManualProfileSelected();
                    refresh();
                }).show();
    }

    void saveDocumentState(Bundle state) { state.putString(PENDING_EXPORT, pendingExport); }
    void restoreDocumentState(Bundle state) { if (state != null) pendingExport = state.getString(PENDING_EXPORT); }

    private void openDocument(boolean exporting) {
        Intent intent = new Intent(exporting ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(exporting ? "application/json" : "*/*");
        try {
            if (exporting) {
                pendingExport = TouchProfileCodec.encode(active, snapshot());
                intent.putExtra(Intent.EXTRA_TITLE, "OcarinaNative-" + active.replaceAll("[^A-Za-z0-9_-]", "_") + ".json");
            }
            activity.startActivityForResult(intent, exporting ? EXPORT_PROFILE : IMPORT_PROFILE);
        } catch (RuntimeException | org.json.JSONException e) {
            pendingExport = null;
            notice("No se pudo abrir el selector de archivos.");
        }
    }

    boolean documentResult(int code, int result, Intent data) {
        if (code != EXPORT_PROFILE && code != IMPORT_PROFILE) return false;
        String exported = pendingExport;
        pendingExport = null;
        if (result != android.app.Activity.RESULT_OK || data == null || data.getData() == null) return true;
        final android.net.Uri uri = data.getData();
        final java.util.Set<String> allowed = settingsKeys();
        new Thread(() -> {
            try {
                if (code == EXPORT_PROFILE) {
                    if (exported == null) throw new java.io.IOException("Exportación caducada");
                    try (java.io.OutputStream out = activity.getContentResolver().openOutputStream(uri, "wt")) {
                        if (out == null) throw new java.io.IOException("Sin archivo");
                        out.write(exported.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    }
                    activity.runOnUiThread(() -> notice("Perfil exportado."));
                } else {
                    java.io.ByteArrayOutputStream contents = new java.io.ByteArrayOutputStream();
                    try (java.io.InputStream in = activity.getContentResolver().openInputStream(uri)) {
                        if (in == null) throw new java.io.IOException("Sin archivo");
                        byte[] buffer = new byte[2048];
                        for (int read; (read = in.read(buffer)) != -1; ) {
                            if (contents.size() + read > TouchProfileCodec.MAX_BYTES) throw new java.io.IOException("Archivo demasiado grande");
                            contents.write(buffer, 0, read);
                        }
                    }
                    String json = java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                            .decode(java.nio.ByteBuffer.wrap(contents.toByteArray())).toString();
                    TouchProfileCodec.Document profile = TouchProfileCodec.decode(json, allowed);
                    activity.runOnUiThread(() -> {
                        if (!activity.isFinishing() && !activity.isDestroyed()) {
                            String suggested = names().stream().anyMatch(n -> n.equalsIgnoreCase(profile.name)) ? "" : profile.name;
                            nameDialog("Importar como perfil nuevo", suggested, null, profile.values, false);
                        }
                    });
                }
            } catch (Exception e) {
                activity.runOnUiThread(() -> notice("No se pudo " + (code == EXPORT_PROFILE ? "guardar" : "leer") + " el perfil."));
            }
        }, "ocarina-profile-document").start();
        return true;
    }

    private void choose() {
        String[] choices = java.util.Arrays.copyOf(labels, labels.length + 4);
        choices[labels.length] = "Ajustar grupo ABXY";
        choices[labels.length + 1] = "Perfiles · " + active;
        choices[labels.length + 2] = "Deshacer último ajuste";
        choices[labels.length + 3] = gridEnabled ? "Ocultar cuadrícula" : "Mostrar cuadrícula";
        new AlertDialog.Builder(activity).setTitle("Controles táctiles").setItems(choices, (d,i) -> {
                    if (i == controls.length) activity.showOcarinaTouchSettings();
                    else if (i == controls.length + 1) profiles();
                    else if (i == controls.length + 2) undoLast();
                    else if (i == controls.length + 3) {
                        gridEnabled = !gridEnabled;
                        prefs.edit().putBoolean(GRID, gridEnabled).apply();
                        shield.invalidate();
                    }
                    else settings(controls[i]);
                })
                .setPositiveButton("Cerrar", null).setNeutralButton("Restaurar todo", (d,i) -> {
                    new AlertDialog.Builder(activity).setMessage("¿Restaurar todos los controles a sus valores originales?")
                            .setNegativeButton("Cancelar", null).setPositiveButton("Restaurar", (dialog,which) -> {
                                Map<String, Object> before = snapshot();
                                SharedPreferences.Editor edit = prefs.edit();
                                for (View v : controls) clear(edit, v);
                                edit.remove(profileKey("ocarinaActionSize")).remove(profileKey("ocarinaActionOpacity")).apply();
                                remember(before);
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
        LinearLayout arrows = new LinearLayout(activity);
        String[] symbols = {"←", "↑", "↓", "→"};
        String[] directions = {"Mover a la izquierda", "Mover arriba", "Mover abajo", "Mover a la derecha"};
        int[][] delta = {{-1,0},{0,-1},{0,1},{1,0}};
        for (int i = 0; i < symbols.length; i++) {
            int direction = i;
            Button arrow = new Button(activity);
            arrow.setText(symbols[i]);
            arrow.setContentDescription(directions[i]);
            arrow.setOnClickListener(button -> moveOneStep(v, delta[direction][0], delta[direction][1]));
            arrows.addView(arrow, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        panel.addView(arrows);
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.addView(panel);
        String name = labels[java.util.Arrays.asList(controls).indexOf(v)];
        new AlertDialog.Builder(activity).setTitle(name).setView(scroll).setPositiveButton("Listo",null)
                .setNeutralButton("Restaurar", (d,i) -> {
                    Map<String, Object> before = snapshot();
                    SharedPreferences.Editor edit = prefs.edit();
                    clear(edit,v);
                    edit.apply();
                    remember(before);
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
            private Map<String, Object> session;
            public void onProgressChanged(SeekBar b, int p, boolean user) {
                if (!user) return;
                Map<String, Object> before = session == null ? snapshot() : null;
                prefs.edit().putInt(key(v,setting), p+min).apply();
                remember(before);
                label.setText(title + " " + (p+min) + "%");
                refresh();
            }
            public void onStartTrackingTouch(SeekBar b) { session = snapshot(); }
            public void onStopTrackingTouch(SeekBar b) { remember(session); session = null; }
        });
    }
}
