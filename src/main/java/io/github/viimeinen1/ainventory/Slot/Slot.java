package io.github.viimeinen1.ainventory.Slot;

import io.github.viimeinen1.ainventory.Interfaces.BuildContext;
import io.github.viimeinen1.ainventory.Interfaces.DynamicBuildContext;
import io.github.viimeinen1.ainventory.Interfaces.ItemClick;
import io.github.viimeinen1.ainventory.Interfaces.ItemRequirement;
import io.github.viimeinen1.ainventory.Interfaces.ListBuildContext;
import io.github.viimeinen1.ainventory.View.View;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.stream.IntStream;

/**
 * Complete slot of View, including all SubSlots
 */
public class Slot {

    /**
     * List of SubSlots in this slot
     */
    public final Map<Integer, SubSlot> slotMap = new HashMap<>();

    /**
     * Single slot in a view, including all SubSlots (slots with different context value).
     */
    public Slot() {}

    /**
     * Write an item to a slot in an inventory.
     *
     * @param inventory inventory to write to
     * @param slot slot to write to
     * @param value context value of what to write from
     * @return true if something was written.
     */
    public boolean write(Inventory inventory, int value, int slot) {
        var subSlot = slotMap.get(value);
        if (subSlot == null) {
            inventory.clear(slot);
            return false;
        }
        else {
            subSlot.write(inventory, slot);
            return true;
        }
    }

    /**
     * Get slots of a character in a pattern.
     * <br><br>
     * For example <code>'#'</code> in:<br><code>
     * "#########"<br>
     * "#.......#"<br>
     * "#########"<br></code>
     * is a border of a 9x3 inventory. Rows have to be 9 characters long.
     *
     * @param size size of the inventory
     * @param key character of the slots
     * @param row first row of the pattern
     * @param rows other rows of the pattern
     * @return slots, row by row
     */
    public static int[] patternSlots(int size, char key, String row, String... rows) {
        var pattern = new String[rows.length + 1];
        pattern[0] = row;
        System.arraycopy(rows, 0, pattern, 1, rows.length);
        return findSlots(size, key, pattern);
    }

    /**
     * Get slots of characters in the pattern of a context.
     *
     * @param view view of the context
     * @param pattern pattern of the context
     * @param key character of the slots
     * @param more more characters
     * @return slots of each character, row by row
     */
    @ApiStatus.Internal
    public static int[] contextSlots(@NotNull View view, @Nullable String[] pattern, char key, char... more) {
        if (pattern == null) throw new IllegalStateException("no pattern set for '" + key + "'");
        int size = view.getInventory().getSize();
        var slots = new ArrayList<Integer>();
        for (int slot : findSlots(size, key, pattern)) slots.add(slot);
        for (char next : more) {
            for (int slot : findSlots(size, next, pattern)) slots.add(slot);
        }
        return slots.stream().mapToInt(i -> i).toArray();
    }

    /**
     * Get slots of a character in a pattern that fits the inventory.
     *
     * @param size size of the inventory
     * @param key character of the slots
     * @param pattern rows of the pattern
     * @return slots, row by row
     */
    private static int[] findSlots(int size, char key, String[] pattern) {
        checkPattern(size, pattern);
        return IntStream.range(0, pattern.length * 9).filter(slot -> pattern[slot / 9].charAt(slot % 9) == key).toArray();
    }

    /**
     * Check that a pattern fits an inventory.
     * Rows have to be 9 characters long, and there can't be more rows than in the inventory.
     *
     * @param size size of the inventory
     * @param pattern rows of the pattern
     */
    @ApiStatus.Internal
    public static void checkPattern(int size, String... pattern) {
        if (pattern.length > size / 9) throw new IllegalArgumentException("pattern has more rows than the inventory");
        for (var row : pattern) {
            if (row.length() != 9) throw new IllegalArgumentException("pattern row \"" + row + "\" isn't 9 characters");
        }
    }

