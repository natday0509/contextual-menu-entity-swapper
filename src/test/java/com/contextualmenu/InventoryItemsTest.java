package com.contextualmenu;

import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import org.junit.Before;
import org.junit.Test;

import static com.contextualmenu.InventoryItems.Choice;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class InventoryItemsTest
{
	private final Client client = mock(Client.class);
	private final ItemContainer inventory = mock(ItemContainer.class);

	@Before
	public void setUp()
	{
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inventory);
		when(client.getItemCount()).thenReturn(ItemID.LOG_BASKET_OPEN + 1);
	}

	@Test
	public void keepsFirstSlotOrderAndCombinesOnlyMatchingIds()
	{
		name(ItemID.LOG_BASKET_OPEN, "<col=ff0000>Log basket</col>");
		name(ItemID.LOG_BASKET_CLOSED, "Log basket");
		name(ItemID.LOGS, "Logs");
		when(inventory.getItems()).thenReturn(new Item[]{
			new Item(ItemID.LOG_BASKET_OPEN, 1), new Item(ItemID.LOGS, 1),
			new Item(-1, 0), new Item(ItemID.LOG_BASKET_CLOSED, 1), new Item(ItemID.LOGS, 1)
		});

		List<Choice> items = InventoryItems.scan(client);
		assertEquals(3, items.size());
		assertEquals(ItemID.LOG_BASKET_OPEN, items.get(0).id);
		assertEquals("Log basket", items.get(0).name);
		assertEquals(ItemID.LOGS, items.get(1).id);
		assertEquals(2L, items.get(1).quantity);
		assertEquals("Logs x2", items.get(1).toString());
		assertEquals(ItemID.LOG_BASKET_CLOSED, items.get(2).id);
		assertEquals(1L, items.get(2).quantity);
		verify(client).getItemDefinition(ItemID.LOGS);
	}

	@Test
	public void snapshotsAreImmutableAndTotalsUseLongs()
	{
		name(ItemID.COINS, "Coins");
		Item[] slots = {new Item(ItemID.COINS, Integer.MAX_VALUE), new Item(ItemID.COINS, 1)};
		when(inventory.getItems()).thenReturn(slots);
		List<Choice> first = InventoryItems.scan(client);
		slots[0] = new Item(-1, 0);

		assertEquals(2147483648L, first.get(0).quantity);
		assertEquals(1L, InventoryItems.scan(client).get(0).quantity);
		assertThrows(UnsupportedOperationException.class, first::clear);
	}

	@Test
	public void ignoresEmptySlotsUnavailableDefinitionsAndMissingInventory()
	{
		int unavailableId = ItemID.LOG_BASKET_OPEN + 1;
		name(ItemID.SHARK, "null");
		name(ItemID.TINDERBOX, "<col=ffff00>  </col>");
		when(inventory.getItems()).thenReturn(new Item[]{
			null, new Item(-1, 1), new Item(ItemID.COINS, 0), new Item(unavailableId, 1),
			new Item(ItemID.LOGS, 1), new Item(ItemID.SHARK, 1), new Item(ItemID.TINDERBOX, 1)
		});
		assertTrue(InventoryItems.scan(client).isEmpty());
		verify(client, never()).getItemDefinition(-1);
		verify(client, never()).getItemDefinition(ItemID.COINS);
		verify(client, never()).getItemDefinition(unavailableId);

		when(client.getItemContainer(InventoryID.INV)).thenReturn(null);
		assertTrue(InventoryItems.scan(client).isEmpty());
	}

	private void name(int id, String name)
	{
		ItemComposition definition = mock(ItemComposition.class);
		when(client.getItemDefinition(id)).thenReturn(definition);
		when(definition.getName()).thenReturn(name);
	}
}
