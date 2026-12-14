import java.io.File;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.jar.JarFile;

/** Check each AAB entry against the upload certificate, including files added after signing. */
class VerifyBundle {
    public static void main(String[] args) throws Exception {
        var required = new HashSet<>(Set.of(
            "BundleConfig.pb", "base/manifest/AndroidManifest.xml", "base/dex/classes.dex"));
        var names = new HashSet<String>();
        var digest = MessageDigest.getInstance("SHA-256");
        try (var jar = new JarFile(new File(args[0]), true)) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String name = entry.getName();
                if (!names.add(name)) throw new SecurityException("Duplicate bundle entry");
                if (entry.isDirectory() && entry.getSize() == 0) continue;
                if (name.matches("(?i)META-INF/(MANIFEST[.]MF|[^/]+[.](SF|RSA|DSA|EC))")) continue;
                // JarFile verifies the signature only when the entry has been fully consumed.
                try (var stream = jar.getInputStream(entry)) {
                    if (stream.transferTo(OutputStream.nullOutputStream()) > 0) required.remove(name);
                }
                var signers = entry.getCodeSigners();
                if (signers == null || signers.length != 1) throw new SecurityException("Expected one AAB signer per entry");
                var cert = signers[0].getSignerCertPath().getCertificates().get(0);
                if (!HexFormat.of().formatHex(digest.digest(cert.getEncoded())).equals(args[1])) {
                    throw new SecurityException("Unexpected AAB upload certificate");
                }
            }
        }
        if (!required.isEmpty()) throw new SecurityException("Missing or empty bundle entries: " + required);
    }
}
