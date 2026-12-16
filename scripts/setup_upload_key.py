"""Configure the first Lee.pe upload key locally. Never run this in CI."""
import base64
from getpass import getpass
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import sys

REPO = "cponce123com-create/Lee.pe"
ALIAS = "leepe-upload"
FINGERPRINT = "LEE_PE_SIGNING_CERT_SHA256"
NAMES = ("LEE_PE_KEYSTORE_BASE64", "LEE_PE_KEYSTORE_PASSWORD", "LEE_PE_KEY_ALIAS", "LEE_PE_KEY_PASSWORD")


def github(*args, data=None):
    result = subprocess.run(["gh", *args, "--repo", "github.com/" + REPO], input=data,
                            stdout=subprocess.PIPE, check=True)
    return result.stdout.decode().strip()


def check_remote():
    names = set(github("secret", "list", "--json", "name", "--jq", ".[].name").splitlines())
    variables = set(github("variable", "list", "--json", "name", "--jq", ".[].name").splitlines())
    if names.intersection(NAMES) or FINGERPRINT in variables:
        raise ValueError("Ya existe una configuración total o parcial de firma. Revisa Actions antes de continuar.")


def generate(path, password):
    validate(password)
    if path.exists():
        raise ValueError("El almacén ya existe.")
    path.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    subprocess.run(["keytool", "-genkeypair", "-storetype", "PKCS12", "-keystore", str(path),
                    "-alias", ALIAS, "-keyalg", "RSA", "-keysize", "3072", "-validity", "10000",
                    "-dname", "CN=Lee.pe Upload, C=PE", "-storepass:env", "LOCAL_UPLOAD_PASSWORD"],
                   env={**os.environ, "LOCAL_UPLOAD_PASSWORD": password}, check=True)


def validate(password):
    if len(password) < 12 or not password.isascii():
        raise ValueError("Se necesita la contraseña del almacén de al menos 12 caracteres ASCII.")


def certificate(path, password):
    validate(password)
    result = subprocess.run(["keytool", "-exportcert", "-storetype", "PKCS12", "-keystore", str(path),
                             "-alias", ALIAS, "-storepass:env", "LOCAL_UPLOAD_PASSWORD"],
                            env={**os.environ, "LOCAL_UPLOAD_PASSWORD": password},
                            stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if result.returncode or not result.stdout:
        raise ValueError("No se pudo leer el certificado. Comprueba la contraseña y el alias.")
    return hashlib.sha256(result.stdout).hexdigest()


def configure(path, password, fingerprint):
    check_remote()
    values = (base64.b64encode(path.read_bytes()), password.encode(), ALIAS.encode(), password.encode())
    for name, data in zip(NAMES, values):
        github("secret", "set", name, data=data)
    github("variable", "set", FINGERPRINT, "--body", fingerprint)
    names = set(github("secret", "list", "--json", "name", "--jq", ".[].name").splitlines())
    if not names.issuperset(NAMES) or github("variable", "list", "--json", "name,value", "--jq", f'.[] | select(.name=="{FINGERPRINT}") | .value') != fingerprint:
        raise ValueError("Configuración incompleta. Revisa los nombres en Actions y conserva el almacén.")


def main():
    if os.getenv("CI") or not sys.stdin.isatty():
        raise ValueError("Usa una terminal interactiva en tu equipo personal.")
    if not all(shutil.which(name) for name in ("gh", "keytool")):
        raise ValueError("Se necesitan GitHub CLI y keytool del JDK en PATH.")
    os.umask(0o077)
    path = Path.home() / ".leepe-signing" / "upload.p12"
    if path.resolve().is_relative_to(Path(__file__).resolve().parents[1]) or path.is_symlink():
        raise ValueError("El almacén debe quedar fuera del repositorio.")
    check_remote()
    print("Repositorio", REPO, "\nArchivo privado", path)
    if not path.exists():
        if input("Solo para la primera firma. Escribe CREAR para generar la clave localmente. ") != "CREAR":
            return
        password = getpass("Contraseña nueva de al menos 12 caracteres ASCII. Guárdala en tu gestor: ")
        if password != getpass("Repite la contraseña: "):
            raise ValueError("Las contraseñas no coinciden.")
        generate(path, password)
    else:
        password = getpass("Contraseña del almacén local: ")
    fingerprint = certificate(path, password)
    print("SHA-256 del certificado público", fingerprint)
    print("Guarda otra copia privada cifrada del archivo y conserva la contraseña por separado.")
    print("Se enviarán el almacén y las credenciales a los secretos de Actions de", REPO)
    if input("Escribe CONFIGURAR para continuar. ") != "CONFIGURAR":
        return
    configure(path, password, fingerprint)
    print("Credenciales registradas. No se ha creado una versión ni publicado la aplicación.")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        sys.exit(str(error))
