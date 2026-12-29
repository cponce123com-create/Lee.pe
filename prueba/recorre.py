import re, subprocess, sys, time, zipfile
P = "pe.lee.app.studio"
def sh(c, **k): return subprocess.run(["adb", "shell", c], capture_output=True, text=True, **k).stdout
def foto(n): open(f"salida/{n}.png", "wb").write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout); print("FOTO", n, flush=True)
def pantalla():
    for _ in range(10):
        sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml"); x = sh("cat /sdcard/u.xml")
        if "isn't responding" in x or "isn&apos;t responding" in x:
            m = re.search(r'text="Wait"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)
            if m: sh(f"input tap {(int(m[1]) + int(m[3])) // 2} {(int(m[2]) + int(m[4])) // 2}")
            time.sleep(4); continue
        if "<node" in x: return x
        time.sleep(2)
    return ""
def textos(x): return [t for t in re.findall(r'(?:text|content-desc)="([^"]+)"', x)]
def toca(t):
    x = pantalla()
    if "keeps stopping" in x or "sigue fall" in x or "se detuvo" in x:
        print("SE CERRÓ", sh("logcat -b crash -d | tail -60")); sys.exit(1)
    for m in re.finditer(r'<node [^>]*?(?:text|content-desc)="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
        if t in m[1]:
            sh(f"input tap {(int(m[2]) + int(m[4])) // 2} {(int(m[3]) + int(m[5])) // 2}"); time.sleep(2); return True
    for m in re.finditer(r'content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
        if t in m[1]:
            sh(f"input tap {(int(m[2]) + int(m[4])) // 2} {(int(m[3]) + int(m[5])) // 2}"); time.sleep(2); return True
    print("NO ESTÁ", t, textos(x)[:40], flush=True); return False
def espera(t, seg):
    f = time.time() + seg
    while time.time() < f:
        x = pantalla()
        if any(k in x for k in t): return x
        time.sleep(5)
    print("NO LLEGÓ", t, textos(x)[:40], flush=True); foto("fallo"); print(sh("logcat -b crash -d | tail -60")); sys.exit(1)
z = zipfile.ZipFile("faro.epub", "w")
z.writestr("mimetype", "application/epub+zip")
z.writestr("META-INF/container.xml", '<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
caps = {"a": ("El faro", "<p>El faro llevaba tres inviernos apagado. Nadie subía ya la escalera, salvo el viento.</p><p>—¿Trajiste las llaves? —preguntó Tomás.</p><p>—Las tengo desde ayer.</p><p>Inés abrió la puerta y dejó pasar la luz. Había polvo en los vidrios, una silla rota y un cuaderno con la tapa azul. Lo levantó con cuidado, como si pudiera deshacerse.</p>"),
        "b": ("La carta", "<p>Entre las páginas encontró una hoja doblada en cuatro.</p><blockquote><p>Querida Inés:</p><p>Aquí sigue lloviendo. He guardado tu lámpara para la noche en que vuelvas, y cada mañana limpio los vidrios por si acaso.</p></blockquote><p>Guardó la hoja en el bolsillo. Afuera, por primera vez en semanas, se veía el horizonte.</p>")}
pag = lambda b: f'<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>x</title></head><body>{b}</body></html>'
z.writestr("OPS/book.opf", '<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">faro</dc:identifier><dc:title>El faro de los inviernos</dc:title><dc:creator>Ana Ruiz</dc:creator><dc:language>es</dc:language></metadata><manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/><item id="a" href="a.xhtml" media-type="application/xhtml+xml"/><item id="b" href="b.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="a"/><itemref idref="b"/></spine></package>')
z.writestr("OPS/nav.xhtml", pag('<nav epub:type="toc"><ol><li><a href="a.xhtml">El faro</a></li><li><a href="b.xhtml">La carta</a></li></ol></nav>'))
for k, (t, b) in caps.items(): z.writestr(f"OPS/{k}.xhtml", pag(f"<h1>{t}</h1>{b}"))
z.close()
subprocess.run(["adb", "root"]); time.sleep(30)
subprocess.run(["adb", "push", "faro.epub", "/data/local/tmp/faro.epub"])
sh(f"cmd locale set-app-locales {P} --user 0 --locales es-PE; pm grant {P} android.permission.POST_NOTIFICATIONS")
import os, threading
d = f"/data/data/{P}/files"
subprocess.run(["adb", "push", "app/src/main/assets/el-tesoro-de-los-incas.epub", "/data/local/tmp/t.epub"])
sh(f"mkdir -p {d}; cp /data/local/tmp/t.epub {d}/; chown -R $(stat -c %u:%g /data/data/{P}) {d}; restorecon -R {d}")
print(sh(f"am start -W -n {P}/pe.lee.feature.audiobook.AudiobookActivity -d file://{d}/t.epub --es pe.lee.audiobook.TITLE 'El tesoro'")); time.sleep(15)
toca("Descargar voces"); espera(["Escuchar una muestra"], 600)
toca("Revisar"); time.sleep(2); sh("input swipe 540 1900 540 900 400"); time.sleep(2)
def oye(palabra, n):
    toca(palabra); time.sleep(1); x = pantalla()
    m = [q for q in re.finditer(r'text="Escuchar"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x)][-1]
    t = time.time(); sh(f"input tap {(int(m[1]) + int(m[3])) // 2} {(int(m[2]) + int(m[4])) // 2}")
    for i in range(12):
        print(n, i, round(time.time() - t, 1), "ACTIVO" if "sampleRate" in "" else "", flush=True); foto(f"{n}-{i}")
        print(sh("dumpsys audio | grep -iE 'state:started' | grep -i USAGE_MEDIA | head -2").strip()[:200]); time.sleep(.6)
    toca("Cancelar"); time.sleep(1)
oye("Burthon", "a"); oye("John", "b")
print(sh("logcat -d | grep -E 'LeePeAudiobook|AudioTrack|sherpa' | tail -20"))
