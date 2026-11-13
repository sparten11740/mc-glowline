package dev.glowline.strip.rules;

import java.util.ArrayList;
import java.util.List;

/** A strip as it lies in its block: its path, and what it does at its first end and at its second. */
public record Strip(StripPath path, EndKind first, EndKind second) {
    /** A strip with a path, plain at both ends, as one is laid. */
    public static Strip plain(StripPath path) {
        return new Strip(path, EndKind.PLAIN, EndKind.PLAIN);
    }

    /** What it does at one of its ends. */
    public EndKind at(StripPath.End end) {
        return end.equals(path.first()) ? first : second;
    }

    /** The ends at which it goes on round the outside of a block, filling the corner. */
    public List<StripPath.End> wraps() {
        return endsOfKind(EndKind.ROUND);
    }

    /** The ends at which it is cut, joining nothing. */
    public List<StripPath.End> cuts() {
        return endsOfKind(EndKind.CUT);
    }

    /** Whether it is cut at one of its ends. */
    public boolean cutAt(StripPath.End end) {
        return path.has(end) && at(end) == EndKind.CUT;
    }

    private List<StripPath.End> endsOfKind(EndKind kind) {
        List<StripPath.End> ends = new ArrayList<>();
        path.ends().stream().filter(end -> at(end) == kind).forEach(ends::add);
        return ends;
    }
}
