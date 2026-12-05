package com.example.thaumaturgesolver.client;

import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.content.research.note.HexGrid;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;

/** What the overlay shows for the current note. Immutable; replaced wholesale whenever a solve finishes. */
record Suggestion(
        Status status,
        List<Ghost> ghosts,
        List<Segment> segments,
        Map<Holder<IAspect>, Integer> needs,
        Map<Holder<IAspect>, Integer> shortages,
        int variant) {

    enum Status {
        NO_NOTE("no_note"),
        COMPLETE("complete"),
        PLANNING("planning"),
        READY("ready"),
        SHORT("short"),
        CONNECTED("connected"),
        ANCHOR_UNKNOWN("anchor_unknown"),
        NO_PATH("no_path"),
        TOO_MANY("too_many"),
        FAILED("failed"),
        MANUAL("manual");

        final String key;

        Status(String key) {
            this.key = key;
        }
    }

    /** One aspect to write on one blank hex. */
    record Ghost(HexGrid.Hex hex, Holder<IAspect> aspect) {}

    /** A link between two neighbouring hexes that the suggestion would create (at least one end is a ghost). */
    record Segment(HexGrid.Hex a, HexGrid.Hex b) {}

    static Suggestion of(Status status) {
        return new Suggestion(status, List.of(), List.of(), Map.of(), Map.of(), 0);
    }

    boolean hasGhosts() {
        return !ghosts.isEmpty();
    }

    @org.jspecify.annotations.Nullable Ghost ghostAt(HexGrid.Hex hex) {
        for (Ghost g : ghosts) {
            if (g.hex().equals(hex)) {
                return g;
            }
        }
        return null;
    }
}
