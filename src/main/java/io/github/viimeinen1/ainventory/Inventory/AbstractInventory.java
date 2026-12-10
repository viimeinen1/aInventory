package io.github.viimeinen1.ainventory.Inventory;

import io.github.viimeinen1.ainventory.Interfaces.*;
import io.github.viimeinen1.ainventory.View.View;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.HumanEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 *  Is Basic inventory, creates Views when opening inventory
 */
public abstract class AbstractInventory {

    /**
     * Inventory size
     */
    public enum SIZE {
        /** 9x1 Chest inventory */
        CHEST_9x1(9),
        /** 9x2 Chest inventory */
        CHEST_9x2(18),
        /** 9x3 Chest inventory */
        CHEST_9x3(27),
        /** 9x4 Chest inventory */
        CHEST_9x4(36),
        /** 9x5 Chest inventory */
        CHEST_9x5(45),
        /** 9x6 Chest inventory */
        CHEST_9x6(54);

        private final int size;
        SIZE(int size) {
            this.size = size;
        }

        /**
         * Get size of this type of inventory.
         * @return size of inventory
         */
        public int size() {
            return this.size;
        }
    }

    /**
     * Builder for this inventory
     */
    protected final Builder inventoryBuilder;

    /**
     * Creates new abstract inventory
     *
     * @param inventoryBuilder inventory builder
     */
    public AbstractInventory(Builder inventoryBuilder) {
        this.inventoryBuilder = inventoryBuilder;
    }

    /**
     * Get view associated with this player.
     * @param player player (or null)
     * @return view associated with this player, or default inventory if null
     */
    public abstract @NotNull View getView(@Nullable HumanEntity player);

    /**
     * Manually remove view. Will close all viewers' gui. New view will be reconstructed on next use of this inventory.
     * @param player player
     */
    public abstract void deleteView(@Nullable HumanEntity player);

    /**
     * Reload this inventory.
     * Will give items in returnOnClose slots back to their viewers, delete all other contents in the inventory that is player placed,
     * and re-run all builder functions.
     * <br><br>
     * Useful for updating inventory if builder functions give different results depending on a state.
     * <br><br>
     * Context values are kept, see {@link AbstractInventory#reset()}.
     * <br><br>
     * If nobody is viewing the inventory, the reload will happen the next time someone opens the inventory.
     */
    public abstract void reload();

    /**
     * Reload this inventory, and set all context values back to <code>0</code>.
     * Will give items in returnOnClose slots back to their viewers, and delete all other contents in the inventory that is player placed.
     */
    public abstract void reset();

    /**
     * Create a builder for opening a view to this inventory for player. The view opens with {@link View.OpenBuilder#run()}.
     * <pre>
     *  inventory.open(player).run();
     *  inventory.open(player).reload().run();
     *  inventory.open(player).data("target", uuid).run();
     * </pre>
     *
     * @param player player
     * @return new open builder
     */
    public View.OpenBuilder open(@NotNull HumanEntity player) {
        return new View.OpenBuilder(this, player);
    }

    /**
     * Get new builder for inventory
     *
     * @return new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     *  Inventory builder.
     */
    public static class Builder {
        /** size of inventory */
        protected SIZE size;
        /** size of inventory */
        protected InventoryContent content;
        /** default action */
        protected ItemClick onClick;
        /** title of inventory */
        protected Component title;
        /** requirement to open */
        protected InventoryRequirement requirement;
        /** open action */
        protected InventoryOpen open;
        /** action after the open went through */
        protected InventoryOpen opened;
        /** close action */
        protected InventoryClose close;
        /** if only whitelisted players can access inventory */
        protected boolean whitelisted = false;
        /** whitelisted players */
        protected Set<UUID> whitelist = new HashSet<>();
        /** data declared for views */
        protected Map<String, View.Data.Type<?>> data = new HashMap<>();

        /**
         * Inventory builder
         */
        public Builder() { }

        /**
         * What happens when any slot in inventory is clicked, or any slot is modified.
         * <br><br>
         * If you want to block all modifications to inventory, it's recommended to use <code>builder.onClick(event -> event.setCancelled(true));</code>
         *
         * @param onClick action that happens when inventory is modified by player
         * @return this builder
         */
        public Builder onClick(@Nullable ItemClick onClick) {
            this.onClick = onClick;
            return this;
        }

        /**
         * Add open function. Other plugins can still cancel the open after it runs.
         * @param fn action that is executed when inventory is opened
         * @return this builder
         */
        public Builder open(@Nullable InventoryOpen fn) {
            this.open = fn;
            return this;
        }

        /**
         * Add opened function. It only runs if nothing canceled the open, and it can't cancel the open.
         * @param fn action that is executed when the open goes through
         * @return this builder
         */
        public Builder opened(@Nullable InventoryOpen fn) {
            this.opened = fn;
            return this;
        }

