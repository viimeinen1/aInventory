package io.github.viimeinen1.ainventory.Slot;

import org.bukkit.event.inventory.ClickType;

import java.util.List;

/**
 * Groups of clicks for {@link Slot.SubSlot.AbstractBuilder#filter(Object...)}
 */
public enum ClickGroup {
    /** Left click, right click, shift left click or shift right click */
    CLICK(ClickType.LEFT, ClickType.RIGHT, ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT),
    /** Left click or shift left click */
    LEFT(ClickType.LEFT, ClickType.SHIFT_LEFT),
    /** Right click or shift right click */
    RIGHT(ClickType.RIGHT, ClickType.SHIFT_RIGHT),
    /** Shift left click or shift right click */
    SHIFT(ClickType.SHIFT_LEFT, ClickType.SHIFT_RIGHT),
    /** Drop key or control and drop key */
    DROP(ClickType.DROP, ClickType.CONTROL_DROP),
    /** Number keys or offhand key */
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
