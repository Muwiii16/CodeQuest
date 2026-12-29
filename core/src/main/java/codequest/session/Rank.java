package codequest.session;

public enum Rank {
    S, A, B, C, D, F;

    /** B or higher earns the lesson badge and counts toward the period and subject certificates. */
    public boolean passes() {
        return ordinal() <= B.ordinal();
    }

    /** The same for a saved rank; a missing or unknown one does not pass. */
    public static boolean passes(String saved) {
        for (Rank r : values()) {
            if (r.name().equals(saved)) {
                return r.passes();
            }
        }
        return false;
    }

    /** The better of this rank and a saved one, so a replay never takes away a badge already earned. */
    public String bestWith(String saved) {
        for (Rank r : values()) {
            if (r.name().equals(saved)) {
                return r.ordinal() < ordinal() ? r.name() : name();
            }
        }
        return name();
    }
}
