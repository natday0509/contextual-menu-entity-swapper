package com.contextualmenu;

import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Objects;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.KeyCode;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;

@PluginDescriptor(
	name = "Contextual Menu Entity Swapper",
	description = "Reorder item and NPC menu options by distance, location or bank state",
	tags = {"menu", "swapper", "item", "npc", "distance", "bank"}
)
public class ContextualMenuEntitySwapperPlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ClientToolbar toolbar;

	@Inject
	private ClientUI ui;

	@Inject
	private OverlayManager overlays;

	@Inject
	private TooltipManager tooltips;

	@Inject
	private RuleConfig config;

	@Inject
	private Gson gson;

	private volatile List<Rule> rules = List.of();
	private MenuSwapper swapper;
	private TargetPicker picker;
	private RangeOverlay range;
	private RuleCodec codec;
	private NavigationButton navigation;
	private RulePanel panel;
	private String loadedConfig;

	@Provides
	RuleConfig provideConfig(ConfigManager manager)
	{
		return manager.getConfig(RuleConfig.class);
	}

	@Override
	protected void startUp()
	{
		codec = new RuleCodec(gson);
		NearestDistance nearest = new NearestDistance(client);
		swapper = new MenuSwapper(client, nearest);
		range = new RangeOverlay(client, nearest);
		picker = new TargetPicker(client, ui, tooltips);
		panel = new RulePanel(picker, range, new EntityLookup(client, clientThread), codec, this::save);
		load();
		navigation = NavigationButton.builder()
			.tooltip("Contextual Menu Entity Swapper")
			.icon(icon()).priority(6).panel(panel).build();
		toolbar.addNavigation(navigation);
		overlays.add(picker);
		overlays.add(range);
	}

	@Override
	protected void shutDown()
	{
		picker.cancel();
		overlays.remove(picker);
		overlays.remove(range);
		toolbar.removeNavigation(navigation);
		panel = null;
		rules = List.of();
	}

	private void load()
	{
		String value = config.rules();
		loadedConfig = value;
		try
		{
			rules = value == null || value.isEmpty() ? List.of() : codec.decode(value);
			panel.load(rules);
		}
		catch (IllegalArgumentException ex)
		{
			rules = List.of();
			panel.load(rules);
			panel.notice("Saved rules could not be read. Saving new rules will replace them.", Sidebar.RED);
		}
	}

	private void save(List<Rule> next)
	{
		String json = codec.encode(next);
		config.setRules(json);
		loadedConfig = json;
		rules = next;
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (RuleConfig.GROUP.equals(event.getGroup()) && RuleConfig.KEY.equals(event.getKey()))
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null && !Objects.equals(loadedConfig, config.rules()))
				{
					load();
				}
			});
		}
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				load();
			}
		});
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (event.getContainerId() == InventoryID.INV)
		{
			refreshInventory();
		}
	}

	private void refreshInventory()
	{
		SwingUtilities.invokeLater(() ->
		{
			if (panel != null)
			{
				panel.inventoryChanged();
			}
		});
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN || event.getGameState() == GameState.LOGIN_SCREEN)
		{
			refreshInventory();
		}
		if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			SwingUtilities.invokeLater(() ->
			{
				if (panel != null)
				{
					panel.onDeactivate();
				}
			});
		}
	}

	@Subscribe(priority = 100)
	public void onMenuOptionClicked(MenuOptionClicked event)
	{
		picker.select(event);
	}

	// Run after the built-in Menu Entry Swapper.
	@Subscribe(priority = -1)
	public void onPostMenuSort(PostMenuSort event)
	{
		if (!rules.isEmpty() && !picker.active() && canSwap(client))
		{
			swapper.apply(rules);
		}
	}

	static boolean canSwap(Client client)
	{
		return client.getGameState() == GameState.LOGGED_IN && !client.isMenuOpen()
			&& !client.isWidgetSelected() && !client.isKeyPressed(KeyCode.KC_SHIFT)
			&& client.getLocalPlayer() != null;
	}

	private static BufferedImage icon()
	{
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(Sidebar.ORANGE);
		g.drawPolyline(new int[]{2, 14, 11}, new int[]{5, 5, 2}, 3);
		g.setColor(Sidebar.GREEN);
		g.drawPolyline(new int[]{14, 2, 5}, new int[]{10, 10, 13}, 3);
		g.dispose();
		return image;
	}
}
