package com.contextualmenu;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.Tile;
import net.runelite.api.TileItem;
import net.runelite.api.TileObject;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;

import static com.contextualmenu.Rule.Reference;

/** One client-thread snapshot per refresh. Only names, IDs and distances leave the game thread. */
final class NearbyEntities
{
	static final class Choice
	{
		final ReferenceEntity entity;
		final int distance;

		Choice(ReferenceEntity entity, int distance)
		{
			this.entity = entity;
			this.distance = distance;
		}

		@Override
		public String toString()
		{
			String type = entity.type == Reference.NPC ? "NPC" : entity.type == Reference.OBJECT ? "Object" : "Item";
			String summary = distance + "t " + entity.name;
			String label = summary + " / " + type;
			String full = label + " #" + entity.id;
			return full.length() <= 24 ? full : label.length() <= 24 ? label : summary;
		}
	}

	private final Map<Map.Entry<Reference, Integer>, Choice> nearest = new HashMap<>();
	private final Map<Integer, Integer> objects = new HashMap<>();
	private final Map<Integer, Integer> items = new HashMap<>();

	static List<Choice> scan(Client client)
	{
		Player player = client.getLocalPlayer();
		if (player == null)
		{
			return List.of();
		}
		NearbyEntities snapshot = new NearbyEntities();
		WorldView world = player.getWorldView();
		snapshot.collectNpcs(world, player.getWorldLocation());
		snapshot.collectTiles(world, player.getLocalLocation());
		// Resolve each base ID just once, even for scenery spanning multiple tiles.
		snapshot.objects.forEach((id, distance) -> snapshot.add(object(client, id), distance));
		snapshot.items.forEach((id, distance) ->
			snapshot.add(ReferenceEntity.lookup(client, Reference.GROUND_ITEM, id), distance));
		return snapshot.nearest.values().stream()
			.sorted(Comparator.comparingInt((Choice choice) -> choice.distance)
				.thenComparing(choice -> choice.entity.name, String.CASE_INSENSITIVE_ORDER)
				.thenComparing(choice -> choice.entity.type)
				.thenComparingInt(choice -> choice.entity.id))
			.collect(Collectors.toUnmodifiableList());
	}

	private void add(ReferenceEntity entity, int distance)
	{
		if (entity == null || entity.id < 0 || entity.id > 65535 || entity.name.isBlank())
		{
			return;
		}
		nearest.merge(Map.entry(entity.type, entity.id), new Choice(entity, distance),
			(a, b) -> a.distance <= b.distance ? a : b);
	}

	private void collectNpcs(WorldView world, WorldPoint origin)
	{
		for (NPC npc : world.npcs())
		{
			int distance = npc.getWorldArea().distanceTo(origin);
			if (distance > Reference.NPC.limit())
			{
				continue;
			}
			NPCComposition definition = npc.getTransformedComposition();
			if (definition != null)
			{
				add(ReferenceEntity.named(Reference.NPC, definition.getId(), definition.getName()), distance);
			}
		}
	}

	private void collectTiles(WorldView world, LocalPoint origin)
	{
		Tile[][] tiles = world.getScene().getTiles()[world.getPlane()];
		int x = origin.getSceneX();
		int y = origin.getSceneY();
		int radius = Reference.OBJECT.limit();
		for (int tx = Math.max(0, x - radius); tx <= Math.min(tiles.length - 1, x + radius); tx++)
		{
			for (int ty = Math.max(0, y - radius); ty <= Math.min(tiles[tx].length - 1, y + radius); ty++)
			{
				Tile tile = tiles[tx][ty];
				if (tile != null)
				{
					collectTile(tile, Math.max(Math.abs(tx - x), Math.abs(ty - y)));
				}
			}
		}
	}

	private void collectTile(Tile tile, int distance)
	{
		collectObject(tile.getWallObject(), distance);
		collectObject(tile.getDecorativeObject(), distance);
		collectObject(tile.getGroundObject(), distance);
		for (GameObject object : tile.getGameObjects())
		{
			collectObject(object, distance);
		}
		List<TileItem> ground = tile.getGroundItems();
		if (ground != null)
		{
			for (TileItem item : ground)
			{
				items.merge(item.getId(), distance, Math::min);
			}
		}
	}

	private void collectObject(TileObject object, int distance)
	{
		if (object != null)
		{
			objects.merge(object.getId(), distance, Math::min);
		}
	}

	private static ReferenceEntity object(Client client, int id)
	{
		ObjectComposition definition = client.getObjectDefinition(id);
		if (definition != null && definition.getImpostorIds() != null)
		{
			definition = definition.getImpostor();
		}
		if (definition != null && definition.getActions() != null)
		{
			for (String action : definition.getActions())
			{
				if (action != null && !action.isBlank() && !"Hidden".equalsIgnoreCase(action))
				{
					return ReferenceEntity.named(Reference.OBJECT, definition.getId(), definition.getName());
				}
			}
		}
		return null;
	}
}
