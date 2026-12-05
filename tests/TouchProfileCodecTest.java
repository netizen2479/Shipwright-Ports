package com.dishii.soh;
import java.util.Map;
import java.util.Set;

public final class TouchProfileCodecTest {
    private static final String X="ocarina.v04.a.x", Y="ocarina.v04.a.y", SIZE="ocarina.v04.a.size", OP="ocarina.v04.a.opacity";
    private static final Set<String> ALLOWED=Set.of(X,Y,SIZE,OP,"ocarinaActionSize","ocarinaActionOpacity");
    private static void rejected(Map<String,Object> values) throws Exception {
        try {
            TouchProfileCodec.decode(TouchProfileCodec.encode("Mando", values), ALLOWED);
            throw new AssertionError("Se aceptó: "+values);
        } catch (org.json.JSONException expected) {}
    }
    public static void main(String[] args) throws Exception {
        Map<String,Object> data=Map.of(X,0.25f,Y,0.75f,SIZE,120,OP,65,"ocarinaActionSize",60,"ocarinaActionOpacity",20);
        TouchProfileCodec.Document decoded=TouchProfileCodec.decode(TouchProfileCodec.encode("Partida normal 🎮",data),ALLOWED);
        if (!decoded.values.equals(data) || !decoded.name.equals("Partida normal 🎮")) throw new AssertionError("Ida/vuelta inválida");
        if (!TouchProfileCodec.decode(TouchProfileCodec.encode("Vacío",Map.of()),ALLOWED).values.isEmpty()) throw new AssertionError();
        rejected(Map.of(X,.5));
        rejected(Map.of(X,-.1,Y,.7));
        rejected(Map.of(OP,19));
        rejected(Map.of(SIZE,150.1));
        rejected(Map.of("ocarinaActionSize",25));
        rejected(Map.of("appVersion",101));
        rejected(Map.of(SIZE,"100"));
        for (String invalid : new String[]{"", " perfil", "x\u0000y", "\u202eperfil", "a".repeat(41)}) {
            if(TouchProfileCodec.validName(invalid)) throw new AssertionError("Nombre no rechazado");
        }
        System.out.println("Perfiles: ciclo completo y entradas inválidas verificados.");
    }
}
