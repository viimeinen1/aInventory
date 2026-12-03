package io.github.viimeinen1.ainventory.View;

import io.github.viimeinen1.ainventory.Animation.Animation;
import io.github.viimeinen1.ainventory.Interfaces.*;
import io.github.viimeinen1.ainventory.Inventory.AbstractInventory;
import io.github.viimeinen1.ainventory.Inventory.SharedInventory;
import io.github.viimeinen1.ainventory.Listeners.InventoryListener;
import io.github.viimeinen1.ainventory.Slot.Slot;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.TooltipDisplay;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

/**
 * Custom view of an inventory
 */
public class View implements InventoryHolder {

    /**
     * Stores all player views to handle deletion.
     */
    @ApiStatus.Internal
    public static class Storage {
        private static final ConcurrentHashMap<UUID, Set<View>> playerViews = new ConcurrentHashMap<>();

        /**
         * Stores all player views to handle deletion.
         */
        public Storage() {}

        /**
         * Add view to global list of views.
         * @param view view
         */
        @ApiStatus.Internal
        public static void addView(View view) {
            if (view.player == null) return;
            if (!playerViews.containsKey(view.player.getUniqueId())) playerViews.put(view.player.getUniqueId(), ConcurrentHashMap.newKeySet());
            playerViews.get(view.player.getUniqueId()).add(view);
        }

        /**
         * Delete all player views.
         * @param uuid uuid of player
         */
        @ApiStatus.Internal
        public static void deletePlayer(UUID uuid) {
            if (!playerViews.containsKey(uuid)) return;
            playerViews.get(uuid).forEach(View::delete);
            playerViews.remove(uuid);
        }

        /**
         * Delete view.
         * @param view view
         */
        @ApiStatus.Internal
        public static void deleteView(View view) {
            if (view.player == null) return;
            if (!playerViews.containsKey(view.player.getUniqueId())) return;
            playerViews.get(view.player.getUniqueId()).remove(view);
            view.delete();
        }
    }

    /**
     * Group of slots with a context.
     */
    public static class SlotGroup {

        /**
         * Context of this group
         */
        public final String context;

        /**
         * Value of the context
         */
        public int value;

        /**
         * Context values that have something set to them.
         */
        public final List<Integer> possibleValues = new ArrayList<>();

        /**
         * Slots in this group, and their position in the view.
         */
        public final HashMap<Integer, Slot> slots = new HashMap<>();

        /**
         * List of dynamic contexts (builders) in this context.
         */
        public final Map<Integer, Map<Integer, DynamicBuildContext>> dynamicContextMap = new HashMap<>();

        /**
         * Create new SlotGroup. Default context value is 0.
         *
         * @param context context of this group
         */
        public SlotGroup(String context) {
            this.context = context;
        }

        /**
         * If this slot exists in this group.
         *
         * @param slot slot to compare to
         * @return if this slot is in this group
         */
        public boolean hasSlot(int slot) {
            return this.slots.containsKey(slot);
        }

        /**
         * Get the SubSlot that is associated with this context, and context value.
         *
         * @param slot slot
         * @return SubSlot
         */
        public @Nullable Slot.SubSlot getCurrent(int slot) {
            var s = this.slots.get(slot);
            if (s == null) return null;
            return s.slotMap.get(this.value);
        }
    }

    /**
     * Data of a view, declared in the inventory builder.
     * Data given when opening stays until it's given again.
     */
    public static class Data {

        /**
         * Declared data
         *
         * @param dataClass class of the data
         * @param creator creator of the data, or null
         * @param <T> type of the data
         */
        @ApiStatus.Internal
        public record Type<T>(@NotNull Class<T> dataClass, @Nullable DataCreator<T> creator) {}

        private final Map<String, Type<?>> types;
        private final HumanEntity player;
        private final Map<String, Object> given = new HashMap<>();
        private final Map<String, Object> created = new HashMap<>();

        /**
         * Create data for a view
         *
         * @param types declared data
         * @param player player of the view, or null
         */
        @ApiStatus.Internal
        public Data(@NotNull Map<String, Type<?>> types, @Nullable HumanEntity player) {
            this.types = types;
            this.player = player;
        }

        /**
         * Give data to the view
         *
         * @param key key of the data
         * @param value data
         * @return this
         */
        public Data put(@NotNull String key, @NotNull Object value) {
            var type = types.get(key);
            if (type == null) throw new IllegalArgumentException("no data with key " + key);
            if (!type.dataClass().isInstance(value)) throw new IllegalArgumentException("data " + key + " has to be " + type.dataClass().getSimpleName());
            given.put(key, value);
            return this;
        }

        /**
         * Get data. If it wasn't given, it will be created with the creator.
         * Created data will be created again on every reload.
         *
         * @param key key of the data
         * @return data
         * @param <T> type of the data
         * @throws MissingDataException if there is no data
         */
        @SuppressWarnings("unchecked")
        public <T> @NotNull T get(@NotNull String key) {
            var type = types.get(key);
            if (type == null) throw new IllegalArgumentException("no data with key " + key);
            if (given.containsKey(key)) return (T) given.get(key);
            var creator = type.creator();
            if (!created.containsKey(key) && creator != null) created.put(key, creator.run(player));
            var value = created.get(key);
            if (value == null) throw new MissingDataException(key);
            return (T) value;
        }
    }

    /**
     * Thrown when data is read, but it wasn't given or created
     */
    public static class MissingDataException extends RuntimeException {
        private MissingDataException(String key) {
            super("no data for " + key);
        }
    }

    private final Set<UUID> viewers = new HashSet<>();

    private final org.bukkit.inventory.Inventory inventory;
    private final HashMap<String, SlotGroup> slotGroups;
    private final SlotGroup globalGroup = new SlotGroup(ContentBuilder.CONTEXT.GLOBAL);

    private final InventoryContent content;
    private final ItemClick onClick;
    private final InventoryRequirement requirement;
    private final InventoryOpen open;
    private final InventoryClose close;
    private final boolean whitelisted;
    private final Set<UUID> whitelist;
    private final HumanEntity player;
    private final Data data;

    private final HashMap<String, Animation> animations = new HashMap<>();
    private Animation currentAnimation = null;

    private boolean reloadOnNextOpen = false;
    private boolean deleting = false;

    private final HashMap<UUID, ItemStack> pendingCursors = new HashMap<>();
    private final Set<subSlotCoordinate> pendingRemovalSlots = new HashSet<>();
    private record subSlotCoordinate(String context, int value, int slot) {}

    private final AbstractInventory InventoryRef;

    /**
     * Create new view
     *
     * @param <T> extends AbstractInventory
     * @param InventoryRef inventory that created this view
     * @param size size of the view
     * @param content content of the view
     * @param onClick click action
     * @param title title of the inventory that is opened
     * @param requirement requirement for opening this view
     * @param open open action
     * @param close close action
     * @param whitelisted if this view is whitelisted
     * @param whitelist whitelisted players
     * @param data data declared for this view
     * @param player player associated with this view (the view will be built using this player)
     */
    public <T extends AbstractInventory> View(
        @Nullable T InventoryRef,
        @NotNull AbstractInventory.SIZE size,
        @NotNull InventoryContent content,
        @Nullable ItemClick onClick,
        @NotNull Component title,
        @Nullable InventoryRequirement requirement,
        @Nullable InventoryOpen open,
        @Nullable InventoryClose close,
        boolean whitelisted,
        Set<UUID> whitelist,
        @NotNull Map<String, Data.Type<?>> data,
        @Nullable HumanEntity player
    ) {
        this.InventoryRef = InventoryRef;
        this.content = content;
        this.onClick = onClick;
        this.requirement = requirement;
        this.open = open;
        this.close = close;
        this.whitelisted = whitelisted;
        this.whitelist = whitelist;
        this.slotGroups = new HashMap<>();
        this.player = player;
        this.data = new Data(data, player);

        this.inventory = Bukkit.createInventory(this, size.size(), title);

        // try initializing listener
        InventoryListener.registerListener();

        // add to global list of views for later deletion.
        // views may be kept until player logs off.
        View.Storage.addView(this);

        reload();
    }

    /**
     * Delete this view. Closes all viewers' GUIs, and removes view from the inventory linked to this.
     */
    public void delete() {
        forget();

        this.inventory.close();
        this.viewers.clear();
    }

