# Firma persistente de actualizaciones

El workflow `Release bundle` exige firma persistente y comprueba APK y AAB.
Los APK de prueba siguen disponibles como artefactos en `Android debug APK`.

## Configuración del repositorio

En GitHub → Settings → Secrets and variables → Actions, conservar estos valores:

| Tipo | Nombre | Contenido |
|---|---|---|
| Secret | `LEE_PE_KEYSTORE_BASE64` | Base64 del almacén de claves privado existente |
| Secret | `LEE_PE_KEYSTORE_PASSWORD` | Contraseña del almacén |
| Secret | `LEE_PE_KEY_ALIAS` | Alias de la clave |
| Secret | `LEE_PE_KEY_PASSWORD` | Contraseña de la clave |
| Variable | `LEE_PE_SIGNING_CERT_SHA256` | SHA-256 del certificado, con o sin dos puntos |

La clave privada y las contraseñas nunca se guardan en Git ni en una conversación.
Mantener una copia privada del almacén y sus credenciales fuera de GitHub. Para
consultar la huella de la clave existente, usar `keytool -list -v -keystore RUTA -alias ALIAS`
y escribir la contraseña en el prompt, sin ponerla en la línea de comandos.

No sustituir una clave de distribución existente por otra nueva: la misma
aplicación solo admite actualizaciones con una firma compatible. Esta configuración
no recupera la clave debug de runners anteriores ni vuelve compatibles APK ya
firmados con certificados distintos. Conservar los respaldos antes de cualquier
cambio de instalación; no hace falta desinstalar para comprobar una huella.

## Publicación y comprobación

Antes de etiquetar, confirma que el commit de main pasó Android y Quality
en el evento push, incluida la auditoría con el secreto `NVD_API_KEY`.
Actualiza `version.properties` antes de integrar los cambios. Usa una etiqueta
`vMAJOR.MINOR.PATCH` que coincida con `versionName`. La publicación exige
`coverageGoals` y distribuye APK, AAB, `signing.json`, `version.properties`
y `SHA256SUMS`. Si falta una credencial, la publicación se detiene.

Después de descargar los assets, ejecuta `sha256sum --check SHA256SUMS` en su
directorio. La verificación de firma comprueba la huella del certificado fijada
en el repositorio. El keystore temporal se elimina aunque falle el build.

Para acreditar la firma estable, comparar `certificate_sha256` de dos ejecuciones
sucesivas y probar una actualización conservando progreso y anotaciones. Las
pruebas del script validan rechazo de huellas diferentes/ausentes y de múltiples
firmantes; no sustituyen una ejecución con la clave real.

## Estado de este lote

Preparación y controles implementados. No se ha configurado, leído ni generado
una clave privada ni se ha ejecutado la publicación firmada: la conexión disponible
no permite administrar secretos/variables. La activación y la validación de la
clave real siguen pendientes de la configuración del propietario.

### Validación conjunta del APK y del AAB

Con JDK 21 y el SDK de Android, después de generar ambos paquetes firmados, ejecuta
`python3 scripts/verify_release_signing.py app/build/outputs/apk/release`.
Se exige un APK y un AAB. El control comprueba el manifiesto del APK y compara la
firma del APK y la de cada archivo de contenido del AAB con la huella de carga
configurada en `LEE_PE_SIGNING_CERT_SHA256`. También exige configuración, manifiesto
base y código DEX en el AAB. Conserva `signing.json` junto con los dos paquetes
para comprobar sus hashes SHA-256 y el commit de origen.

Las pruebas automáticas usan una clave desechable y datos sintéticos. Antes de
publicar, valida los paquetes reales y prueba la instalación desde el canal interno
de Play. La clave de distribución de Play puede diferir de la clave de carga.

## Primera clave de subida desde Windows

Para la primera publicación con Google Play App Signing, Google puede gestionar la clave de distribución. Conserva la de subida en tu equipo. Si ya hay una clave de subida registrada, recupera la original y omite este asistente.

Usa una terminal privada con Python 3.10 o posterior, JDK 21 con keytool en PATH y GitHub CLI actualizado. En la carpeta del proyecto, ejecuta en PowerShell:

```powershell
gh auth login --hostname github.com
py -3 scripts/setup_upload_key.py
```

El asistente comprueba los nombres en GitHub, pide CREAR y solicita la contraseña dos veces sin mostrarla. Usa al menos 12 caracteres ASCII y conserva la contraseña en tu gestor. El archivo privado se guarda en `%USERPROFILE%\.leepe-signing\upload.p12`. Haz una copia cifrada en otro lugar antes de escribir CONFIGURAR. La segunda confirmación envía el almacén y las credenciales a los cuatro secretos de Actions y registra la huella pública. El script se detiene ante una configuración parcial. En ese caso, completa solo lo que falta con el mismo almacén. No compartas el archivo ni la contraseña por chat.

El asistente no genera una etiqueta de publicación ni sube el AAB a Google Play. La primera entrega en Play Console se realiza con el AAB firmado en una pista de pruebas.
