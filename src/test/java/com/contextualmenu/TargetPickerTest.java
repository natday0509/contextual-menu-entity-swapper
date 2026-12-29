package com.contextualmenu;

import java.awt.Cursor;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemComposition;
import net.runelite.api.KeyCode;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.ObjectComposition;
import net.runelite.api.gameval.ObjectID;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.junit.Test;
import static com.contextualmenu.ContextualMenuEntitySwapperPlugin.canSwap;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class TargetPickerTest
{
	private final Client client = mock(Client.class);
	private final ClientUI ui = mock(ClientUI.class);
	private final TooltipManager tips = new TooltipManager();
	private final TargetPicker picker = new TargetPicker(client, ui, tips);

	@Test
	public void previewsAndConsumesOnlyTheSelectionClick() throws Exception
	{
		Cursor original = Cursor.getDefaultCursor();
		Cursor crosshair = Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR);
		when(ui.getCurrentCursor()).thenReturn(original, crosshair);
		Menu menu = mock(Menu.class);
		MenuEntry entry = mock(MenuEntry.class);
		when(entry.getType()).thenReturn(MenuAction.CC_OP);
		when(entry.getItemId()).thenReturn(ItemID.LOG_BASKET_CLOSED);
		when(entry.getParam1()).thenReturn(InterfaceID.Inventory.ITEMS);
		when(entry.getOption()).thenReturn("Drop");
		when(entry.getTarget()).thenReturn("<col=ff9040>Log basket</col>");
		when(client.getMenu()).thenReturn(menu);
		when(menu.getMenuEntries()).thenReturn(new MenuEntry[]{entry});
		ItemComposition item = mock(ItemComposition.class);
		when(client.getItemCount()).thenReturn(ItemID.LOG_BASKET_CLOSED + 1);
		when(client.getItemDefinition(ItemID.LOG_BASKET_CLOSED)).thenReturn(item);
		when(item.getName()).thenReturn("Log basket");

		AtomicReference<TargetMenu> selected = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> picker.start(selected::set));
		verify(ui).setCursor(crosshair);
		picker.render(null);
		assertEquals("Pick Log basket  #" + ItemID.LOG_BASKET_CLOSED, tips.getTooltips().get(0).getText());
		MenuOptionClicked click = new MenuOptionClicked(entry);
		picker.select(click);
		assertTrue(click.isConsumed());
		SwingUtilities.invokeAndWait(() -> assertFalse(picker.active()));
		assertEquals(ItemID.LOG_BASKET_CLOSED, selected.get().id);
		assertEquals("Drop", selected.get().actions.get(0));
		verify(ui).setCursor(original);
		MenuOptionClicked next = new MenuOptionClicked(entry);
		picker.select(next);
		assertFalse(next.isConsumed());
	}

	@Test
	public void worldObjectCanBePickedAsReferenceWithoutExecutingItsAction() throws Exception
	{
		MenuEntry entry = mock(MenuEntry.class);
		when(entry.getType()).thenReturn(MenuAction.GAME_OBJECT_FIRST_OPTION);
		when(entry.getIdentifier()).thenReturn(ObjectID.TREE);
		ObjectComposition tree = mock(ObjectComposition.class);
		when(client.getObjectDefinition(ObjectID.TREE)).thenReturn(tree);
		when(tree.getId()).thenReturn(ObjectID.TREE);
		when(tree.getName()).thenReturn("Tree");
		AtomicReference<ReferenceEntity> selected = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> picker.startReference(selected::set));
		MenuOptionClicked click = new MenuOptionClicked(entry);
		picker.select(click);
		assertTrue(click.isConsumed());
		SwingUtilities.invokeAndWait(() -> assertFalse(picker.active()));
		assertEquals(Rule.Reference.OBJECT, selected.get().type);
		assertEquals(ObjectID.TREE, selected.get().id);
		assertEquals("Tree", selected.get().name);
	}

	@Test
	public void cancellationDoesNotConsumeTheNextClick() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			picker.start(target -> fail("Cancelled selection was delivered"));
			picker.cancel();
		});
		MenuOptionClicked click = new MenuOptionClicked(mock(MenuEntry.class));
		picker.select(click);
		assertFalse(click.isConsumed());
	}

	@Test
	public void ignoresOpenMenusSelectionsShiftAndLoginTransitions()
	{
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		assertFalse(canSwap(client));
		when(client.getLocalPlayer()).thenReturn(mock(Player.class));
		assertTrue(canSwap(client));
		when(client.isMenuOpen()).thenReturn(true);
		assertFalse(canSwap(client));
		when(client.isMenuOpen()).thenReturn(false);
		when(client.isWidgetSelected()).thenReturn(true);
		assertFalse(canSwap(client));
		when(client.isWidgetSelected()).thenReturn(false);
		when(client.isKeyPressed(KeyCode.KC_SHIFT)).thenReturn(true);
		assertFalse(canSwap(client));
		when(client.isKeyPressed(KeyCode.KC_SHIFT)).thenReturn(false);
		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
		assertFalse(canSwap(client));
	}
}