    /**
     * Remove this view from its inventory and from the views of its player.
     */
    private void forget() {
        if (this.InventoryRef != null) {
            if (this.InventoryRef instanceof io.github.viimeinen1.ainventory.Inventory.Inventory inv) {
                inv.views.remove(player.getUniqueId(), this);
            } else if (this.InventoryRef instanceof SharedInventory inv) {
                if (inv.view == this) inv.view = null;
            }
        }
        if (player != null) {
            var views = Storage.playerViews.get(player.getUniqueId());
            if (views != null) views.remove(this);
        }
    }

    /**
     * Get the inventory associated with this view.
     *
     * @return inventory
     */
    @Override
    public @NotNull org.bukkit.inventory.Inventory getInventory() {
        return inventory;
    }

    /**
     * Add animation to this view
     * @param id id of animation
     * @param animation animation
     */
    public void addAnimation(String id, Animation animation) {
        animations.put(id, animation);
    }

    /**
     * Run an animation that has been added to this view
     * @param id id of animation
     */
    public void runAnimation(String id) {
        var animation = animations.get(id);
        if (animation == null) return;
        animation.run(this.inventory, this::write);

        currentAnimation = animation;
    }

    /**
     * Get group with this identifier.
     * If no group exists, new group with this identifier is created.
     *
     * @param id identifier of the group
     * @return SlotGroup
     */
    private SlotGroup getGroup(String id) {
        if (ContentBuilder.CONTEXT.GLOBAL.equals(id)) return globalGroup;
        var group = this.slotGroups.get(id);
        if (group == null) {
            group = new SlotGroup(id);
            this.slotGroups.put(id, group);
        }
        return group;
    }

    /**
     * Get the SubSlot that is currently being displayed in this slot.
     *
     * @param slot slot
     * @return SubSlot, null if no SubSlot is displayed here
     */
    private @Nullable Slot.SubSlot getCurrent(int slot) {
        if (this.globalGroup.slots.containsKey(slot) && this.globalGroup.slots.get(slot).slotMap.containsKey(0)) {
            return globalGroup.slots.get(slot).slotMap.get(0);
        }
        for (SlotGroup group : this.slotGroups.values()) {
            var current = group.getCurrent(slot);
            if (current != null) return current;
        }
        return null;
    }

    /**
     * If something is already set to this slot, either in this context value or in any other context.
     *
     * @param slot slot
     * @param context context
     * @param contextValue context value
     * @return true if the slot is set
     */
    private boolean isSet(int slot, String context, int contextValue) {
        if (this.globalGroup.hasSlot(slot)) return true;
        for (var group : this.slotGroups.values()) {
            if (!group.hasSlot(slot)) continue;
            if (!group.context.equals(context)) continue;
            if (group.slots.get(slot).slotMap.containsKey(contextValue)) return true;
        }
        return false;
    }

    /**
     * Apply slots from SubSlot builder to this view.
     *
     * @param builder SubSlot builder
     */
    @ApiStatus.Internal
    public void applySlots(@NotNull Slot.SubSlot.Builder builder) {
        for (int slot : builder.slots) {
            if (slot < 0 || slot >= inventory.getSize()) continue;
            var group = this.getGroup(builder.context);
            if (!group.slots.containsKey(slot)) group.slots.put(slot, new Slot());

            var prev = group.slots.get(slot).slotMap.get(builder.contextValue);
            var n = new Slot.SubSlot(builder);
            if (prev != null) n.storage = prev.storage; // pass storage to new subSlot
            group.slots.get(slot).slotMap.put(builder.contextValue, n);

            if (!group.possibleValues.contains(builder.contextValue)) group.possibleValues.add(builder.contextValue);
        }
    }

    /**
     * Apply slots from dynamic SubSlot builder to this view.<br><br>
     * TODO: make dynamic slots display above normal slots (?) (then static slots wouldn't get deleted on clearOnWrite())
     * @param builder dynamic builder
     */
    @ApiStatus.Internal
    public void applySlots(@NotNull Slot.SubSlot.DynamicBuilder builder) {
        for (int slot : builder.slots) {
            if (slot < 0 || slot >= inventory.getSize()) continue;
            var group = this.getGroup(builder.context);
            if (!group.slots.containsKey(slot)) group.slots.put(slot, new Slot());

            var prev = group.slots.get(slot).slotMap.get(builder.contextValue);
            var n = new Slot.SubSlot(builder);
            if (prev != null) n.storage = prev.storage; // pass storage to new subSlot
            group.slots.get(slot).slotMap.put(builder.contextValue, n);

            if (!group.possibleValues.contains(builder.contextValue)) group.possibleValues.add(builder.contextValue);
        }
    }

    /**
     * Apply dynamic slots to this view
     * @param builder builder
     * @param context context
     * @param contextValue value
     * @param slots slots
     */
    private void applyDynamicSlots(@NotNull DynamicBuildContext builder, String context, int contextValue, int... slots) {
        for (int slot : slots) {
            if (slot < 0 || slot >= inventory.getSize()) continue;
            var group = this.getGroup(context);
            if (!group.dynamicContextMap.containsKey(slot)) group.dynamicContextMap.put(slot, new HashMap<>());
            group.dynamicContextMap.get(slot).put(contextValue, builder);

            if (!group.possibleValues.contains(contextValue)) group.possibleValues.add(contextValue);
        }
    }

    /**
     * Add slot coordinate to list for removal on next write.
     * @param context context
     * @param value value
     * @param slot slot
     */
    @ApiStatus.Internal
    public void removeOnNextWrite(String context, int value, int slot) {
        pendingRemovalSlots.add(new subSlotCoordinate(context, value, slot));
    }

    /**
     * Remove slots that should be cleared after write (mainly dynamic slots).<br><br>
     * removing the slot should be handled by next loop.
     */
    private void removePendingRemovalSlots() {
        for (var coord : pendingRemovalSlots) {
            removeSlot(coord.context, coord.value, coord.slot);
        }
    }

    /**
     * Remove slot from slot list.
     * @param context context
     * @param value value
     * @param slot slot
     */
    private void removeSlot(String context, int value, int slot) {
        if (!this.slotGroups.containsKey(context)) return;
        var group = this.slotGroups.get(context);
        if (!group.slots.containsKey(slot)) return;
        group.slots.get(slot).slotMap.remove(value);
    }

    /**
     * Write current state to inventory. Will not delete items in storage, only redraw the inventory state.<br>
     * Will call {@link View#update()} to update view to its viewers.
     */
    public void write() {
        write(this.inventory);
    }

    /**
     * Write current state to inventory. Will not delete items in storage, only redraw the inventory state.<br>
     * Will call {@link View#update()} to update view to its viewers.
     * @param inventory inventory to write to
     */
    public void write(Inventory inventory) {
        write(inventory, false, IntStream.range(0, inventory.getSize()).toArray());
        update();
    }

    /**
     * Write current state to this slot. Will not delete items in storage, only redraw the inventory state.<br>
     * Will call `update()` to update view to all it's viewers.
     * @param slots slots to write state to
     */
    public void write(int... slots) {
        write(this.inventory, true, slots);
    }

    /**
     * Write current state to this slot. Will not delete items in storage, only redraw the inventory state.
     * @param update if inventory should be updated to its viewers.
     * @param slots slots to write to
     */
    public void write(boolean update, int... slots) {
        write(this.inventory, update, slots);
    }

    /**
     * Write current state to this slot. Will not delete items in storage, only redraw the inventory state.<br>
     * Will call `update()` to update view to all it's viewers.
     * @param inventory inventory to write to
     * @param slots slots to write to
     */
    public void write(Inventory inventory, int... slots) {
        write(inventory, true, slots);
    }

    /**
     * Write current state to this slot. Will not delete items in storage, only redraw the inventory state.
     * @param inventory inventory to write to
     * @param update if inventory should be updated to its viewers
     * @param slots slots to write to
     */
    public void write(Inventory inventory, boolean update, int... slots) {
        removePendingRemovalSlots();
        for (int slotNum : slots) {
            runDynamicBuilder(this.globalGroup, slotNum);
            if (writeToSlot(inventory, this.globalGroup, slotNum)) continue; // display only global if it exists
            boolean written = false;
            for (var group : this.slotGroups.values()) {
                runDynamicBuilder(group, slotNum);
                written = writeToSlot(inventory, group, slotNum);
                if (written) break; // display first possible value
            }
            if (!written && hasSlot(slotNum)) inventory.clear(slotNum);
        }
        if (update) update();
    }