    /**
     * SubSlot of a slot
     */
    public static class SubSlot {

        /**
         * UUID of player who has stored something into this slot
         * If nothing is stored, this is <code>null</code>
         */
        public UUID storage; // if content shouldn't be cleared (something was placed to the slot)

        /**
         * Item in this slot. This item is created with the builder, and written to the inventory.
         * This is different from storage item, which is displayed on top of this item if it exists.
         */
        public ItemStack item;

        /**
         * Action that is run when this slot is clicked
         */
        public final ItemClick action;

        /**
         * Requirement for storing items to this slot.
         */
        public final ItemRequirement requirement;

        /**
         * If this slot shouldn't be modified.
         */
        public final boolean preventModification;

        /**
         * If content in this slot should be returned to the player.
         * Only affects items placed by player, and items that are placed using {@link View#setStorage(int, ItemStack, UUID)}.
         */
        public final boolean returnOnClose;

        /**
         * If placing an item to this slot should be prevented.
         * Taking an item from this slot will still be permitted.
         */
        public final boolean preventPlace;

        /**
         * If taking an item from this slot should be prevented.
         * Placing an item to this slot will still be permitted.
         */
        public final boolean preventTake;

        /**
         * If this slot's item only acts as a placeholder which player can't take, but can place on top of.
         */
        public final boolean placeholder;

        /**
         * Should this slot be cleared on next write
         */
        public final boolean clearOnWrite;

        /**
         * Clicks the action runs on, all if empty and runOnDrag is false
         */
        public final Set<ClickType> clicks;

        /**
         * If the action runs on drags
         */
        public final boolean runOnDrag;

        /**
         * Inventory actions the action runs on, all if empty
         */
        public final Set<InventoryAction> actions;

        /**
         * Create a new SubSlot
         *
         * @param builder SubSlot builder
         */
        public SubSlot(AbstractBuilder<?> builder) {
            this.item = builder.item;
            this.action = builder.action;
            this.requirement = builder.requirement;
            this.preventModification = builder.preventModification;
            this.returnOnClose = builder.returnOnClose;
            this.preventPlace = builder.preventPlace;
            this.preventTake = builder.preventTake;
            this.placeholder = builder.placeholder;
            this.clearOnWrite = builder instanceof DynamicBuilder dynamicBuilder && dynamicBuilder.clearOnWrite;
            this.clicks = Set.copyOf(builder.clicks);
            this.runOnDrag = builder.runOnDrag;
            this.actions = Set.copyOf(builder.actions);
        }

        /**
         * Clear this slot if it doesn't have storage in it.
         * Slot will not get cleared if there is storage in it.
         *
         * @param inventory inventory to clear from
         * @param slot slot to clear
         */
        public void clear(Inventory inventory, int slot) {
            if (storage != null) return;
            inventory.clear(slot);
        }

        /**
         * Write item to this inventory.
         * If there is player placed content in this slot, nothing will happen.
         *
         * @param inventory inventory to write to
         * @param slot slot to write to
         */
        public void write(Inventory inventory, int slot) {
            if (storage == null) inventory.setItem(slot, this.item);
        }

        /**
         * Run click action if the click isn't filtered out. This should never be manually run.
         *
         * @param event click event
         */
        @ApiStatus.Internal
        public void click(InventoryClickEvent event) {
            boolean filtered = !clicks.isEmpty() || runOnDrag;
            if (filtered && !clicks.contains(event.getClick())) return;
            run(event);
        }

        /**
         * Run click action for items dragged into this slot. This should never be manually run.
         *
         * @param event click event made from the drag
         */
        @ApiStatus.Internal
        public void drag(InventoryClickEvent event) {
            if (!clicks.isEmpty() && !runOnDrag) return;
            run(event);
        }

        private void run(InventoryClickEvent event) {
            if (!actions.isEmpty() && !actions.contains(event.getAction())) return;
            action.run(event);
        }

