package app.southstar21.extension.instagram.community;

import android.app.Activity;

/** Community themes, from outside the package: the menu's Community section and the garage. */
public final class Community {
    private Community() {
    }

    /** The menu's pages for Community, framed by {@code host}. */
    public static Pages pages(Activity activity, Host host) {
        return new Pages(activity, host);
    }

    /** "Share to Community" on a saved build in the garage. */
    public static void shareBuild(Activity activity, String name, String code) {
        if (!CommunityPatch.isIncluded()) return;
        Pages.sheets(activity).share(name, code);
    }
}