        /**
         * Add close function.
         * @param fn action that is executed when inventory is closed
         * @return this builder
         */
        public Builder close(@Nullable InventoryClose fn) {
            this.close = fn;
            return this;
        }

        /**
         * Set the size of this inventory
         *
         * @param size {@link SIZE} of inventory
         * @return this builder
         */
        public Builder size(@Nullable SIZE size) {
            this.size = size;
            return this;
        }

        /**
         * Set the title of this inventory
         *
         * @param title title as component
         * @return this builder
         */
        public Builder title(Component title) {
            this.title = title;
            return this;
        }

        /**
         * Set the title of this inventory. The text will be deserialized as <a href="https://docs.papermc.io/adventure/minimessage/format/">MiniMessage.</a>
         *
         * @param title title as text
         * @return this builder
         */
        public Builder title(String title) {
            this.title = MiniMessage.miniMessage().deserialize(title);
            return this;
        }

        /**
         * If this inventory should be whitelisted, and only players in whitelist are allowed to access (and use) the inventory.
         *
         * @param whitelisted true if inventory should be whitelisted
         * @return this builder
         */
        public Builder whitelisted(boolean whitelisted) {
            this.whitelisted = whitelisted;
            return this;
        }

        /**
         * Add players to whitelist. Whitelist uses UUIDs to track players.
         *
         * @param uuid UUID(s) of players to add to whitelist
         * @return this builder
         */
        public Builder whitelist(UUID... uuid) {
            this.whitelist.addAll(Arrays.asList(uuid));
            return this;
        }

        /**
         * Add data that has to be given when opening with {@link View.OpenBuilder#data(String, Object)}.
         * <br><br>
         * If the content reads it before it's given, the inventory won't open.
         *
         * @param key key of the data
         * @param dataClass class of the data
         * @return this builder
         * @param <T> type of the data
         */
        public <T> Builder data(@NotNull String key, @NotNull Class<T> dataClass) {
            return data(key, dataClass, null);
        }

        /**
         * Add data that will be created with creator when it's not given. It is created once for every view.
         * <br><br>
         * If the content reads it before it's given and the creator returns null, the inventory won't open.
         *
         * @param key key of the data
         * @param dataClass class of the data
         * @param creator creates the data if it's not given
         * @return this builder
         * @param <T> type of the data
         */
        public <T> Builder data(@NotNull String key, @NotNull Class<T> dataClass, @Nullable DataCreator<T> creator) {
            if (dataClass.isPrimitive()) throw new IllegalArgumentException("data type can't be primitive");
            this.data.put(key, new View.Data.Type<>(dataClass, creator));
            return this;
        }

        /**
         * Add data that will be defaultValue when it's not given. Every view gets the same value.
         *
         * @param key key of the data
         * @param dataClass class of the data
         * @param defaultValue value of the data if it's not given
         * @return this builder
         * @param <T> type of the data
         * @throws ClassCastException if defaultValue is not of dataClass
         */
        public <T> Builder data(@NotNull String key, @NotNull Class<T> dataClass, @NotNull Object defaultValue) {
            T value = dataClass.cast(defaultValue);
            return data(key, dataClass, player -> value);
        }

        /**
         * Requirement to use this inventory.
         * <br><br>
         * Players will be able to access this inventory only if they pass this requirement. If not set, the inventory will let everyone access it.
         *
         * @param requirement true if player should be able to access this inventory
         * @return this builder
         */
        public Builder require(InventoryRequirement requirement) {
            this.requirement = requirement;
            return this;
        }

        /**
         * Set the content of the inventory.
         * <br><br>
         * Default context is <code>default</code> and value <code>0</code>.
         * <br><br>
         * Change contexts with {@link io.github.viimeinen1.ainventory.View.View.ContentBuilder#context(int, InventoryContent)} or {@link io.github.viimeinen1.ainventory.View.View.ContentBuilder#context(String, int, InventoryContent)}.
         *
         * @param content content to be added to the inventory
         * @return this builder
         */
        public Builder content(InventoryContent content) {
            this.content = content;
            return this;
        }

        /**
         * Build inventory that shares it's view between players.
         * <br><br>
         * Useful for inventories that require dynamic updating; the inventory will update to other players just like a normal chest.
         * <br><br>
         * WARNING: context is also shared, so if you want to for example make multiple pages, the page change will be updated to all players.
         *
         * @return Shared inventory
         */
        public SharedInventory buildShared() {
            return new SharedInventory(this);
        }

        /**
         * Build inventory where all players have their own unique view of the inventory.
         * Changes in one player's inventory will not affect other player's views.<br>
         * <br>
         * View will get removed after player logs out, so if someone else is viewing inventory built for the player, the inventory will close.
         *
         * @return new Inventory
         */
        public Inventory build() {
            return new Inventory(this);
        }
    }
}
