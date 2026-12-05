package com.dishii.soh;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Portable representation of a touch layout; never imports unrelated preferences. */
final class TouchProfileCodec {
    static final int MAX_BYTES = 32 * 1024;
    static final int MAX_NAME = 40;
    private static final String FORMAT = "ocarina-native-touch-profile";

    static boolean validName(String name) {
        if (name.isEmpty() || name.length() > MAX_NAME || !name.equals(name.trim())) return false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT) return false;
        }
        return true;
    }

    static String encode(String name, Map<String, Object> values) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("version", 1);
        root.put("name", name);
        root.put("controls", new JSONObject(values));
        return root.toString(2);
    }

    static final class Document {
        final String name;
        final Map<String, Object> values;
        Document(String name, Map<String, Object> values) { this.name = name; this.values = values; }
    }

    static Document decode(String json, Set<String> allowed) throws JSONException {
        org.json.JSONTokener parser = new org.json.JSONTokener(json);
        Object next = parser.nextValue();
        if (!(next instanceof JSONObject) || parser.nextClean() != 0) throw new JSONException("Formato inválido");
        JSONObject root = (JSONObject)next;
        if (!FORMAT.equals(root.opt("format")) || !Integer.valueOf(1).equals(root.opt("version"))
                || !(root.opt("name") instanceof String) || root.length() != 4) {
            throw new JSONException("Formato de perfil no compatible");
        }
        String name = root.getString("name");
        if (!validName(name)) throw new JSONException("Nombre de perfil inválido");
        JSONObject data = root.getJSONObject("controls");
        Map<String, Object> values = new LinkedHashMap<>();
        Iterator<String> entries = data.keys();
        while (entries.hasNext()) {
            String key = entries.next();
            Object raw = data.get(key);
            if (!allowed.contains(key) || !(raw instanceof Number)) {
                throw new JSONException("Ajuste de perfil desconocido");
            }
            double n = ((Number)raw).doubleValue();
            if (Double.isNaN(n) || Double.isInfinite(n)) throw new JSONException("Valor fuera de rango");
            if (key.endsWith(".x") || key.endsWith(".y")) {
                if (n < 0 || n > 1) throw new JSONException("Coordenada fuera de rango");
                String other = key.substring(0, key.length() - 1) + (key.endsWith(".x") ? "y" : "x");
                if (!data.has(other)) throw new JSONException("Falta una coordenada");
                values.put(key, (float)n);
            } else {
                int min = key.equals("ocarinaActionSize") ? 60 : key.endsWith(".size") ? 50 : 20;
                int max = key.endsWith(".size") ? 150 : 100;
                if (n < min || n > max || n != Math.rint(n)) throw new JSONException("Ajuste fuera de rango");
                values.put(key, (int)n);
            }
        }
        return new Document(name, values);
    }
}
