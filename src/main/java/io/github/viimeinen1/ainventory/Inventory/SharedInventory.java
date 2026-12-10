package io.github.viimeinen1.ainventory.Inventory;

import io.github.viimeinen1.ainventory.View.View;
import org.bukkit.entity.HumanEntity;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Inventory that holds single view for all viewers.
 * <b>ALL</b> changes in the inventory are reflected to all viewers instantly,
 * including page changes, changes in content and placed items.<br>
 * <br>
 * As the underlying inventory is shared (exact same as having same chest open between 2 players),
 * players will not be able to duplicate items by taking them out at the same time.
 */
public class SharedInventory extends AbstractInventory {
    /**
     * The view everyone shares. Changes in this will get reflected to all inventory viewers.
     */
    @ApiStatus.Internal
    public View view;

    /**
     * Create new shared inventory
     *
     * @param builder new builder
     */
    public SharedInventory(Builder builder) {
        super(builder);
    }

    /**
     * Get new inventory builder.
     * <br><br>
     * Use {@link Builder#buildShared()} to create new shared inventory. Otherwise, a normal inventory is created.
     *
     * @return new inventory builder
     */
    public static SharedInventory.Builder builder() {
        return new SharedInventory.Builder();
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
     */
    @Override
    public void reload() {
        if (view != null) view.reload();
    }

    /**
     * Reload this inventory, and set all context values back to <code>0</code>.
     * Will give items in returnOnClose slots back to their viewers, and delete all other contents in the inventory that is player placed.
     */
    @Override
    public void reset() {
        if (view != null) view.reset();
    }

    /**
     * Get view associated with this inventory.
     * As this inventory is shared, will always return the same view, even if player is null.
     *
     * @param player player (or null)
     * @return view associated with this inventory
     */
    @Override
    public @NotNull View getView(@Nullable HumanEntity player) {
        if (view == null) {
            this.view = new View(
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
                null
            );
        }
        return view;
    }

    /**
     * Manually delete the shared view. All viewers' gui will be closed, and new view will be reconstructed on next use.
     * @param player player
     */
    @Override
    public void deleteView(@Nullable HumanEntity player) {
        if (view != null) view.delete();
    }
}
