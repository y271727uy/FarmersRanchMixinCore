package com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics;

import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfileSession.BfsStats;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfileSession.MaidStats;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfileSession.SearchStats;
import com.y271727uy.FRMC.integration.touhoulittlemaid.diagnostics.MaidProfileSession.Timing;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns a finished session into translation keys plus pre-formatted arguments. The English template doubles as
 * the log line, so the server log and the chat output always show the same numbers.
 */
public final class MaidProfileLines {
    private static final String PREFIX = "frmc.maid.profile.report.";

    private MaidProfileLines() {
    }

    public record Line(String key, String english, Object... args) {
        public String format() {
            return String.format(Locale.ROOT, english, args);
        }
    }

    static List<Line> of(MaidProfileSession s, long endNanos, int rows) {
        List<Line> lines = new ArrayList<>();
        int ticks = Math.max(1, s.ticks);
        long searchNanos = 0;
        for (SearchStats search : s.searches.values()) {
            searchNanos += search.totalNanos;
        }
        long otherBfsNanos = 0;
        for (BfsStats bfs : s.otherBfs.values()) {
            otherBfsNanos += bfs.totalNanos;
        }
        long total = s.astar.totalNanos + searchNanos + otherBfsNanos;
        lines.add(new Line(PREFIX + "header",
                "Maid path profile: %s ticks (%s ms), maids=%s, maid path work=%s ms/tick (A* %s, work search %s, other BFS %s)",
                s.ticks, (endNanos - s.startNanos) / 1_000_000L, s.maids.size(), perTick(total, ticks),
                perTick(s.astar.totalNanos, ticks), perTick(searchNanos, ticks), perTick(otherBfsNanos, ticks)));
        if (total == 0 && s.switches.isEmpty() && s.switchSkips == 0) {
            lines.add(new Line(PREFIX + "empty", "  no maid path work recorded"));
            return lines;
        }

        if (s.astar.count > 0) {
            lines.add(new Line(PREFIX + "astar",
                    "  A*: n=%s total=%s ms avg=%s us max=%s us reached=%s partial=%s none=%s avg nodes=%s multi-target=%s",
                    s.astar.count, ms(s.astar.totalNanos), avgUs(s.astar), us(s.astar.maxNanos),
                    s.reached, s.partial, s.none, fixed((double) s.astarNodes / s.astar.count), s.multiTarget));
            for (Map.Entry<String, Timing> entry : top(s.astarByCaller, rows)) {
                Timing t = entry.getValue();
                lines.add(new Line(PREFIX + "astar_caller", "    caller %s: n=%s total=%s ms avg=%s us max=%s us",
                        entry.getKey(), t.count, ms(t.totalNanos), avgUs(t), us(t.maxNanos)));
            }
            for (Map.Entry<String, Timing> entry : top(s.astarByFinder, rows)) {
                Timing t = entry.getValue();
                lines.add(new Line(PREFIX + "astar_finder", "    finder %s: n=%s total=%s ms avg=%s us",
                        entry.getKey(), t.count, ms(t.totalNanos), avgUs(t)));
            }
            for (Map.Entry<String, Timing> entry : top(s.astarByShape, rows)) {
                Timing t = entry.getValue();
                lines.add(new Line(PREFIX + "astar_shape", "    distance %s: n=%s total=%s ms avg=%s us",
                        entry.getKey(), t.count, ms(t.totalNanos), avgUs(t)));
            }
            lines.add(new Line(PREFIX + "astar_repeat", "    same target asked again within %s ticks: %s of %s",
                    MaidProfileSession.REPEAT_WINDOW_TICKS, s.repeats, s.astar.count));
        }

        for (Map.Entry<String, SearchStats> entry : top(s.searches, rows)) {
            SearchStats t = entry.getValue();
            lines.add(new Line(PREFIX + "search",
                    "  work search %s: n=%s total=%s ms avg=%s us max=%s us found=%s BFS=%s ms expanded avg=%s max=%s full floods=%s",
                    entry.getKey(), t.count, ms(t.totalNanos), avgUs(t), us(t.maxNanos), t.found, ms(t.bfsNanos),
                    fixed((double) t.expansions / Math.max(1, t.count)), t.maxExpansions, t.fullFloods));
        }
        for (Map.Entry<String, BfsStats> entry : top(s.otherBfs, rows)) {
            BfsStats t = entry.getValue();
            lines.add(new Line(PREFIX + "bfs",
                    "  other BFS %s: n=%s total=%s ms avg=%s us expanded avg=%s max=%s full floods=%s",
                    entry.getKey(), t.count, ms(t.totalNanos), avgUs(t),
                    fixed((double) t.expansions / Math.max(1, t.count)), t.maxExpansions, t.fullFloods));
        }

        for (Map.Entry<String, int[]> entry : s.switches.entrySet()) {
            lines.add(new Line(PREFIX + "switch", "  navigation switch to %s: ok=%s failed=%s",
                    entry.getKey(), entry.getValue()[0], entry.getValue()[1]));
        }
        if (s.switchSkips > 0) {
            lines.add(new Line(PREFIX + "switch_skip", "    switches skipped by FRMC cooldown: %s", s.switchSkips));
        }
        s.maids.values().stream().max(Comparator.comparingInt(m -> m.maxFailStreak))
                .filter(m -> m.maxFailStreak > 0)
                .ifPresent(m -> lines.add(new Line(PREFIX + "switch_streak",
                        "    longest switch failure streak: %s consecutive ticks (%s)", m.maxFailStreak, m.label)));

        lines.add(new Line(PREFIX + "evaluator", "  maid block path type evaluations: %s (%s per tick)",
                s.evaluatorCalls, fixed((double) s.evaluatorCalls / ticks)));
        if (s.offThread > 0) {
            lines.add(new Line(PREFIX + "offthread", "  off-thread A* (counted, not timed): %s", s.offThread));
        }
        s.maids.values().stream()
                .sorted(Comparator.comparingLong((MaidStats m) -> m.pathNanos).reversed())
                .limit(rows)
                .filter(m -> m.pathNanos > 0 || m.switchFailures > 0)
                .forEach(m -> lines.add(new Line(PREFIX + "maid",
                        "  maid %s: path work=%s ms A*=%s searches=%s switch failures=%s",
                        m.label, ms(m.pathNanos), m.astar, m.searches, m.switchFailures)));
        return lines;
    }

    private static <T extends Timing> List<Map.Entry<String, T>> top(Map<String, T> map, int rows) {
        return map.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, T> e) -> e.getValue().totalNanos).reversed())
                .limit(rows)
                .toList();
    }

    private static String perTick(long nanos, int ticks) {
        return String.format(Locale.ROOT, "%.3f", nanos / 1_000_000.0 / ticks);
    }

    private static String ms(long nanos) {
        return String.format(Locale.ROOT, "%.2f", nanos / 1_000_000.0);
    }

    private static String us(long nanos) {
        return String.format(Locale.ROOT, "%.1f", nanos / 1_000.0);
    }

    private static String avgUs(Timing t) {
        return us(t.count == 0 ? 0 : t.totalNanos / t.count);
    }

    private static String fixed(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
