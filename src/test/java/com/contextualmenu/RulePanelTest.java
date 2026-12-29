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
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;
import static org.junit.Assert.*;

/** Exercise just the plugin's Swing panel with an in-memory list and a stub item lookup. */
public class RulePanelTest
{
	private final RuleCodec codec = new RuleCodec(RuneLiteAPI.GSON);
	private final AtomicReference<List<Rule>> saved = new AtomicReference<>(List.of());
	private RulePanel panel;

	private void open()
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
				callback.accept(new ReferenceEntity(type, id, "Tree"));
			}
		};
		panel = new RulePanel(new TargetPicker(null, null, null), new RangeOverlay(null, null), lookup, codec, saved::set);
		panel.load(saved.get());
	}

	@Test
	public void addReorderSearchExpandEditAndDelete() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			open();
			click("+ Add rule");
			find(panel, JComboBox.class).get(0).setSelectedItem(Rule.Reference.BANK);
			field("targetId").setText(String.valueOf(ItemID.LOG_BASKET_CLOSED));
			click("Load");
			field("ruleName").setText("Away from bank");
			click("▼");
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
	public void selectingNearbyObjectPreservesIndependentMenuTarget() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			open();
			click("+ Add rule");
			find(panel, JComboBox.class).get(0).setSelectedItem(Rule.Reference.OBJECT);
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
			click("+ Add rule");
			JComboBox<?> when = find(panel, JComboBox.class).get(0);
			assertEquals(Rule.Reference.NPC, when.getSelectedItem());
			when.setSelectedItem(Rule.Reference.TILE);
			click("Use current tile");
			field("targetId").setText(String.valueOf(ItemID.LOG_BASKET_CLOSED));
			click("Load");
			click("Save rule");
			Rule rule = saved.get().get(0);
			assertEquals(Rule.Comparison.WITHIN, rule.comparison);
			assertEquals(5, rule.tiles);
			assertEquals(new WorldPoint(3200, 3201, 1), WorldPoint.fromCoord(rule.referenceId));
			click(rule.label);
			click("Show range");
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
			click("+ Add rule");
			field("ruleName").setText("Put away basket");
			combo(Rule.Reference.class).setSelectedItem(Rule.Reference.BANKING);
			assertFalse(combo(Rule.Target.class).isEnabled());
			assertEquals(Rule.BankState.OPEN, combo(Rule.BankState.class).getSelectedItem());
			assertTrue(find(panel, JTextField.class).stream().noneMatch(f -> "tiles".equals(f.getName())));
			find(panel, InventoryDropdown.class).get(0).setSelectedIndex(1);
			assertEquals(Integer.toString(ItemID.LOG_BASKET_CLOSED), field("targetId").getText());
			click("▼");
			panel.inventoryChanged();
			click("Save rule");
			Rule first = saved.get().get(0);
			assertEquals("Put away basket", first.label);
			assertEquals(Rule.BankState.OPEN, first.bankState);
			assertEquals(List.of("Deposit-All", "Deposit-1"), first.actions);

			click("Edit");
			assertEquals("Put away basket", field("ruleName").getText());
			field("ruleName").setText("Deposit basket");
			click("Save rule");
			click("Deposit basket");
			assertFalse(hasButton("Show range"));
			click("+ Add rule");
			find(panel, InventoryDropdown.class).get(0).setSelectedIndex(1);
			combo(Rule.Reference.class).setSelectedItem(Rule.Reference.BANKING);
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
			click("+ Add rule");
			assertEquals(1, find(panel, InventoryDropdown.class).size());
			combo(Rule.Target.class).setSelectedItem(Rule.Target.NPC);
			assertTrue(find(panel, InventoryDropdown.class).isEmpty());
			combo(Rule.Reference.class).setSelectedItem(Rule.Reference.BANKING);
			assertEquals(Rule.Target.ITEM, combo(Rule.Target.class).getSelectedItem());
			assertEquals(1, find(panel, InventoryDropdown.class).size());
			combo(Rule.Reference.class).setSelectedItem(Rule.Reference.BANK);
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
		JButton button = find(panel, JButton.class).stream()
			.filter(b -> ("Delete " + label).equals(b.getAccessibleContext().getAccessibleName()))
			.findFirst().orElseThrow();
		assertEquals("×", button.getText());
		button.doClick(0);
	}

	private JTextField field(String name)
	{
		return find(panel, JTextField.class).stream().filter(f -> name.equals(f.getName())).findFirst().orElseThrow();
	}

	private boolean hasButton(String text)
	{
		return find(panel, JButton.class).stream().anyMatch(b -> text.equals(b.getText()));
	}

	private void click(String text)
	{
		find(panel, JButton.class).stream().filter(b -> b.isEnabled() && text.equals(b.getText()))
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
