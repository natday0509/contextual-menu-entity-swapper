package com.contextualmenu;

import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;

/** The backpack beside the full bank, separate from bank storage and deposit boxes. */
final class BankInventory
{
	private BankInventory()
	{
	}

	static boolean isOpen(Client client)
	{
		Widget bank = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
		return bank != null && !bank.isHidden();
	}

	static Widget findItem(Client client, int id)
	{
		if (!isOpen(client))
		{
			return null;
		}
		Widget inventory = client.getWidget(InterfaceID.Bankside.ITEMS);
		if (inventory == null || inventory.isHidden())
		{
			return null;
		}
		Widget[] children = inventory.getDynamicChildren();
		if (children != null)
		{
			for (Widget child : children)
			{
				if (child != null && child.getItemId() == id && !child.isHidden())
				{
					return child;
				}
			}
		}
		return null;
	}
}
