package com.innovify.skillswap.assessmentpeerreview.domain.model.valueobjects;

import java.time.Duration;

/**
 * How the student gives the final demonstration of a completed path (US28), and how long they have, from the moment
 * they start it, to upload its video (R5).
 *
 * <ul>
 *   <li>{@link #ADVANCED_PROJECT}: the student shows an advanced project that applies the skills of the path; 3
 *       days.</li>
 *   <li>{@link #SUPERVISED_EXAM}: the student solves an exam on the skills of the path, recorded; 24 hours.</li>
 * </ul>
 */
public enum DemonstrationModality {
    ADVANCED_PROJECT("AdvancedProject", Duration.ofDays(3)),
    SUPERVISED_EXAM("SupervisedExam", Duration.ofHours(24));

    private final String value;
    private final Duration timeLimit;

    DemonstrationModality(String value, Duration timeLimit) {
        this.value = value;
        this.timeLimit = timeLimit;
    }

    /** How long the student has, from the start, to upload the video of the demonstration. */
    public Duration timeLimit() {
        return timeLimit;
    }

    /** The representation stored in the database and exposed by the API. */
    public String value() {
        return value;
    }

    /** Case-insensitive lookup by {@link #value()}. */
    public static DemonstrationModality fromValue(String value) {
        for (DemonstrationModality candidate : values()) {
            if (candidate.value.equalsIgnoreCase(value)) {
                return candidate;
            }
        }
        throw new IllegalArgumentException("Unknown DemonstrationModality: " + value);
    }
}
