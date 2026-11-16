package infrastructure;

    import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

    class PasswordHasherTest {

        private final PasswordHasher hasher = new PasswordHasher();
        private static final String PASSWORD = "parolaMeaSecreta123";

        @Test
        void hash_returnsValueDifferentFromPlaintext() {
            String hashed = hasher.hash(PASSWORD);

            assertNotNull(hashed);
            assertNotEquals(PASSWORD, hashed);
            assertFalse(hashed.contains(PASSWORD));
        }

        @Test
        void hash_producesBcryptFormat() {
            String hashed = hasher.hash(PASSWORD);

            assertTrue(hashed.startsWith("$2a$")
                    || hashed.startsWith("$2b$")
                    || hashed.startsWith("$2y$"));
        }

        @Test
        void verify_distinguishesCorrectFromWrongPassword() {
            String hashed = hasher.hash(PASSWORD);

            assertTrue(hasher.verify(PASSWORD, hashed));
            assertFalse(hasher.verify("parolaGresita999", hashed));
        }

        @Test
        void hash_ofSamePasswordDiffersEachTime_butBothVerify() {
            String hashed1 = hasher.hash(PASSWORD);
            String hashed2 = hasher.hash(PASSWORD);

            assertNotEquals(hashed1, hashed2);
            assertTrue(hasher.verify(PASSWORD, hashed1));
            assertTrue(hasher.verify(PASSWORD, hashed2));
        }
    }

