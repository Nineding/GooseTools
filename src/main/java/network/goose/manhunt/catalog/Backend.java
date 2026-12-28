package network.goose.manhunt.catalog;

/** The lifetime of a backend is one PLAY listener, not the proxy socket or the dimension. */
public enum Backend {
    LOCAL, SWITCHING, OTHER, LOBBY, MANHUNT, GOOSE;

    public boolean blocked() {
        return this == SWITCHING || this == LOBBY || this == GOOSE;
    }

    Backend identify(boolean goose, boolean lobby, boolean commandsReady) {
        if (goose || this == GOOSE) return GOOSE;
        if (this == MANHUNT) return MANHUNT;
        if (lobby || this == LOBBY) return LOBBY;
        return commandsReady ? OTHER : this;
    }

    Backend catalog() {
        return this == GOOSE || this == LOBBY || this == LOCAL ? this : MANHUNT;
    }
}
