package com.contextualmenu;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;

/** Inventory refreshes must not replace a saved choice or reset a user's action order. */
final class InventoryDropdown extends JComboBox<Object>
{
	private final EntityLookup lookup;
	private int revision;
	private int selectedId = -1;
	private boolean updating;

	InventoryDropdown(EntityLookup lookup, IntConsumer onSelect)
	{
		this.lookup = lookup;
		addActionListener(event ->
		{
			if (!updating && getSelectedItem() instanceof InventoryItems.Choice)
			{
				InventoryItems.Choice item = (InventoryItems.Choice) getSelectedItem();
				onSelect.accept(item.id);
			}
		});
	}

	void reload()
	{
		int request = ++revision;
		lookup.inventory(items ->
		{
			if (request == revision)
			{
				updateItems(items);
			}
		});
	}

	private void updateItems(List<InventoryItems.Choice> items)
	{
		DefaultComboBoxModel<Object> model = new DefaultComboBoxModel<>();
		model.addElement(items == null ? "Log in to see inventory" : items.isEmpty() ? "Inventory empty" : "Choose from inventory...");
		if (items != null)
		{
			Set<String> names = new HashSet<>();
			Set<String> duplicates = new HashSet<>();
			for (InventoryItems.Choice item : items)
			{
				if (!names.add(item.name))
				{
					duplicates.add(item.name);
				}
			}
			for (InventoryItems.Choice item : items)
			{
				model.addElement(duplicates.contains(item.name)
					? new InventoryItems.Choice(item.id, item.name + " #" + item.id, item.quantity) : item);
			}
		}
		updating = true;
		setModel(model);
		setEnabled(model.getSize() > 1);
		select(selectedId);
	}

	void select(int id)
	{
		selectedId = id;
		int index = 0;
		for (int i = 1; i < getItemCount(); i++)
		{
			if (((InventoryItems.Choice) getItemAt(i)).id == id)
			{
				index = i;
				break;
			}
		}
		updating = true;
		try
		{
			if (getItemCount() > 0)
			{
				setSelectedIndex(index);
			}
		}
		finally
		{
			updating = false;
		}
	}
}
