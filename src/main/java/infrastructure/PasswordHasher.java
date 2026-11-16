package infrastructure;
import com.password4j.Password;

public class PasswordHasher {
    public String hash(String plainPassword) {
        return Password.hash(plainPassword).withBcrypt().getResult();
    }

    public boolean verify(String plainPassword, String storedHash) {
        return Password.check(plainPassword, storedHash).withBcrypt();
    }
}
