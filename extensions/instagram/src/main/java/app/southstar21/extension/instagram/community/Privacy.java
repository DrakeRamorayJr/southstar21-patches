package app.southstar21.extension.instagram.community;

import java.util.ArrayList;
import java.util.List;

/**
 * Community's privacy policy, in the app: the same as PRIVACY.md in the server's repo, as rows of
 * what's kept and why. It ships with the patch, so reading it sends nothing.
 */
final class Privacy {
    /**
     * The policy's version. Raise it, and add what changed to {@link #CHANGES}, whenever its words
     * change: everyone who agreed to an older one is asked again before anything more is sent.
     */
    static final int VERSION = 1;
    static final String UPDATED = "6 December 2026";

    static final String REPO = "https://github.com/southstar21dev/southstar21-patches-community";
    static final String ON_GITHUB = REPO + "/blob/main/PRIVACY.md";
    static final String CONTACT = "support@southstar21.dev";

    private Privacy() {
    }

    /** A row: its line icon, what, why, and what tapping it opens (a link, or null). */
    static final class Item {
        final String icon, title, body, link;

        Item(String icon, String title, String body) {
            this(icon, title, body, null);
        }

        Item(String icon, String title, String body, String link) {
            this.icon = icon;
            this.title = title;
            this.body = body;
            this.link = link;
        }
    }

    /** A heading, a line under it if any, its rows, and a note after them if any. */
    static final class Section {
        final String title, intro, outro;
        final Item[] items;

        Section(String title, String intro, String outro, Item... items) {
            this.title = title;
            this.intro = intro;
            this.outro = outro;
            this.items = items;
        }
    }

    /** The short version, first on the policy and on the first-open notice. */
    static final Item[] GLANCE = {
            new Item("nocam", "Your Instagram account is never used", "Never linked, read or sent."),
            new Item("lock", "Nothing is sent until you agree",
                    "Before that, Community doesn't contact the server at all."),
            new Item("trash", "Delete everything at once",
                    "Your account, the themes you shared and your ratings, from You in Community."),
            new Item("code", "The server is open source",
                    "Its code is public, so you can check what it keeps.", REPO),
    };

    static final Section[] SECTIONS = {
            new Section("At a glance", null, null, GLANCE),
            new Section("Without an account", null, null,
                    new Item("hash", "Adding a theme", "The app sends a random id made for this install, never "
                            + "anything from your phone. The server keeps only a one-way hash of it, next to the "
                            + "theme, so each install counts once."),
                    new Item("link", "Opening a shared link",
                            "The theme's open count goes up by one. Nothing about you is kept.")),
            new Section("With an account",
                    "You need one only to share and rate themes. You sign in with Google or GitHub.",
                    "Your name and profile picture from Google or GitHub are not copied.",
                    new Item("mail", "Your Google or GitHub id and email", "To recognise you when you sign in "
                            + "again. Never shown to anyone, never used to contact you unless you write first."),
                    new Item("at", "Your handle and avatar",
                            "Shown next to the themes you share. The avatar is one of the app's own."),
                    new Item("palette", "The themes you share", "Name, build code, when, and where they are in "
                            + "review, to show them in Community."),
                    new Item("star_o", "Your ratings", "To count each account once per theme.")),
            new Section("Logs", null, null,
                    new Item("list", "Requests, kept 3 days",
                            "Time, path and status, to spot errors and abuse. No IP addresses."),
                    new Item("timer", "Rate limits", "Use your IP address in memory only, for up to a minute.")),
            new Section("Where it lives", null, null,
                    new Item("server", "A server I run myself",
                            "Behind Cloudflare. Backups are encrypted and kept for 14 days."),
                    new Item("code", "Open source", "The server's code, the rules for who may read and change "
                            + "what, and this policy are all on GitHub, under the AGPL-3.0.", REPO)),
            new Section("Stopping", null, null,
                    new Item("stop", "Stop using Community", "In Community, You, Danger zone. It signs you out on "
                            + "this phone and takes back your agreement: nothing more is sent until you agree again. "
                            + "Your account, if you have one, stays until you delete it, and themes you added stay.")),
            new Section("Deleting", null, null,
                    new Item("trash", "Delete my account and themes", "In Community, You, Danger zone. It all goes at once, "
                            + "and leaves the backups within 14 days. A theme you added from someone else stays on "
                            + "your phone: it's yours.")),
            new Section("Changes", null, null,
                    new Item("restart", "If this policy changes",
                            "The app shows what changed and asks you to agree again before it sends anything more.")),
            new Section("Contact", null, null,
                    new Item("mail", CONTACT, "For questions, or to ask what is stored about you.",
                            "mailto:" + CONTACT)),
    };

    /**
     * What changed in each version after the first, as {title, why} rows: {@code CHANGES[0]} is
     * version 2's, and so on.
     */
    static final String[][][] CHANGES = {};

    /** What changed since {@code agreed}, newest first. */
    static List<String[]> changesSince(int agreed) {
        List<String[]> out = new ArrayList<>();
        for (int v = VERSION; v > Math.max(1, agreed); v--) {
            int i = v - 2;
            if (i >= 0 && i < CHANGES.length) {
                for (String[] change : CHANGES[i]) out.add(change);
            }
        }
        return out;
    }
}
