# aInventory
Inventory GUI library with focus on having the whole configuration on one file (instead of needing to move listeners to another method or spot).

The library was made for usage in my own plugins, so some features may be missing.

Library does not currently support animations (easily), or other inventory sizes than 9x1 to 9x6

## features

- All functionality in one place
- Clean item and inventory creation with builders
- custom drag, double click and shift click recreation for better content managing.
- Context system that allows creating multiple pages per inventory
- Lists that wrap to next page 
- Dynamic slots that are built again on every write, with conditions
- Patterns
- GUIs with custom keys for better multi-view GUI support
- Click filters for slot actions
- Data given to views on open
- Default slots (border, button, page buttons, close, back, head)
- Pages kept on reload, `reset()` to go back to the first page
- Sounds with a builder for volume and pitch, premade ones for menus

## TODO
- Bundle compatibility
- complete placeholder implementation

## Add as dependency

To use the library in your project, add it as a dependency.

The dependency can be seen at https://central.sonatype.com/artifact/io.github.viimeinen1.ainventory/aInventory

build.gradle.kts
```kotlin
dependencies (
    implementation("io.github.viimeinen1.ainventory:aInventory:3.1.0")
)
```

## Updating from 3.4

- `c.set(...)` is `c.item(...)`, slots can also be added to the builder with `.slot(...)`
- `c.pattern(rows)` sets the pattern of the context, then `c.item('#')` or `.slot('#')` gives the slots of `#`
- the old `c.pattern(rows)` builder is `c.item().slot(rows)`, it gives the slots of `#` in the rows
- `c.border`, `c.nextPage` and `c.prevPage` are in `DefaultSlots`, the item for no page is set with `.disabled(...)`
- `c.list` and `c.patternList` are replaced by `c.list(context, items)...build()`, the list is placed to that context
- `SlotCoordinate` and `c.setCoordinate` are removed, use slots or patterns
- patterns with rows that aren't 9 characters long throw
- `slots` of a builder is `slots()`
- `reload()` keeps pages, `reset()` starts from the first page
- `reload()` and `reset()` give items in returnOnClose slots back to their viewers, the view's `deleteStored(uuid)` deletes placed items without giving them back
- `inventory.open(player)` returns a builder and opens nothing by itself, the view opens with `.run()`: `inventory.open(player).run()`
- a view isn't opened again if the player has it open, `inventory.open(player).reload().run()` reloads it first
- `c.dynamic(b -> ..., slots)` is `c.dynamic().slot(slots).custom(b -> ...).build()`, conditions are added with `.when(() -> condition, b -> ...)`
- dynamic slots are empty and can't be modified when nothing is built to them on a write, unless they have a placed item in them or were built with `clearOnWrite(false)`
- `c.player()` can't be used in shared inventories (the view won't open), `c.player(false)` gives null there

## Usage

<details>
<summary>Creating basic inventory</summary>

```java
/*
        Basic inventory usage
     */
Inventory inventory = Inventory.builder()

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

/*
    All options are optional, instead defaults are used. Even this is a valid inventory (though with no content)
 */
Inventory emptyInventory = Inventory.builder().build();

// then we can open inventories with the builder of Inventory#open(HumanEntity)
inventory.open(player).run();

// reload the view before opening it
inventory.open(player).reload().run();
```

</details>

<details>
<summary>Adding content</summary>

```java
Inventory inventory = Inventory.builder()
        .size(AbstractInventory.SIZE.CHEST_9x3)
        .content(c -> {

            // add new item to slot 10
            c.item(10)
                .material(Material.WOODEN_PICKAXE)
                .preventModification()
                .action(event -> event.getWhoClicked().sendMessage("You clicked wooden pickaxe!"))
                .build();

            // create border
            DefaultSlots.border(c).slot(
                "#########",
                "#.......#",
                "#########"
            ).build();

            // only run the action on left clicks
            c.item(12)
                .material(Material.COMPASS)
                .preventModification()
                .filter(ClickGroup.LEFT)
                .action(event -> event.getWhoClicked().sendMessage("You clicked compass!"))
                .build();

        })
        .build();
```

</details>

<details>
<summary>Patterns, lists and default slots</summary>

```java
Inventory inventory = Inventory.builder()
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

        })
        .build();
```

</details>

<details>
<summary>Dynamic slots</summary>

```java
boolean enabled = false;

Inventory inventory = Inventory.builder()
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

        })
        .build();
```

</details>

<details>
<summary>Data given when opening</summary>

```java
Inventory inventory = Inventory.builder()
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
        })
        .build();

inventory.open(player).data("target", "Steve").run();
```

</details>

<details>
<summary>Sounds</summary>

```java
// any sound, volume and pitch are 1 if not set
Sounds.sound(Sound.BLOCK_ANVIL_USE).volume(0.5f).pitch(1.2f).play(player);

// premade sounds: click, open, close, success, fail, warn, tick, item, accept
Sounds.click().play(player);

// volume and pitch can still be changed
Sounds.success().volume(1f).play(player);

Inventory inventory = Inventory.builder()
        .size(AbstractInventory.SIZE.CHEST_9x1)
        .content(c -> {
            DefaultSlots.button(c).slot(4)
                .material(Material.EMERALD)
                .action(event -> Sounds.click().play(event.getWhoClicked()))
                .build();
        })
        .build();
```

</details>