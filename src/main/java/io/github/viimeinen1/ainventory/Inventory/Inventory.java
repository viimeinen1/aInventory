package io.github.viimeinen1.ainventory.Inventory;

import io.github.viimeinen1.ainventory.View.View;
import org.bukkit.entity.HumanEntity;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Inventory which opens unique view for each viewing entity.
 */
public class Inventory extends AbstractInventory {

    /** All views inside this inventory */
    @ApiStatus.Internal
    public final ConcurrentHashMap<UUID, View> views = new ConcurrentHashMap<>();

    /**
     * Create new inventory
     *
     * @param builder inventory builder
     */
    public Inventory(AbstractInventory.Builder builder) {
        super(builder);
    }

    /**
     * Get new inventory builder.
     *
     * @return new inventory builder
     */
    public static Inventory.Builder builder() {
        return new Inventory.Builder();
    }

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
     * <br><br>
     * To reload only single player's view, use {@link Inventory#getView(HumanEntity)} and reload the view itself.
     */
    @Override
    public void reload() {
        this.views.values().forEach(View::reload);
    }

    /**
     * Reload this inventory, and set all context values back to <code>0</code>.
     * Will give items in returnOnClose slots back to their viewers, and delete all other contents in the inventory that is player placed.
     * <br><br>
     * To reset only single player's view, use {@link Inventory#getView(HumanEntity)} and reset the view itself.
     */
    @Override
    public void reset() {
        this.views.values().forEach(View::reset);
    }

    /**
     * get view associated with this player. As this inventory type is not shared, it always excepts a player. Giving <code>null</code> as a parameter will throw an error.
     *
     * @throws IllegalArgumentException if player is null, since this type of inventory always excepts player.
     *
     * @param player player
     * @return view linked to the player
     */
    @Override
    public @NotNull View getView(@Nullable HumanEntity player) {
        if (player == null) throw new UnsupportedOperationException("uuid cannot be null");
        var view = views.get(player.getUniqueId());
        if (view == null) {
            view = new View(
                this,
                this.inventoryBuilder.size,
                this.inventoryBuilder.content,
                this.inventoryBuilder.onClick,
                this.inventoryBuilder.title,
                this.inventoryBuilder.requirement,
                this.inventoryBuilder.open,
                this.inventoryBuilder.opened,
                this.inventoryBuilder.close,
                this.inventoryBuilder.whitelisted,
                this.inventoryBuilder.whitelist,
                this.inventoryBuilder.data,
                player
            );
            this.views.put(player.getUniqueId(), view);
        }
        return view;
    }

    /**
     * Manually remove view linked to a player. Will close the view for all viewers, and remove it completely.
     * All content inside will be lost if they are not returned on close.
     * New inventory will be created when player opens new inventory.
     * @param player player
     */
    public void deleteView(@Nullable HumanEntity player) {
        if (player == null) throw new UnsupportedOperationException("uuid cannot be null");
        var view = views.remove(player.getUniqueId());
        if (view != null) view.delete();
    }

}
