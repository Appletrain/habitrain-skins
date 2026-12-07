import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Set;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/** Reads only the Desert Eagle visual/audio inputs from Mike's local MCS2 1.0.6 JAR. */
class ExtractDeagle {
    private static byte[] decrypt(byte[] key, byte[] nonce, byte[] ciphertext) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        return cipher.doFinal(ciphertext);
    }

    public static void main(String[] args) throws Exception {
        Path destination = Path.of(args[1]).toAbsolutePath().normalize();
        Set<String> inputs = Set.of(
                "assets/mcs2/geo_models/gun/cs_deagle_geo.json",
                "assets/mcs2/animations/cs_deagle.animation.json",
                "assets/mcs2/display/guns/cs_deagle_display.json",
                "assets/mcs2/textures/gun/uv/cs_deagle.png",
                "assets/mcs2/tacz_sounds/cs_deagle/cs_deagle_shoot.ogg",
                "assets/mcs2/tacz_sounds/cs_deagle/cs_deagle_shoot_3p.ogg");
        try (ZipFile jar = new ZipFile(args[0])) {
            String entryClass = jar.stream().map(entry -> entry.getName())
                    .filter(name -> name.endsWith("/AeBfGqZx.class")).findFirst().orElseThrow();
            byte[] classBytes = jar.getInputStream(jar.getEntry(entryClass)).readAllBytes();
            byte[] seal = jar.getInputStream(jar.getEntry("META-INF/gp.seal")).readAllBytes();
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] digest = sha.digest(classBytes);
            sha.update(digest);
            byte[] sealKey = sha.digest("qs.seal.v1".getBytes(StandardCharsets.UTF_8));
            char[] password = new String(decrypt(sealKey, Arrays.copyOfRange(seal, 0, 12),
                    Arrays.copyOfRange(seal, 12, seal.length)), StandardCharsets.UTF_8).toCharArray();
            byte[] pack = jar.getInputStream(jar.getEntry("assets/mcs2_gunpack/pack_01.zip")).readAllBytes();
            int count = 0;
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(pack))) {
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    String name = entry.getName();
                    if (!name.endsWith(".j1") || !inputs.contains(name.substring(0, name.length() - 3))) continue;
                    byte[] encrypted = zip.readAllBytes();
                    PBEKeySpec spec = new PBEKeySpec(password, Arrays.copyOfRange(encrypted, 0, 16), 100_000, 256);
                    byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
                    spec.clearPassword();
                    byte[] plain = decrypt(key, Arrays.copyOfRange(encrypted, 16, 28),
                            Arrays.copyOfRange(encrypted, 28, encrypted.length));
                    Arrays.fill(key, (byte) 0);
                    Path output = destination.resolve(name.substring(0, name.length() - 3)).normalize();
                    if (!output.startsWith(destination)) throw new IllegalArgumentException("Invalid asset path");
                    Files.createDirectories(output.getParent());
                    Files.write(output, plain);
                    System.out.println("Read Desert Eagle asset: " + name.substring(0, name.length() - 3));
                    count++;
                }
            } finally { Arrays.fill(password, '\0'); }
            if (count != inputs.size()) throw new IllegalStateException("Missing Desert Eagle inputs: " + count);
        }
    }
}
