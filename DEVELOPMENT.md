# Build and test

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

## In-game checks

- Save your current tile. Check the preview at five tiles diagonally, at six
  tiles and on a different floor. Test the exact tile with a radius of zero.
- Open **When** and check the four choices. **Location** defaults to **Within 5**.
  Under **Distance**, select a nearby NPC, an object and a ground item in turn.
  Pick an inventory item and check that selecting it does not use it. Walk across
  the threshold and verify the menu changes.
- Open a saved rule made with the old exact-target condition. It keeps its
  original behaviour until you select **Change** and save a new condition.
- Import the basket example. With logs in the basket, check Fill two tiles
  from a bank and Empty three tiles away. Repeat with both forms and with Shift.
- Name two banking rules for the same item. Check its left click with the bank
  open and closed without moving. Rename one, then use **×** on its collapsed
  card to check both cancelling and confirming deletion.
- Export a rule, preview it in Import, and cancel. Reopen the client to check
  that the original list and labels persist.

## Editor examples

<img src="docs/location.png" alt="Saved location" width="225"> <img src="docs/editor.png" alt="Distance to the nearest banker" width="225"> <img src="docs/banking.png" alt="Bank open" width="225">

Licensed under [BSD 2-Clause](LICENSE). See [third-party notices](THIRD-PARTY-NOTICES.md).