        /**
         * Abstract SlotBuilder
         * @param <T> extending builder
         */
        public static abstract class AbstractBuilder <T extends AbstractBuilder<T>> {
            /**
             * View this slot will get added to
             */
            protected final View view;

            /**
             * Context this builder will be applied to.
             */
            public final String context;

            /**
             * Context value this builder will be applied to.
             */
            public final int contextValue;

            /**
             * Pattern of the context this builder was created in.
             */
            protected final String[] pattern;

            /**
             * Slots this builder will be applied to.
             */
            protected final Set<Integer> slots = new LinkedHashSet<>();
            /** Item that will be added to the inventory */
            protected ItemStack item = ItemStack.empty();
            /** Click action */
            protected ItemClick action = null;
            /** clicks the action is run on */
            protected final Set<ClickType> clicks = EnumSet.noneOf(ClickType.class);
            /** if the action is run when items are dragged over the slot */
            protected boolean runOnDrag = false;
            /** inventory actions the action is run on */
            protected final Set<InventoryAction> actions = EnumSet.noneOf(InventoryAction.class);
            /** requirement */
            protected ItemRequirement requirement = null;
            /** should the modification of this slot be prevented */
            protected boolean preventModification = false;
            /** should item stored in this slot be returned to the player when inventory is closed */
            protected boolean returnOnClose = false;
            /** should placing items to this slot be prevented */
            protected boolean preventPlace = false;
            /** should taking items from this slot be prevented */
            protected boolean preventTake = false;
            /** should this slot be placeholder item, which gets displaced by items players place on top */
            protected boolean placeholder = false;

            /**
             * This builder
             * @return this
             */
            protected abstract T self();

            /**
             * New SubSlot builder
             *
             * @param view view to apply this builder to
             * @param context context to apply this builder to
             * @param contextValue context value to apply this builder to
             * @param pattern pattern of the context
             * @param slots slots to apply this builder to
             */
            public AbstractBuilder(View view, String context, int contextValue, @Nullable String[] pattern, int... slots) {
                this.view = view;
                this.context = context;
                this.contextValue = contextValue;
                this.pattern = pattern;
                for (int slot : slots) this.slots.add(slot);
            }

            /**
             * Get slots of this builder
             *
             * @return slots
             */
            public int[] slots() {
                return this.slots.stream().mapToInt(i -> i).toArray();
            }

            /**
             * Add slots to this builder
             *
             * @param slots slots
             * @return this builder
             */
            public T slot(int... slots) {
                for (int slot : slots) this.slots.add(slot);
                return self();
            }

            /**
             * Add slots of these characters in the context pattern, set with {@link View.ContentBuilder#pattern(String...)}
             *
             * @param key character in the pattern
             * @param more more characters in the pattern
             * @return this builder
             */
            public T slot(char key, char... more) {
                return slot(Slot.contextSlots(this.view, this.pattern, key, more));
            }

            /**
             * Add slots of this character in a pattern
             *
             * @param key character in the pattern
             * @param row first row of the pattern
             * @param rows other rows of the pattern
             * @return this builder
             */
            public T slot(char key, String row, String... rows) {
                return slot(Slot.patternSlots(this.view.getInventory().getSize(), key, row, rows));
            }

            /**
             * Set item to this slot.
             *
             * @param item item
             * @return this builder
             */
            public T setItem(@NotNull ItemStack item) {
                this.item = item.clone();
                return self();
            }

            /**
             * Set material of the item in this slot
             *
             * @param material material
             * @return this builder
             */
            public T material(@NotNull Material material) {
                if (this.item.getAmount() == 0 || this.item.getType().equals(Material.AIR)) this.item = ItemStack.of(material);
                else this.item = this.item.withType(material);
                return self();
            }

            /**
             * Set the amount of the item in this slot.
             * Default is 1.
             *
             * @param amount amount
             * @return this builder
             */
            public T amount(int amount) {
                this.item.setAmount(amount);
                return self();
            }

