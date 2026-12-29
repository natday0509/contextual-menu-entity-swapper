package com.contextualmenu;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import net.runelite.api.Client;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.widgets.Widget;
import org.junit.Before;
import org.junit.Test;

import static com.contextualmenu.Rule.Comparison.EQUAL;
import static com.contextualmenu.Rule.Comparison.OVER;
import static com.contextualmenu.Rule.Comparison.UNDER;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class MenuSwapperTest
{
	private final Client client = mock(Client.class);
	private final Menu menu = mock(Menu.class);
	private final WorldView world = mock(WorldView.class);
	private final Player player = mock(Player.class);
	private MenuSwapper swapper;

	@Before
	public void setUp()
	{
		when(client.getMenu()).thenReturn(menu);
		when(client.getLocalPlayer()).thenReturn(player);
		when(world.getId()).thenReturn(WorldView.TOPLEVEL);
		when(player.getWorldView()).thenReturn(world);
		LocalPoint local = LocalPoint.fromScene(10, 10, world);
		when(player.getLocalLocation()).thenReturn(local);
		when(player.getWorldLocation()).thenReturn(new WorldPoint(10, 10, 0));
		swapper = new MenuSwapper(client);
	}

	@Test
	public void ordersOnlyTheHoveredTransformedNpcAtItsDiagonalFootprintBoundary()
	{
		NPC banker = npc(41, "Talk-to", "Bank", "Collect");
		MenuEntry talk = action(banker, MenuAction.NPC_FIRST_OPTION, "Talk-to");
		MenuEntry bank = action(banker, MenuAction.NPC_SECOND_OPTION, "Bank");
		MenuEntry collect = action(banker, MenuAction.NPC_THIRD_OPTION, "Collect");
		MenuEntry other = action(npc(42, "Bank"), MenuAction.NPC_SECOND_OPTION, "Bank");
		MenuEntry walk = mock(MenuEntry.class);
		when(walk.getType()).thenReturn(MenuAction.WALK);
		show(walk, collect, other, bank, talk);

		swapper.apply(List.of(rule(UNDER, 2, "Collect"), rule(OVER, 2, "Collect")));
		verifyUnchanged();
		swapper.apply(List.of(rule(EQUAL, 2, "Bank", "Collect", "Talk-to")));
		verify(menu).setMenuEntries(new MenuEntry[]{walk, talk, other, collect, bank});
	}

	@Test
	public void missingPrimaryDoesNotFallBackToAnotherActionOrAnotherNpc()
	{
		NPC banker = npc(41, "Talk-to", "Bank", "Collect");
		show(action(npc(42, "Bank"), MenuAction.NPC_SECOND_OPTION, "Bank"),
			action(banker, MenuAction.NPC_THIRD_OPTION, "Collect"),
			action(banker, MenuAction.NPC_FIRST_OPTION, "Talk-to"));

		swapper.apply(List.of(rule(UNDER, 3, "Bank", "Collect", "Talk-to")));
		verifyUnchanged();
	}

	@Test
	public void doesNotPromoteAttack()
	{
		NPC npc = npc(41, "Talk-to", "Attack");
		show(action(npc, MenuAction.NPC_SECOND_OPTION, "Attack"),
			action(npc, MenuAction.NPC_FIRST_OPTION, "Talk-to"));
		swapper.apply(List.of(rule(OVER, 1, "Attack", "Talk-to")));
		verifyUnchanged();
	}

	@Test
	public void doesNotChangeBlackjackingMenus()
	{
		NPC npc = npc(41, "Talk-to", "Pickpocket", "Knock-out");
		show(action(npc, MenuAction.NPC_THIRD_OPTION, "Knock-out"),
			action(npc, MenuAction.NPC_SECOND_OPTION, "Pickpocket"),
			action(npc, MenuAction.NPC_FIRST_OPTION, "Talk-to"));
		swapper.apply(List.of(rule(EQUAL, 2, "Pickpocket", "Talk-to")));
		verifyUnchanged();
	}

	@Test
	public void promotesOnlyTheMatchingSlotsRealSubmenuActionOutsideBankRange()
	{
		@SuppressWarnings("unchecked")
		IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
		when(npcs.iterator()).thenReturn(Collections.emptyIterator());
		when(world.npcs()).thenAnswer(call -> npcs);
		Scene scene = mock(Scene.class);
		when(world.getScene()).thenReturn(scene);
		when(scene.getTiles()).thenReturn(new Tile[4][20][20]);

		MenuEntry fill = basket("Fill", 3, InterfaceID.Inventory.ITEMS);
		MenuEntry check = basket("Check", 3, InterfaceID.Inventory.ITEMS);
		MenuEntry empty = basket("Empty", 3, InterfaceID.Inventory.ITEMS);
		Consumer<MenuEntry> callback = entry -> {};
		when(empty.onClick()).thenReturn(callback);
		when(empty.getIdentifier()).thenReturn(12345);
		when(empty.getType()).thenReturn(MenuAction.CC_OP_LOW_PRIORITY);
		Menu submenu = mock(Menu.class);
		when(check.getSubMenu()).thenReturn(submenu);
		when(submenu.getMenuEntries()).thenReturn(new MenuEntry[]{empty});
		MenuEntry promoted = mock(MenuEntry.class, RETURNS_SELF);
		when(menu.createMenuEntry(-1)).thenReturn(promoted);
		MenuEntry bank = basket("Empty", 3, InterfaceID.Bankside.ITEMS);
		MenuEntry other = basket("Empty", 4, InterfaceID.Inventory.ITEMS);
		show(bank, other, check, fill);

		swapper.apply(List.of(new Rule(Rule.Target.ITEM, ItemID.LOG_BASKET_CLOSED, "Log basket",
			OVER, 2, List.of("Empty", "Check", "Fill"))));

		verify(menu).setMenuEntries(new MenuEntry[]{bank, other, fill, check});
		verify(promoted).setType(MenuAction.CC_OP);
		verify(promoted).setOption("Empty");
		verify(promoted).setTarget("Log basket");
		verify(promoted).setIdentifier(12345);
		verify(promoted).setItemId(ItemID.LOG_BASKET_CLOSED);
		verify(promoted).setParam0(3);
		verify(promoted).setParam1(InterfaceID.Inventory.ITEMS);
		verify(promoted).setWorldViewId(WorldView.TOPLEVEL);
		verify(promoted).onClick(callback);
	}

	@Test
	public void groundItemRulesUseTheHoveredTileOnly()
	{
		MenuEntry take = logs("Take", 12, MenuAction.GROUND_ITEM_THIRD_OPTION);
		MenuEntry light = logs("Light", 12, MenuAction.GROUND_ITEM_FIRST_OPTION);
		MenuEntry other = logs("Light", 11, MenuAction.GROUND_ITEM_FIRST_OPTION);
		show(other, light, take);
		swapper.apply(List.of(new Rule(Rule.Target.GROUND_ITEM, ItemID.LOGS, "Logs",
			EQUAL, 2, List.of("Light", "Take"))));
		verify(menu).setMenuEntries(new MenuEntry[]{other, take, light});
	}

	@Test
	public void openingAndClosingTheBankChangesTheSameItemsDefaultWithoutMoving()
	{
		List<Rule> rules = List.of(banking(Rule.BankState.OPEN, "Deposit-All"), banking(Rule.BankState.CLOSED, "Fill"));
		MenuEntry fill = basket("Fill", 3, InterfaceID.Inventory.ITEMS);
		MenuEntry check = basket("Check", 3, InterfaceID.Inventory.ITEMS);
		show(fill, check);
		swapper.apply(rules); // No bank widget yet.
		verify(menu).setMenuEntries(new MenuEntry[]{check, fill});

		Widget bank = mock(Widget.class);
		when(client.getWidget(InterfaceID.Bankmain.UNIVERSE)).thenReturn(bank);
		MenuEntry all = basket("Deposit-All", 3, InterfaceID.Bankside.ITEMS);
		MenuEntry one = basket("Deposit-1", 3, InterfaceID.Bankside.ITEMS);
		show(all, one);
		swapper.apply(rules);
		verify(menu).setMenuEntries(new MenuEntry[]{one, all});

		when(bank.isHidden()).thenReturn(true);
		show(fill, check);
		swapper.apply(rules);
		verify(menu, times(2)).setMenuEntries(new MenuEntry[]{check, fill});
		verify(world, never()).npcs();
		verify(world, never()).getScene();
		verify(player, never()).getWorldLocation();
	}

	@Test
	public void bankingRequiresTheCorrectInventoryWidgetForTheCurrentState()
	{
		List<Rule> rules = List.of(banking(Rule.BankState.OPEN, "Fill"), banking(Rule.BankState.CLOSED, "Fill"));
		show(basket("Fill", 3, InterfaceID.Bankside.ITEMS), basket("Check", 3, InterfaceID.Bankside.ITEMS));
		swapper.apply(rules);
		Widget bank = mock(Widget.class);
		when(client.getWidget(InterfaceID.Bankmain.UNIVERSE)).thenReturn(bank);
		for (int widget : new int[]{InterfaceID.Inventory.ITEMS, InterfaceID.Bankmain.ITEMS,
			InterfaceID.Bankside.LOOTINGBAG_ITEMS})
		{
			show(basket("Fill", 3, widget), basket("Check", 3, widget));
			swapper.apply(rules);
		}
		verifyUnchanged();
	}

	@Test
	public void depositXNeverSubstitutesForAMissingCustomAmountOrViceVersa()
	{
		Widget bank = mock(Widget.class);
		when(client.getWidget(InterfaceID.Bankmain.UNIVERSE)).thenReturn(bank);
		MenuEntry one = basket("Deposit-1", 3, InterfaceID.Bankside.ITEMS);
		MenuEntry amount = basket("Deposit-37", 3, InterfaceID.Bankside.ITEMS);
		MenuEntry prompt = basket("Deposit-X", 3, InterfaceID.Bankside.ITEMS);
		show(amount, one);
		swapper.apply(List.of(banking(Rule.BankState.OPEN, "Deposit-X", "Deposit-37")));
		show(prompt, one);
		swapper.apply(List.of(banking(Rule.BankState.OPEN, "Deposit-37", "Deposit-X")));
		verifyUnchanged();

		show(amount, prompt, one);
		swapper.apply(List.of(banking(Rule.BankState.OPEN, "Deposit-37", "Deposit-X")));
		verify(menu).setMenuEntries(new MenuEntry[]{one, prompt, amount});
	}

	private Rule banking(Rule.BankState state, String... options)
	{
		return Rule.banking(ItemID.LOG_BASKET_CLOSED, "Log basket", List.of(options), "Basket", state);
	}

	@Test
	public void savedLocationSwapsAtFiveTilesButNotSixOrAnotherPlane()
	{
		MenuEntry fill = basket("Fill", 1, InterfaceID.Inventory.ITEMS);
		MenuEntry empty = basket("Empty", 1, InterfaceID.Inventory.ITEMS);
		ReferenceEntity ref = ReferenceEntity.tile(new WorldPoint(15, 15, 0));
		Rule rule = new Rule(Rule.Target.ITEM, ItemID.LOG_BASKET_CLOSED, "Log basket",
			Rule.Comparison.WITHIN, 5, List.of("Fill", "Empty"), "Here", ref.type, ref.id, ref.name);
		show(fill, empty);
		when(player.getWorldLocation()).thenReturn(new WorldPoint(9, 10, 0), new WorldPoint(15, 15, 1),
			new WorldPoint(10, 10, 0));
		swapper.apply(List.of(rule));
		swapper.apply(List.of(rule));
		verifyUnchanged();
		swapper.apply(List.of(rule));
		verify(menu).setMenuEntries(new MenuEntry[]{empty, fill});
	}

	@Test
	public void npcDistanceControlsInventoryItemAndUsesFirstMatchingRule()
	{
		@SuppressWarnings("unchecked")
		IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
		NPC banker = npc(12, "Bank");
		when(npcs.iterator()).thenReturn(List.of(banker).iterator());
		when(world.npcs()).thenAnswer(call -> npcs);
		MenuEntry fill = basket("Fill", 3, InterfaceID.Inventory.ITEMS);
		MenuEntry empty = basket("Empty", 3, InterfaceID.Inventory.ITEMS);
		when(empty.getType()).thenReturn(MenuAction.CC_OP_LOW_PRIORITY);
		show(empty, fill);
		Rule first = new Rule(Rule.Target.ITEM, ItemID.LOG_BASKET_CLOSED, "Log basket",
			EQUAL, 2, List.of("Empty"), "Near NPC", Rule.Reference.NPC, NpcID.BANKER1, "Banker");
		Rule next = new Rule(Rule.Target.ITEM, ItemID.LOG_BASKET_CLOSED, "Log basket",
			UNDER, 3, List.of("Fill"), "Second", Rule.Reference.NPC, NpcID.BANKER1, "Banker");
		swapper.apply(List.of(first, next));
		verify(menu).setMenuEntries(new MenuEntry[]{fill, empty});
		verify(empty).setType(MenuAction.CC_OP);
	}

	private Rule rule(Rule.Comparison comparison, int tiles, String... options)
	{
		return new Rule(Rule.Target.NPC, NpcID.BANKER1, "Banker", comparison, tiles, List.of(options));
	}

	private NPC npc(int index, String... options)
	{
		NPC npc = mock(NPC.class);
		NPCComposition transformed = mock(NPCComposition.class);
		when(npc.getId()).thenReturn(NpcID.BANKER2);
		when(npc.getIndex()).thenReturn(index);
		when(npc.getTransformedComposition()).thenReturn(transformed);
		when(transformed.getId()).thenReturn(NpcID.BANKER1);
		when(transformed.getActions()).thenReturn(options);
		when(npc.getWorldView()).thenReturn(world);
		when(npc.getWorldArea()).thenReturn(new WorldArea(6, 6, 3, 3, 0));
		return npc;
	}

	private MenuEntry action(NPC npc, MenuAction type, String option)
	{
		MenuEntry entry = mock(MenuEntry.class);
		int index = npc.getIndex();
		when(entry.getIdentifier()).thenReturn(index);
		when(entry.getNpc()).thenReturn(npc);
		when(entry.getType()).thenReturn(type);
		when(entry.getOption()).thenReturn(option);
		return entry;
	}

	private MenuEntry basket(String option, int slot, int widget)
	{
		MenuEntry entry = mock(MenuEntry.class);
		when(entry.getOption()).thenReturn(option);
		when(entry.getTarget()).thenReturn("Log basket");
		when(entry.getType()).thenReturn(MenuAction.CC_OP);
		when(entry.getItemId()).thenReturn(ItemID.LOG_BASKET_CLOSED);
		when(entry.getParam0()).thenReturn(slot);
		when(entry.getParam1()).thenReturn(widget);
		return entry;
	}

	private MenuEntry logs(String option, int x, MenuAction type)
	{
		MenuEntry entry = mock(MenuEntry.class);
		when(entry.getOption()).thenReturn(option);
		when(entry.getType()).thenReturn(type);
		when(entry.getIdentifier()).thenReturn(ItemID.LOGS);
		when(entry.getParam0()).thenReturn(x);
		when(entry.getParam1()).thenReturn(10);
		when(entry.getWorldViewId()).thenReturn(WorldView.TOPLEVEL);
		return entry;
	}

	private void show(MenuEntry... entries)
	{
		when(menu.getMenuEntries()).thenReturn(entries);
	}

	private void verifyUnchanged()
	{
		verify(menu, never()).setMenuEntries(any(MenuEntry[].class));
		verify(menu, never()).createMenuEntry(anyInt());
	}
}
