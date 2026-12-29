package com.contextualmenu;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.util.Text;

/** Read on the client thread. The editor receives only immutable item summaries. */
final class InventoryItems
{
	static final class Choice
	{
		final int id;
		final String name;
		final long quantity;

		Choice(int id, String name, long quantity)
		{
			this.id = id;
			this.name = name;
			this.quantity = quantity;
		}

		@Override
		public String toString()
		{
			return name + " x" + quantity;
		}
	}

	static List<Choice> scan(Client client)
	{
		ItemContainer inventory = client.getItemContainer(InventoryID.INV);
		if (inventory == null)
		{
			return List.of();
		}

		// Keep the first slot for each exact ID, even if two IDs share a name.
		Map<Integer, Long> quantities = new LinkedHashMap<>();
		int count = client.getItemCount();
		for (Item item : inventory.getItems())
		{
			if (item != null && item.getQuantity() > 0 && item.getId() >= 0
				&& item.getId() < count && item.getId() <= 65535)
			{
				quantities.merge(item.getId(), (long) item.getQuantity(), Long::sum);
			}
		}

		List<Choice> choices = new ArrayList<>();
		quantities.forEach((id, quantity) ->
		{
			ItemComposition definition = client.getItemDefinition(id);
			if (definition != null && definition.getName() != null)
			{
				String name = Text.removeTags(definition.getName()).strip();
				if (!name.isEmpty() && !"null".equalsIgnoreCase(name))
				{
					choices.add(new Choice(id, name, quantity));
				}
			}
		});
		return List.copyOf(choices);
	}
}