    /**
     * Write to single slot in a slotGroup.
     * @param inv inventory to write to
     * @param group group
     * @param slotNum slot
     * @return if something was written.
     */
    private boolean writeToSlot(Inventory inv, SlotGroup group, int slotNum) {
        if (group == null) return false;
        var slot = group.slots.get(slotNum);
        if (slot == null || !slot.slotMap.containsKey(group.value)) return false;
        return slot.write(inv, group.value, slotNum);
    }

    /**
     * If any context of this view has this slot.
     * @param slot slot
     * @return true if the slot is used
     */
    private boolean hasSlot(int slot) {
        if (this.globalGroup.hasSlot(slot)) return true;
        for (var group : this.slotGroups.values()) {
            if (group.hasSlot(slot)) return true;
        }
        return false;
    }

    /**
     * Run dynamic builder.<br>
     * Only 1 slot at a time, since we don't track duplicate slot builders.
     * @param group context
     * @param slot slot
     */
    private void runDynamicBuilder(SlotGroup group, int slot) {
        if (group == null) return;
        var valueMap = group.dynamicContextMap.get(slot);
        if (valueMap == null) return;
        if (!valueMap.containsKey(group.value)) return;
        runAction(null, () -> valueMap.get(group.value).run(new Slot.SubSlot.DynamicBuilder(
            this,
            group.context,
            group.value,
            slot
        )));
    }

    /**
     * Update view to its viewers on next tick.<br>
     * <br>
     * Done on next tick to avoid sudden jumps in gui. Generally updating on next tick is enough. If you want to update on the same tick, use {@link View#updateNow()}
     */
    public void update() {
        // update on next tick to avoid sudden changes in inventory
        runOnNextTick(this::updateNow);
    }

    /**
     * Update view to its viewers now.<br>
     * <br>
     * Can cause sudden jumps in gui. Prefer {@link View#update()}.
     */
    public void updateNow() {
        this.inventory.getViewers().forEach(viewer -> {
            if (viewer instanceof Player pl) {
                pl.updateInventory();
            }
        });
    }

    /**
     * Open this view for player.
     * Will also trigger {@link View#write()}.
     * <br><br>
     * If the content reads data that doesn't exist, the view will not open and will get deleted.
     *
     * @param player player
     */
    public void open(@NotNull HumanEntity player) {
        try {
            if (reloadOnNextOpen) applyReload();
            else write();
        } catch (MissingDataException e) {
            deleteOnNextTick();
            return;
        }
        if (deleting) return;
        player.openInventory(this.inventory);
    }

    /**
     * Give data to this view and open it for player. Resets the view like {@link View#reset()}.
     * <br><br>
     * If the view is open, items in returnOnClose slots are given back to their viewers first.
     * On shared inventories the view is rebuilt for every viewer. If player has it open already, it's rebuilt without opening it again.
     * Nothing will happen if player can't open this view.
     *
     * @param player player
     * @param data data editor
     */
    public void open(@NotNull HumanEntity player, @NotNull DataEditor data) {
        if (!mayOpen(player)) return;
        data.run(this.data);
        this.inventory.getViewers().forEach(this::returnItems);
        resetContextValues();
        this.reloadOnNextOpen = true;
        if (this.inventory.getViewers().contains(player)) reload();
        else open(player);
    }

    /**
     * Get data of this view
     *
     * @return data
     */
    public @NotNull Data data() {
        return this.data;
    }

    /**
     * Close inventory of player on next tick.
     * @param player player
     */
    public static void close(@NotNull HumanEntity player) {
        runOnNextTick(player::closeInventory);
    }

    /**
     * Reload inventory completely.
     * Will delete all contents in the inventory that is player placed,
     * and re-run all builder functions.
     * <br><br>
     * Useful for updating inventory if builder functions give different results depending on a state.
     * <br><br>
     * Context values are kept, see {@link View#reset()}. If a page doesn't exist after the reload, the closest lower page will be shown and the content will be built again for it.
     * <br><br>
     * If nobody is viewing the inventory, the reload will happen the next time someone opens the inventory.
     */
    public void reload() {
        if (this.inventory.getViewers().isEmpty()) {
            this.reloadOnNextOpen = true;
            return;
        }
        try {
            applyReload();
        } catch (MissingDataException e) {
            deleteOnNextTick();
        }
    }

    /**
     * Remove this view now, block its clicks and close it on next tick.
     */
    private void deleteOnNextTick() {
        if (deleting) return;
        this.deleting = true;
        forget();
        runOnNextTick(this::delete);
    }

    /**
     * Run an action, callback or dynamic builder. Missing data cancels the event and deletes this view.
     *
     * @param event event to cancel, or null
     * @param action action to run
     */
    private void runAction(@Nullable Cancellable event, Runnable action) {
        try {
            action.run();
        } catch (MissingDataException e) {
            if (event != null) event.setCancelled(true);
            deleteOnNextTick();
        }
    }

    /**
     * Check the requirement of a slot. Missing data deletes this view.
     *
     * @param slot slot
     * @param item item to check
     * @return true if the item is allowed
     */
    private boolean allows(Slot.SubSlot slot, @Nullable ItemStack item) {
        if (slot.requirement == null) return true;
        try {
            return slot.requirement.isAllowed(item);
        } catch (MissingDataException e) {
            deleteOnNextTick();
            return false;
        }
    }

    /**
     * Reload inventory completely, and set all context values back to <code>0</code>.
     * Will delete all contents in the inventory that is player placed.
     */
    public void reset() {
        resetContextValues();
        reload();
    }

    /**
     * Set all context values to 0
     */
    private void resetContextValues() {
        this.slotGroups.values().forEach(group -> group.value = 0);
    }

    /**
     * Reload functionality
     */
    private void applyReload() {
        // current pages
        var values = new HashMap<String, Integer>();
        var hadContent = new HashSet<String>();
        this.slotGroups.forEach((context, group) -> {
            values.put(context, group.value);
            if (group.possibleValues.contains(group.value)) hadContent.add(context);
        });

        this.data.created.clear();
        build(values);

        // old page is gone, use the closest lower one
        boolean moved = false;
        for (var entry : values.entrySet()) {
            var group = this.slotGroups.get(entry.getKey());
            if (!hadContent.contains(entry.getKey()) || group == null || group.possibleValues.contains(entry.getValue())) continue;
            int value = entry.getValue();
            entry.setValue(group.possibleValues.stream().filter(v -> v <= value).max(Integer::compare).orElse(0));
            moved = true;
        }
        if (moved) build(values);
        this.reloadOnNextOpen = false;

        write();
    }

    /**
     * Clear this view and run the content builder with these context values.
     *
     * @param values context values
     */
    private void build(Map<String, Integer> values) {
        this.getInventory().clear();
        this.slotGroups.clear();
        this.globalGroup.slots.clear();
        this.globalGroup.dynamicContextMap.clear();
        values.forEach((context, value) -> getGroup(context).value = value);

        content.run(new View.ContentBuilder(
            this,
            ContentBuilder.CONTEXT.DEFAULT,
            0,
            this.player
        ));
        this.slotGroups.values().removeIf(group -> group.slots.isEmpty() && group.dynamicContextMap.isEmpty());
    }

    /**
     * Set item to storage like player would have placed it.
     * Will display on top of specified item in the slot, and can be returned with returnOnClose().
     * The item will only be returned to the player with same uuid.<br>
     * <br>
     * Will fail if there is no subSlot in this slot.
     *
     * @param slot slot to place item to
     * @param item item to place
     * @param uuid uuid of player who the item will be returned to
     */
    public void setStorage(int slot, @NotNull ItemStack item, @NotNull UUID uuid) {
        var subSlot = getCurrent(slot);
        if (subSlot == null) return;
        this.inventory.setItem(slot, item);
        subSlot.storage = uuid;
    }