            /**
             * Set name of the item in this slot.
             * @param name name as component.
             * @return this builder
             */
            public T name(@NotNull Component name) {
                this.item.setData(DataComponentTypes.ITEM_NAME, name);
                return self();
            }

            /**
             * Set the name of the item in this slot.
             * Name will be parsed as <a href="https://docs.papermc.io/adventure/minimessage/format/">MiniMessage.</a>
             *
             * @param name name as text
             * @return this builder
             */
            public T name(@NotNull String name) {
                this.item.setData(DataComponentTypes.ITEM_NAME, MiniMessage.miniMessage().deserialize(name));
                return self();
            }

            /**
             * Set lore of the item in this slot
             *
             * @param lore lore as components
             * @return this builder
             */
            public T lore(ComponentLike... lore) {
                var loreBuilder = ItemLore.lore();
                for (var line : lore) {
                    loreBuilder.addLine(Objects.requireNonNullElseGet(line, Component::empty));
                }
                item.setData(DataComponentTypes.LORE, loreBuilder.build());
                return self();
            }

            /**
             * Remove lore of the item.
             *
             * @return this builder
             */
            public T lore() {
                item.setData(DataComponentTypes.LORE, ItemLore.lore().build());
                return self();
            }

            /**
             * Set lore of the item as text.
             * Text will be parsed using <a href="https://docs.papermc.io/adventure/minimessage/format/">MiniMessage.</a>
             *
             * @param lore lore as text
             * @return this builder
             */
            public T lore(String... lore) {
                var loreBuilder = ItemLore.lore();
                for (var line : lore) {
                    if (line == null) loreBuilder.addLine(Component.empty());
                    else loreBuilder.addLine(MiniMessage.miniMessage().deserialize(line));
                }
                item.setData(DataComponentTypes.LORE, loreBuilder.build());
                return self();
            }

            /**
             * Set lore of the item.
             * Will accept both {@link ComponentLike} and {@link String}. If other objects are given, they will be parsed using {@link Object#toString()}.
             * All non-components be parsed using <a href="https://docs.papermc.io/adventure/minimessage/format/">MiniMessage.</a>
             *
             * @param lore lore as text
             * @return this builder
             */
            public T lore(Object... lore) {
                var loreBuilder = ItemLore.lore();
                for (var line : lore) {
                    switch (line) {
                        case String str -> loreBuilder.addLine(MiniMessage.miniMessage().deserialize(str));
                        case ComponentLike com -> loreBuilder.addLine(com);
                        default -> loreBuilder.addLine(MiniMessage.miniMessage().deserialize(line.toString()));
                    }
                }
                item.setData(DataComponentTypes.LORE, loreBuilder.build());
                return self();
            }

            /**
             * Helper method for hiding the tooltip if the item.<br>
             * <br>
             * Executes <code>Builder#setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build())</code>.
             * @return this builder
             */
            public T hideTooltip() {
                return hideTooltip(true);
            }

            /**
             * Helper method for hiding the tooltip of the item.<br>
             * <br>
             * Executes <code>Builder#setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(boolean).build())</code>.
             *
             * @param hide if tooltip should be hidden
             * @return this builder
             */
            public T hideTooltip(boolean hide) {
                this.item.setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(hide).build());
                return self();
            }

            /**
             * Set data to item in this slot.
             * Works exactly like {@link ItemStack#setData(DataComponentType.Valued, Object)}
             * 
             * @param type type
             * @param value value
             * @return this builder
             * @param <K> type of data
             */
            public <K> T setData(@NotNull DataComponentType.Valued<K> type, @NotNull K value) {
                this.item.setData(type, value);
                return self();
            }

            /**
             * Action run when this slot is clicked
             * <br><br>
             * Calling this again replaces the action.
             *
             * @param action click action
             * @return this builder
             */
            public T action(@NotNull ItemClick action) {
                this.action = action;
                return self();
            }

