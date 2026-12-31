package com.halcyon.lore;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import javax.annotation.Nullable;

/**
 * What the people of the Annex left behind in writing. The words are Hearth's own and are kept exactly as typed, one file for each
 * in src/main/resources/notes, named like the note. A note without its file is nowhere in the game.
 * A line with nothing but ~~~ parts what was there first from what somebody else wrote under it by hand.
 */
public enum Notes {
    WELCOME(0, "arrival", "typed", "clean", false),
    FREEZER(1, "kitchen", "cook", "greasy", false),
    CHART(4, "ward", "nurse", "lined", false),
    LAB_LOG(5, "library", "vasko", "lined", true),
    ORDER(9, "security", "typed", "clean", false),
    CELL_WALL(11, "cellblock", "scratched", "", false),
    DIGGER(20, "dig", "digger", "greasy", false),
    LAST_PAGE(24, "shelter", "vasko", "lined", true),
    /** Not a page but the card that page speaks of, on the floor beside the way in. */
    ID_CARD(24, "shelter", "typed", "card", true);

    /** Counted from 0. */
    public final int floor;
    public final String room, hand, paper;
    /** Whether it lies on a table, where there is one, and does not hang on a wall. */
    public final boolean lies;
    @Nullable private final String text;

    Notes(int floor, String room, String hand, String paper, boolean lies) {
        this.floor = floor; this.room = room; this.hand = hand; this.paper = paper; this.lies = lies;
        text = read(id());
    }

    @Nullable
    private static String read(String id) {
        try (InputStream in = Notes.class.getResourceAsStream("/notes/" + id + ".txt")) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "").stripTrailing();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    public String id() { return name().toLowerCase(Locale.ROOT); }
    public boolean written() { return text != null && !text.isBlank(); }
    public String text() { return text == null ? "" : text; }
    /** Cut into the wall itself, so nobody takes it along. */
    public boolean scratched() { return hand.equals("scratched"); }

    public boolean card() { return this == ID_CARD; }

    @Nullable
    public static Notes of(String id) {
        for (Notes note : values()) if (note.id().equals(id)) return note;
        return null;
    }
}
