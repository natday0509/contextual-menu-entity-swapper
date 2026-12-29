package com.contextualmenu;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Tile;
import net.runelite.api.TileItem;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;

import static com.contextualmenu.Rule.Reference;

/** Client-thread lookups shared by rules for the current player tile and game tick. */
final class NearestDistance
{
	private static final class Search
	{
		final int limit;
		final int distance;
		final WorldArea area;

		Search(int limit, int distance, WorldArea area)
		{
			this.limit = limit;
			this.distance = distance;
			this.area = area;
		}
	}

	private final Client client;
	private final Map<Map.Entry<Reference, Integer>, Search> searches = new HashMap<>();
	private WorldView world;
	private WorldPoint position;
	private int tick;
	private int x;
	private int y;

	NearestDistance(Client client)
	{
		this.client = client;
	}

	/** Returns Integer.MAX_VALUE when no matching reference is within the requested radius. */
	int measure(Player player, Reference reference, int referenceId, int limit)
	{
		Search result = search(player, reference, referenceId, limit);
		return result.distance <= limit ? result.distance : Integer.MAX_VALUE;
	}

	/** Shares the menu's cached result with the overlay. Null means no match in range. */
	WorldArea find(Player player, Reference reference, int referenceId, int limit)
	{
		Search result = search(player, reference, referenceId, limit);
		return result.distance <= limit ? result.area : null;
	}

	private Search search(Player player, Reference reference, int referenceId, int limit)
	{
		updateOrigin(player);
		Map.Entry<Reference, Integer> key = Map.entry(reference, referenceId);
		Search result = searches.get(key);
		// Once a hit is known, a larger radius cannot produce a closer match.
		if (result == null || (limit > result.limit && result.area == null))
		{
			if (result == null && searches.size() >= RuleCodec.MAX_RULES)
			{
				searches.clear();
			}
			result = findNearest(reference, referenceId, limit);
			searches.put(key, result);
		}
		return result;
	}

	private void updateOrigin(Player player)
	{
		WorldView currentWorld = player.getWorldView();
		WorldPoint currentPosition = player.getWorldLocation();
		LocalPoint local = player.getLocalLocation();
		int currentTick = client.getTickCount();
		if (currentWorld != world || currentTick != tick || !currentPosition.equals(position)
			|| local.getSceneX() != x || local.getSceneY() != y)
		{
			searches.clear();
			world = currentWorld;
			position = currentPosition;
			tick = currentTick;
			x = local.getSceneX();
			y = local.getSceneY();
		}
	}

	private Search findNearest(Reference reference, int id, int limit)
	{
		int best = Integer.MAX_VALUE;
		WorldArea nearest = null;
		if (reference == Reference.NPC || reference == Reference.BANK)
		{
			for (NPC npc : world.npcs())
			{
				NPCComposition definition = npc.getTransformedComposition();
				if (definition == null)
				{
					continue;
				}
				boolean matches = reference == Reference.NPC ? definition.getId() == id
					: hasAction(definition.getActions(), "Bank");
				if (matches)
				{
					WorldArea area = npc.getWorldArea();
					int distance = area.distanceTo(position);
					if (distance < best)
					{
						best = distance;
						nearest = area;
					}
				}
			}
			if (reference == Reference.NPC || best == 0)
			{
				// NPCs were searched across the entire world view, irrespective of the limit.
				return new Search(Integer.MAX_VALUE, best, nearest);
			}
		}

		// A multi-tile object is present on every tile in its footprint.
		Tile[][] tiles = world.getScene().getTiles()[world.getPlane()];
		int radius = Math.min(limit, best - 1);
		for (int tx = Math.max(0, x - radius); tx <= Math.min(tiles.length - 1, x + radius); tx++)
		{
			for (int ty = Math.max(0, y - radius); ty <= Math.min(tiles[tx].length - 1, y + radius); ty++)
			{
				if (Math.max(Math.abs(tx - x), Math.abs(ty - y)) > radius)
				{
					continue;
				}
				WorldArea area = matchArea(tiles[tx][ty], tx, ty, reference, id);
				if (area != null)
				{
					int distance = area.distanceTo(position);
					if (distance < best)
					{
						best = distance;
						nearest = area;
						radius = best - 1;
					}
				}
			}
		}
		// A more distant banker cannot rule out a closer booth in an unsearched ring.
		return best <= limit ? new Search(limit, best, nearest) : new Search(limit, Integer.MAX_VALUE, null);
	}

	private WorldArea matchArea(Tile tile, int tx, int ty, Reference reference, int id)
	{
		if (tile == null)
		{
			return null;
		}
		if (reference == Reference.GROUND_ITEM)
		{
			List<TileItem> items = tile.getGroundItems();
			if (items != null)
			{
				for (TileItem item : items)
				{
					if (item.getId() == id)
					{
						return tileArea(tx, ty);
					}
				}
			}
			return null;
		}
		if (matches(tile.getWallObject(), reference, id) || matches(tile.getDecorativeObject(), reference, id)
			|| matches(tile.getGroundObject(), reference, id))
		{
			return tileArea(tx, ty);
		}
		for (GameObject object : tile.getGameObjects())
		{
			if (matches(object, reference, id))
			{
				Point min = object.getSceneMinLocation();
				if (min == null)
				{
					return tileArea(tx, ty);
				}
				WorldPoint corner = WorldPoint.fromScene(world, min.getX(), min.getY(), world.getPlane());
				return new WorldArea(corner, object.sizeX(), object.sizeY());
			}
		}
		return null;
	}

	private WorldArea tileArea(int tx, int ty)
	{
		return WorldPoint.fromScene(world, tx, ty, world.getPlane()).toWorldArea();
	}

	private boolean matches(TileObject object, Reference reference, int id)
	{
		if (object == null)
		{
			return false;
		}
		ObjectComposition definition = client.getObjectDefinition(object.getId());
		if (definition == null)
		{
			return false;
		}
		if (definition.getImpostorIds() != null)
		{
			definition = definition.getImpostor();
			if (definition == null)
			{
				return false;
			}
		}
		if (reference == Reference.OBJECT)
		{
			return definition.getId() == id;
		}
		String[] actions = definition.getActions();
		if (hasAction(actions, "Bank"))
		{
			return true;
		}
		String name = definition.getName();
		if (name == null)
		{
			return false;
		}
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.contains("bank") && !lower.contains("deposit")
			&& (hasAction(actions, "Use") || hasAction(actions, "Collect"));
	}

	private static boolean hasAction(String[] actions, String option)
	{
		if (actions != null)
		{
			for (String action : actions)
			{
				if (option.equalsIgnoreCase(action))
				{
					return true;
				}
			}
		}
		return false;
	}
}
