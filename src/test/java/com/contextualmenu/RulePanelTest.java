package com.contextualmenu;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.ObjectComposition;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;
import static com.contextualmenu.RuleEditor.When;
import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Exercise just the plugin's Swing panel with an in-memory list and a stub item lookup. */
public class RulePanelTest
{
	private final RuleCodec codec = new RuleCodec(RuneLiteAPI.GSON);
	private final AtomicReference<List<Rule>> saved = new AtomicReference<>(List.of());
	private RulePanel panel;

	private void open()
	{
		open(new TargetPicker(null, null, null));
	}

	private void open(TargetPicker picker)
	{
		EntityLookup lookup = new EntityLookup(null, null)
		{
			@Override
			void inventory(Consumer<List<InventoryItems.Choice>> callback)
			{
				callback.accept(List.of(new InventoryItems.Choice(ItemID.LOG_BASKET_CLOSED, "Log basket", 1)));
			}

			@Override
			void loadBankItem(int id, Rule.BankState state, Consumer<TargetMenu> callback)
			{
				if (state == Rule.BankState.OPEN)
				{
					callback.accept(new TargetMenu(Rule.Target.ITEM, id, "Log basket", List.of("Deposit-1", "Deposit-All")));
				}
				else
				{
					load(Rule.Target.ITEM, id, callback);
				}
			}

			@Override
			void load(Rule.Target type, int id, Consumer<TargetMenu> callback)
			{
				callback.accept(new TargetMenu(type, id, "Log basket", List.of("Fill", "Empty")));
			}

			@Override
			void here(Consumer<ReferenceEntity> callback)
			{
				callback.accept(ReferenceEntity.tile(new WorldPoint(3200, 3201, 1)));
			}

			@Override
			void nearby(Consumer<List<NearbyEntities.Choice>> callback)
			{
				ReferenceEntity tree = new ReferenceEntity(Rule.Reference.OBJECT, ObjectID.TREE, "Tree");
				callback.accept(List.of(new NearbyEntities.Choice(tree, 2)));
			}

			@Override
			void loadReference(Rule.Reference type, int id, Consumer<ReferenceEntity> callback)
			{
				String name = type == Rule.Reference.NPC ? "Banker" : type == Rule.Reference.OBJECT ? "Tree" : "Logs";
				callback.accept(new ReferenceEntity(type, id, name));
			}
		};
		panel = new RulePanel(picker, new RangeOverlay(null, null), lookup, codec, saved::set);
		panel.load(saved.get());
	}