            /**
             * Only run the click action on these clicks. Default is all clicks.<br>
             * Calling this again replaces the clicks.
             * <br><br>
             * Filtered clicks don't run the action, so it can't cancel them.
             * Use {@link AbstractBuilder#require(ItemRequirement)} or the prevents to keep items out of the slot.
             *
             * @param clicks click types
             * @return this builder
             */
            public T clicks(@NotNull ClickType... clicks) {
                this.clicks.clear();
                this.clicks.addAll(Arrays.asList(clicks));
                this.runOnDrag = false;
                return self();
            }

            /**
             * Only run the click action on these click groups. Works like {@link AbstractBuilder#clicks(ClickType...)}.<br>
             * {@link ClickGroup#DRAG} runs it for every slot items are dragged into.
             *
             * @param groups click groups
             * @return this builder
             */
            public T clicks(@NotNull ClickGroup... groups) {
                this.clicks.clear();
                this.runOnDrag = false;
                for (var group : groups) {
                    this.clicks.addAll(group.clicks());
                    if (group == ClickGroup.DRAG) this.runOnDrag = true;
                }
                return self();
            }

            /**
             * Only run the click action on these inventory actions. Calling this again replaces the actions.<br>
             * If clicks are set too, both have to match.
             *
             * @param actions inventory actions
             * @return this builder
             */
            public T actions(@NotNull InventoryAction... actions) {
                this.actions.clear();
                this.actions.addAll(Arrays.asList(actions));
                return self();
            }

            /**
             * If item should be allowed to be placed to this slot.
             * If false is returned, the action will be canceled.
             *
             * @param requirement requirement function
             * @return this builder
             */
            public T require(ItemRequirement requirement) {
                this.requirement = requirement;
                return self();
            }

            /**
             * Prevent modification of this slot.
             * Players will not be able to take or place items to this slot.
             *
             * @return this builder
             */
            public T preventModification() {
                return preventModification(true);
            }

            /**
             * If all modifications to this slot should be canceled.
             * Will still run click action if slot is clicked.
             *
             * @param preventModification boolean
             * @return this builder
             */
            public T preventModification(boolean preventModification) {
                this.preventModification = preventModification;
                return self();
            }

            /**
             * make player placed content be returned to the player.
             * Only affects items placed by player, and items that are placed using {@link View#setStorage(int, ItemStack, UUID)}.
             *
             * @return this builder
             */
            public T returnOnClose() {
                return returnOnClose(true);
            }

            /**
             * If content of this slot should be returned to the player on inventory close.
             * All items that have been placed by the player in question will be returned.
             *
             * @param returnOnClose boolean
             * @return builder
             */
            public T returnOnClose(boolean returnOnClose) {
                this.returnOnClose = returnOnClose;
                return self();
            }

            /**
             * Cancel all actions that try to place items to this slot.
             * Will still allow taking items from this slot.
             * <br><br>
             * Click action won't be run when trying to take items from this slot.
             *
             * @return builder
             */
            public T preventPlace() {
                return preventPlace(true);
            }

            /**
             * If placing item to this slot should be canceled.
             * Will still allow taking items from this slot.
             * <br><br>
             * if this is true, click action won't be run when trying to take items from this slot.
             *
             * @param preventPlace boolean
             * @return builder
             */
            public T preventPlace(boolean preventPlace) {
                this.preventPlace = preventPlace;
                return self();
            }

            /**
             * Cancel all actions that would result in taking an item out of this slot.
             * Will still allow placing items to this slot.
             * <br><br>
             * click actions won't be run when trying to take an item from the slot.
             *
             * @return builder
             */
            public T preventTake() {
                return preventTake(true);
            }

            /**
             * If taking item from this slot should be canceled.
             * Will still allow placing items to this slot.
             * <br><br>
             * if true, click actions won't be run when trying to take an item from the slot.
             *
             * @param preventTake boolean
             * @return builder
             */
            public T preventTake(boolean preventTake) {
                this.preventTake = preventTake;
                return self();
            }

