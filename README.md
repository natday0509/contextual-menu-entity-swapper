# Contextual Menu Entity Swapper

Change what left-click does on an inventory item, ground item or NPC as you move around the world or open your bank. You choose the action and make the click.

## One log basket, two left clicks

Two **Bank distance** rules change what happens when you click the same log basket. Turn on the eye beside the **Fill** rule to see its range.

**Within two tiles, left-click fills the basket.** The green tiles mark the edge of the range. The white outline marks the bank booth.

![The player stands inside the green tile boundary next to the booth. The inventory tooltip reads Fill Open log basket.](docs/log-basket-near-bank.png)

**Three tiles away, left-click empties it.** Step outside the boundary and the tiles turn amber. Walk back inside and **Fill** returns.

![The player stands one tile beyond the amber boundary. The same basket now shows Empty.](docs/log-basket-away-from-bank.png)

**Try it yourself.** Copy [the log basket rules](examples/log-basket.json), open the orange and green arrows in the RuneLite sidebar and click the green down arrow. Paste the text, select **Preview** and confirm. The four rules cover both the open and closed basket, just like [Contextual Log Basket](https://github.com/natday0509/contexual-log-basket).

<details>
<summary>See the two rules for the closed basket</summary>

| Within two tiles of a bank | Three or more tiles away |
| --- | --- |
| <img src="docs/fill.png" alt="Bank distance under three tiles with Fill first" width="244"> | <img src="docs/empty.png" alt="Bank distance over two tiles with Empty first" width="244"> |

</details>

## Make your first rule

1. Click the green **+** and name your rule. Leave the name blank to use the item or NPC name and the first action.
2. Stand on the tile you want to mark. Leave **When** on **Location**, click **Use current tile** and choose a radius. The default is five tiles.
3. Under **Change menu for**, select an item from your backpack. You can also enter an ID and click **Load**, or use **Pick from game** to click an item or NPC without using it.
4. Move the action you want to the top with the arrows and click **Save rule**. Walk across the boundary to try it.

<img src="docs/location-card.png" alt="Location condition set to within five tiles of a marked tile" width="244"> <img src="docs/inventory-card.png" alt="Log basket selected from the inventory list" width="244">

## Choose when a rule applies

| When | What the rule checks |
| --- | --- |
| **Location** | Your distance from a saved tile on the same floor. Use **Within 0** for that exact tile or **Within 5** for an 11×11 square. |
| **Distance** | The nearest matching **NPC**, **Object** or **Ground item**. For example, choose a banker, a tree or a pile of logs. |
| **Banking** | Whether the full bank interface is **open** or **closed**. Applies to backpack items. |
| **Bank distance** | The nearest banker, bank booth or usable bank chest. Deposit boxes and closed chests don't count. |

**Distance** lets you choose what to measure separately from the menu you want to change. For example, pick a banker as the reference and your log basket as the item. Choose from **Nearby**, click **Pick reference** in game or enter an ID and press **Find**. The rule follows the nearest match as you move.

<img src="docs/distance-card.png" alt="Distance to the nearest banker NPC with a three-tile threshold" width="244">

**Show range in game** draws the boundary. Green means the condition matches and amber means it doesn't. The eye on a saved rule toggles its preview. The white outline marks the tile or entity.

**Within** includes the boundary. **Under** and **Over** exclude it. **Equal** matches exactly. Diagonal steps count as one tile. If no matching entity is in range, **Over** applies. Locations support 0–104 tiles and nearby entities support 0–20.

## Change clicks while banking

Give one inventory item two **Banking** rules. Set **Bank open** to **Deposit-All** and **Bank closed** to **Fill** on a log basket. You can switch between them without moving a tile.

For item-specific deposit options, open the bank with the item in your backpack and press **Load**. The rule changes the backpack menu only. Bank storage slots, equipment and deposit boxes are separate interfaces.

<img src="docs/bank-rules.png" alt="Two named backpack rules for the open and closed bank" width="244">

## Organise and share rules

<img src="docs/rules.png" alt="Searchable rules with priority, preview, export and delete controls" width="244">

- **Click a name** to see the condition and action order. Search by name, action or ID. The first two toolbar icons expand and collapse all cards.
- **Move rules with the arrows.** The first matching rule wins. Put specific rules above general ones.
- **Edit** renames or changes a rule. The red **×** asks for confirmation before deleting it.
- **Export** copies one rule from a card or the entire list from the toolbar. Location rules include coordinates.
- **Import** previews shared rules before you add them. Check the IDs and left clicks, especially actions such as **Drop**. Imports go below your existing rules. Each RuneLite profile can hold up to 100 rules.

## If a swap doesn't appear

Check the first matching rule and make sure its top action is available. The plugin reorders existing actions, including inventory submenu options. If the chosen action is missing, the menu stays unchanged. For ground items, pick the item in game to see actions beyond **Take**.

Shift-click, selected items and spells, open menus, player actions and blackjacking NPCs are left alone. NPC **Attack** follows your game settings. Other menu swappers can affect the available actions.

[Report an issue](https://github.com/natday0509/contextual-menu-entity-swapper/issues) · [Build and test the development client](DEVELOPMENT.md) · [License](LICENSE) · [Third-party notices](THIRD-PARTY-NOTICES.md)

*The gameplay screenshots show the open log basket. The sidebar previews use sample rules.*
