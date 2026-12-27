package com.edovia.launcher;

import java.util.Map;
import java.util.function.IntConsumer;
import javax.swing.Timer;

/**
 * A note Edovia asks the installed Windows launcher to show before it starts the game, and how
 * long to show it. It never holds up downloads or updates, and a launcher that can't read it
 * starts the game as usual.
 *
 * @param text what to tell the player
 * @param delaySeconds how long to wait before the game starts, 0 to {@value #MAX_DELAY}
 */
record LaunchNotice(String text, int delaySeconds) {

    static final int MAX_DELAY = 60;
    private static final int MAX_TEXT = 300;

    LaunchNotice {
        text = text.strip();
        if (text.length() > MAX_TEXT) {
            text = text.substring(0, MAX_TEXT - 1).stripTrailing() + "…";
        }
        delaySeconds = Math.max(0, Math.min(MAX_DELAY, delaySeconds));
    }

    /** Reads {@code data.notice} from Edovia's answer, or {@code null} when it's missing, empty or not what we expect. */
    static LaunchNotice parse(Object root) {
        if (root instanceof Map<?, ?> body && body.get("data") instanceof Map<?, ?> data
                && data.get("notice") instanceof Map<?, ?> notice
                && notice.get("text") instanceof String text && !text.isBlank()) {
            int delay = notice.get("delay_seconds") instanceof Number n ? (int) Math.max(0, Math.min(MAX_DELAY, n.longValue())) : 0;
            return new LaunchNotice(text, delay);
        }
        return null;
    }

    /**
     * Counts down on the Swing thread, then runs {@code start}. Without a note it starts at once.
     *
     * @param notice the note, or {@code null}
     * @param tick called with the seconds left, first with the full wait
     * @param start starts the game
     */
    static void countDown(LaunchNotice notice, IntConsumer tick, Runnable start) {
        if (notice == null || notice.delaySeconds() == 0) {
            start.run();
            return;
        }
        int[] left = {notice.delaySeconds()};
        tick.accept(left[0]);
        Timer timer = new Timer(1000, null);
        timer.addActionListener(e -> {
            left[0]--;
            if (left[0] > 0) {
                tick.accept(left[0]);
            } else {
                timer.stop();
                start.run();
            }
        });
        timer.start();
    }
}
