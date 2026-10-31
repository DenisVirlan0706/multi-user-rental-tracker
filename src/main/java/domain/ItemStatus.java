package domain;

import java.util.Locale;

public enum ItemStatus {
    AVAILABLE, RENTED, UNLISTED;

    public boolean canMoveTo(ItemStatus next) {
        return switch (this) {
            case AVAILABLE -> next == RENTED || next == UNLISTED;
            case RENTED    -> next == AVAILABLE || next == UNLISTED;
            case UNLISTED  -> next == AVAILABLE;
        };
    }

    public String dbValue() { return name().toLowerCase(Locale.ROOT); }

    public static ItemStatus fromDb(String value) { return valueOf(value.toUpperCase(Locale.ROOT)); }
}

