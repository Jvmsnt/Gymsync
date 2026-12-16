import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;
import java.util.Locale;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class SecurityUtil {
    private SecurityUtil() {}

    private static final String PBKDF2_PREFIX = "pbkdf2$";
    private static final int PBKDF2_ITERATIONS = 600_000;
    private static final int PBKDF2_KEY_BITS = 256;
    private static final int PBKDF2_SALT_BYTES = 16;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public static String sha256(String input) {
        if (input == null) return "";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    public static String hashPassword(String rawPassword) {
        String safe = rawPassword != null ? rawPassword : "";
        byte[] salt = new byte[PBKDF2_SALT_BYTES];
        SECURE_RANDOM.nextBytes(salt);
        byte[] derived = pbkdf2(safe.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS);
        Base64.Encoder enc = Base64.getEncoder();
        return PBKDF2_PREFIX + PBKDF2_ITERATIONS + "$"
                + enc.encodeToString(salt) + "$"
                + enc.encodeToString(derived);
    }

    public static boolean verifyPassword(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null || storedHash.isEmpty()) {
            return false;
        }
        if (storedHash.startsWith(PBKDF2_PREFIX)) {
            String[] parts = storedHash.split("\\$");
            if (parts.length != 4) return false;
            try {
                int iterations = Integer.parseInt(parts[1]);
                if (iterations <= 0) return false;
                Base64.Decoder dec = Base64.getDecoder();
                byte[] salt = dec.decode(parts[2]);
                byte[] expected = dec.decode(parts[3]);
                byte[] actual = pbkdf2(rawPassword.toCharArray(), salt, iterations, expected.length * 8);
                return MessageDigest.isEqual(actual, expected);
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
        byte[] actualHex = sha256(rawPassword).getBytes(StandardCharsets.UTF_8);
        byte[] expectedHex = storedHash.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(actualHex, expectedHex);
    }

    public static boolean needsRehash(String storedHash) {
        if (storedHash == null || !storedHash.startsWith(PBKDF2_PREFIX)) return true;
        String[] fields = storedHash.split("\\$");
        return fields.length == 4 && Integer.parseInt(fields[1]) < PBKDF2_ITERATIONS;
    }

    public static java.net.URI validateExternalMediaUri(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            throw new IllegalArgumentException("Media URL is required.");
        }
        java.net.URI uri = java.net.URI.create(rawUrl.trim());
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (host == null || host.isBlank()
                || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) {
            throw new IllegalArgumentException("Only http:// and https:// URLs are allowed.");
        }
        return uri;
    }

    private static byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyBits) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyBits);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            return skf.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new RuntimeException("PBKDF2WithHmacSHA256 algorithm not available", e);
        } finally {
            spec.clearPassword();
        }
    }
}
