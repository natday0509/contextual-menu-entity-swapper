package com.contextualmenu;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.util.Text;
import static com.contextualmenu.Rule.Target;

final class MenuSwapper
{
	private final Client client;
	private final NearestDistance nearest;

	MenuSwapper(Client client)
	{
		this(client, new NearestDistance(client));
	}

	MenuSwapper(Client client, NearestDistance nearest)
	{
		this.client = client;
		this.nearest = nearest;
	}

	void apply(List<Rule> rules)
	{
		if (rules.isEmpty())
		{
			return;
		}
		Menu menu = client.getMenu();
		MenuEntry[] entries = menu.getMenuEntries();
		if (entries.length == 0)
		{
			return;
		}

		MenuEntry top = entries[entries.length - 1];
		Target target = targetOf(top);
		if (target == null)
		{
			return;
		}
		int id = idOf(top, target);
		for (Rule rule : rules)
		{
			if (rule.target != target || rule.id != id)
			{
				continue;
			}
			if (matches(top, rule))
			{
				reorder(menu, entries, top, rule);
				return;
			}
		}
	}

	private boolean matches(MenuEntry entry, Rule rule)
	{
		if (rule.reference == Rule.Reference.BANKING)
		{
			boolean open = BankInventory.isOpen(client);
			return (rule.bankState == Rule.BankState.OPEN) == open
				&& entry.getParam1() == (open ? InterfaceID.Bankside.ITEMS : InterfaceID.Inventory.ITEMS);
		}
		int distance = distanceTo(entry, rule);
		return distance >= 0 && rule.comparison.matches(distance, rule.tiles);
	}

	private int distanceTo(MenuEntry entry, Rule rule)
	{
		Player player = client.getLocalPlayer();
		if (rule.reference == Rule.Reference.TILE)
		{
			int distance = WorldPoint.fromCoord(rule.referenceId).distanceTo(player.getWorldLocation());
			return distance == Integer.MAX_VALUE ? -1 : distance;
		}
		if (rule.reference != Rule.Reference.TARGET)
		{
			return nearest.measure(player, rule.reference, rule.referenceId, rule.tiles);
		}
		switch (rule.target)
		{
			case NPC:
				NPC npc = entry.getNpc();
				if (npc.getWorldView() != player.getWorldView())
				{
					return -1;
				}
				int distance = npc.getWorldArea().distanceTo(player.getWorldLocation());
				return distance == Integer.MAX_VALUE ? -1 : distance;
			case GROUND_ITEM:
				if (entry.getWorldViewId() != player.getWorldView().getId())
				{
					return -1;
				}
				LocalPoint point = player.getLocalLocation();
				return Math.max(Math.abs(entry.getParam0() - point.getSceneX()),
					Math.abs(entry.getParam1() - point.getSceneY()));
			default:
				return -1;
		}
	}

	static Target targetOf(MenuEntry entry)
	{
		switch (entry.getType())
		{
			case CC_OP:
			case CC_OP_LOW_PRIORITY:
			case WIDGET_TARGET:
				int widget = entry.getParam1();
				return (widget == InterfaceID.Inventory.ITEMS || widget == InterfaceID.Bankside.ITEMS)
					&& entry.getItemId() >= 0 ? Target.ITEM : null;
			case NPC_FIRST_OPTION:
			case NPC_SECOND_OPTION:
			case NPC_THIRD_OPTION:
			case NPC_FOURTH_OPTION:
			case NPC_FIFTH_OPTION:
				return entry.getNpc() == null ? null : Target.NPC;
			case GROUND_ITEM_FIRST_OPTION:
			case GROUND_ITEM_SECOND_OPTION:
			case GROUND_ITEM_THIRD_OPTION:
			case GROUND_ITEM_FOURTH_OPTION:
			case GROUND_ITEM_FIFTH_OPTION:
				return Target.GROUND_ITEM;
			default:
				return null;
		}
	}

	static int idOf(MenuEntry entry, Target target)
	{
		switch (target)
		{
			case NPC:
				NPCComposition definition = entry.getNpc().getTransformedComposition();
				return definition == null || isBlackjackTarget(definition) ? -1 : definition.getId();
			case GROUND_ITEM:
				return entry.getIdentifier();
			default:
				return entry.getItemId();
		}
	}

