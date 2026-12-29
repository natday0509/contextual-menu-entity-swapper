package com.contextualmenu;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.util.ArrayList;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuEntry;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldArea;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Draw only the reference footprint and perimeter of a user-selected range. */
final class RangeOverlay extends Overlay
{
	static final class Preview
	{
		final Rule.Reference reference;
		final int id;
		final Rule.Comparison comparison;
		final int tiles;
		final Rule.Target target;
		final int targetId;

		Preview(Rule.Reference reference, int id, Rule.Comparison comparison, int tiles,
			Rule.Target target, int targetId)
		{
			this.reference = reference;
			this.id = id;
			this.comparison = comparison;
			this.tiles = tiles;
			this.target = target;
			this.targetId = targetId;
		}
	}

	private final Client client;
	private final NearestDistance nearest;
	private volatile Preview preview;
	private WorldArea lastBoundary;
	private List<WorldPoint> border = List.of();

	RangeOverlay(Client client, NearestDistance nearest)
	{
		this.client = client;
		this.nearest = nearest;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
	}

	void show(Preview preview)
	{
		this.preview = preview;
	}

	void showRule(Rule rule)
	{
		show(rule == null || rule.reference == Rule.Reference.BANKING ? null : new Preview(rule.reference, rule.referenceId, rule.comparison,
			rule.tiles, rule.target, rule.id));
	}

	private WorldArea resolve(Player player, Preview current)
	{
		WorldView world = player.getWorldView();
		if (current.reference == Rule.Reference.TILE)
		{
			return WorldPoint.fromCoord(current.id).toWorldArea();
		}
		if (current.reference != Rule.Reference.TARGET)
		{
			return nearest.find(player, current.reference, current.id, current.reference.limit());
		}
		MenuEntry[] entries = client.getMenu().getMenuEntries();
		if (entries.length == 0)
		{
			return null;
		}
		MenuEntry top = entries[entries.length - 1];
		if (MenuSwapper.targetOf(top) != current.target || MenuSwapper.idOf(top, current.target) != current.targetId)
		{
			return null;
		}
		if (current.target == Rule.Target.NPC && top.getNpc().getWorldView() == world)
		{
			return top.getNpc().getWorldArea();
		}
		return current.target == Rule.Target.GROUND_ITEM && top.getWorldViewId() == world.getId()
			? WorldPoint.fromScene(world, top.getParam0(), top.getParam1(), world.getPlane()).toWorldArea() : null;
	}

	static WorldArea boundary(WorldArea area, Rule.Comparison comparison, int tiles)
	{
		int radius = comparison == Rule.Comparison.UNDER ? Math.max(0, tiles - 1) : tiles;
		return new WorldArea(area.getX() - radius, area.getY() - radius,
			area.getWidth() + 2 * radius, area.getHeight() + 2 * radius, area.getPlane());
	}

	static List<WorldPoint> perimeter(WorldArea area)
	{
		List<WorldPoint> result = new ArrayList<>();
		int x2 = area.getX() + area.getWidth() - 1;
		int y2 = area.getY() + area.getHeight() - 1;
		for (int x = area.getX(); x <= x2; x++)
		{
			result.add(new WorldPoint(x, area.getY(), area.getPlane()));
			if (y2 != area.getY())
			{
				result.add(new WorldPoint(x, y2, area.getPlane()));
			}
		}
		for (int y = area.getY() + 1; y < y2; y++)
		{
			result.add(new WorldPoint(area.getX(), y, area.getPlane()));
			if (x2 != area.getX())
			{
				result.add(new WorldPoint(x2, y, area.getPlane()));
			}
		}
		return result;
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		Preview current = preview;
		if (current == null || client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
		{
			return null;
		}
		Player player = client.getLocalPlayer();
		WorldArea area = resolve(player, current);
		WorldView world = player.getWorldView();
		if (area == null || area.getPlane() != world.getPlane())
		{
			return null;
		}
		int distance = area.distanceTo(player.getWorldLocation());
		Color color = current.comparison.matches(distance, current.tiles) ? Sidebar.GREEN : Sidebar.ORANGE;
		WorldArea boundary = boundary(area, current.comparison, current.tiles);
		if (!boundary.equals(lastBoundary))
		{
			lastBoundary = boundary;
			border = perimeter(boundary);
		}
		Graphics2D g = (Graphics2D) graphics.create();
		try
		{
			Color fill = new Color(color.getRed(), color.getGreen(), color.getBlue(), 45);
			g.setStroke(new BasicStroke(1.2f));
			for (WorldPoint point : border)
			{
				draw(g, world, point, fill, color);
			}
			g.setStroke(new BasicStroke(2));
			draw(g, world, area.toWorldPoint(), fill, Color.WHITE);
		}
		finally
		{
			g.dispose();
		}
		return null;
	}

	private void draw(Graphics2D g, WorldView world, WorldPoint point, Color fill, Color outline)
	{
		LocalPoint local = LocalPoint.fromWorld(world, point);
		if (local == null)
		{
			return;
		}
		Polygon poly = Perspective.getCanvasTilePoly(client, local);
		if (poly != null)
		{
			g.setColor(fill);
			g.fill(poly);
			g.setColor(outline);
			g.draw(poly);
		}
	}
}
