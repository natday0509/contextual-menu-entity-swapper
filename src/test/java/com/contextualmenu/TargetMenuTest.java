package com.contextualmenu;

import java.util.Collections;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.ItemComposition;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPCComposition;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.widgets.Widget;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class TargetMenuTest
{
	private static final int BASKET = ItemID.LOG_BASKET_CLOSED;
	private final Client client = mock(Client.class);

	@Before
	public void setUp()
	{
		when(client.getItemCount()).thenReturn(BASKET + 1);
	}

	@Test
	public void rejectsInvalidIdsBeforeReadingDefinitions()
	{
		assertNull(TargetMenu.lookup(client, Rule.Target.ITEM, -1));
		assertNull(TargetMenu.lookup(client, Rule.Target.ITEM, BASKET + 1));
		assertNull(TargetMenu.lookup(client, Rule.Target.NPC, -1));
		verify(client, never()).getItemDefinition(anyInt());
		verify(client, never()).getNpcDefinition(anyInt());
	}

	@Test
	public void itemLookupIncludesUseAndNestedActions()
	{
		ItemComposition item = basket();
		when(item.getSubops()).thenReturn(new String[][]{null, {null, "Empty"}, null, null, null});
		TargetMenu target = TargetMenu.lookup(client, Rule.Target.ITEM, BASKET);

		assertNotNull(target);
		assertEquals(Rule.Target.ITEM, target.target);
		assertEquals(BASKET, target.id);
		assertEquals("Log basket", target.name);
		assertTrue(target.actions.containsAll(List.of("Fill", "Check", "Empty", "Use")));
	}

	@Test
	public void groundLookupDoesNotExposeInventoryActions()
	{
		basket();
		TargetMenu target = TargetMenu.lookup(client, Rule.Target.GROUND_ITEM, BASKET);
		assertNotNull(target);
		assertEquals(List.of("Take"), target.actions);
	}

	@Test
	public void captureCombinesTaggedLiveActionsAndDefinitionForOnlyTheClickedSlot()
	{
		basket();
		MenuEntry clicked = option("<col=ff9040>FILL </col>", 2);
		MenuEntry configure = option("Configure", 2);
		Menu sub = mock(Menu.class);
		when(configure.getSubMenu()).thenReturn(sub);
		MenuEntry empty = option("<col=ff0000>Empty</col>", 2);
		MenuEntry wrongChild = option("Unrelated", 3);
		when(sub.getMenuEntries()).thenReturn(new MenuEntry[]{wrongChild, empty});
		Menu menu = mock(Menu.class);
		when(client.getMenu()).thenReturn(menu);
		MenuEntry wrongSlot = option("Open", 3);
		when(menu.getMenuEntries()).thenReturn(new MenuEntry[]{wrongSlot, configure, clicked});

		TargetMenu target = TargetMenu.capture(client, clicked);
		assertNotNull(target);
		assertEquals(Rule.Target.ITEM, target.target);
		assertEquals(BASKET, target.id);
		assertEquals("Log basket", target.name);
		assertEquals("FILL", target.actions.get(0));
		assertEquals(1, Collections.frequency(target.actions, "FILL"));
		assertTrue(target.actions.containsAll(List.of("Configure", "Empty", "Check")));
		assertFalse(target.actions.contains("Open"));
		assertFalse(target.actions.contains("Fill"));
		assertFalse(target.actions.contains("Unrelated"));
	}

	@Test
	public void npcLookupOmitsAttackAndRejectsBlackjackingTargets()
	{
		NPCComposition npc = mock(NPCComposition.class);
		when(npc.getId()).thenReturn(NpcID.FEUD_BANDIT_TOUGHGUY);
		when(npc.getName()).thenReturn("Bandit");
		when(client.getNpcDefinition(NpcID.FEUD_BANDIT_TOUGHGUY)).thenReturn(npc);
		when(npc.getActions()).thenReturn(new String[]{"Talk-to", "Attack", null, "Pickpocket"});
		TargetMenu target = TargetMenu.lookup(client, Rule.Target.NPC, NpcID.FEUD_BANDIT_TOUGHGUY);
		assertNotNull(target);
		assertTrue(target.actions.containsAll(List.of("Talk-to", "Pickpocket")));
		assertFalse(target.actions.contains("Attack"));

		when(npc.getActions()).thenReturn(new String[]{"Talk-to", "Knock-out", "Pickpocket"});
		assertNull(TargetMenu.lookup(client, Rule.Target.NPC, NpcID.FEUD_BANDIT_TOUGHGUY));
	}

	@Test
	public void lookupUsesCurrentlyVisibleNpcForm()
	{
		NPCComposition base = mock(NPCComposition.class);
		NPCComposition visible = mock(NPCComposition.class);
		when(client.getNpcDefinition(NpcID.BANKER1)).thenReturn(base);
		when(base.getConfigs()).thenReturn(new int[]{NpcID.BANKER2});
		when(base.transform()).thenReturn(visible);
		when(visible.getId()).thenReturn(NpcID.BANKER2);
		when(visible.getName()).thenReturn("Banker");
		when(visible.getActions()).thenReturn(new String[]{"Bank", "Talk-to"});
		TargetMenu result = TargetMenu.lookup(client, Rule.Target.NPC, NpcID.BANKER1);
		assertEquals(NpcID.BANKER2, result.id);
		assertEquals(List.of("Bank", "Talk-to"), result.actions);
	}

	@Test
	public void bankOptionsComeFromTheMatchingBackpackChildIncludingItsSubmenus()
	{
		basket();
		Widget bank = mock(Widget.class);
		Widget inventory = mock(Widget.class);
		Widget unrelated = mock(Widget.class);
		Widget item = mock(Widget.class);
		when(client.getWidget(InterfaceID.Bankmain.UNIVERSE)).thenReturn(bank);
		when(client.getWidget(InterfaceID.Bankside.ITEMS)).thenReturn(inventory);
		when(inventory.getDynamicChildren()).thenReturn(new Widget[]{null, unrelated, item});
		when(unrelated.getItemId()).thenReturn(ItemID.LOGS);
		when(unrelated.getActions()).thenReturn(new String[]{"Light"});
		when(item.getItemId()).thenReturn(BASKET);
		when(item.getActions()).thenReturn(new String[]{null, "Deposit-1", "Deposit-1", "Deposit-All", "Examine"});
		when(item.getSubOps()).thenReturn(new String[][]{null, {null, "<col=ffffff>Empty</col>"}});
		TargetMenu open = TargetMenu.banking(client, BASKET, Rule.BankState.OPEN);
		assertEquals(List.of("Deposit-1", "Deposit-All", "Empty"), open.actions);
		TargetMenu closed = TargetMenu.banking(client, BASKET, Rule.BankState.CLOSED);
		assertTrue(closed.actions.contains("Fill"));
		assertFalse(closed.actions.contains("Deposit-All"));
	}

	@Test
	public void pickerUsesDesiredBankStateEvenWhenPlayerIsInTheOppositeState()
	{
		basket();
		MenuEntry entry = option("Drop", 2);
		TargetMenu open = TargetMenu.capture(client, entry, Rule.BankState.OPEN);
		assertTrue(open.actions.containsAll(List.of("Deposit-1", "Deposit-All", "Deposit-X")));
		assertFalse(open.actions.contains("Drop"));
		when(entry.getParam1()).thenReturn(InterfaceID.Bankside.ITEMS);
		when(entry.getOption()).thenReturn("Deposit-1");
		TargetMenu closed = TargetMenu.capture(client, entry, Rule.BankState.CLOSED);
		assertTrue(closed.actions.contains("Fill"));
		assertFalse(closed.actions.contains("Deposit-1"));
	}

	private ItemComposition basket()
	{
		ItemComposition item = mock(ItemComposition.class);
		when(client.getItemDefinition(BASKET)).thenReturn(item);
		when(item.getId()).thenReturn(BASKET);
		when(item.getName()).thenReturn("Log basket");
		when(item.getInventoryActions()).thenReturn(new String[]{"Fill", "Check", null, null, "Drop"});
		return item;
	}

	private MenuEntry option(String text, int slot)
	{
		MenuEntry entry = mock(MenuEntry.class);
		when(entry.getType()).thenReturn(MenuAction.CC_OP);
		when(entry.getOption()).thenReturn(text);
		when(entry.getTarget()).thenReturn("<col=ff9040>Log basket</col>");
		when(entry.getItemId()).thenReturn(BASKET);
		when(entry.getParam0()).thenReturn(slot);
		when(entry.getParam1()).thenReturn(InterfaceID.Inventory.ITEMS);
		return entry;
	}
}
