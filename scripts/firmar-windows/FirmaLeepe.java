import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.jar.*;
import java.util.zip.ZipFile;
import jdk.security.jarsigner.JarSigner;

/** Herramienta local para la entrega de Lee.pe 0.5.1 (17). Sin llamadas de red. */
public class FirmaLeepe {
    static final String SHA = "REPLACE_BUNDLE_SHA";
    static final String ALIAS = "leepe-upload";
    static final Path IN = Path.of("Leepe-sin-firmar.aab");
    static final Path OUT = Path.of("Leepe-0.5.1-17-Play.aab");
    static final Path DIR = Path.of(System.getProperty("user.home"), ".leepe-signing");
    static final Path KEY = DIR.resolve("upload.p12");
    static final boolean WINDOWS = System.getProperty("os.name").startsWith("Windows");
    static final Path TOOL = Path.of(System.getProperty("java.home"),"bin", WINDOWS ? "keytool.exe" : "keytool");
    static final Console c = System.console();

    static void require(boolean ok, String message) throws IOException {
        if (!ok) throw new IOException(message);
    }

    static String sha(Path file) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (var in = new DigestInputStream(Files.newInputStream(file), d)) {
            in.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(d.digest());
    }

    static void checkInput() throws Exception {
        require(!Files.exists(OUT, LinkOption.NOFOLLOW_LINKS), "Ya existe " + OUT + ". Para evitar sobrescribirlo, revisa la carpeta.");
        require(Files.isRegularFile(IN) && !Files.isSymbolicLink(IN), "Falta " + IN + ". Extrae todo el ZIP en una misma carpeta.");
        require(sha(IN).equals(SHA), "El archivo no coincide con la compilacion verificada. Descarga de nuevo el paquete.");
        require(!Files.isSymbolicLink(DIR) && !Files.isSymbolicLink(KEY), "Comprueba la carpeta de la clave. Hay un enlace simbolico.");
    }

    static KeyStore.PrivateKeyEntry loadKey(char[] password) throws Exception {
        var vault=KeyStore.getInstance("PKCS12");
        try (var inp=Files.newInputStream(KEY)) {vault.load(inp,password);}
        catch (IOException ex) {throw new IOException("No se pudo abrir la clave. Verifica la contrasena y conserva el archivo original.");}
        require(vault.isKeyEntry(ALIAS), "El archivo no contiene el alias leepe-upload. Conserva tu clave original.");
        var protection = new KeyStore.PasswordProtection(password);
        try {
            var entry = (KeyStore.PrivateKeyEntry)vault.getEntry(ALIAS,protection);
            var cert = (X509Certificate)entry.getCertificate();
            cert.checkValidity();
            require(!cert.getSubjectX500Principal().getName().toLowerCase(Locale.ROOT).contains("android debug"), "Certificado de depuracion. Detenido.");
            return entry;
        } finally { protection.destroy(); }
    }

    static void verify(Path path, X509Certificate expected) throws Exception {
        var core = new HashSet<>(Set.of("BundleConfig.pb", "base/dex/classes.dex", "base/manifest/AndroidManifest.xml"));
        var names = new HashSet<String>();
        try (var jar = new JarFile(path.toFile(), true)) {
            var it = jar.entries();
            while (it.hasMoreElements()) {
                JarEntry e=it.nextElement();
                String n=e.getName();
                require(names.add(n), "Hay entradas duplicadas.");
                if ((e.isDirectory() && e.getSize()==0) || n.matches("(?i)META-INF/(MANIFEST[.]MF|[^/]+[.](SF|RSA|DSA|EC))")) continue;
                try (var in=jar.getInputStream(e)) {
                    if (in.transferTo(OutputStream.nullOutputStream())>0) core.remove(n);
                }
                var signers=e.getCodeSigners();
                require(signers!=null && signers.length==1 && expected.equals(signers[0].getSignerCertPath().getCertificates().get(0)),
                        "Firma ausente o incorrecta en " + n);
            }
        }
        require(core.isEmpty(), "AAB incompleto.");
    }

    static void sign(KeyStore.PrivateKeyEntry entry) throws Exception {
        checkInput();
        Path tmp=Files.createTempFile(Path.of("."),"Leepe-",".tmp");
        try {
            var signer=new JarSigner.Builder(entry).digestAlgorithm("SHA-256").signatureAlgorithm("SHA256withRSA").build();
            try (var input=new ZipFile(IN.toFile()); var output=Files.newOutputStream(tmp)) {
                signer.sign(input,output);
            }
            verify(tmp,(X509Certificate)entry.getCertificate());
            Files.move(tmp,OUT);
        } finally {Files.deleteIfExists(tmp);}
    }

    static void run() throws Exception {
        require(c!=null, "Ejecuta el asistente desde una ventana de terminal interactiva.");
        c.printf("%n  Lee.pe     Google Play     0.5.1 (17)     pe.lee.app%n%n");
        c.printf("Verificando el paquete...%n");
        checkInput();
        require(Files.isRegularFile(KEY), "Falta la clave de la version 16 en " + KEY + ". Usa la misma cuenta de Windows y conserva tu copia original.");
        c.printf("Se utilizara tu clave existente en %s%n", KEY);
        char[] pw=c.readPassword("Contrasena de tu clave (no se vera al escribir): ");
        if (pw==null) return;
        KeyStore.PrivateKeyEntry entry;
        try { entry=loadKey(pw); }
        finally { Arrays.fill(pw,(char)0); }
        String cert=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(entry.getCertificate().getEncoded()));
        require(cert.equals("4173aec5839f0e011da49704f905899138b5da0ea2ac97a1ec51add34f419f40"), "Esta clave no es la que firmo la version 16. Se cancelo la firma.");
        c.printf("Certificado de subida comprobado. Coincide con la version 16.%n");
        c.printf("%nConserva una copia privada de upload.p12 y guarda la contrasena por separado.%nNunca envies el archivo ni la contrasena por chat ni a Play Console.%n");
        if (!"FIRMAR".equals(c.readLine("Para firmar el paquete escribe FIRMAR y pulsa Intro: "))) return;
        c.printf("%nFirmando y comprobando cada archivo...%n");
        sign(entry);
        c.printf("%nFirma verificada. Sube unicamente este archivo a Google Play Console:%n%s%n%n",OUT.toAbsolutePath());
    }

    public static void main(String[] args) {
        try {
            if (args.length == 1 && args[0].equals("--verificar")) {
                checkInput();
                require(Files.isExecutable(TOOL), "Instala un JDK que incluya keytool.");
                System.out.println("AAB verificado. Keytool disponible. No se ha creado ninguna clave.");
                return;
            }
            run();
        }
        catch (Exception e) {
            System.err.println("El proceso se detuvo. " + e.getMessage());
            System.exit(1);
        }
    }
}
