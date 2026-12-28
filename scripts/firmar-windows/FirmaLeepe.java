import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.jar.*;
import java.util.zip.ZipFile;
import jdk.security.jarsigner.JarSigner;

/** Herramienta local para la entrega de Lee.pe 0.5.0 (16). Sin llamadas de red. */
public class FirmaLeepe {
    static final String SHA = "9dcd00cfd3373e070ea3617cab27cd95b7ff4e0d945e67a9b82d6354d8fe6699";
    static final String ALIAS = "leepe-upload";
    static final Path IN = Path.of("Leepe-sin-firmar.aab");
    static final Path OUT = Path.of("Leepe-0.5.0-16-Play.aab");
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

    static void createKey(char[] password) throws Exception {
        require(!Files.exists(KEY, LinkOption.NOFOLLOW_LINKS), "Ya hay una clave de subida. Se conserva sin cambios.");
        require(Files.isExecutable(TOOL), "Se necesita un JDK con keytool. Instala JDK 21.");
        if (!Files.exists(DIR)) {
            if (WINDOWS) Files.createDirectory(DIR);
            else Files.createDirectory(DIR, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        }
        Path temp = Files.createTempDirectory(DIR,"generando-");
        Path k = temp.resolve("subida.p12");
        try {
            var pb = new ProcessBuilder(TOOL.toString(), "-genkeypair", "-keystore", k.toString(),
                "-storetype", "PKCS12", "-alias", ALIAS, "-keyalg", "RSA", "-keysize", "3072",
                "-validity", "10000", "-dname", "CN=Lee.pe Upload, C=PE", "-storepass:env", "CLAVE_LOCAL_LEEPE");
            pb.environment().put("CLAVE_LOCAL_LEEPE", String.valueOf(password));
            pb.redirectErrorStream(true);
            Process process = pb.start();
            pb.environment().remove("CLAVE_LOCAL_LEEPE");
            process.getOutputStream().close();
            process.getInputStream().transferTo(OutputStream.nullOutputStream());
            require(process.waitFor()==0, "Keytool no pudo crear la clave. Comprueba el JDK y los permisos de tu carpeta.");
            if (!WINDOWS) Files.setPosixFilePermissions(k, PosixFilePermissions.fromString("rw-------"));
            Files.move(k,KEY);
        } finally {
            Files.deleteIfExists(k);
            Files.deleteIfExists(temp);
        }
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
        c.printf("%n  Lee.pe     Google Play     0.5.0 (16)     pe.lee.app%n%n");
        c.printf("Verificando el paquete...%n");
        checkInput();
        boolean fresh=Files.notExists(KEY, LinkOption.NOFOLLOW_LINKS);
        c.printf("Firma en este equipo. La clave permanece aqui:%n%s%n%n", KEY);
        if (fresh) {
            c.printf("Crea una clave solo si es tu primera subida y no tienes otra para Lee.pe.%nSi ya tienes una clave en otro lugar, cierra y usa la original.%n");
            if (!"CREAR".equals(c.readLine("Para crear tu clave privada escribe CREAR y pulsa Intro: "))) return;
        } else {
            c.printf("Se usara la clave existente. No se reemplazara.%n");
        }
        char[] pw=c.readPassword(fresh ? "Nueva contrasena (minimo 12 caracteres ASCII, no se vera al escribir): " : "Contrasena de tu clave (no se vera al escribir): ");
        if (pw==null) return;
        KeyStore.PrivateKeyEntry entry;
        try {
            if (fresh) {
                boolean good=pw.length>=12;
                for (char ch:pw) if (ch<32 || ch>126) good=false;
                require(good,"Usa al menos 12 caracteres imprimibles sin tildes ni enes con tilde.");
                char[] again=c.readPassword("Repite la contrasena: ");
                boolean match=Arrays.equals(pw,again);
                if (again!=null) Arrays.fill(again,(char)0);
                require(match,"Las contrasenas no coinciden. No se creo ninguna clave.");
                createKey(pw);
                c.printf("%nClave creada en %s%n",KEY);
            }
            entry=loadKey(pw);
        } finally {Arrays.fill(pw,(char)0);}
        String cert=HexFormat.ofDelimiter(":").withUpperCase().formatHex(MessageDigest.getInstance("SHA-256").digest(entry.getCertificate().getEncoded()));
        c.printf("%nHuella SHA-256 del certificado de subida%n%s%n",cert);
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
