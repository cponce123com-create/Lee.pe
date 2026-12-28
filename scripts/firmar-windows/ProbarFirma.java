import java.nio.file.*;
import java.security.*;
import java.util.*;
/** Solo para CI. Ejecutar en un directorio aislado fuera de la entrega. */
public class ProbarFirma {
    public static void main(String[] args) throws Exception {
        var base = Path.of("").toAbsolutePath().normalize();
        if (!FirmaLeepe.DIR.toAbsolutePath().normalize().startsWith(base.resolve("perfil-de-prueba"))
            || Files.exists(FirmaLeepe.DIR) || !Files.exists(Path.of("prueba-aislada")))
            throw new IllegalStateException("Se requiere un perfil temporal de pruebas");
        char[] password = UUID.randomUUID().toString().toCharArray();
        try {
            FirmaLeepe.checkInput();
            FirmaLeepe.createKey(password);
            var key = FirmaLeepe.loadKey(password);
            FirmaLeepe.sign(key);
            if (Files.size(FirmaLeepe.OUT) <= 0) throw new IllegalStateException();
            System.out.println("Firma temporal y verificacion de todas las entradas correctas");
        } finally {
            Arrays.fill(password, (char)0);
            Files.deleteIfExists(FirmaLeepe.KEY);
        }
    }
}
