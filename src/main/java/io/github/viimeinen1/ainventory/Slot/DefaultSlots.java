package io.github.viimeinen1.ainventory.Slot;

import io.github.viimeinen1.ainventory.Interfaces.BuildContext;
import io.github.viimeinen1.ainventory.Inventory.AbstractInventory;
import io.github.viimeinen1.ainventory.View.View;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

/**
 * Premade slots for borders, page buttons and other buttons.
 * All of them return a builder that can be changed before building:
 * <pre>
 *  DefaultSlots.border(c).slot('#').material(Material.BLACK_STAINED_GLASS_PANE).build();
 * </pre>
 * None of them can be modified by players.
 */
public class DefaultSlots {

    /**
     * Premade slots
     */
    public DefaultSlots() {}

    /**
     * Border slot. No tooltip and can't be modified.
     *
     * @param contentBuilder content builder
     * @return new slot builder
     */
    public static Slot.SubSlot.Builder border(@NotNull View.ContentBuilder contentBuilder) {
        return borderLook(contentBuilder.slot());
    }

    /**
     * Button without an item or action. Runs on {@link ClickGroup#CLICK}.
     *
     * @param contentBuilder content builder
     * @return new slot builder
     */
    public static Slot.SubSlot.Builder button(@NotNull View.ContentBuilder contentBuilder) {
        return contentBuilder.slot()
            .preventModification()
            .filter(ClickGroup.CLICK);
    }

    /**
     * Close button. Runs on {@link ClickGroup#CLICK}.
     *
     * @param contentBuilder content builder
     * @return new slot builder
     */
    public static Slot.SubSlot.Builder close(@NotNull View.ContentBuilder contentBuilder) {
        return button(contentBuilder)
            .material(Material.BARRIER)
            .name("Close")
            .action(event -> View.close(event.getWhoClicked()));
    }

    /**
     * Back button, reloads the clicking player's view of the inventory and opens it.
     * Runs on {@link ClickGroup#CLICK}.
     *
     * @param contentBuilder content builder
     * @param inventory inventory to open
     * @return new slot builder
     */
    public static Slot.SubSlot.Builder back(@NotNull View.ContentBuilder contentBuilder, @NotNull AbstractInventory inventory) {
        return button(contentBuilder)
            .material(Material.IRON_DOOR)
            .name("Back")
            .action(event -> View.runOnNextTick(() -> inventory.open(event.getWhoClicked(), true)));
    }

    /**
     * Head of a player
     *
     * @param contentBuilder content builder
     * @param uuid uuid of the player
     * @return new slot builder
     */
    public static Slot.SubSlot.Builder head(@NotNull View.ContentBuilder contentBuilder, @NotNull UUID uuid) {
        return contentBuilder.slot()
            .material(Material.PLAYER_HEAD)
            .setData(DataComponentTypes.PROFILE, ResolvableProfile.resolvableProfile().uuid(uuid).build())
            .preventModification();
    }

    /**
     * Next page button. Disabled on the last page. Runs on {@link ClickGroup#CLICK}.
     * <br><br>
     * Item is set to every page of pageContext, so build it after the page contents.
     * A custom action has to call {@link View#next(String)}.
     *
     * @param contentBuilder content builder
     * @param pageContext context of the pages
     * @return new page button builder
     */
    public static PageButtonBuilder nextPage(@NotNull View.ContentBuilder contentBuilder, @NotNull String pageContext) {
        return new PageButtonBuilder(contentBuilder, pageContext, true)
            .material(Material.ARROW)
            .name("Next page")
            .preventModification()
            .filter(ClickGroup.CLICK)
            .action(_ -> contentBuilder.view().next(pageContext));
    }

    /**
     * Previous page button. Disabled on the first page. Runs on {@link ClickGroup#CLICK}.
     * <br><br>
     * Item is set to every page of pageContext, so build it after the page contents.
     * A custom action has to call {@link View#prev(String)}.
     *
     * @param contentBuilder content builder
     * @param pageContext context of the pages
     * @return new page button builder
     */
    public static PageButtonBuilder prevPage(@NotNull View.ContentBuilder contentBuilder, @NotNull String pageContext) {
        return new PageButtonBuilder(contentBuilder, pageContext, false)
            .material(Material.ARROW)
            .name("Previous page")
            .preventModification()
            .filter(ClickGroup.CLICK)
            .action(_ -> contentBuilder.view().prev(pageContext));
    }

    private static Slot.SubSlot.Builder borderLook(Slot.SubSlot.Builder builder) {
        return builder
            .material(Material.GRAY_STAINED_GLASS_PANE)
            .hideTooltip()
            .preventModification();
    }

    /**
     * Builder for page buttons
     */
    public static class PageButtonBuilder extends Slot.SubSlot.AbstractBuilder<PageButtonBuilder> {

        private final String pageContext;
        private final boolean next;
        private BuildContext disabled = builder -> borderLook(builder).build();

        @Override
        protected PageButtonBuilder self() {
            return this;
        }

        /**
         * Create new page button builder
         *
         * @param contentBuilder content builder the button is created in
         * @param pageContext context of the pages
         * @param next next page if true, else previous
         */
        public PageButtonBuilder(@NotNull View.ContentBuilder contentBuilder, @NotNull String pageContext, boolean next) {
            super(contentBuilder.view(), contentBuilder.context(), contentBuilder.contextValue());
            this.pageContext = pageContext;
            this.next = next;
        }

        /**
         * Item shown when there is no page to turn to. Default is a border slot. Can't be modified by players.
         *
         * @param disabled slot builder
         * @return this builder
         */
        public PageButtonBuilder disabled(@NotNull BuildContext disabled) {
            this.disabled = disabled;
            return this;
        }

        /**
         * Apply the button to every page of pageContext
         */
        @Override
        public void build() {
            var pages = this.view.contextValues(this.pageContext);
            var buttonSlots = slots();
            if (pages.isEmpty()) {
                disabled.run(new Slot.SubSlot.Builder(this.view, this.context, this.contextValue, buttonSlots).preventModification());
                return;
            }

            for (int page : pages) {
                if (pages.contains(next ? page + 1 : page - 1)) this.view.applySlots(this, this.pageContext, page);
                else disabled.run(new Slot.SubSlot.Builder(this.view, this.pageContext, page, buttonSlots).preventModification());
            }
        }
    }
}
