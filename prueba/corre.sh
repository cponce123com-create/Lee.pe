mkdir -p salida
adb install -r app/build/outputs/apk/debug/app-debug.apk
timeout 1500 python3 prueba/recorre.py 2>&1 | tee salida/recorrido.txt
adb logcat -b crash -d | tail -80 | tee salida/caidas.txt
adb logcat -d | grep -E "AndroidRuntime|LeePe|ForegroundService|sherpa" | tail -80 | tee salida/registro.txt
