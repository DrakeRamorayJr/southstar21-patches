package app.southstar21.extension.instagram.community;

/** Community themes: glass bar builds shared by other people, at patches.southstar21.dev. */
@SuppressWarnings("unused")
public final class CommunityPatch {
    private CommunityPatch() {
    }

    /** The patch makes this return true, so the Community section only works when it's applied. */
    public static boolean isIncluded() {
        return false;
    }
}
