package io.github.term4.polyp.loot;

public class LootException extends RuntimeException {
    public LootException(String message) {
        super(message);
    }

    public LootException(String message, Throwable cause) {
        super(message, cause);
    }
}
