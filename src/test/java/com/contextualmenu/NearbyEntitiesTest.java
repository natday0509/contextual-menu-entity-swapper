package com.contextualmenu;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.ItemComposition;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.TileItem;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import org.junit.Before;
import org.junit.Test;

import static com.contextualmenu.NearbyEntities.Choice;
import static com.contextualmenu.Rule.Reference;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class NearbyEntitiesTest
{
	private final Client client = mock(Client.class);
	private final Tile[][][] tiles = new Tile[4][32][32];
	private final List<NPC> npcs = new ArrayList<>();

	@Before
	@SuppressWarnings("unchecked")
	public void setUp()
	{
		WorldView world = mock(WorldView.class);
		Player player = mock(Player.class);
		Scene scene = mock(Scene.class);
		IndexedObjectSet<NPC> actors = mock(IndexedObjectSet.class);
		LocalPoint local = LocalPoint.fromScene(5, 5, world);
		when(client.getLocalPlayer()).thenReturn(player);
		when(client.getItemCount()).thenReturn(200);
		when(player.getWorldView()).thenReturn(world);
		when(player.getLocalLocation()).thenReturn(local);
		when(player.getWorldLocation()).thenReturn(new WorldPoint(5, 5, 0));
		when(world.getScene()).thenReturn(scene);
		when(world.npcs()).thenAnswer(call -> actors);
		when(actors.iterator()).thenAnswer(call -> npcs.iterator());
		when(scene.getTiles()).thenReturn(tiles);
	}

	@Test
	public void deduplicatesByVisibleIdAndTypeThenOrdersByDistanceAndName()
	{
		npc(7, "Tree spirit", new WorldArea(15, 5, 1, 1, 0));
		npc(7, "Tree spirit", new WorldArea(1, 1, 3, 3, 0));
		groundItem(1, 1, 7, "Logs");
		groundItem(5, 6, 7, "Logs");
		ObjectComposition form = object(2, 5, 31, "Booth", "Open");
		tiles[0][3][5] = tiles[0][2][5];
		ObjectComposition visible = mock(ObjectComposition.class);
		when(form.getImpostorIds()).thenReturn(new int[]{7});
		when(form.getImpostor()).thenReturn(visible);
		when(visible.getId()).thenReturn(7);
		when(visible.getName()).thenReturn("<col=ff0000>Bank booth</col>");
		when(visible.getActions()).thenReturn(new String[]{null, "Bank"});
		ObjectComposition second = object(12, 10, 32, "Booth", "Open");
		when(second.getImpostorIds()).thenReturn(new int[]{7});
		when(second.getImpostor()).thenReturn(visible);

		List<Choice> choices = NearbyEntities.scan(client);
		assertEquals(3, choices.size());
		check(choices.get(0), Reference.GROUND_ITEM, 7, "Logs", 1);
		check(choices.get(1), Reference.OBJECT, 7, "Bank booth", 2);
		check(choices.get(2), Reference.NPC, 7, "Tree spirit", 2);
		verify(client).getObjectDefinition(31);
		verify(client).getItemDefinition(7);
		assertThrows(UnsupportedOperationException.class, choices::clear);
	}

	@Test
	public void includesTheTwentiethDiagonalTileAndExcludesOtherPlanesAndHiddenScenery()
	{
		npc(1, "Far", new WorldArea(26, 5, 1, 1, 0));
		npc(2, "Upstairs", new WorldArea(5, 5, 1, 1, 1));
		npc(3, "null", new WorldArea(6, 6, 1, 1, 0));
		object(5, 4, 21, "Decoration", "Hidden", null, " ");
		object(5, 5, 22, "null", "Search");
		object(5, 6, 23, "Hidden form", "Open");
		when(client.getObjectDefinition(23).getImpostorIds()).thenReturn(new int[]{44});
		object(25, 25, 24, "Tree", "Chop down");
		groundItem(26, 6, 13, "Far away");
		groundItem(6, 6, 14, "Downstairs");
		tiles[1][6][6] = tiles[0][6][6];
		tiles[0][6][6] = null;

		List<Choice> choices = NearbyEntities.scan(client);
		assertEquals(1, choices.size());
		check(choices.get(0), Reference.OBJECT, 24, "Tree", 20);
	}

	@Test
	public void refreshesWithoutMutatingPreviousChoicesAndHandlesLogout()
	{
		npc(8, "Clerk", new WorldArea(5, 5, 1, 1, 0));
		List<Choice> first = NearbyEntities.scan(client);
		npcs.clear();
		assertTrue(NearbyEntities.scan(client).isEmpty());
		check(first.get(0), Reference.NPC, 8, "Clerk", 0);
		when(client.getLocalPlayer()).thenReturn(null);
		assertTrue(NearbyEntities.scan(client).isEmpty());
	}

	private static void check(Choice choice, Reference type, int id, String name, int distance)
	{
		assertEquals(type, choice.entity.type);
		assertEquals(id, choice.entity.id);
		assertEquals(name, choice.entity.name);
		assertEquals(distance, choice.distance);
		assertTrue(choice.toString().contains(name));
		assertTrue(choice.toString().startsWith(distance + "t "));
	}

	private void npc(int id, String name, WorldArea area)
	{
		NPC npc = mock(NPC.class);
		NPCComposition definition = mock(NPCComposition.class);
		when(npc.getWorldArea()).thenReturn(area);
		when(npc.getTransformedComposition()).thenReturn(definition);
		when(definition.getId()).thenReturn(id);
		when(definition.getName()).thenReturn(name);
		npcs.add(npc);
	}

	private ObjectComposition object(int x, int y, int id, String name, String... actions)
	{
		Tile tile = mock(Tile.class);
		tiles[0][x][y] = tile;
		GameObject object = mock(GameObject.class);
		ObjectComposition definition = mock(ObjectComposition.class);
		when(tile.getGameObjects()).thenReturn(new GameObject[]{null, object});
		when(object.getId()).thenReturn(id);
		when(client.getObjectDefinition(id)).thenReturn(definition);
		when(definition.getId()).thenReturn(id);
		when(definition.getName()).thenReturn(name);
		when(definition.getActions()).thenReturn(actions);
		return definition;
	}

	private void groundItem(int x, int y, int id, String name)
	{
		Tile tile = mock(Tile.class);
		tiles[0][x][y] = tile;
		TileItem item = mock(TileItem.class);
		ItemComposition definition = mock(ItemComposition.class);
		when(item.getId()).thenReturn(id);
		when(client.getItemDefinition(id)).thenReturn(definition);
		when(definition.getName()).thenReturn(name);
		when(tile.getGroundItems()).thenReturn(List.of(item));
		when(tile.getGameObjects()).thenReturn(new GameObject[0]);
	}
}
