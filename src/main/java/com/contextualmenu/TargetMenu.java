package com.contextualmenu;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.ItemComposition;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPCComposition;
import net.runelite.client.util.Text;
import static com.contextualmenu.Rule.Target;

/** A snapshot of an entity's options that is safe to hand to Swing. */
final class TargetMenu
{
	final Target target;
	final int id;
	final String name;
	final List<String> actions;

	TargetMenu(Target target, int id, String name, List<String> actions)
	{
		this.target = target;
		this.id = id;
		this.name = name;
		this.actions = List.copyOf(actions);
	}

	static TargetMenu lookup(Client client, Target target, int id)
	{
		return read(client, target, id, null);
	}

	static TargetMenu capture(Client client, MenuEntry clicked)
	{
		Target target = MenuSwapper.targetOf(clicked);
		if (target == null)
		{
			return null;
		}
		return read(client, target, MenuSwapper.idOf(clicked, target), clicked);
	}

	private static TargetMenu read(Client client, Target target, int id, MenuEntry clicked)
	{
		if (id < 0)
		{
			return null;
		}
		Set<String> actions = new LinkedHashSet<>();
		if (clicked != null)
		{
			collect(actions, client.getMenu().getMenuEntries(), clicked, target);
			add(actions, clicked.getOption());
		}

		String name;
		if (target == Target.NPC)
		{
			NPCComposition npc = clicked == null ? client.getNpcDefinition(id) : clicked.getNpc().getTransformedComposition();
			if (clicked == null && npc != null && npc.getConfigs() != null)
			{
				npc = npc.transform();
			}
			if (npc == null || MenuSwapper.isBlackjackTarget(npc)
				|| actions.stream().anyMatch("Knock-out"::equalsIgnoreCase))
			{
				return null;
			}
			id = npc.getId();
			name = npc.getName();
			add(actions, npc.getActions());
			actions.removeIf("Attack"::equalsIgnoreCase);
		}
		else
		{
			if (id >= client.getItemCount())
			{
				return null;
			}
			ItemComposition item = client.getItemDefinition(id);
			if (item == null)
			{
				return null;
			}
			name = item.getName();
			if (target == Target.ITEM)
			{
				String[] options = item.getInventoryActions();
				if (options != null)
				{
					for (int i = 0; i < options.length; i++)
					{
						if (i == 3)
						{
							add(actions, "Use");
						}
						add(actions, options[i]);
					}
				}
				add(actions, "Use");
				String[][] subops = item.getSubops();
				if (subops != null)
				{
					for (String[] sub : subops)
					{
						add(actions, sub);
					}
				}
			}
			else if (clicked == null)
			{
				// Ground-specific options are only available on the live menu.
				add(actions, "Take");
			}
		}
		if (name == null || name.isBlank() || "null".equalsIgnoreCase(name) || actions.isEmpty())
		{
			return null;
		}
		return new TargetMenu(target, id, Text.removeTags(name), List.copyOf(actions));
	}

	private static void collect(Set<String> actions, MenuEntry[] entries, MenuEntry clicked, Target target)
	{
		for (int i = entries.length - 1; i >= 0; i--)
		{
			MenuEntry entry = entries[i];
			if (MenuSwapper.sameTarget(entry, clicked, target))
			{
				add(actions, entry.getOption());
				if (target == Target.ITEM && entry.getSubMenu() != null)
				{
					collect(actions, entry.getSubMenu().getMenuEntries(), clicked, target);
				}
			}
		}
	}

	private static void add(Set<String> actions, String... options)
	{
		if (options == null)
		{
			return;
		}
		for (String option : options)
		{
			if (option == null)
			{
				continue;
			}
			String text = Text.removeTags(option).trim();
			if (!text.isEmpty() && !"Examine".equalsIgnoreCase(text) && !"Hidden".equalsIgnoreCase(text)
				&& actions.stream().noneMatch(text::equalsIgnoreCase))
			{
				actions.add(text);
			}
		}
	}
}