	@Test
	public void addReorderSearchExpandEditAndDelete() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			open();
			click("Add rule");
			combo(When.class).setSelectedItem(When.BANK_DISTANCE);
			field("targetId").setText(String.valueOf(ItemID.LOG_BASKET_CLOSED));
			click("Load");
			field("ruleName").setText("Away from bank");
			click("Move down");
			click("Save rule");
			assertEquals(List.of("Empty", "Fill"), saved.get().get(0).actions);
			assertEquals("Away from bank", saved.get().get(0).label);
			open();
			IconTextField search = find(panel, IconTextField.class).get(0);
			search.setText("moon");
			assertFalse(hasButton("Edit"));
			search.setText("basket");
			click("Away from bank");
			assertTrue(find(panel, JLabel.class).stream().anyMatch(l -> "1.  Empty".equals(l.getText())));
			click("Edit");
			assertEquals(When.BANK_DISTANCE, combo(When.class).getSelectedItem());
			field("tiles").setText("6");
			click("Save rule");
			assertEquals(1, saved.get().size());
			assertEquals(6, saved.get().get(0).tiles);
			deleteCard("Away from bank");
			click("Cancel");
			assertEquals(1, saved.get().size());
			deleteCard("Away from bank");
			assertEquals(1, saved.get().size());
			click("Delete");
			assertTrue(saved.get().isEmpty());
		});
	}

	@Test
	public void compactToolbarAndCardIconsAreNamedAndExposeDetailsOnDemand() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			saved.set(List.of(basket("Near bank", Rule.Comparison.UNDER, "Fill", "Empty"),
				basket("Far away", Rule.Comparison.OVER, "Empty", "Fill")));
			open();
			for (String name : List.of("Add rule", "Import", "Export all", "Expand all", "Collapse all", "Help",
				"Show details", "Move up", "Move down", "Export Near bank", "Delete Near bank",
				"Export Far away", "Delete Far away"))
			{
				assertIcon(name);
			}
			assertEquals(2, find(panel, JButton.class).stream().filter(b -> "Edit".equals(b.getText())).count());
			assertFalse(hasLabel("Menu order"));
			assertFalse(hasLabel("1.  Fill"));
			assertFalse(hasLabel("1.  Empty"));

			click("Show details");
			assertIcon("Hide details");
			assertTrue(hasLabel("1.  Fill"));
			assertFalse(hasLabel("1.  Empty"));
			click("Hide details");
			assertFalse(hasLabel("1.  Fill"));

			click("Expand all");
			assertTrue(hasLabel("1.  Fill"));
			assertTrue(hasLabel("1.  Empty"));
			click("Collapse all");
			assertFalse(hasLabel("1.  Fill"));
			assertFalse(hasLabel("1.  Empty"));
			assertTrue(hasButton("Edit"));
		});
	}

	@Test
	public void searchStaysPinnedAndLongNamesLeaveRoomForTheActions() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			String longName = "W".repeat(40);
			saved.set(List.of(basket(longName, Rule.Comparison.UNDER, "Fill"),
				basket("Bank", Rule.Comparison.OVER, "Empty"),
				basket("Logs", Rule.Comparison.OVER, "Empty"),
				basket("Woodcutting", Rule.Comparison.OVER, "Empty")));
			open();
			panel.setSize(panel.getPreferredSize().width, 280);
			layoutTree(panel);
			JScrollPane list = find(panel, JScrollPane.class).get(0);
			IconTextField search = find(panel, IconTextField.class).get(0);
			assertEquals(30, search.getHeight());
			assertFalse(SwingUtilities.isDescendingFrom(search, list));
			assertTrue(list.getVerticalScrollBar().isVisible());
			assertTrue(list.getViewport().getViewSize().width <= list.getViewport().getWidth());
			for (String name : List.of("Edit", "Export " + longName, "Delete " + longName))
			{
				JButton button = find(panel, JButton.class).stream().filter(b -> matches(b, name)).findFirst().orElseThrow();
				assertTrue(button.getWidth() > 0);
				assertTrue(list.getViewport().getViewRect().contains(
					SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), list.getViewport().getView())));
			}
			list.getVerticalScrollBar().setValue(60);
			assertTrue(list.getVerticalScrollBar().getValue() > 0);
			search.setText("Woodcutting");
			assertEquals(0, list.getVerticalScrollBar().getValue());
			assertTrue(hasButton("Woodcutting"));
			assertFalse(hasButton(longName));
			click("Help");
			click("Back");
			assertTrue(hasButton("Woodcutting"));
			assertFalse(hasButton(longName));
		});
	}

	private static void layoutTree(Container root)
	{
		root.doLayout();
		for (Component child : root.getComponents())
		{
			if (child instanceof Container)
			{
				layoutTree((Container) child);
			}
		}
	}

	@Test
	public void collapsedRulesCanMoveInBothDirectionsWithoutExpanding() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Rule first = basket("First", Rule.Comparison.UNDER, "Fill", "Empty");
			Rule second = basket("Second", Rule.Comparison.OVER, "Empty", "Fill");
			saved.set(List.of(first, second));
			open();
			click("Move down");
			assertEquals(List.of(second, first), saved.get());
			assertFalse(hasButton("Hide details"));
			click("Move up");
			assertEquals(List.of(first, second), saved.get());
			assertFalse(hasButton("Hide details"));
		});
	}

	private Rule basket(String label, Rule.Comparison comparison, String... actions)
	{
		return new Rule(Rule.Target.ITEM, ItemID.LOG_BASKET_CLOSED, "Log basket", comparison, 2,
			List.of(actions), label);
	}

	@Test
	public void previewRequiresConfirmationAndKeepsExistingRules() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Rule first = new Rule(Rule.Target.ITEM, ItemID.LOG_BASKET_CLOSED, "Basket",
				Rule.Comparison.UNDER, 3, List.of("Fill"));
			Rule incoming = new Rule(Rule.Target.ITEM, ItemID.LOG_BASKET_CLOSED, "Basket",
				Rule.Comparison.OVER, 2, List.of("Empty"));
			saved.set(List.of(first));
			open();
			click("Import");
			JTextArea input = find(panel, JTextArea.class).stream().filter(JTextArea::isEditable).findFirst().get();
			input.setText(codec.encode(List.of(incoming)));
			click("Preview");
			assertTrue(hasButton("Import 1 rule"));
			input.setText("not a rule");
			assertFalse(hasButton("Import 1 rule"));
			click("Preview");
			assertEquals(1, saved.get().size());
			input.setText(codec.encode(List.of(incoming)));
			click("Preview");
			assertEquals(1, saved.get().size());
			click("Import 1 rule");
			assertEquals(2, saved.get().size());
			assertSame(first, saved.get().get(0));
			assertEquals(incoming.actions, saved.get().get(1).actions);
		});
	}

	@Test
	public void whenOffersFourChoicesAndOnlyDistanceShowsTheEntitySelector() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			open();
			click("Add rule");
			JComboBox<?> when = combo(When.class);
			assertSame(when, find(panel, JComboBox.class).get(0));
			assertEquals(List.of("Location", "Distance", "Banking", "Bank distance"), choices(when));
			assertEquals(When.LOCATION, when.getSelectedItem());
			when.setSelectedItem(When.DISTANCE);
			JComboBox<?> entity = combo(Rule.Reference.class);
			assertEquals(List.of("NPC", "Object", "Ground item"), choices(entity));
			assertEquals(Rule.Reference.NPC, entity.getSelectedItem());
			for (When other : List.of(When.BANKING, When.BANK_DISTANCE, When.LOCATION))
			{
				when.setSelectedItem(other);
				assertTrue(find(panel, JComboBox.class).stream()
					.noneMatch(box -> box.getSelectedItem() instanceof Rule.Reference));
			}
		});
	}

	@Test
	public void distanceTypesSaveAndReopenWithoutChangingTheInventoryTarget() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			open();
			click("Add rule");
			combo(When.class).setSelectedItem(When.DISTANCE);
			field("targetId").setText(Integer.toString(ItemID.LOG_BASKET_CLOSED));
			click("Load");
			for (ReferenceEntity entity : List.of(new ReferenceEntity(Rule.Reference.NPC, NpcID.BANKER1, "Banker"),
				new ReferenceEntity(Rule.Reference.OBJECT, ObjectID.TREE, "Tree"),
				new ReferenceEntity(Rule.Reference.GROUND_ITEM, ItemID.LOGS, "Logs")))
			{
				if (!saved.get().isEmpty())
				{
					Rule previous = saved.get().get(0);
					combo(Rule.Reference.class).setSelectedItem(entity.type);
					assertEquals("", field("referenceId").getText());
					click("Save rule");
					assertSame(previous, saved.get().get(0));
				}
				field("referenceId").setText(Integer.toString(entity.id));
				click("Find");
				click("Save rule");
				assertEquals(1, saved.get().size());
				Rule current = saved.get().get(0);
				assertEquals(entity.type, current.reference);
				assertEquals(entity.id, current.referenceId);
				assertEquals(entity.name, current.referenceName);
				assertEquals(Rule.Target.ITEM, current.target);
				assertEquals(ItemID.LOG_BASKET_CLOSED, current.id);
				assertEquals(List.of("Fill", "Empty"), current.actions);

				open();
				click("Edit");
				assertEquals(When.DISTANCE, combo(When.class).getSelectedItem());
				assertEquals(entity.type, combo(Rule.Reference.class).getSelectedItem());
				assertEquals(Integer.toString(entity.id), field("referenceId").getText());
				assertEquals(Integer.toString(ItemID.LOG_BASKET_CLOSED), field("targetId").getText());
			}
		});
	}

	private static List<String> choices(JComboBox<?> combo)
	{
		List<String> options = new ArrayList<>();
		for (int i = 0; i < combo.getItemCount(); i++)
		{
			options.add(combo.getItemAt(i).toString());
		}
		return options;
	}

	@Test
	public void pickingADifferentKindUpdatesTheNearestSelector() throws Exception
	{
		Client client = mock(Client.class);
		TargetPicker picker = new TargetPicker(client, mock(ClientUI.class), null);
		ObjectComposition tree = mock(ObjectComposition.class);
		when(client.getObjectDefinition(ObjectID.TREE)).thenReturn(tree);
		when(tree.getId()).thenReturn(ObjectID.TREE);
		when(tree.getName()).thenReturn("Tree");
		MenuEntry entry = mock(MenuEntry.class);
		when(entry.getType()).thenReturn(MenuAction.GAME_OBJECT_FIRST_OPTION);
		when(entry.getIdentifier()).thenReturn(ObjectID.TREE);
		SwingUtilities.invokeAndWait(() ->
		{
			open(picker);
			click("Add rule");
			combo(When.class).setSelectedItem(When.DISTANCE);
			assertEquals(Rule.Reference.NPC, combo(Rule.Reference.class).getSelectedItem());
			click("Pick reference");
		});
		MenuOptionClicked click = new MenuOptionClicked(entry);
		picker.select(click);
		assertTrue(click.isConsumed());
		SwingUtilities.invokeAndWait(() ->
		{
			assertEquals(When.DISTANCE, combo(When.class).getSelectedItem());
			assertEquals(Rule.Reference.OBJECT, combo(Rule.Reference.class).getSelectedItem());
			assertEquals(Integer.toString(ObjectID.TREE), field("referenceId").getText());
			find(panel, InventoryDropdown.class).get(0).setSelectedIndex(1);
			click("Save rule");
			assertEquals(Rule.Reference.OBJECT, saved.get().get(0).reference);
			assertEquals(ObjectID.TREE, saved.get().get(0).referenceId);
		});
	}

	@Test
	public void olderExactTargetRulesKeepTheirMeaningUntilChanged() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			for (Rule original : List.of(
				new Rule(Rule.Target.NPC, NpcID.BANKER1, "Banker", Rule.Comparison.EQUAL, 2, List.of("Bank")),
				new Rule(Rule.Target.GROUND_ITEM, ItemID.LOGS, "Logs", Rule.Comparison.WITHIN, 5, List.of("Take"))))
			{
				saved.set(codec.decode(codec.encode(List.of(original))));
				open();
				click("Edit");
				click("Save rule");
				assertEquals(codec.encode(List.of(original)), codec.encode(saved.get()));
				click("Edit");
				click("Change");
				assertEquals(When.DISTANCE, combo(When.class).getSelectedItem());
				Rule.Reference nearest = original.target == Rule.Target.NPC
					? Rule.Reference.NPC : Rule.Reference.GROUND_ITEM;
				assertEquals(nearest, combo(Rule.Reference.class).getSelectedItem());
				click("Save rule");
				Rule updated = saved.get().get(0);
				assertEquals(nearest, updated.reference);
				assertEquals(original.id, updated.referenceId);
				assertEquals(original.actions, updated.actions);
				assertEquals(original.tiles, updated.tiles);
			}
		});
	}

	@Test
	public void selectingNearbyObjectPreservesIndependentMenuTarget() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			open();
			click("Add rule");
			combo(When.class).setSelectedItem(When.DISTANCE);
			combo(Rule.Reference.class).setSelectedItem(Rule.Reference.OBJECT);
			field("targetId").setText(String.valueOf(ItemID.LOG_BASKET_CLOSED));
			click("Load");
			click("Refresh");
			JComboBox<?> nearby = find(panel, JComboBox.class).stream()
				.filter(box -> box.getItemCount() > 1 && box.getItemAt(1) instanceof NearbyEntities.Choice)
				.findFirst().get();
			nearby.setSelectedIndex(1);
			click("Save rule");
			Rule rule = saved.get().get(0);
			assertEquals(Rule.Target.ITEM, rule.target);
			assertEquals(ItemID.LOG_BASKET_CLOSED, rule.id);
			assertEquals(Rule.Reference.OBJECT, rule.reference);
			assertEquals(ObjectID.TREE, rule.referenceId);
			assertEquals("Tree", rule.referenceName);
			click("Edit");
			click("Save rule");
			assertEquals(ObjectID.TREE, saved.get().get(0).referenceId);
		});
	}

	@Test
	public void locationDefaultsToWithinFiveTilesAndHasRangeToggle() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			open();
			click("Add rule");
			assertEquals(When.LOCATION, combo(When.class).getSelectedItem());
			assertEquals(Rule.Comparison.WITHIN, combo(Rule.Comparison.class).getSelectedItem());
			assertEquals("5", field("tiles").getText());
			click("Use current tile");
			field("targetId").setText(String.valueOf(ItemID.LOG_BASKET_CLOSED));
			click("Load");
			click("Save rule");
			Rule rule = saved.get().get(0);
			assertEquals(Rule.Comparison.WITHIN, rule.comparison);
			assertEquals(5, rule.tiles);
			assertEquals(new WorldPoint(3200, 3201, 1), WorldPoint.fromCoord(rule.referenceId));
			click(rule.label);
			assertIcon("Show range");
			click("Show range");
			assertIcon("Hide range");
			click("Hide range");
			click("Edit");
			field("tiles").setText("0");
			click("Save rule");
			assertEquals(0, saved.get().get(0).tiles);
			assertEquals(rule.referenceId, saved.get().get(0).referenceId);
		});
	}

	@Test
	public void twoBankStatesCanHaveIndependentNamesAndMenuOrders() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			open();
			click("Add rule");
			field("ruleName").setText("Put away basket");
			combo(When.class).setSelectedItem(When.BANKING);
			assertFalse(combo(Rule.Target.class).isEnabled());
			assertEquals(Rule.BankState.OPEN, combo(Rule.BankState.class).getSelectedItem());
			assertTrue(find(panel, JTextField.class).stream().noneMatch(f -> "tiles".equals(f.getName())));
			find(panel, InventoryDropdown.class).get(0).setSelectedIndex(1);
			assertEquals(Integer.toString(ItemID.LOG_BASKET_CLOSED), field("targetId").getText());
			click("Move down");
			panel.inventoryChanged();
			click("Save rule");
			Rule first = saved.get().get(0);
			assertEquals("Put away basket", first.label);
			assertEquals(Rule.BankState.OPEN, first.bankState);
			assertEquals(List.of("Deposit-All", "Deposit-1"), first.actions);

			click("Edit");
			assertEquals(When.BANKING, combo(When.class).getSelectedItem());
			assertEquals("Put away basket", field("ruleName").getText());
			field("ruleName").setText("Deposit basket");
			click("Save rule");
			click("Deposit basket");
			assertFalse(hasButton("Show range"));
			click("Add rule");
			find(panel, InventoryDropdown.class).get(0).setSelectedIndex(1);
			combo(When.class).setSelectedItem(When.BANKING);
			combo(Rule.BankState.class).setSelectedItem(Rule.BankState.CLOSED);
			field("ruleName").setText("Fill while chopping");
			click("Save rule");
			assertEquals(2, saved.get().size());
			assertEquals("Deposit basket", saved.get().get(0).label);
			assertEquals("Deposit-All", saved.get().get(0).actions.get(0));
			Rule second = saved.get().get(1);
			assertEquals(first.id, second.id);
			assertEquals(Rule.BankState.CLOSED, second.bankState);
			assertEquals(List.of("Fill", "Empty"), second.actions);

			open();
			deleteCard("Deposit basket");
			click("Delete");
			assertEquals(List.of(second), saved.get());
		});
	}

	@Test
	public void inventorySelectorIsOnlyAvailableForInventoryItems() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			open();
			click("Add rule");
			assertEquals(1, find(panel, InventoryDropdown.class).size());
			combo(Rule.Target.class).setSelectedItem(Rule.Target.NPC);
			assertTrue(find(panel, InventoryDropdown.class).isEmpty());
			combo(When.class).setSelectedItem(When.BANKING);
			assertEquals(Rule.Target.ITEM, combo(Rule.Target.class).getSelectedItem());
			assertEquals(1, find(panel, InventoryDropdown.class).size());
			combo(When.class).setSelectedItem(When.BANK_DISTANCE);
			assertTrue(combo(Rule.Target.class).isEnabled());
			assertTrue(find(panel, JTextField.class).stream().anyMatch(f -> "tiles".equals(f.getName())));
		});
	}

	private JComboBox<?> combo(Class<?> itemType)
	{
		return find(panel, JComboBox.class).stream().filter(c -> itemType.isInstance(c.getSelectedItem()))
			.findFirst().orElseThrow();
	}

	private void deleteCard(String label)
	{
		String name = "Delete " + label;
		assertIcon(name);
		JButton delete = find(panel, JButton.class).stream().filter(b -> matches(b, name)).findFirst().orElseThrow();
		assertEquals(RuleIcon.REMOVE, delete.getForeground());
		delete.doClick(0);
	}

	private void assertIcon(String name)
	{
		JButton button = find(panel, JButton.class).stream()
			.filter(b -> name.equals(b.getAccessibleContext().getAccessibleName()))
			.findFirst().orElseThrow(() -> new AssertionError("Missing accessible button " + name));
		assertTrue(name, button.getText() == null || button.getText().isEmpty());
		assertNotNull(name, button.getIcon());
		assertNotNull(name, button.getToolTipText());
		assertFalse(name, button.getToolTipText().isBlank());
	}

	private boolean hasLabel(String text)
	{
		return find(panel, JLabel.class).stream().anyMatch(l -> text.equals(l.getText()));
	}

	private JTextField field(String name)
	{
		return find(panel, JTextField.class).stream().filter(f -> name.equals(f.getName())).findFirst().orElseThrow();
	}

	private static boolean matches(JButton button, String name)
	{
		return name.equals(button.getText()) || name.equals(button.getAccessibleContext().getAccessibleName())
			|| name.equals(button.getToolTipText());
	}

	private boolean hasButton(String text)
	{
		return find(panel, JButton.class).stream().anyMatch(b -> matches(b, text));
	}

	private void click(String text)
	{
		find(panel, JButton.class).stream().filter(b -> b.isEnabled() && matches(b, text))
			.findFirst().orElseThrow(() -> new AssertionError("No button " + text)).doClick(0);
	}

	private static <T extends Component> List<T> find(Container root, Class<T> type)
	{
		List<T> results = new ArrayList<>();
		for (Component child : root.getComponents())
		{
			if (type.isInstance(child))
			{
				results.add(type.cast(child));
			}
			if (child instanceof Container)
			{
				results.addAll(find((Container) child, type));
			}
		}
		return results;
	}
}
