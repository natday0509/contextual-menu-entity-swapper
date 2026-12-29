package com.contextualmenu;

import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameObject;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ObjectComposition;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Scene;
import net.runelite.api.Tile;
import net.runelite.api.TileItem;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import org.junit.Before;
import org.junit.Test;

import static com.contextualmenu.Rule.Reference.BANK;
import static com.contextualmenu.Rule.Reference.GROUND_ITEM;
import static com.contextualmenu.Rule.Reference.NPC;
import static com.contextualmenu.Rule.Reference.OBJECT;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class NearestDistanceTest
{
	private final Client client = mock(Client.class);
	private final Player player = mock(Player.class);
	private final WorldView world = mock(WorldView.class);
	private final Scene scene = mock(Scene.class);
	private final Tile[][][] tiles = new Tile[4][16][16];
	private final List<NPC> npcs = new ArrayList<>();

	@SuppressWarnings("unchecked")
	private final IndexedObjectSet<NPC> actors = mock(IndexedObjectSet.class);
	private final NearestDistance distances = new NearestDistance(client);

	@Before
	public void setUp()
	{
		when(player.getWorldView()).thenReturn(world);
		moveTo(5, 5);
		when(world.getScene()).thenReturn(scene);
		when(scene.getTiles()).thenReturn(tiles);
		when(actors.iterator()).thenAnswer(call -> npcs.iterator());
		when(world.npcs()).thenAnswer(call -> actors);
	}

	@Test
	public void usesNearestOccupiedTileAndTransformedActions()
	{
		place(1, 1, "Bank booth", null, "Bank");
		ObjectComposition chest = place(7, 7, "Bank chest", "Open");
		tiles[0][8][7] = tiles[0][7][7];
		ObjectComposition open = mock(ObjectComposition.class);
		when(chest.getImpostorIds()).thenReturn(new int[]{1001});
		when(chest.getImpostor()).thenReturn(open);
		when(open.getName()).thenReturn("Bank chest");
		when(open.getActions()).thenReturn(new String[]{"Use"});

		assertEquals(2, distances.measure(player, BANK, -1, 5));
		assertEquals(Integer.MAX_VALUE, distances.measure(player, BANK, -1, 1));
		assertEquals(2, distances.measure(player, BANK, -1, 2));
		verify(scene).getTiles();
	}

	@Test
	public void excludesClosedChestsDepositBoxesAndNonBankContainers()
	{
		place(5, 4, "Bank chest", "Open");
		place(4, 5, "Bank deposit box", "Deposit", "Use");
		place(4, 6, "Chest", "Use");
		place(5, 6, "Bank booth", "Collect");
		tiles[1][5][6] = tiles[0][5][6];
		tiles[0][5][6] = null;
		assertEquals(Integer.MAX_VALUE, distances.measure(player, BANK, -1, 10));
	}

	@Test
	public void measuresTransformedBankerFootprintAndIgnoresOtherPlanes()
	{
		place(10, 5, "Bank booth", "Bank");
		npc(17, new WorldArea(5, 5, 1, 1, 1));
		npc(17, new WorldArea(1, 1, 3, 3, 0));
		assertEquals(2, distances.measure(player, BANK, -1, 6));
	}

	@Test
	public void rescansOnWiderMissMovementTickOrWorldChange()
	{
		place(7, 5, "Bank booth", "Collect");
		assertEquals(Integer.MAX_VALUE, distances.measure(player, BANK, -1, 1));
		assertEquals(2, distances.measure(player, BANK, -1, 2));
		moveTo(6, 5);
		assertEquals(1, distances.measure(player, BANK, -1, 2));
		tiles[0][7][5] = null;
		when(client.getTickCount()).thenReturn(1);
		assertEquals(Integer.MAX_VALUE, distances.measure(player, BANK, -1, 2));

		WorldView other = mock(WorldView.class);
		when(other.npcs()).thenAnswer(call -> actors);
		when(other.getScene()).thenReturn(scene);
		when(player.getWorldView()).thenReturn(other);
		place(6, 5, "Bank booth", "Bank");
		assertEquals(0, distances.measure(player, BANK, -1, 2));
	}

	@Test
	public void searchesOnlyNpcsByTransformedIdAndNearestFootprint()
	{
		npc(20, new WorldArea(5, 5, 1, 1, 1));
		npc(21, new WorldArea(5, 6, 1, 1, 0));
		npc(20, new WorldArea(0, 1, 1, 1, 0));
		npc(20, new WorldArea(1, 1, 3, 3, 0));

		assertEquals(Integer.MAX_VALUE, distances.measure(player, NPC, 20, 1));
		assertEquals(2, distances.measure(player, NPC, 20, 5));
		assertEquals(1, distances.measure(player, NPC, 21, 5));
		assertEquals(2, distances.measure(player, NPC, 20, 5));
		verify(actors, times(2)).iterator();
		verify(scene, never()).getTiles();
	}

	@Test
	public void matchesVisibleObjectIdAcrossItsFootprintAndIgnoresHiddenForms()
	{
		ObjectComposition closed = place(6, 5, "Door", "Open");
		when(closed.getImpostorIds()).thenReturn(new int[]{101});
		ObjectComposition gate = place(8, 7, "Gate", "Open");
		tiles[0][7][7] = tiles[0][8][7];
		ObjectComposition open = mock(ObjectComposition.class);
		when(open.getId()).thenReturn(101);
		when(gate.getImpostorIds()).thenReturn(new int[]{101});
		when(gate.getImpostor()).thenReturn(open);
		ObjectComposition distant = place(0, 5, "Open gate", "Close");
		when(distant.getId()).thenReturn(101);

		assertEquals(2, distances.measure(player, OBJECT, 101, 5));
		assertEquals(Integer.MAX_VALUE, distances.measure(player, OBJECT, gate.getId(), 5));
		verify(actors, never()).iterator();
	}

	@Test
	public void separatesGroundItemsFromOtherReferencesWithTheSameId()
	{
		groundItem(0, 1, 1, 42);
		groundItem(0, 5, 4, 42);
		groundItem(1, 5, 5, 42);
		groundItem(0, 5, 5, 43);
		ObjectComposition object = place(7, 7, "Tree", "Chop down");
		when(object.getId()).thenReturn(42);
		npc(42, new WorldArea(2, 3, 1, 1, 0));

		for (int i = 0; i < 2; i++)
		{
			assertEquals(1, distances.measure(player, GROUND_ITEM, 42, 5));
			assertEquals(0, distances.measure(player, GROUND_ITEM, 43, 0));
			assertEquals(2, distances.measure(player, OBJECT, 42, 5));
			assertEquals(3, distances.measure(player, NPC, 42, 5));
		}
		verify(scene, times(3)).getTiles();
		verify(actors).iterator();
	}

	@Test
	public void cachesNearestNpcFootprintEvenWhenTheFirstRadiusMisses()
	{
		WorldArea nearest = new WorldArea(1, 1, 3, 3, 0);
		npc(17, new WorldArea(10, 5, 1, 1, 0));
		npc(17, nearest);
		npc(17, new WorldArea(5, 5, 1, 1, 1));

		assertNull(distances.find(player, NPC, 17, 1));
		assertEquals(2, distances.measure(player, NPC, 17, 5));
		assertSame(nearest, distances.find(player, NPC, 17, 2));
		verify(actors).iterator();
	}

	@Test
	public void widerBankSearchCanFindABoothCloserThanTheBanker()
	{
		npc(17, new WorldArea(12, 5, 1, 1, 0));
		place(7, 5, "Bank booth", "Bank");
		GameObject booth = tiles[0][7][5].getGameObjects()[1];
		when(booth.getSceneMinLocation()).thenReturn(new Point(7, 5));
		when(booth.sizeX()).thenReturn(2);
		when(booth.sizeY()).thenReturn(3);

		assertNull(distances.find(player, BANK, -1, 1));
		assertEquals(2, distances.measure(player, BANK, -1, 8));
		WorldArea area = distances.find(player, BANK, -1, 2);
		assertEquals(new WorldPoint(7, 5, 0), area.toWorldPoint());
		assertEquals(2, area.getWidth());
		assertEquals(3, area.getHeight());
		assertSame(area, distances.find(player, BANK, -1, 20));
		verify(scene, times(2)).getTiles();
	}

	@Test
	public void groundItemUsesWorldCoordinatesAndRefreshesOnTheNextTick()
	{
		when(world.getBaseX()).thenReturn(3200);
		when(world.getBaseY()).thenReturn(3250);
		when(player.getWorldLocation()).thenReturn(new WorldPoint(3205, 3255, 0));
		groundItem(0, 7, 3, 42);
		groundItem(0, 9, 5, 42);
		WorldArea area = distances.find(player, GROUND_ITEM, 42, 5);
		assertEquals(new WorldPoint(3207, 3253, 0), area.toWorldPoint());
		assertEquals(2, distances.measure(player, GROUND_ITEM, 42, 5));
		assertNull(distances.find(player, GROUND_ITEM, 42, 1));
		verify(scene).getTiles();

		tiles[0][7][3] = null;
		when(client.getTickCount()).thenReturn(1);
		assertEquals(new WorldPoint(3209, 3255, 0), distances.find(player, GROUND_ITEM, 42, 5).toWorldPoint());
		verify(scene, times(2)).getTiles();
	}

	private void groundItem(int plane, int x, int y, int id)
	{
		Tile tile = mock(Tile.class);
		tiles[plane][x][y] = tile;
		TileItem item = mock(TileItem.class);
		when(item.getId()).thenReturn(id);
		when(tile.getGroundItems()).thenReturn(List.of(item));
		when(tile.getGameObjects()).thenReturn(new GameObject[0]);
	}

	private void moveTo(int x, int y)
	{
		LocalPoint point = LocalPoint.fromScene(x, y, world);
		when(player.getLocalLocation()).thenReturn(point);
		when(player.getWorldLocation()).thenReturn(new WorldPoint(x, y, 0));
	}

	private ObjectComposition place(int x, int y, String name, String... actions)
	{
		int id = x * 16 + y;
		Tile tile = mock(Tile.class);
		tiles[0][x][y] = tile;
		GameObject object = mock(GameObject.class);
		when(tile.getGameObjects()).thenReturn(new GameObject[]{null, object});
		when(object.getId()).thenReturn(id);
		ObjectComposition definition = mock(ObjectComposition.class);
		when(client.getObjectDefinition(id)).thenReturn(definition);
		when(definition.getId()).thenReturn(id);
		when(definition.getName()).thenReturn(name);
		when(definition.getActions()).thenReturn(actions);
		return definition;
	}

	private void npc(int id, WorldArea area)
	{
		NPC npc = mock(NPC.class);
		NPCComposition definition = mock(NPCComposition.class);
		when(npc.getTransformedComposition()).thenReturn(definition);
		when(definition.getId()).thenReturn(id);
		when(definition.getActions()).thenReturn(new String[]{"Talk-to", "Bank"});
		when(npc.getWorldArea()).thenReturn(area);
		npcs.add(npc);
	}
}
