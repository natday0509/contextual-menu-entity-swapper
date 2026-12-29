# Contextual Menu Entity Swapper

Choose what left-click does on an item or NPC based on where you are. For example,
make **Fill** the first action on a log basket near a banker, or change a menu only
while you're within five tiles of a spot you marked.

<img src="docs/rules.png" alt="Searchable list with an expanded rule" width="225"> <img src="docs/editor.png" alt="NPC distance rule for an inventory item" width="225"> <img src="docs/location.png" alt="Location rule set to within five tiles of a saved position" width="225">

*Sidebar previews use sample data and RuneLite's look and feel.*

## Create a rule

1. Open the orange and green arrows in the RuneLite sidebar and select **+ Add rule**.
2. Choose **When**. For **NPC distance**, select a nearby NPC, use **Pick reference**
   to click one in game, or enter its ID and press **Find**. For **Location**, stand
   on the tile and press **Use current tile**. The default radius is five tiles.
3. Choose the comparison and enter a whole number of tiles. **Within** includes the
   boundary. **Under** and **Over** are strict. **Equal** matches exactly.
4. Under **Change menu for**, press **Pick from game**. Hover an inventory item,
   ground item or NPC to see its name and ID, then click it. The picker consumes
   the selection click. Alternatively, choose the type, enter its ID and press
   **Load** while logged in.
5. Move actions up and down using the arrows. The first action becomes the left
   click. Give the rule a label or let the plugin name it. Select **Save rule**.

Search by name, action or ID. Expand a rule to see its menu order, change its
priority, show its range or delete it. **Edit** updates a rule in place.
The first matching rule wins. Rules are saved in your RuneLite profile.

## Distance and location

| When | What the distance uses | Tiles |
| --- | --- | --- |
| NPC distance | Nearest NPC with the chosen visible ID | 0–20 |
| Location | The saved world tile on its original plane | 0–104 |
| Object distance | Nearest matching object, such as a tree or a chest | 0–20 |
| Ground item distance | Nearest tile holding the chosen item | 0–20 |
| Bank distance | Nearest banker, bank booth or usable bank chest | 0–20 |
| Hovered target | The NPC or ground item whose menu you're changing | 0–104 |

The **Nearby** dropdown lists the nearest instance of each visible ID, closest
first. Press **Refresh** after moving. A saved rule keeps checking for the nearest
match as you move. Distance uses the closest occupied tile and counts diagonals as
one step. Walls do not affect it. When no matching entity is in range, **Over**
matches. A saved location only applies on the same plane. Use **Within 0** for
the exact tile or **Within 5** for an 11-by-11 square centred on it.

**Show range in game** previews the boundary while editing. Expand a saved rule
and click **Show range** to keep one preview visible, then **Hide range** to turn
it off. A white outline marks the reference. Green means the condition matches.
Amber means it does not. For **Under**, the outline shows the last included ring.
For **Over**, it shows the threshold you need to move beyond. A nearby reference
must be visible within the search range for its outline to appear.

## Share rules

**Export** copies one rule to the clipboard. **Export all** copies the full list
in priority order. Send the JSON text to another player. Location rules include
the saved coordinates. To import, select **Import**, paste the text and click
**Preview**. Review the target IDs and left clicks before confirming, especially
actions such as Drop. Imports append to the current list, which holds up to 100 rules.

To try the original [Contextual Log Basket](https://github.com/natday0509/contexual-log-basket)
behaviour, copy [the four example rules](examples/log-basket.json) into **Import**.
Both the closed basket (28140) and open basket (28142) use **Fill** under three
tiles from a bank and **Empty** over two tiles away. Closed chests and deposit
boxes do not count as banks.

## Menu behaviour

The plugin reorders existing options on the hovered target. It can promote an
inventory submenu action while preserving its original callback. Unranked
options keep their relative order. If the chosen action is unavailable, the menu
stays unchanged. The plugin does not automate clicks.

Shift-click, selected items and spells, open menus, player actions and blackjacking
NPCs are left alone. NPC Attack follows the game's settings. Inventory rules also
work in the inventory beside the bank when the action is available. Equipped
items and bank storage slots are outside the scope of these rules. For ground
items, ID lookup lists Take. Pick one in game to see extra live actions.
Other menu swappers can affect which options are available.

## Build and test

Based on the [official RuneLite example plugin](https://github.com/runelite/example-plugin/tree/46e14f2c448fab6cbc599df1015b9631dcf1fc52).
Version **0.0.1** targets Java 11. Use JDK 17 for the development build.
From the checkout on `feat/distance-rules`, run

```sh
./gradlew clean test build
./gradlew run
```

Use `gradlew.bat` on Windows. The run task opens a development client.
Follow [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts)
if needed. Enable **Contextual Menu Entity Swapper** in the plugin list.
Building the jar does not install it in the regular RuneLite launcher.
This project has not been submitted to the Plugin Hub.

### In-game checks

- Save your current tile. Check the preview at five tiles diagonally, at six
  tiles and on a different floor. Test the exact tile with a radius of zero.
- Select a nearby banker and pick an inventory item. Check that selecting it
  does not use it. Walk across the threshold and verify the menu changes.
- Import the basket example. With logs in the basket, check Fill two tiles
  from a bank and Empty three tiles away. Repeat with both forms and with Shift.
- Export a rule, preview it in Import, and cancel. Reopen the client to check
  that the original list and labels persist.

Licensed under [BSD 2-Clause](LICENSE). See [third-party notices](THIRD-PARTY-NOTICES.md).
