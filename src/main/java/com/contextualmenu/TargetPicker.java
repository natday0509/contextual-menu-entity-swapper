package com.contextualmenu;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.MenuEntry;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import net.runelite.client.util.Text;

final class TargetPicker extends Overlay
{
	private final Client client;
	private final ClientUI ui;
	private final TooltipManager tooltips;
	private final Cursor crosshair = Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR);
	private Cursor previous;
	private boolean pickingReference;
	private volatile Function<MenuEntry, Runnable> pending;

	TargetPicker(Client client, ClientUI ui, TooltipManager tooltips)
	{
		this.client = client;
		this.ui = ui;
		this.tooltips = tooltips;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_WIDGETS);
	}

	boolean active()
	{
		return pending != null;
	}

	void start(Consumer<TargetMenu> callback)
	{
		start(null, callback);
	}

	void start(Rule.BankState bankState, Consumer<TargetMenu> callback)
	{
		arm(false, entry -> TargetMenu.capture(client, entry, bankState), callback);
	}

	void startReference(Consumer<ReferenceEntity> callback)
	{
		arm(true, entry -> ReferenceEntity.capture(client, entry), callback);
	}

	private <T> void arm(boolean reference, Function<MenuEntry, T> read, Consumer<T> callback)
	{
		cancel();
		previous = ui.getCurrentCursor();
		pickingReference = reference;
		pending = entry ->
		{
			T snapshot = read.apply(entry);
			return () -> callback.accept(snapshot);
		};
		ui.setCursor(crosshair);
	}

	void cancel()
	{
		pending = null;
		if (previous != null && ui.getCurrentCursor() == crosshair)
		{
			ui.setCursor(previous);
		}
		previous = null;
	}

	void select(MenuOptionClicked event)
	{
		Function<MenuEntry, Runnable> request = pending;
		if (request == null)
		{
			return;
		}
		// Consume before inspecting the option, even for an unsupported target.
		event.consume();
		Runnable deliver = request.apply(event.getMenuEntry());
		SwingUtilities.invokeLater(() ->
		{
			if (pending == request)
			{
				cancel();
				deliver.run();
			}
		});
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (!active() || client.isMenuOpen())
		{
			return null;
		}
		MenuEntry[] entries = client.getMenu().getMenuEntries();
		String hint = pickingReference ? "Pick a nearby NPC, object or ground item" : "Click an item or NPC to pick it";
		if (entries.length > 0)
		{
			MenuEntry top = entries[entries.length - 1];
			if (pickingReference)
			{
				ReferenceEntity ref = ReferenceEntity.capture(client, top);
				if (ref != null)
				{
					hint = "Distance to nearest " + ref.name + "  #" + ref.id;
				}
			}
			else
			{
				Rule.Target target = MenuSwapper.targetOf(top);
				int id = target == null ? -1 : MenuSwapper.idOf(top, target);
				if (id >= 0)
				{
					hint = "Pick " + Text.removeTags(top.getTarget()) + "  #" + id;
				}
			}
		}
		tooltips.addFront(new Tooltip(hint));
		return null;
	}
}
