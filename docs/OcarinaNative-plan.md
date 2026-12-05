# OcarinaNative: 14 mejoras por bloques

Base verificada: v0.5 (4afe7b6). Mantener v0.4 estable y v0.5 sin Release.
Los bloques sirven para organizar el trabajo. Cada versión reúne varias mejoras relacionadas y se prueba como un conjunto. El APK y el ZIP del artefacto se identifican solo por la versión.
No hace falta compartir ROM, credenciales ni partidas reales para las pruebas.

| Bloque | Alcance | Prueba de salida |
|---|---|---|
| 1 · 01–04 | Administrar perfiles, exportar/importar por el selector Android (SD o almacenamiento interno), deshacer y ajustar con cuadrícula y flechas. | Principal conserva su distribución; renombrar/favorito/eliminar una copia; exportar y reimportar; cancelar el selector; probar deshacer en dos perfiles; probar cuadrícula, flechas y controles en juego. |
| 2 · 05–08 | Perfil táctil para partida normal o Randomizer; perfiles por mando Bluetooth; ocultar/restaurar controles al conectar/desconectar; probador de mandos. | Probar mando telescópico y genérico, conexión/desconexión y regreso desde segundo plano. Leer modo de partida del motor; respetar selección manual y nunca inferir el modo por nombre de ranura. |
| 3 · 09–10 | Acceso rápido al Randomizer y compartir semilla y configuración. | Usar el generador del motor y las restricciones de la selección de archivos. Exportar semilla real, revisión y ajustes efectivos; comprobar equivalencia del resultado sin compartir archivos del juego. |
| 4 · 11–12 | Respaldar/restaurar por ranura y respaldo previo al editor de partidas. | Usar el directorio efectivo del motor, guardar copia verificable y coordinar con la cola de persistencia. Restaurar solo fuera de partida y sobre ranura de prueba; forzar errores de copia para confirmar que no se escribe. |
| 5 · 13–14 | Perfiles gráficos con FPS y menú rápido táctil verde/dorado. | Comparar los mismos escenarios en Galaxy A05 y mantener los ajustes personalizados como opción; comprobar que menú y motor respetan las restricciones existentes. |

## Verificar el bloque 1
1. Actualizar la versión de prueba sin desinstalarla. Entra al engrane y comprueba Principal.
2. Mantén pulsado ✓: Opciones → Crear copia. Cámbiale el nombre y márcala como favorita.
3. Arrastra joystick y cambia tamaño/opacidad. Prueba deshacer en el menú de perfiles o tocando un espacio libre del editor.
4. Toca un espacio libre y activa la cuadrícula. Toca un control, usa una flecha y verifica que solo se mueve ese control.
5. Exporta la copia a la tarjeta SD mediante el selector de Android. Importa como perfil nuevo, sin sobrescribir. Comprueba también que cancelar conserva lo anterior.
6. Renombra y elimina solo un perfil de prueba. Cierra y abre el juego; confirma que los perfiles restantes, el mando, los controles normales y las partidas siguen accesibles.

## Compilación de prueba

En GitHub Actions, ejecuta **Android Test APK** con la rama `ocarina-v0.6-bloque-1`. Para esta versión, el artefacto `OcarinaNative-v0.6` incluye `OcarinaNative-v0.6.apk` y `OcarinaNative-v0.6.apk.sha256`. No se crea una Release ni se cambia `main`.

## OcarinaNative v0.7 (mejoras 05–08)

Mantén pulsado el engrane, sin entrar al editor, para abrir **Perfiles y mandos**.

- Asigna perfiles táctiles para partida normal y Randomizer. Generar una semilla
  en la pantalla de selección no cambia el perfil: debe cargarse la partida.
- Configura por separado los mandos que Android detecte (Bluetooth o USB).
  El perfil táctil del mando preferido, si está conectado y tiene uno asignado,
  tiene prioridad sobre el perfil por partida. No cambia el mapeo físico de SDL.
- El apagado automático de controles está desactivado por defecto. Al habilitarlo,
  se recupera la visibilidad previa al desconectar el último mando. Cada mando
  puede seguir el ajuste general, ocultarlos o mostrarlos. El botón táctil de
  visibilidad sigue disponible con su opción nativa habilitada.
- El probador muestra presión/liberación, botones sostenidos y valores de ejes.
  No modifica los eventos que recibe el juego fuera del diálogo.
- Una selección manual de perfil se mantiene durante el contexto actual; al
  cambiar de modo o mando vuelve a aplicarse la asignación automática.

**Prueba en Galaxy A05**: crea dos perfiles, abre una partida normal y una
Randomizer y confirma que cambia el perfil. Comprueba ambos mandos por separado,
conecta y desconecta con el juego abierto, vuelve del segundo plano y prueba
botones y palancas. Comprueba que aún puedes abrir el editor y que se conservan
los perfiles y partidas de v0.6. El artefacto se llama **OcarinaNative-v0.7**.