    /**
     * Remove itemStack in storage from slot. Slot will get cleared instantly, and be written over.
     * @param slot slot
     * @return Cleared ItemStack
     */
    public @Nullable ItemStack removeStorage(int slot) {
        var subSlot = getCurrent(slot);
        if (subSlot != null) subSlot.storage = null;
        var item = this.inventory.getItem(slot);
        // write over the slot
        // do it only after next tick, since the item needs to be taken out first
        runOnNextTick(() -> this.write(false, slot));
        return item;
    }

    /**
     * If this click will take the whole stack out of the clicked slot.
     *
     * @param event click event
     * @return true if nothing is left in the slot after the click
     */
    private boolean takesAll(@NotNull InventoryClickEvent event) {
        var item = event.getCurrentItem();
        if (item == null || item.isEmpty()) return true;
        return switch (event.getAction()) {
            case PICKUP_ALL, DROP_ALL_SLOT, PICKUP_ALL_INTO_BUNDLE -> true;
            case PICKUP_HALF, DROP_ONE_SLOT -> item.getAmount() == 1;
            case MOVE_TO_OTHER_INVENTORY -> roomFor(item, event.getWhoClicked()) >= item.getAmount();
            // only happens with oversized stacks, some always stays
            default -> false;
        };
    }

    /**
     * How many of this item fit into the player's inventory.
     *
     * @param item item
     * @param player player
     * @return amount that fits
     */
    private int roomFor(ItemStack item, HumanEntity player) {
        int room = 0;
        for (var content : player.getInventory().getStorageContents()) {
            if (content == null || content.isEmpty()) room += item.getMaxStackSize();
            else if (content.isSimilar(item)) room += Math.max(0, content.getMaxStackSize() - content.getAmount());
        }
        return room;
    }

    /**
     * Change storage recipient and/or item. If null is given to item or uuid, the previous value will be used.
     *
     * @param slot slot to change
     * @param item ItemStack or null
     * @param uuid UUID or null
     */
    public void changeStorage(int slot, @Nullable ItemStack item, @Nullable UUID uuid) {
        var subSlot = getCurrent(slot);
        if (subSlot == null) return;

        if (item != null) this.inventory.setItem(slot, item);
        if (uuid != null) subSlot.storage = uuid;
    }

    /**
     * Get context value. Default context is {@link ContentBuilder.CONTEXT#DEFAULT}.
     *
     * @param context context
     * @return value of the context
     */
    public int context(String context) {
        var group = this.slotGroups.get(context);
        if (group == null) return 0;
        return group.value;
    }

    /**
     * Set context value. Will also call {@link View#write()} to update the new state to the inventory.
     *
     * @param context context
     * @param contextValue new context value
     */
    public void context(String context, int contextValue) {
        var group = this.slotGroups.get(context);
        if (group == null) return;
        group.value = contextValue;
        write();
    }

    /**
     * Add 1 to context value if able to. Will also call {@link View#write()} to update the new state to the inventory.
     * @param context context
     */
    public void nextIfExists(String context) {
        if (!hasNext(context)) return;
        var group = this.slotGroups.get(context);
        if (group == null) return;
        group.value++;
        write();
    }

    /**
     * Add 1 to context value. Will also call {@link View#write()} to update the new state to the inventory.
     * @param context context
     */
    public void next(String context) {
        var group = this.slotGroups.get(context);
        if (group == null) return;
        group.value++;
        write();
    }

    /**
     * Remove 1 from context value if able to. Will also call {@link View#write()} to update the new state to the inventory.
     * @param context context
     */
    public void prevIfExists(String context) {
        if (!hasPrev(context)) return;
        var group = this.slotGroups.get(context);
        if (group == null) return;
        group.value--;
        write();
    }

    /**
     * Remove 1 from context value. Will also call {@link View#write()} to update the new state to the inventory.
     * @param context context
     */
    public void prev(String context) {
        var group = this.slotGroups.get(context);
        if (group == null) return;
        group.value--;
        write();
    }

    /**
     * Check if there is something to display if we call {@link View#next(String)}.
     * @param context context
     * @return true if {@link View#next(String)} will display something.
     */
    public boolean hasNext(String context) {
        var group = this.slotGroups.get(context);
        if (group == null) return false;
        return group.possibleValues.contains(group.value + 1);
    }

    /**
     * Check if there is something to display if we call {@link View#prev(String)}.
     * @param context context
     * @return true if {@link View#prev(String)} will display something.
     */
    public boolean hasPrev(String context) {
        var group = this.slotGroups.get(context);
        if (group == null) return false;
        return group.possibleValues.contains(group.value - 1);
    }

    /**
     * Check if there is something to display at this context value.
     * @param context context
     * @param value value
     * @return true if {@link View#context(String, int)} with value `value` will display something.
     */
    public boolean hasContextValue(String context, int value) {
        var group = this.slotGroups.get(context);
        if (group == null) return false;
        return group.possibleValues.contains(value);
    }

    /**
     * Run task on next tick.
     *
     * @param task task
     */
    public static void runOnNextTick(@NotNull Runnable task) {
        var plugin = JavaPlugin.getProvidingPlugin(View.class);
        Bukkit.getScheduler().runTask(plugin, task);
    }

    /**
     * Handling opening this view. This should never be manually run.
     *
     * @param event InventoryOpenEvent
     */
    @ApiStatus.Internal
    public void onOpen(InventoryOpenEvent event) {
        // stop if event was canceled by some other plugin
        if (event.isCancelled()) return;

        if (!mayOpen(event.getPlayer())) event.setCancelled(true);
        else if (this.viewers.contains(event.getPlayer().getUniqueId())) event.setCancelled(true); // prevent reopening inventory if it wasn't closed
        else {
            if (open == null) return;
            runAction(event, () -> open.run(event));
        }
    }

    /**
     * If player passes the whitelist and the requirement of this view.
     *
     * @param player player
     * @return true if player can open this view
     */
    private boolean mayOpen(HumanEntity player) {
        if (whitelisted && !whitelist.contains(player.getUniqueId())) return false;
        return player instanceof Player pl && (requirement == null || requirement.run(pl));
    }

    /**
     * Handling an open of this view that went through. This should never be manually run.
     *
     * @param event InventoryOpenEvent
     */
    @ApiStatus.Internal
    public void onOpened(InventoryOpenEvent event) {
        this.viewers.add(event.getPlayer().getUniqueId());
    }

    /**
     * Handling closing this view. This should never be manually run.
     *
     * @param event InventoryOpenEvent
     */
    @ApiStatus.Internal
    public void onClose(InventoryCloseEvent event) {
        // pending drag cursor
        var pendingCursor = pendingCursors.remove(event.getPlayer().getUniqueId());
        if (pendingCursor != null) event.getPlayer().setItemOnCursor(pendingCursor);

        // return slots with storage and return flag
        returnItems(event.getPlayer());

        if (this.close != null) runAction(null, () -> this.close.run(event));
        this.viewers.remove(event.getPlayer().getUniqueId());
    }

    /**
     * Give back items in slots with returnOnClose that player has placed.
     *
     * @param player player
     */
    private void returnItems(HumanEntity player) {
        for (int i = 0; i < this.inventory.getSize(); i++) {
            var slot = getCurrent(i);
            if (slot == null) continue;
            if (!slot.returnOnClose) continue;
            if (!player.getUniqueId().equals(slot.storage)) continue;

            var item = removeStorage(i);
            if (item == null) continue;
            this.inventory.clear(i);
            player.getInventory().addItem(item)
                .values().forEach(leftover -> player.dropItem(leftover));
        }
    }

    /*
        checks:
        (0. whitelist -> no actions)
        1. requirement -> no actions
        2. prevent place -> no actions
        3. prevent take -> no actions
        4. prevent modification -> all actions
        5. all checks passed -> all actions
     */

