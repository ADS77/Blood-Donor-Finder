package com.bd.blooddonorfinder.shared.domain;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Blood group value object with compatibility rules.
 * Shared across all modules as a core domain primitive.
 */
@Getter
public enum BloodGroup {
    A_POSITIVE("A+", new String[]{"A+", "AB+"}),
    A_NEGATIVE("A-", new String[]{"A+", "A-", "AB+", "AB-"}),
    B_POSITIVE("B+", new String[]{"B+", "AB+"}),
    B_NEGATIVE("B-", new String[]{"B+", "B-", "AB+", "AB-"}),
    AB_POSITIVE("AB+", new String[]{"AB+"}),
    AB_NEGATIVE("AB-", new String[]{"AB+", "AB-"}),
    O_POSITIVE("O+", new String[]{"A+", "B+", "AB+", "O+"}),
    O_NEGATIVE("O-", new String[]{"A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"});

    private final String displayName;
    private final String[] compatibleWith;

    BloodGroup(String displayName, String[] compatibleWith) {
        this.displayName = displayName;
        this.compatibleWith = compatibleWith;
    }

    /** Negative groups are the ones that are hard to find. */
    public boolean isNegative() {
        return displayName.endsWith("-");
    }

    /** Whether a patient of the given group can receive blood of this group. */
    public boolean canDonateTo(BloodGroup recipient) {
        if (recipient == null) {
            return false;
        }
        for (String group : compatibleWith) {
            if (group.equals(recipient.displayName)) {
                return true;
            }
        }
        return false;
    }

    /** The groups whose patients this group can give blood to, this group included. */
    public Set<BloodGroup> recipients() {
        return Arrays.stream(values())
                .filter(this::canDonateTo)
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * The groups that can give blood to a patient of this group: this group
     * first, the others after it with O- last, so the rarest donors are asked
     * only when nobody else fits.
     */
    public List<BloodGroup> donors() {
        return Stream.concat(
                        Stream.of(this),
                        Arrays.stream(values()).filter(group -> group != this && group.canDonateTo(this)))
                .toList();
    }

    /**
     * Parse blood group from display name (e.g., "A+", "O-").
     *
     * @param displayName the display name string
     * @return the matching BloodGroup, or null if not found
     */
    public static BloodGroup fromDisplayName(String displayName) {
        for (BloodGroup bloodGroup : BloodGroup.values()) {
            if (bloodGroup.displayName.equalsIgnoreCase(displayName)) {
                return bloodGroup;
            }
        }
        return null;
    }
}
