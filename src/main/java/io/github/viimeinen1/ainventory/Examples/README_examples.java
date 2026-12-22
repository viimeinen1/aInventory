package io.github.viimeinen1.ainventory.Examples;

import io.github.viimeinen1.ainventory.GUI.Gui;
import io.github.viimeinen1.ainventory.Inventory.AbstractInventory;
import io.github.viimeinen1.ainventory.Inventory.Inventory;
import io.github.viimeinen1.ainventory.Slot.ClickGroup;
import io.github.viimeinen1.ainventory.Slot.DefaultSlots;
import io.github.viimeinen1.ainventory.Sound.Sounds;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.UUID;

public class README_examples {

    /*
        All options are optional, even this is a valid inventory (tough with no content)
     */
    Inventory emptyInventory = Inventory.builder().build();

    /*
        Basic inventory usage
     */
    Inventory basicInventory = Inventory.builder()

        // set size of the inventory
        .size(AbstractInventory.SIZE.CHEST_9x3)

        // set title for the inventory
        .title("<gold>Title")

        // create onClick function that is ran every time someone clicks inventory (or tries to modify it with dragging or moving items to it)
        .onClick(event -> event.getWhoClicked().sendMessage("You clicked inventory!"))

        // create custom functionality on open
        .open(event -> event.getPlayer().sendMessage("You opened inventory!"))

        // create custom functionality when the open goes through (nothing canceled it)
        .opened(event -> event.getPlayer().sendMessage("Inventory is open!"))

        // create custom functionality on close
        .close(event -> event.getPlayer().sendMessage("You closed inventory!"))

        // create requirements for the inventory
        // only players who pass this check will be able to use this inventory
        .require(pl -> pl.isOp() || pl.hasPermission("example.admin"))

        // instead of checking for a permission, we can also just whitelist only specific players
        .whitelisted(true)

        // setting whitelisted UUIDs
        .whitelist(UUID.randomUUID(), UUID.randomUUID())
        .whitelist(UUID.randomUUID()) // you can add more in another call

        // creating inventory content
        .content(c -> {

            // set inventory content here

        })

        // build inventory
        .build();

    // then we can open inventories with the builder of Inventory#open(HumanEntity)
    public void openForPlayer(Player player) {
        basicInventory.open(player).run();

        // reload the view before opening it
        basicInventory.open(player).reload().run();
    }


    /*
        Adding content
     */
    Inventory contentExample = Inventory.builder()
        .size(AbstractInventory.SIZE.CHEST_9x3)
        .content(c -> {

            // add new item to slot 10
            c.item(10)
                .material(Material.WOODEN_PICKAXE)
                .action(event -> event.getWhoClicked().sendMessage("You clicked wooden pickaxe!"))
                .build();

            DefaultSlots.border(c).slot(
                "#########",
                "#.......#",
                "#########"
            ).build();

            // create border
            c.item().slot(
                "#########",
                "#.......#",
                "#########"
            ).material(Material.BLACK_STAINED_GLASS_PANE)
                .preventModification()
                .build();

            // only run the action on left clicks
            c.item(12)
                .material(Material.COMPASS)
                .preventModification()
                .filter(ClickGroup.LEFT)
                .action(event -> event.getWhoClicked().sendMessage("You clicked compass!"))
                .build();

            // create animation
            c.animation("test")
                .item("#", ItemStack.of(Material.GREEN_STAINED_GLASS_PANE))
                .item(".", ItemStack.of(Material.RED_STAINED_GLASS_PANE))
                .frame(
                    "#########",
                    "#########",
                    "#########"
                )
                .frame(
                    ".........",
                    ".........",
                    "........."
                )
                .frame(
                    "#########",
                    "#########",
                    "#########"
                )
                .callback(() -> c.player().sendPlainMessage("Hello, World!"))
                .build();

            c.item(11)
                .returnOnClose()
                .build();

        }).build();

    /*
        Patterns, lists and default slots
     */
    Inventory listExample = Inventory.builder()
        .size(AbstractInventory.SIZE.CHEST_9x6)
        .content(c -> {

            // characters of the pattern can be used as slots
            c.pattern(
                "#########",
                "#ooooooo#",
                "#ooooooo#",
                "#ooooooo#",
                "#ooooooo#",
                "<###x###>"
            );

            DefaultSlots.border(c).slot('#').build();
            DefaultSlots.close(c).slot('x').build();

            // list gets its own context
            c.list("list", List.of(Material.DIAMOND, Material.EMERALD, Material.GOLD_INGOT))
                .slot('o')
                .empty(b -> b.slot(22).material(Material.BARRIER).name("Nothing here").build())
                .each(b -> b.material(b.value).preventModification().build())
                .build();

            // page buttons go after the list
            DefaultSlots.prevPage(c, "list").slot('<').build();
            DefaultSlots.nextPage(c, "list").slot('>').build();

        }).build();

    /*
        Dynamic slots
     */
    boolean enabled = false;

    Inventory dynamicExample = Inventory.builder()
        .size(AbstractInventory.SIZE.CHEST_9x1)
        .content(c -> {

            // conditions are checked on every write, from top to bottom
            c.dynamic()
                .slot(4)
                .when(() -> enabled, b -> b.material(Material.LIME_DYE).name("Enabled").preventModification().build())
                .otherwise(b -> b.material(Material.GRAY_DYE).name("Disabled").preventModification().build())
                .build();

            // slot with custom logic
            c.dynamic()
                .slot(0)
                .custom(b -> b.material(Material.PAPER).name("Enabled: " + enabled).preventModification().build())
                .build();

            // change the state and write the slots again
            DefaultSlots.button(c).slot(8)
                .material(Material.LEVER)
                .action(event -> {
                    enabled = !enabled;
                    c.view().write(0, 4);
                })
                .build();

        }).build();

    /*
        Data given when opening
     */
    Inventory dataExample = Inventory.builder()
        .size(AbstractInventory.SIZE.CHEST_9x1)

        // has to be given when opening the first time
        .data("target", String.class)

        // created from the player if it's not given
        .data("name", String.class, p -> p.getName() + "'s target")

        // default value
        .data("amount", Integer.class, 1)

        .content(c -> {
            String target = c.data("target");
            String name = c.data("name");
            int amount = c.data("amount");
            c.item(4).material(Material.NAME_TAG).name(name).lore(target).amount(amount).preventModification().build();
            DefaultSlots.border(c).slot(0, 1, 2, 3, 5, 6, 7, 8).build();
        }).build();

    public void openWithData(Player player) {
        dataExample.open(player).data("target", "Steve").run();
    }

    /*
        Sounds
     */
    public void playSounds(Player player) {
        // any sound, volume and pitch are 1 if not set
        Sounds.sound(Sound.BLOCK_ANVIL_USE).volume(0.5f).pitch(1.2f).play(player);

        // premade sounds: click, open, close, success, fail, warn, tick, item, accept
        Sounds.click().play(player);

        // volume and pitch can still be changed
        Sounds.success().volume(1f).play(player);
    }

    Inventory soundExample = Inventory.builder()
        .size(AbstractInventory.SIZE.CHEST_9x1)
        .content(c -> {
            DefaultSlots.button(c).slot(4)
                .material(Material.EMERALD)
                .action(event -> Sounds.click().play(event.getWhoClicked()))
                .build();
        }).build();

    Gui<String> gui = Gui.from(builder -> {
        builder.set("view1").build();
        builder.set("view2").build();
        builder.set("view3").build();
    });
}
