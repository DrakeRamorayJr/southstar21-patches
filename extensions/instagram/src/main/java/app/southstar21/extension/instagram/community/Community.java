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

    /** The menu's Community page without the Community themes patch: what it is, and how to get it. */
    public static android.view.View unavailablePage(Activity activity, Runnable back) {
        return Pages.unavailable(activity, back);
    }

    /** "Share to Community" on a saved build in the garage. */
    public static void shareBuild(Activity activity, String name, String code) {
        if (!CommunityPatch.isIncluded()) return;
        Pages.sheets(activity).share(name, code);
    }
}