	static boolean isBlackjackTarget(NPCComposition npc)
	{
		String[] actions = npc.getActions();
		if (actions != null)
		{
			for (String action : actions)
			{
				if ("Knock-out".equalsIgnoreCase(action))
				{
					return true;
				}
			}
		}
		return false;
	}

	static boolean sameTarget(MenuEntry entry, MenuEntry top, Target target)
	{
		if (targetOf(entry) != target || entry.getWorldViewId() != top.getWorldViewId())
		{
			return false;
		}
		if (target == Target.NPC)
		{
			return entry.getNpc() == top.getNpc();
		}
		return entry.getParam0() == top.getParam0() && entry.getParam1() == top.getParam1()
			&& idOf(entry, target) == idOf(top, target);
	}

	private static void reorder(Menu menu, MenuEntry[] entries, MenuEntry top, Rule rule)
	{
		// RuneLite stores the left click last. Sort only this target's slots.
		List<Integer> slots = new ArrayList<>();
		List<MenuEntry> actions = new ArrayList<>();
		for (int i = entries.length - 1; i >= 0; i--)
		{
			MenuEntry entry = entries[i];
			if (sameTarget(entry, top, rule.target))
			{
				if (rule.target == Target.NPC && "Knock-out".equalsIgnoreCase(Text.removeTags(entry.getOption()).trim()))
				{
					return;
				}
				slots.add(i);
				actions.add(entry);
			}
		}
		String first = rule.actions.get(0);
		if (rule.target == Target.NPC && "Attack".equalsIgnoreCase(first))
		{
			return;
		}
		actions.sort(Comparator.comparingInt(entry -> rank(entry, rule)));
		MenuEntry chosen = actions.get(0);
		MenuEntry child = null;
		if (rank(chosen, rule) != 0)
		{
			// A missing primary must never fall through to an action like Drop.
			if (rule.target == Target.ITEM)
			{
				for (MenuEntry parent : actions)
				{
					child = findChild(parent.getSubMenu(), top, first);
					if (child != null)
					{
						break;
					}
				}
			}
			if (child == null || child.isDeprioritized())
			{
				return;
			}
		}
		else if (chosen.isDeprioritized())
		{
			return;
		}
		boolean changed = false;
		for (int i = 0; i < slots.size(); i++)
		{
			int index = slots.get(i);
			changed |= entries[index] != actions.get(i);
			entries[index] = actions.get(i);
		}
		if (child == null && chosen.getType() == MenuAction.CC_OP_LOW_PRIORITY)
		{
			chosen.setType(MenuAction.CC_OP);
			changed = true;
		}
		if (changed)
		{
			menu.setMenuEntries(entries);
		}
		if (child != null)
		{
			promoteChild(menu, child);
		}
	}

	private static int rank(MenuEntry entry, Rule rule)
	{
		String option = Text.removeTags(entry.getOption()).trim();
		for (int i = 0; i < rule.actions.size(); i++)
		{
			if (rule.actions.get(i).equalsIgnoreCase(option))
			{
				return i;
			}
		}
		return Integer.MAX_VALUE;
	}

	private static MenuEntry findChild(Menu sub, MenuEntry top, String option)
	{
		if (sub == null)
		{
			return null;
		}
		for (MenuEntry entry : sub.getMenuEntries())
		{
			if (!sameTarget(entry, top, Target.ITEM))
			{
				continue;
			}
			if (option.equalsIgnoreCase(Text.removeTags(entry.getOption()).trim()))
			{
				return entry;
			}
			MenuEntry child = findChild(entry.getSubMenu(), top, option);
			if (child != null)
			{
				return child;
			}
		}
		return null;
	}

	// RuneLite cannot reparent a child. Mirror its existing game action at the root.
	private static void promoteChild(Menu menu, MenuEntry child)
	{
		menu.createMenuEntry(-1)
			.setOption(child.getOption()).setTarget(child.getTarget())
			.setIdentifier(child.getIdentifier()).setType(child.getType() == MenuAction.CC_OP_LOW_PRIORITY ? MenuAction.CC_OP : child.getType())
			.setParam0(child.getParam0()).setParam1(child.getParam1())
			.setItemId(child.getItemId()).setWorldViewId(child.getWorldViewId())
			.onClick(child.onClick());
	}
}
