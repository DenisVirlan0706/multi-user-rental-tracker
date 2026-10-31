package domain;

import java.util.Locale;

public enum RentalStatus {
    ACTIVE, CLOSED;

    public String dbValue() { return name().toLowerCase(Locale.ROOT); }

    public static RentalStatus fromDb(String value) { return valueOf(value.toUpperCase(Locale.ROOT)); }
}

