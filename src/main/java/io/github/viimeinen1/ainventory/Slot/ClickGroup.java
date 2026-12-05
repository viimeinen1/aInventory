package io.github.viimeinen1.ainventory.Slot;

import org.bukkit.event.inventory.ClickType;

import java.util.List;

/**
 * Groups of clicks for {@link Slot.SubSlot.AbstractBuilder#clicks(ClickGroup...)}
 */
public enum ClickGroup {
    /** Left or right click, with or without shift */
    CLICK(ClickType.LEFT, ClickType.RIGHT, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT),
    /** Left click, with or without shift */
    LEFT(ClickType.LEFT, ClickType.SHIFT_LEFT),
    /** Right click, with or without shift */
    RIGHT(ClickType.RIGHT, ClickType.SHIFT_RIGHT),
    /** Shift left or shift right click */
    SHIFT(ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT),
    /** Drop key, with or without control */
    DROP(ClickType.DROP, ClickType.CONTROL_DROP),
    /** Number keys and offhand key */
    SWAP(ClickType.NUMBER_KEY, ClickType.SWAP_OFFHAND),
    /** Dragging items into the slot. Dragging over a single slot is a normal click. */
    DRAG;

    private final List<ClickType> clicks;

    ClickGroup(ClickType... clicks) {
        this.clicks = List.of(clicks);
    }

    /**
     * Get click types in this group. {@link ClickGroup#DRAG} has none.
     *
     * @return click types
     */
    public List<ClickType> clicks() {
        return this.clicks;
    }
}
