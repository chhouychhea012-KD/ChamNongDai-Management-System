import java.io.Console;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * One-off helper: reads a new password from a hidden console prompt and writes only its
 * BCrypt hash (cost 12, the same encoder as SecurityConfig.passwordEncoder) to a new file.
 *
 * The plaintext password is never printed, logged or written. The password rules below
 * mirror AccountService.validatePassword.
 *
 * Usage (single-file source launch, Spring Security crypto jars on the class path):
 *   java -cp "<classpath>" ops/BcryptHash.java <output-file>
 */
public final class BcryptHash {
    private static final Set<String> COMMON_PASSWORDS = Set.of("password1234", "password12345",
        "password123456", "123456789012", "qwertyuiop123", "administrator", "letmeinletmein");

    private BcryptHash() { }

    public static void main(String[] args) throws IOException {
        if (args.length != 1) fail("Usage: java -cp <classpath> ops/BcryptHash.java <output-file>");
        Path out = Path.of(args[0]).toAbsolutePath();
        if (Files.exists(out)) fail("Output file already exists; choose a new path: " + out);

        Console console = System.console();
        if (console == null || !console.isTerminal())
            fail("A real interactive terminal is required so the password prompt can be hidden.");

        char[] first = console.readPassword("New SUPER_ADMIN password: ");
        char[] second = console.readPassword("Repeat password: ");
        String password = null;
        try {
            if (first == null || second == null || !Arrays.equals(first, second)) fail("The two passwords do not match.");
            password = new String(first);
            String problem = validate(password);
            if (problem != null) fail(problem);

            var encoder = new BCryptPasswordEncoder(12);
            String hash = encoder.encode(password);
            if (!encoder.matches(password, hash)) fail("Internal check failed: the hash did not verify.");
            Files.writeString(out, hash + System.lineSeparator(), StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
            System.err.println("BCrypt hash (cost 12) written to: " + out);
            System.err.println("The password was not printed or saved. Delete that file after you have used the hash.");
        } finally {
            if (first != null) Arrays.fill(first, '\0');
            if (second != null) Arrays.fill(second, '\0');
            password = null;
        }
    }

    /** Returns a message when the password breaks an application rule, otherwise null. */
    private static String validate(String password) {
        int utf8Bytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (password.length() > 72 || utf8Bytes > 72 || password.codePointCount(0, password.length()) < 12)
            return "Password must be at least 12 characters and at most 72 UTF-8 bytes.";
        if (password.isBlank() || password.codePoints().distinct().limit(2).count() < 2
                || COMMON_PASSWORDS.contains(password.strip().toLowerCase(Locale.ROOT)))
            return "Choose a less predictable password or a longer passphrase.";
        return null;
    }

    private static void fail(String message) {
        System.err.println(message);
        System.exit(1);
    }
}