    /**
     * Handling a click in this view. This should never be manually run.
     * @param event InventoryClickEvent
     */
    @ApiStatus.Internal
    public void onClick(InventoryClickEvent event) {
        // deleted on next tick
        if (deleting) {
            event.setCancelled(true);
            return;
        }

        // stop if event was canceled by some other plugin
        if (event.isCancelled()) return;

        // drag not finished
        if (pendingCursors.containsKey(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
            return;
        }

        // animation
        if (currentAnimation != null && !currentAnimation.allowClickPassthrough) {
            event.setCancelled(true);
            return;
        }

        // whitelist
        if (whitelisted && !whitelist.contains(event.getWhoClicked().getUniqueId())) {
            event.setCancelled(true);
            runOnNextTick(() -> event.getWhoClicked().closeInventory());
            return;
        }

        // default action
        if (this.onClick != null) runAction(event, () -> this.onClick.run(event));
        if (deleting) {
            event.setCancelled(true);
            return;
        }

        var action = event.getAction();

        // unknown action
        if (action == InventoryAction.UNKNOWN) {
            event.setCancelled(true);
            return;
        }

        var slot = getCurrent(event.getSlot());

        // if click happened on the bottom inventory, not on the top one
        if (!Objects.equals(event.getClickedInventory(), event.getView().getTopInventory())) {
            onOtherInventoryClick(event);
            return;
        }

        // if there is no slot specified in the inventory
        if (slot == null) return;

        // handling actions
        switch (action) {

            // click on empty slot
            case NOTHING -> {
                if (slot.action != null) runAction(event, () -> slot.click(event));
            }

            // placing to empty slot
            case PLACE_ALL, PLACE_ONE, PLACE_SOME -> onPlace(event, slot, allows(slot, event.getCursor()));

            // any item in the bundle can come out
            case PLACE_FROM_BUNDLE -> {
                var contents = event.getCursor().getData(DataComponentTypes.BUNDLE_CONTENTS);
                onPlace(event, slot, contents == null ? allows(slot, event.getCursor()) : contents.contents().stream().allMatch(item -> allows(slot, item)));
            }

            // picking up
            // adding to bundle should work the same
            case PICKUP_ALL, PICKUP_ONE, PICKUP_SOME, PICKUP_HALF, PICKUP_ALL_INTO_BUNDLE, PICKUP_SOME_INTO_BUNDLE -> {
                // no taking
                if (slot.preventTake) event.setCancelled(true);

                // no prevents
                else {
                    if (slot.preventModification) event.setCancelled(true);
                    // if there's no player placed items in the slot, and the item is only placeholder; block
                    if (slot.storage == null && slot.placeholder) event.setCancelled(true);
                    if (slot.action != null) runAction(event, () -> slot.click(event));

                    // if we took everything, storage has to be false
                    if (!event.isCancelled() && takesAll(event)) removeStorage(event.getSlot());
                }
            }

            // swapping (both place and pick up)
            case SWAP_WITH_CURSOR -> {
                if (!allows(slot, event.getCursor())) event.setCancelled(true);
                else if (slot.preventPlace) event.setCancelled(true);
                else if (slot.preventTake && slot.storage != null) event.setCancelled(true);
                else {
                    if (slot.preventModification) event.setCancelled(true);
                    if (slot.action != null) runAction(event, () -> slot.click(event));

                    if (!event.isCancelled()) {
                        // phantom take; remove from cursor on next tick (if the event goes through)
                        // do same if slot is placeholder and there's no player placed items in the slot
                        if (slot.preventTake || (slot.storage == null && slot.placeholder)) {
                            runOnNextTick(() -> event.getWhoClicked().setItemOnCursor(ItemStack.empty()));
                        }

                        slot.storage = event.getWhoClicked().getUniqueId();
                    }
                }

            }

            // hotbar swap
            case HOTBAR_SWAP -> {
                if (slot.requirement != null) {
                    var replacement = event.getHotbarButton() == -1
                        ? event.getWhoClicked().getInventory().getItemInOffHand()
                        : event.getWhoClicked().getInventory().getItem(event.getHotbarButton());
                    if (replacement != null && !replacement.isEmpty() && !allows(slot, replacement)) {
                        event.setCancelled(true);
                        return;
                    }
                }

                if (slot.preventPlace) event.setCancelled(true);
                else if (slot.preventTake && slot.storage != null) event.setCancelled(true);
                else {
                    if (slot.preventModification) event.setCancelled(true);
                    if (slot.action != null) runAction(event, () -> slot.click(event));
                    if (!event.isCancelled()) {
                        // phantom remove; remove from slot on next tick (if the event goes through)
                        // do same if slot is placeholder and there's no player placed items in the slot
                        if (slot.preventTake || (slot.storage == null && slot.placeholder)) {
                            runOnNextTick(() -> {
                                if (event.getHotbarButton() == -1) event.getWhoClicked().getInventory().setItemInOffHand(ItemStack.empty());
                                else event.getWhoClicked().getInventory().setItem(event.getHotbarButton(), ItemStack.empty());
                            });
                        }
                        slot.storage = event.getWhoClicked().getUniqueId();
                    }
                }
            }

            // collect to cursor
            case COLLECT_TO_CURSOR -> onCollectToCursor(event, true);

            // drop
            case DROP_ALL_SLOT, DROP_ONE_SLOT -> {
                // no taking
                if (slot.preventTake) event.setCancelled(true);

                // no prevents
                else {
                    if (slot.preventModification) event.setCancelled(true);
                    if (slot.action != null) runAction(event, () -> slot.click(event));

                    // if we took everything, storage has to be false
                    if (!event.isCancelled() && takesAll(event)) removeStorage(event.getSlot());
                }
            }

            // clone
            case CLONE_STACK -> {
                if (slot.preventTake) event.setCancelled(true);
                else {
                    if (slot.preventModification) event.setCancelled(true);
                    if (slot.action != null) runAction(event, () -> slot.click(event));
                }
            }

            // move
            case MOVE_TO_OTHER_INVENTORY -> {
                // no taking
                if (slot.preventTake) event.setCancelled(true);

                // no prevents
                else {
                    if (slot.preventModification) event.setCancelled(true);
                    if (slot.action != null) runAction(event, () -> slot.click(event));

                    // if we took everything, storage has to be false
                    if (!event.isCancelled() && takesAll(event)) removeStorage(event.getSlot());
                }
            }

            case PLACE_SOME_INTO_BUNDLE, PLACE_ALL_INTO_BUNDLE, PICKUP_FROM_BUNDLE -> event.setCancelled(true); // bundle inside GUI not supported currently

            // drop cursor
            case DROP_ALL_CURSOR, DROP_ONE_CURSOR -> {
                // just drop them if you want
            }
        }
    }

    /**
     * Handle placing items to a slot.
     *
     * @param event click event
     * @param slot clicked slot
     * @param allowed if the placed item passes the requirement
     */
    private void onPlace(InventoryClickEvent event, Slot.SubSlot slot, boolean allowed) {
        // wrong kind of item
        if (!allowed) event.setCancelled(true);

        // no placing
        else if (slot.preventPlace) event.setCancelled(true);

        // no prevents
        else {
            if (slot.preventModification) event.setCancelled(true);
            if (slot.action != null) runAction(event, () -> slot.click(event));

            // if we placed an item, we set storage to true
            if (!event.isCancelled()) slot.storage = event.getWhoClicked().getUniqueId();
        }
    }

    private void onOtherInventoryClick(InventoryClickEvent event) {
        // check if we affect the other inventory in any way
        switch (event.getAction()) {
            case MOVE_TO_OTHER_INVENTORY -> onPluginInventoryItemTransfer(event);
            case COLLECT_TO_CURSOR -> onCollectToCursor(event, false);
            default -> {}
        }
    }

    /**
     * Recreates cursor collect
     * @param event click Event
     */
    private void onCollectToCursor(InventoryClickEvent event, boolean pluginInventory) {
        if (event.isCancelled()) return;
        if (event.getClickedInventory() == null) return;

        var collectItem = event.getCursor();
        if (collectItem.isEmpty()) return;
        if (collectItem.getAmount() == collectItem.getMaxStackSize()) return;

        var itemInSlot = event.getClickedInventory().getItem(event.getSlot());
        if (itemInSlot != null && !collectItem.isSimilar(itemInSlot)) return;
        if (itemInSlot != null && itemInSlot.getAmount() == itemInSlot.getMaxStackSize()) return;

        // onClick action
        if (pluginInventory) {
            if (this.onClick != null) runAction(event, () -> this.onClick.run(event));
            if (event.isCancelled()) return;
        }

        // future cursor
        var cursorItem = collectItem.clone();

        // current slot
        cursorItem.setAmount(collectSlotAndGetAmount(cursorItem, itemInSlot, event, pluginInventory));

        if (cursorItem.getAmount() < cursorItem.getMaxStackSize()) {
            var itemList = new HashMap<Integer, ItemStack>();
            var slotList = new HashMap<Integer, Slot.SubSlot>();

            // get all slots
            var pluginInventoryContent = this.inventory.getContents();
            for (int i = 0; i < pluginInventoryContent.length; i++) {
                if (pluginInventory && i == event.getSlot()) continue;
                if (pluginInventoryContent[i] == null) continue;
                if (!collectItem.isSimilar(pluginInventoryContent[i])) continue;

                // custom slot functionality
                var slot = getCurrent(i);
                if (slot != null) {
                    if (slot.preventTake || slot.preventModification) continue;
                    slotList.put(i, slot);
                }

                itemList.put(i, pluginInventoryContent[i]);
            }
            var playerInventoryContent = event.getView().getBottomInventory().getContents();
            for (int i = 0; i < playerInventoryContent.length; i++) {
                if (playerInventoryContent[i] == null) continue;
                if (!collectItem.isSimilar(playerInventoryContent[i])) continue;

                if (i >= 9) itemList.put(i + 100, playerInventoryContent[i]); // 100 for normal slots
                else itemList.put(i + 200, playerInventoryContent[i]); // 200 for hotbar
            }

            int[] sortedSlots = itemList.keySet().stream().mapToInt(i -> i).sorted().toArray();

            // non-max-stack items
            for (int i : sortedSlots) {
                if (deleting || cursorItem.getAmount() >= cursorItem.getMaxStackSize()) {break;}
                var item = itemList.get(i);
                if (item.getAmount() == item.getMaxStackSize()) continue;

                var slot = slotList.get(i);
                if (slot != null) {
                    if (slot.action != null) {
                        runAction(event, () -> slot.click(event));
                        if (event.isCancelled()) {
                            event.setCancelled(false);
                            continue;
                        }
                    }
                }

                int amount = item.getAmount() + cursorItem.getAmount();

                // partial take
                if (amount > cursorItem.getMaxStackSize()) {
                    cursorItem.setAmount(cursorItem.getMaxStackSize());
                    amount = amount - cursorItem.getMaxStackSize();

                // full take
                } else {
                    cursorItem.setAmount(cursorItem.getAmount() + item.getAmount());
                    amount = 0;
                }

                // hotbar
                if (i >= 200) {
                    if (amount == 0) event.getView().getBottomInventory().clear(i - 200);
                    else event.getView().getBottomInventory().setItem(i - 200, itemList.get(i).asQuantity(amount));
                }

                // player inventory
                else if (i >= 100) {
                    if (amount == 0) event.getView().getBottomInventory().clear(i - 100);
                    else event.getView().getBottomInventory().setItem(i - 100, itemList.get(i).asQuantity(amount));
                }

                // plugin inventory
                else {
                    if (amount == 0) removeStorage(i);
                    else this.inventory.setItem(i, itemList.get(i).asQuantity(amount));
                }
            }

            // repeat for max-stacks
            if (cursorItem.getAmount() < cursorItem.getMaxStackSize()) {
                for (int i : sortedSlots) {
                    if (deleting || cursorItem.getAmount() >= cursorItem.getMaxStackSize()) {break;}
                    var item = itemList.get(i);
                    if (item.getAmount() != item.getMaxStackSize()) continue;

                    var slot = slotList.get(i);
                    if (slot != null) {
                        if (slot.action != null) {
                            runAction(event, () -> slot.click(event));
                            if (event.isCancelled()) {
                                event.setCancelled(false);
                                continue;
                            }
                        }
                    }

                    int amount = item.getAmount() + cursorItem.getAmount();

                    // partial take
                    if (amount > cursorItem.getMaxStackSize()) {
                        cursorItem.setAmount(cursorItem.getMaxStackSize());
                        amount = amount - cursorItem.getMaxStackSize();

                        // full take
                    } else {
                        cursorItem.setAmount(cursorItem.getAmount() + item.getAmount());
                        amount = 0;
                    }

                    // hotbar
                    if (i >= 200) {
                        if (amount == 0) event.getView().getBottomInventory().clear(i - 200);
                        else event.getView().getBottomInventory().setItem(i - 200, itemList.get(i).asQuantity(amount));
                    }

                    // player inventory
                    else if (i >= 100) {
                        if (amount == 0) event.getView().getBottomInventory().clear(i - 100);
                        else event.getView().getBottomInventory().setItem(i - 100, itemList.get(i).asQuantity(amount));
                    }

                    // plugin inventory
                    else {
                        if (amount == 0) removeStorage(i);
                        else this.inventory.setItem(i, itemList.get(i).asQuantity(amount));
                    }
                }
            }
        }

        event.getWhoClicked().setItemOnCursor(cursorItem);
        event.setCancelled(true);
        update();
    }

    private int collectSlotAndGetAmount(ItemStack cursorItem, ItemStack itemInSlot, InventoryClickEvent event, boolean pluginInventory) {
        if (itemInSlot == null) return cursorItem.getAmount();
        if (event.getClickedInventory() == null) return cursorItem.getAmount();

        // check if action is canceled (for this slot)
        if (pluginInventory) {
            var slot = getCurrent(event.getSlot());
            if (slot != null) {
                if (slot.preventTake || slot.preventModification) return cursorItem.getAmount();
                if (slot.action != null) {
                    runAction(event, () -> slot.click(event));
                    if (event.isCancelled()) {
                        event.setCancelled(false);
                        return cursorItem.getAmount();
                    }
                }
            }
        }

        // apply modifications to slot
        int amount = cursorItem.getAmount() + itemInSlot.getAmount();
        if (amount > cursorItem.getMaxStackSize()) {
            int remain = Math.min(itemInSlot.getMaxStackSize(), amount - cursorItem.getMaxStackSize());
            event.getClickedInventory().setItem(event.getSlot(), itemInSlot.asQuantity(remain));
        } else {
            event.getClickedInventory().clear(event.getSlot());
            if (pluginInventory) {
                removeStorage(event.getSlot());
            }
        }

        // return size of cursor
        return Math.min(amount, cursorItem.getMaxStackSize());
    }

    /**
     * Recreates moving items to plugin inventory for better control
     * @param event click event
     */
    private void onPluginInventoryItemTransfer(InventoryClickEvent event) {
        // return if something else canceled event
        if (event.isCancelled()) return;

        // isAllowed default click action
        if (this.onClick != null) runAction(event, () -> this.onClick.run(event));
        if (event.isCancelled()) return;

        // recreate functionality
        ItemStack transferStack = event.getCurrentItem();
        if (transferStack == null) return;

        Inventory destinationInventory = event.getView().getTopInventory();

        var slotMap = new HashMap<Integer, Slot.SubSlot>();
        for (int i = 0; i < destinationInventory.getSize(); i++) {
            slotMap.put(i, getCurrent(i));
        }

        var applicableSlots = slotMap.entrySet().stream().filter(e -> {
            var slot = e.getValue();
            var currentItem = destinationInventory.getItem(e.getKey());
            boolean empty = currentItem == null || currentItem.isEmpty();
            boolean fits = empty || currentItem.isSimilar(transferStack) && currentItem.getAmount() < currentItem.getMaxStackSize();

            if (slot == null) return fits;

            if (!allows(slot, transferStack)) return false;
            if (slot.preventPlace || slot.preventModification) return false;
            if (slot.storage == null && slot.placeholder) return true; // same as empty slot
            return fits;
        }).map(Map.Entry::getKey).toList();

        // move items
        int remain = transferStack.getAmount();
        for (var slot : applicableSlots) {
            if (deleting || remain <= 0) {break;}
            ItemStack curr = inventory.getItem(slot);
            var subSlot = slotMap.get(slot);

            // trigger action right before setting the item
            if (subSlot != null && subSlot.action != null) {
                runAction(event, () -> subSlot.click(event));
                if (event.isCancelled()) {
                    event.setCancelled(false);
                    continue; // don't add if action doesn't pass
                }
            }

            int addition;
            if (curr == null || curr.isEmpty() || subSlot != null && subSlot.storage == null) {
                addition = Math.min(inventory.getMaxStackSize(), remain);
                inventory.setItem(slot, transferStack.asQuantity(addition));
                if (subSlot != null) subSlot.storage = event.getWhoClicked().getUniqueId();
            } else {
                addition = Math.min(curr.getMaxStackSize() - curr.getAmount(), remain);
                curr.add(addition);
            }

            remain -= addition;
        }

        // remove item
        if (remain < 1) event.getView().getBottomInventory().clear(event.getSlot());
        else event.getView().getBottomInventory().setItem(event.getSlot(), transferStack.asQuantity(remain));

        event.setCancelled(true); // finally cancel event for good
        update(); // update for viewers
    }

    /**
     * Handle dragging inside views. This should never be manually run.
     * @param event drag event
     */
    @ApiStatus.Internal
    public void onDrag(InventoryDragEvent event) {
        if (event.isCancelled()) return;
        event.setCancelled(true);
        if (deleting) return;

        if (pendingCursors.containsKey(event.getWhoClicked().getUniqueId())) return;

        var slots = event.getRawSlots();
        var actualSlots = new HashSet<Integer>();

        // remove slots that can't be placed to
        for (var slot : slots) {
            if (deleting) return;
            var slotInv = event.getView().getInventory(slot);
            if (event.getView().getTopInventory().equals(slotInv)) {
                var subSlot = getCurrent(event.getView().convertSlot(slot));
                if (subSlot != null) {
                    if (!allows(subSlot, event.getOldCursor())) continue;
                    if (subSlot.preventPlace || subSlot.preventModification) continue;
                    // all slots after here should get added to
                    if (subSlot.action != null) {
                        @SuppressWarnings("UnstableApiUsage")
                        var e = new InventoryClickEvent(event.getView(), InventoryType.SlotType.CONTAINER, slot, ClickType.UNKNOWN, InventoryAction.PLACE_SOME);
                        runAction(e, () -> subSlot.drag(e));
                        if (e.isCancelled()) {
                            continue;
                        }
                    }
                }
            }
            actualSlots.add(slot);
        }
        if (deleting || actualSlots.isEmpty()) return;

        var oldCursor = event.getOldCursor();
        int amountPerSlot = event.getType().equals(DragType.EVEN) ? oldCursor.getAmount() / actualSlots.size() : 1;
        int remain = oldCursor.getAmount() - amountPerSlot * actualSlots.size();
        for (var slot : actualSlots) {
            var slotInv = event.getView().getInventory(slot);
            if (slotInv != null) {
                int convertedSlot = event.getView().convertSlot(slot);
                var subSlot = slotInv.equals(event.getView().getTopInventory()) ? getCurrent(convertedSlot) : null;
                var oldSlot = slotInv.getItem(convertedSlot);
                if (subSlot != null && subSlot.storage == null) oldSlot = null;
                if (oldSlot != null && !oldSlot.isEmpty()) {
                    int amount = oldSlot.getAmount() + amountPerSlot;
                    if (amount > oldSlot.getMaxStackSize()) {
                        remain += amount - oldSlot.getMaxStackSize();
                        amount = oldSlot.getMaxStackSize();
                    }
                    slotInv.setItem(convertedSlot, oldSlot.asQuantity(amount));
                } else {
                    slotInv.setItem(event.getView().convertSlot(slot), oldCursor.asQuantity(amountPerSlot));
                }

                // if we placed an item, we set storage
                if (subSlot != null) subSlot.storage = event.getWhoClicked().getUniqueId();
            }
        }

        // paper puts the old cursor back, so set it next tick
        var uuid = event.getWhoClicked().getUniqueId();
        pendingCursors.put(uuid, remain <= 0 ? ItemStack.empty() : oldCursor.asQuantity(remain));
        runOnNextTick(() -> {
            var cursor = pendingCursors.remove(uuid);
            if (cursor != null) event.getWhoClicked().setItemOnCursor(cursor);
        });
        update();
    }

    /**
     * Create new ContentBuilder.
     *
     * @param view view to place content to
     * @param context context to place the content to
     * @param contextValue value of the context to place the content to
     * @param player player
     */
    public record ContentBuilder(View view, String context, int contextValue, HumanEntity player) {

        /**
         * Helper class for setting inventory context.
         */
        public static class CONTEXT {

            /**
             * Helper class for setting inventory context.
             */
            public CONTEXT() { }

            /**
             * Default context when creating new inventory.
             */
            public static final String DEFAULT = "default";

            /**
             * Global context.
             * Will always be written from contextValue 0,
             * so items in this context will always be displayed.
             */
            public static final String GLOBAL = "global";

            /**
             * Helper method for mapping int into layer.<br>
             * <br>
             * <code>CONTEXT.LAYER(1) = "layer1"</code>
             * @param num int
             * @return context
             */
            public static String LAYER(int num) {
                return "layer" + num;
            }

            /**
             * Helper method for mapping int into list.<br>
             * <br>
             * <code>CONTEXT.LIST(1) = "list1"</code>
             * @param num int
             * @return context
             */
            public static String LIST(int num) {
                return "list" + num;
            }
        }

        /**
         * Create new animation.
         *
         * @param id id of animation
         * @return animation builder
         */
        public Animation.Builder animation(@NotNull String id) {
            return new Animation.Builder(id, view);
        }

        /**
         * Create new list.
         * @param items items in this list
         * @param context context builder for this list
         * @param pattern pattern of the slots
         * @param <T> type of values in this list
         */
        public <T> void patternList(@NotNull List<T> items, @NotNull ListBuildContext<T> context, String... pattern) {
            patternList(items, null, context, pattern);
        }

        /**
         * Create new list.
         * @param items items in this list
         * @param comparator comparator for sorting the list
         * @param context context builder for this list
         * @param pattern pattern of the slots
         * @param <T> type of values in this list
         */
        public <T> void patternList(@NotNull List<T> items, @Nullable Comparator<T> comparator, @NotNull ListBuildContext<T> context, String... pattern) {
            list(items, comparator, context, getSlotsFromPattern(pattern));
        }

        /**
         * Create new list.
         * @param items items in this list
         * @param context context builder for this list
         * @param row of slot
         * @param column of slot
         * @param <T> type of values in this list
         */
        public <T> void list(@NotNull List<T> items, int row, int column, @NotNull ListBuildContext<T> context) {
            list(items, context, new SlotCoordinate(row, column));
        }

        /**
         * Create new list.
         * @param items items in this list
         * @param comparator comparator for sorting the list
         * @param context context builder for this list
         * @param row of slot
         * @param column of slot
         * @param <T> type of values in this list
         */
        public <T> void list(@NotNull List<T> items, @Nullable Comparator<T> comparator, int row, int column, @NotNull ListBuildContext<T> context) {
            list(items, comparator, context, new SlotCoordinate(row, column));
        }

        /**
         * Create new list.
         * @param items items in this list
         * @param context context builder for this list
         * @param coordinate coordinate of slot
         * @param <T> type of values in this list
         */
        public <T> void list(@NotNull List<T> items, ListBuildContext<T> context, @NotNull SlotCoordinate coordinate) {
            list(items, null, context, coordinate.asSlot());
        }

        /**
         * Create new list.
         * @param items items in this list
         * @param comparator comparator for sorting the list
         * @param context context builder for this list
         * @param coordinate coordinate of slot
         * @param <T> type of values in this list
         */
        public <T> void list(@NotNull List<T> items, @Nullable Comparator<T> comparator, ListBuildContext<T> context, @NotNull SlotCoordinate coordinate) {
            list(items, comparator, context, coordinate.asSlot());
        }

        /**
         * Create new list.
         * @param items items in this list
         * @param context context builder for this list
         * @param slots slots to place this list to
         * @param <T> type of values in this list
         */
        public <T> void list(@NotNull List<T> items, @NotNull ListBuildContext<T> context, int... slots) {
            list(items, null, context, slots);
        }

        /**
         * Create new list.
         * @param items items in this list
         * @param comparator comparator for sorting the list
         * @param context context builder for this list
         * @param slots slots to place this list to
         * @param <T> type of values in this list
         */
        public <T> void list(@NotNull List<T> items, @Nullable Comparator<T> comparator, @NotNull ListBuildContext<T> context, int... slots) {
            if (slots == null || slots.length == 0) return;

            // sort items
            var sorted = comparator == null ? items : items.stream().sorted(comparator).toList();

            int index = 0;
            int slotVal = 0;
            int contextVal = this.contextValue;
            for (T item : sorted) {
                if (slotVal >= slots.length) {
                    slotVal = 0;
                    contextVal++;
                }
                int slot = slots[slotVal];
                slotVal++;

                context.run(new Slot.SubSlot.ValuedBuilder<>(this.view, item, this.context, contextVal, index, slot));
                index++;
            }

            // lock unused slots on the last page
            for (; slotVal < slots.length; slotVal++) {
                if (this.view.isSet(slots[slotVal], this.context, contextVal)) continue;
                new Slot.SubSlot.Builder(this.view, this.context, contextVal, slots[slotVal]).preventModification().build();
            }
        }

        /**
         * create builder for slots in pattern.
         * <br><br>
         * For example:<br><code>
         * "#########"<br>
         * "#.......#"<br>
         * "#########"<br></code>
         * would create a border to a 3x9 inventory
         * <br><br>
         * if inventory is not correct size, the items will not get applied,
         * and an error will be displayed in console.
         * <br><br>
         * All other strings except for the item string will be empty slots.
         *
         * @param pattern pattern for placing items
         * @return builder
         */
        public Slot.SubSlot.Builder pattern(String... pattern) {
            return new Slot.SubSlot.Builder(this.view, this.context, this.contextValue, getSlotsFromPattern(pattern));
        }

        private int[] getSlotsFromPattern(String... pattern) {
            if (pattern.length * 9 != view.inventory.getSize()) return new int[0];
            for (String s : pattern) {
                if (s.length() != 9) return new int[0];
            }

            List<Integer> slotList = new ArrayList<>();
            int row = 0;
            for (String t : pattern) {
                int column = 0;
                for (String s : t.split("")) {
                    if (s.equals("#")) slotList.add(row * 9 + column);
                    column++;
                }
                row++;
            }

            int[] slots = new int[slotList.size()];
            for (int i = 0; i < slots.length; i++) {
                slots[i] = slotList.get(i);
            }

            return slots;
        }

        /**
         * Slot coordinate
         *
         * @param row row
         * @param column column
         */
        public record SlotCoordinate(int row, int column) {
            /**
             * Get this coordinate as a slot.
             * @return slot
             */
            public int asSlot() {
                return row * 9 + column;
            }

            /**
             * Create new coordinate from row and column
             * @param row row
             * @param column column
             * @return new SlotCoordinate
             */
            public static SlotCoordinate of(int row, int column) {
                return new SlotCoordinate(row, column);
            }
        }

        /**
         * Create a builder for slot in coordinates
         *
         * @param row row
         * @param column column
         * @return new SubSlot builder
         */
        public Slot.SubSlot.Builder setCoordinate(int row, int column) {
            return set(new SlotCoordinate(row, column));
        }

        /**
         * Create a builder for slot in coordinates
         *
         * @param coordinate coordinates of a slot
         * @return new SubSlot builder
         */
        public Slot.SubSlot.Builder set(@NotNull SlotCoordinate coordinate) {
                return set(coordinate.asSlot());
            }

        /**
         * Create a builder for slots.
         *
         * @param slots slots
         * @return new SubSlot builder
         */
        public Slot.SubSlot.Builder set(int... slots) {
            return new Slot.SubSlot.Builder(this.view, this.context, this.contextValue, slots);
        }

        /**
         * Get data of the view. If it doesn't exist, the view won't open, or closes if it's open.
         *
         * @param key key of the data
         * @return data
         * @param <T> type of the data
         */
        public <T> @NotNull T data(@NotNull String key) {
            return view.data.get(key);
        }

        /**
         * Create new ContentBuilder with different context value
         * @param contextValue new context value
         * @param content content
         */
        public void context(int contextValue, @NotNull InventoryContent content) {
            content.run(new ContentBuilder(view, this.context, contextValue, this.player));
        }

        /**
         * Create new ContentBuilder with different context and context value
         * @param context new context
         * @param contextValue new context value
         * @param content content
         */
        public void context(@NotNull String context, int contextValue, @NotNull InventoryContent content) {
            content.run(new ContentBuilder(view, context, contextValue, this.player));
        }

        /**
         * Create dynamic slot(s). The method here will be run on all writes.
         * @param context context
         * @param slots slots
         */
        public void dynamic(DynamicBuildContext context, int... slots) {
            this.view.applyDynamicSlots(context, this.context, this.contextValue, slots);
        }

        /*
            Modules
         */

        /**
         * Create a border to slots.
         * <br><br>
         * Is shortened version of:
         * <pre>
         *  context.set(slots)
         *      .material(material)
         *      .setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build())
         *      .preventModification()
         *      .build();
         * </pre>
         *
         * @param material material of border
         * @param slots slots to place border in
         */
        public void border(@NotNull Material material, int... slots) {
            set(slots)
                .material(material)
                .setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build())
                .preventModification()
                .build();
        }

        /**
         * Create a border to a pattern.
         * <br><br>
         * use "#" to signal item, and any other character to signal no item.
         * <br><br>
         * Is shortened version of:
         * <pre>
         *  context.pattern(pattern)
         *      .material(material)
         *      .setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build())
         *      .preventModification()
         *      .build();
         * </pre>
         *
         * @param material material of border
         * @param pattern pattern the border is placed to
         */
        public void border(@NotNull Material material, String... pattern) {
            border(material, getSlotsFromPattern(pattern));
        }

        /**
         * Will display item created with nextPageContext if pageContext has items in next contextValue. If not, noNextPageContext will be displayed.
         * <br><br>
         * Item is set to every context value of pageContext, so it changes with the page. Should be called after the page contents are set.
         * <br><br>
         * Action <code>view.next(pageContext)</code> will be automatically added. If you want to create your own action, please remember to use {@link View#next(String)} again to make sure page is turned correctly.
         *
         * @param pageContext context to read from
         * @param nextPageContext next page item
         * @param noNextPageContext no next page item
         * @param slots slot(s) to place to
         */
        public void nextPage(@NotNull String pageContext, @NotNull BuildContext nextPageContext, @NotNull BuildContext noNextPageContext, int... slots) {
            var group = this.view.slotGroups.get(pageContext);
            if (group == null || group.possibleValues.isEmpty()) {
                noNextPageContext.run(new Slot.SubSlot.Builder(this.view, CONTEXT.DEFAULT, 0, slots));
                return;
            }

            var values = group.possibleValues.stream().sorted().toList();
            for (int value : values) {
                if (!values.contains(value + 1)) noNextPageContext.run(new Slot.SubSlot.Builder(this.view, pageContext, value, slots));
                else nextPageContext.run(new Slot.SubSlot.Builder(this.view, pageContext, value, slots).action(_ -> this.view.next(pageContext)));
            }
        }

        /**
         * Will display item created with prevPageContext if pageContext has items in previous contextValue. If not, noPrevPageContext will be displayed.
         * <br><br>
         * Item is set to every context value of pageContext, so it changes with the page. Should be called after the page contents are set.
         * <br><br>
         * Action <code>view.prev(pageContext)</code> will be automatically added. If you want to create your own action, please remember to use {@link View#prev(String)} again to make sure page is turned correctly.
         *
         * @param pageContext context to read from
         * @param prevPageContext next page item
         * @param noPrevPageContext no next page item
         * @param slots slot(s) to place to
         */
        public void prevPage(@NotNull String pageContext, @NotNull BuildContext prevPageContext, @NotNull BuildContext noPrevPageContext, int... slots) {
            var group = this.view.slotGroups.get(pageContext);
            if (group == null || group.possibleValues.isEmpty()) {
                noPrevPageContext.run(new Slot.SubSlot.Builder(this.view, CONTEXT.DEFAULT, 0, slots));
                return;
            }

            var values = group.possibleValues.stream().sorted().toList();
            for (int value : values) {
                if (!values.contains(value - 1)) noPrevPageContext.run(new Slot.SubSlot.Builder(this.view, pageContext, value, slots));
                else prevPageContext.run(new Slot.SubSlot.Builder(this.view, pageContext, value, slots).action(_ -> this.view.prev(pageContext)));
            }
        }

    }

}
