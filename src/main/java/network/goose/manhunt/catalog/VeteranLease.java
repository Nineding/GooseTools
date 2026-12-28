package network.goose.manhunt.catalog;

/** A missed revocation must not leave movement prediction enabled indefinitely. */
final class VeteranLease {
    private static final long TIMEOUT = 6_000_000_000L;
    private volatile long deadline;

    void update(boolean enabled, long now) {
        deadline = enabled ? now + TIMEOUT : 0;
    }

    boolean active(boolean marked, long now) {
        long expiry = deadline;
        return marked && expiry != 0 && now - expiry < 0;
    }
}
