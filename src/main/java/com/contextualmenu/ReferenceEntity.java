package com.contextualmenu;

import net.runelite.api.Client;
import net.runelite.api.ItemComposition;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.util.Text;
import static com.contextualmenu.Rule.Reference;

/** Only a definition is retained. There may be many nearby instances of it. */
final class ReferenceEntity
{
	final Reference type;
	final int id;
	final String name;

	ReferenceEntity(Reference type, int id, String name)
	{
		this.type = type;
		this.id = id;
		this.name = name;
	}

	// WorldPoint.fromCoord uses the game's packed plane, x and y coordinate.
	static ReferenceEntity tile(WorldPoint point)
	{
		int coord = (point.getPlane() << 28) | (point.getX() << 14) | point.getY();
		String label = point.getX() + ", " + point.getY() + " (plane " + point.getPlane() + ")";
		return new ReferenceEntity(Reference.TILE, coord, label);
	}

	static boolean validTile(int coord, String label)
	{
		ReferenceEntity canonical = tile(WorldPoint.fromCoord(coord));
		return coord == canonical.id && canonical.name.equals(label);
	}

	static ReferenceEntity capture(Client client, MenuEntry entry)
	{
		switch (entry.getType())
		{
			case GAME_OBJECT_FIRST_OPTION:
			case GAME_OBJECT_SECOND_OPTION:
			case GAME_OBJECT_THIRD_OPTION:
			case GAME_OBJECT_FOURTH_OPTION:
			case GAME_OBJECT_FIFTH_OPTION:
			case EXAMINE_OBJECT:
				return lookup(client, Reference.OBJECT, entry.getIdentifier());
			case EXAMINE_NPC:
				break;
			case EXAMINE_ITEM_GROUND:
				return lookup(client, Reference.GROUND_ITEM, entry.getIdentifier());
			default:
				Rule.Target target = MenuSwapper.targetOf(entry);
				if (target == Rule.Target.GROUND_ITEM)
				{
					return lookup(client, Reference.GROUND_ITEM, entry.getIdentifier());
				}
				if (target != Rule.Target.NPC)
				{
					return null;
				}
		}
		return entry.getNpc() == null ? null : npc(entry.getNpc().getTransformedComposition());
	}

	static ReferenceEntity lookup(Client client, Reference type, int id)
	{
		if (id < 0 || id > 65535)
		{
			return null;
		}
		switch (type)
		{
			case OBJECT:
				ObjectComposition object = client.getObjectDefinition(id);
				if (object != null && object.getImpostorIds() != null)
				{
					object = object.getImpostor();
				}
				return object == null ? null : named(type, object.getId(), object.getName());
			case NPC:
				NPCComposition definition = client.getNpcDefinition(id);
				return npc(definition != null && definition.getConfigs() != null ? definition.transform() : definition);
			case GROUND_ITEM:
				ItemComposition item = id < client.getItemCount() ? client.getItemDefinition(id) : null;
				return item == null ? null : named(type, id, item.getName());
			default:
				return null;
		}
	}

	private static ReferenceEntity npc(NPCComposition definition)
	{
		return definition == null ? null : named(Reference.NPC, definition.getId(), definition.getName());
	}

	static ReferenceEntity named(Reference type, int id, String name)
	{
		return name == null || name.isBlank() || "null".equalsIgnoreCase(name)
			? null : new ReferenceEntity(type, id, Text.removeTags(name));
	}
}
