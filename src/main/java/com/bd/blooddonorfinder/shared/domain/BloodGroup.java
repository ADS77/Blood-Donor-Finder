package com.bd.blooddonorfinder.shared.domain;

import lombok.Getter;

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

    /**
     * Check if this blood group can donate to another blood group.
     *
     * @param otherBloodGroup the recipient's blood group
     * @return true if donation is compatible
     */
    public boolean isCompatibleWith(BloodGroup otherBloodGroup) {
        for (String group : compatibleWith) {
            if (group.equals(otherBloodGroup.displayName)) {
                return true;
            }
        }
        return false;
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