            /**
             * If players are able to place items in this slot, but not get the item in this slot other than storage items.
             * @return builder
             */
            public T placeholder() {
                return placeholder(true);
            }

            /**
             * If players are able to place items in this slot, but not get the item in this slot other than storage items. The item set into this slot acts as a placeholder the player can't get.
             * @param placeholder true if this slot is placeholder slot
             * @return builder
             */
            public T placeholder(boolean placeholder) {
                this.placeholder = placeholder;
                return self();
            }

            /**
             * Apply the slot to view.
             * <br><br>
             * If this is not called, this slot will not get added.
             */
            abstract void build();

        }

        /**
         * SubSlot builder
         */
        public static class Builder extends AbstractBuilder<Builder> {

            @Override
            protected Builder self() {
                return this;
            }

            /**
             * New SubSlot builder
             *
             * @param view         view to apply this builder to
             * @param context      context to apply this builder to
             * @param contextValue context value to apply this builder to
             * @param pattern      pattern of the context
             * @param slots        slots to apply this builder to
             */
            public Builder(View view, String context, int contextValue, @Nullable String[] pattern, int... slots) {
                super(view, context, contextValue, pattern, slots);
            }

            /**
             * Build slot
             */
            @Override
            public void build() {
                this.view.applySlots(this);
            }
        }

        /**
         * Valued slot builder
         *
         * @param <T> type of the value
         */
        public static class ValuedBuilder<T> extends Builder {

            /**
             * Value associated with this slot.
             */
            public final T value;
            /** index associated with this slot */
            public final int index;

            /**
             * Create new valued slot builder.
             *
             * @param view view to apply this builder to
             * @param value value this builder is associated with
             * @param context context this builder will be applied to
             * @param contextValue context value this builder will be applied to
             * @param index index of the value this builder is associated with
             * @param pattern pattern of the context
             * @param slots slots this builder will be applied to
             */
            public ValuedBuilder(View view, T value, String context, int contextValue, int index, @Nullable String[] pattern, int... slots) {
                super(view, context, contextValue, pattern, slots);
                this.value = value;
                this.index = index;
            }
        }

        /**
         * Dynamic slot builder. Has additional data for slots specific for dynamic slots.
         */
        public static class DynamicBuilder extends AbstractBuilder<DynamicBuilder> {

            @Override
            protected DynamicBuilder self() {
                return this;
            }

            private boolean clearOnWrite = true;

            /**
             * New dynamic SubSlot builder
             *
             * @param view         view to apply this builder to
             * @param context      context to apply this builder to
             * @param contextValue context value to apply this builder to
             * @param slots        slots to apply this builder to
             */
            public DynamicBuilder(View view, String context, int contextValue, int... slots) {
                super(view, context, contextValue, null, slots);
            }

            /**
             * Not supported, slots of dynamic slots are set with {@link View.ContentBuilder#dynamic(DynamicBuildContext, int...)}
             *
             * @param slots slots
             * @return never returns
             */
            @Override
            public DynamicBuilder slot(int... slots) {
                throw new UnsupportedOperationException("dynamic slots can't have more slots");
            }

            /**
             * If this item should be cleared on next write.<br>
             * Default is true
             * @param clearOnWrite true if slot should be wiped on next clear.
             * @return this builder
             */
            public DynamicBuilder clearOnWrite(boolean clearOnWrite) {
                this.clearOnWrite = clearOnWrite;
                return this;
            }

            /**
             * Apply the slot to the view if condition is met. If not, run the other builder.
             *
             * @param condition condition.
             * @param orElse builder to use if condition is not met.
             */
            public void buildIfOrElse(boolean condition, DynamicBuildContext orElse) {
                if (!condition) orElse.run(new DynamicBuilder(this.view, this.context, this.contextValue, slots()));
                else this.view.applySlots(this);
            }

            @Override
            public void build() {
                this.view.applySlots(this);
            }

        }

