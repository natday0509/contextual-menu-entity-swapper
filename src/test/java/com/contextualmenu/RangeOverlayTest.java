package com.contextualmenu;

import java.util.HashSet;
import java.util.List;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;
import static com.contextualmenu.Rule.Comparison.*;
import static org.junit.Assert.*;

public class RangeOverlayTest
{
	@Test
	public void withinFiveHighlightsBothDiagonalBoundaries()
	{
		WorldArea tile = new WorldArea(3200, 3200, 1, 1, 0);
		WorldArea boundary = RangeOverlay.boundary(tile, WITHIN, 5);
		List<WorldPoint> points = RangeOverlay.perimeter(boundary);
		assertEquals(11, boundary.getWidth());
		assertEquals(11, boundary.getHeight());
		assertEquals(40, points.size());
		assertEquals(40, new HashSet<>(points).size());
		assertTrue(points.contains(new WorldPoint(3195, 3205, 0)));
		assertTrue(points.contains(new WorldPoint(3205, 3195, 0)));
		for (WorldPoint point : points)
		{
			assertEquals(5, tile.distanceTo(point));
			assertTrue(WITHIN.matches(tile.distanceTo(point), 5));
		}
		assertFalse(WITHIN.matches(6, 5));
		assertEquals(List.of(tile.toWorldPoint()), RangeOverlay.perimeter(RangeOverlay.boundary(tile, WITHIN, 0)));
	}

	@Test
	public void strictUnderUsesLastIncludedRingOfAnNpcFootprint()
	{
		WorldArea npc = new WorldArea(11, 18, 2, 3, 1);
		for (WorldPoint point : RangeOverlay.perimeter(RangeOverlay.boundary(npc, UNDER, 4)))
		{
			assertEquals(3, npc.distanceTo(point));
		}
		for (WorldPoint point : RangeOverlay.perimeter(RangeOverlay.boundary(npc, EQUAL, 4)))
		{
			assertEquals(4, npc.distanceTo(point));
		}
	}

	@Test
	public void sharesFixedLocationsWithoutAllowingAFalseLabel()
	{
		RuleCodec codec = new RuleCodec(RuneLiteAPI.GSON);
		WorldPoint point = new WorldPoint(3200, 3201, 2);
		ReferenceEntity tile = ReferenceEntity.tile(point);
		Rule original = new Rule(Rule.Target.ITEM, ItemID.LOG_BASKET_OPEN, "Log basket", WITHIN,
			5, List.of("Fill"), "At the bank", tile.type, tile.id, tile.name);
		String json = codec.encode(List.of(original));
		Rule imported = codec.decode(json).get(0);
		assertEquals(point, WorldPoint.fromCoord(imported.referenceId));
		assertEquals(tile.name, imported.referenceName);
		assertThrows(IllegalArgumentException.class, () -> codec.decode(json.replace("3200,", "4200,")));
	}
}
