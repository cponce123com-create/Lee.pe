# Servicios en primer plano de Lee.pe

Demostraciones de la versión 0.5.0 (16) en emuladores Android, con la compilación de pruebas de Lee.pe y una biblioteca de muestra. Las grabaciones de pantalla son silenciosas. Se ve el toque del usuario, la actividad iniciada y su notificación al dejar la app en segundo plano.

| Permiso | Acción iniciada por el usuario | Demostración |
| --- | --- | --- |
| `MEDIA_PLAYBACK` | El lector abre el archivo de voz de muestra *Viaje*, vuelve al inicio y puede controlar el audio en la notificación. Un corte detendría la escucha. | [Reproducción en Android 15](escucha-android-15.mp4) |
| `DATA_SYNC` | En Android 10 a 14 se usa para procesamiento local. El lector pulsa **Crear audiolibro** para generar el audio de un libro en el dispositivo. | [Conversión en Android 14](conversion-android-14.mp4) |
| `MEDIA_PROCESSING` | En Android 15 o posterior se usa para la misma conversión local a M4B. La notificación muestra el avance y permite pausar el trabajo. Una interrupción retrasaría la generación del archivo. | [Conversión en Android 15](conversion-android-15.mp4) |

Las grabaciones muestran el inicio de la conversión y el control en segundo plano. La generación del libro completo puede tardar horas. El texto no se envía a un servidor para sintetizar el audiolibro. El fragmento de voz de la prueba de reproducción se creó para la demostración.