        /**
         * List builder. Will continue on the next context value when the slots run out.
         *
         * @param <T> type of values in the list
         */
        public static class ListBuilder<T> {

            private final View view;
            private final String context;
            private final int contextValue;
            private final String[] pattern;
            private final Collection<T> items;
            private final Set<Integer> slots = new LinkedHashSet<>();
            private Comparator<T> comparator = null;
            private ListBuildContext<T> each = null;
            private BuildContext empty = null;

            /**
             * Create new list builder
             *
             * @param view view to apply this list to
             * @param context context to apply this list to
             * @param contextValue context value of the first page
             * @param pattern pattern of the context
             * @param items values in this list
             */
            public ListBuilder(View view, String context, int contextValue, @Nullable String[] pattern, @NotNull Collection<T> items) {
                this.view = view;
                this.context = context;
                this.contextValue = contextValue;
                this.pattern = pattern;
                this.items = items;
            }

            /**
             * Add slots to this list. They will be filled in the order they are added.
             *
             * @param slots slots
             * @return this builder
             */
            public ListBuilder<T> slot(int... slots) {
                for (int slot : slots) this.slots.add(slot);
                return this;
            }

            /**
             * Add slots of these characters in the context pattern
             *
             * @param key character in the pattern
             * @param more more characters in the pattern
             * @return this builder
             */
            public ListBuilder<T> slot(char key, char... more) {
                return slot(Slot.contextSlots(this.view, this.pattern, key, more));
            }

            /**
             * Add slots of this character in a pattern
             *
             * @param key character in the pattern
             * @param row first row of the pattern
             * @param rows other rows of the pattern
             * @return this builder
             */
            public ListBuilder<T> slot(char key, String row, String... rows) {
                return slot(Slot.patternSlots(this.view.getInventory().getSize(), key, row, rows));
            }

            /**
             * Sort values before placing them
             *
             * @param comparator comparator, or null to keep the order of the list
             * @return this builder
             */
            public ListBuilder<T> sort(@Nullable Comparator<T> comparator) {
                this.comparator = comparator;
                return this;
            }

            /**
             * Slot builder for every value
             *
             * @param each slot builder
             * @return this builder
             */
            public ListBuilder<T> each(@NotNull ListBuildContext<T> each) {
                this.each = each;
                return this;
            }

            /**
             * Slot builder for when the list is empty. Its slots have to be set, a slot of the list works too.
             * Can't be modified by players.
             *
             * @param empty slot builder
             * @return this builder
             */
            public ListBuilder<T> empty(@Nullable BuildContext empty) {
                this.empty = empty;
                return this;
            }

            /**
             * Place the list to the view.
             * Unused slots on the last page can't be modified.
             * <br><br>
             * Nothing will be placed if slots or {@link ListBuilder#each(ListBuildContext)} are missing.
             */
            public void build() {
                if (slots.isEmpty() || each == null) return;
                var listSlots = slots.stream().mapToInt(i -> i).toArray();

                // sort items
                var sorted = comparator == null ? items : items.stream().sorted(comparator).toList();

                if (sorted.isEmpty() && empty != null) empty.run(new Builder(this.view, this.context, this.contextValue, this.pattern).preventModification());

                int index = 0;
                int slotVal = 0;
                int contextVal = this.contextValue;
                for (T item : sorted) {
                    if (slotVal >= listSlots.length) {
                        slotVal = 0;
                        contextVal++;
                    }
                    int slot = listSlots[slotVal];
                    slotVal++;

                    each.run(new ValuedBuilder<>(this.view, item, this.context, contextVal, index, this.pattern, slot));
                    index++;
                }

                // lock unused slots on the last page
                for (; slotVal < listSlots.length; slotVal++) {
                    if (this.view.isSet(listSlots[slotVal], this.context, contextVal)) continue;
                    new Builder(this.view, this.context, contextVal, this.pattern, listSlots[slotVal]).preventModification().build();
                }
            }
        }
    }
}
