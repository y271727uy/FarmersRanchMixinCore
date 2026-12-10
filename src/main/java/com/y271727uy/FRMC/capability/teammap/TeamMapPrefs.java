package com.y271727uy.FRMC.capability.teammap;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * One player's team-map choices.
 *
 * @param showTeammates whether this player receives teammates' positions on the map
 * @param shareSelf     whether teammates receive this player's position
 */
public record TeamMapPrefs(boolean showTeammates, boolean shareSelf) {
    /** Matches the behaviour without FRMC: everyone sees and is seen. */
    public static final TeamMapPrefs DEFAULT = new TeamMapPrefs(true, true);

    private static final String TAG = "frmc_teammap";
    private static final String SHOW = "show_teammates";
    private static final String SHARE = "share_self";

    /** Reads from a holder tag (e.g. a team's extra data); missing values fall back to {@link #DEFAULT}. */
    public static TeamMapPrefs readFrom(CompoundTag holder) {
        if (holder == null || !holder.contains(TAG, Tag.TAG_COMPOUND)) {
            return DEFAULT;
        }
        CompoundTag tag = holder.getCompound(TAG);
        boolean show = !tag.contains(SHOW, Tag.TAG_BYTE) || tag.getBoolean(SHOW);
        boolean share = !tag.contains(SHARE, Tag.TAG_BYTE) || tag.getBoolean(SHARE);
        return show && share ? DEFAULT : new TeamMapPrefs(show, share);
    }

    /** Writes into a holder tag under FRMC's own sub-key, leaving everything else untouched. */
    public void writeTo(CompoundTag holder) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(SHOW, showTeammates);
        tag.putBoolean(SHARE, shareSelf);
        holder.put(TAG, tag);
    }
}
