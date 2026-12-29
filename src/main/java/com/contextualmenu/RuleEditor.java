package com.contextualmenu;

import java.awt.BorderLayout;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import net.runelite.client.ui.DynamicGridLayout;
import static com.contextualmenu.Rule.Reference;
import static com.contextualmenu.Sidebar.*;

final class RuleEditor extends JPanel
{
	/** The sidebar groups the three nearest-entity references without changing the saved format. */
	enum When
	{
		LOCATION("Location", Reference.TILE),
		DISTANCE("Distance", null),
		BANKING("Banking", Reference.BANKING),
		BANK_DISTANCE("Bank distance", Reference.BANK);

		private final String label;
		private final Reference reference;

		When(String label, Reference reference)
		{
			this.label = label;
			this.reference = reference;
		}

		static When from(Reference reference)
		{
			for (When value : values())
			{
				if (value.reference == reference)
				{
					return value;
				}
			}
			return DISTANCE;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	private final JComboBox<When> condition = new JComboBox<>(When.values());
	private final JComboBox<Reference> distanceTo = new JComboBox<>(new Reference[]{
		Reference.NPC, Reference.OBJECT, Reference.GROUND_ITEM
	});
	private boolean legacyTarget;
	private final JComboBox<Rule.BankState> bankState = new JComboBox<>(Rule.BankState.values());
	private final JPanel conditionFields = column(4);
	private final JPanel inventoryField = column(0);
	private final InventoryDropdown inventory;
	private Rule.BankState menuState;
	private final JComboBox<Rule.Comparison> comparison = new JComboBox<>(Rule.Comparison.values());
	private final JComboBox<Rule.Target> type = new JComboBox<>(Rule.Target.values());
	private final JTextField tiles = new JTextField("2", 4);
	private final JTextField id = new JTextField();
	private final JTextField title = new JTextField();
	private final JComboBox<Object> nearby = new JComboBox<>();
	private final JButton refreshNearby = button("Refresh", this::refreshNearby);
	private final JButton pickReference = button("Pick reference", this::toggleReferencePicker);
	private final JTextField referenceId = new JTextField();
	private final JPanel referenceFields = column(3);
	private final JLabel referenceName = label("", DIM);
	private ReferenceEntity reference;
	private final JCheckBox highlight = new JCheckBox("Show range in game", true);
	private final RangeOverlay range;
	private List<NearbyEntities.Choice> choices;
	private boolean loading;
	private final JLabel idLabel = label("", DIM);
	private final JButton pick = button("Pick from game", this::togglePicker);
	private final JPanel status = column(2);
	private final JPanel order = column(4);
	private final List<String> actions = new ArrayList<>();
	private final TargetPicker picker;
	private final EntityLookup lookup;
	private final Consumer<Rule> save;
	private TargetMenu selected;
	private int revision;

	RuleEditor(Rule rule, TargetPicker picker, RangeOverlay range, EntityLookup lookup, Consumer<Rule> save, Runnable cancel)
	{
		super(new DynamicGridLayout(0, 1, 0, 7));
		setOpaque(false);
		this.picker = picker;
		this.range = range;
		this.lookup = lookup;
		this.save = save;
		inventory = new InventoryDropdown(lookup, itemId ->
		{
			id.setText(Integer.toString(itemId));
			load();
		});

		title.setName("ruleName");
		id.setName("targetId");
		referenceId.setName("referenceId");
		tiles.setName("tiles");
		add(row(label(rule == null ? "Add rule" : "Edit rule", Color.WHITE), link("Cancel", DIM, cancel)));
		add(label("Rule name", Color.WHITE));
		title.setToolTipText("Leave blank to use the item or NPC name and left click");
		add(title);
		JPanel when = card();
		when.add(label("When", Color.WHITE));
		when.add(conditionSelector(rule));
		tiles.setHorizontalAlignment(SwingConstants.CENTER);
		when.add(conditionFields);
		pickReference.setForeground(GREEN);
		highlight.setOpaque(false);
		add(when);

		JPanel entity = card();
		entity.add(label("Change menu for", Color.WHITE));
		entity.add(type);
		entity.add(inventoryField);
		entity.add(idLabel);
		entity.add(row(id, button("Load", this::load)));
		pick.setForeground(GREEN);
		entity.add(pick);
		add(entity);
		add(status);
		add(order);

		condition.addActionListener(event -> changeReference());
		distanceTo.addActionListener(event -> changeReference());
		bankState.addActionListener(event -> changeMenuState());
		highlight.addActionListener(event -> preview());
		comparison.addActionListener(event -> preview());
		listen(tiles.getDocument(), this::preview);
		referenceId.addActionListener(event -> loadReference());
		listen(referenceId.getDocument(), () ->
		{
			cancelPick();
			reference = null;
			referenceName.setText("Enter an ID and press Find");
			preview();
		});
		nearby.addActionListener(event ->
		{
			Object value = nearby.getSelectedItem();
			if (value instanceof NearbyEntities.Choice)
			{
				useReference(((NearbyEntities.Choice) value).entity);
				nearby.setSelectedIndex(0);
			}
		});
		type.addActionListener(event ->
		{
			id.setText("");
			invalidateTarget();
			refreshInventory();
		});
		id.addActionListener(event -> load());
		listen(id.getDocument(), this::invalidateTarget);
		changeReference();
		if (rule != null)
		{
			if (rule.reference.needsId())
			{
				useReference(new ReferenceEntity(rule.reference, rule.referenceId, rule.referenceName));
			}
			if (rule.reference == Reference.BANKING)
			{
				bankState.setSelectedItem(rule.bankState);
			}
			else
			{
				comparison.setSelectedItem(rule.comparison);
				tiles.setText(Integer.toString(rule.tiles));
			}
			if (!rule.label.equals(autoLabel(rule.name, rule.actions.get(0))))
			{
				title.setText(rule.label);
			}
			use(new TargetMenu(rule.target, rule.id, rule.name, rule.actions));
		}
		else
		{
			invalidateTarget();
		}
		refreshInventory();
		preview();
	}

	private JPanel conditionSelector(Rule rule)
	{
		JPanel selector = column(0);
		condition.getAccessibleContext().setAccessibleName("When");
		distanceTo.getAccessibleContext().setAccessibleName("Distance to nearest");
		if (rule != null)
		{
			condition.setSelectedItem(When.from(rule.reference));
			legacyTarget = rule.reference == Reference.TARGET;
			if (legacyTarget)
			{
				// Preserve the original instance-specific check until the user requests a change.
				selector.add(row(label(rule.distanceLabel(), DIM), link("Change", GREEN, () ->
				{
					legacyTarget = false;
					selector.removeAll();
					selector.add(condition);
					Reference kind = rule.target == Rule.Target.NPC ? Reference.NPC : Reference.GROUND_ITEM;
					distanceTo.setSelectedItem(kind);
					useReference(new ReferenceEntity(kind, rule.id, rule.name));
					refresh(selector);
				})));
				return selector;
			}
			if (condition.getSelectedItem() == When.DISTANCE)
			{
				distanceTo.setSelectedItem(rule.reference);
			}
		}
		selector.add(condition);
		return selector;
	}

	void refreshInventory()
	{
		inventoryField.removeAll();
		if (target() == Rule.Target.ITEM)
		{
			inventoryField.add(inventory);
			inventory.reload();
		}
		refresh(inventoryField);
	}

	private Rule.Target target()
	{
		return (Rule.Target) type.getSelectedItem();
	}

	void cancelPick()
	{
		picker.cancel();
		pick.setText("Pick from game");
		pickReference.setText("Pick reference");
		revision++;
		message("", DIM);
	}

	private void invalidateTarget()
	{
		cancelPick();
		selected = null;
		inventory.select(-1);
		actions.clear();
		order.removeAll();
		idLabel.setText(target() == Rule.Target.NPC ? "NPC ID" : "Item ID");
		preview();
		refresh(this);
	}

	private Reference distanceType()
	{
		if (legacyTarget)
		{
			return Reference.TARGET;
		}
		When when = (When) condition.getSelectedItem();
		return when == When.DISTANCE ? (Reference) distanceTo.getSelectedItem() : when.reference;
	}

	void preview()
	{
		range.show(null);
		Reference origin = distanceType();
		if (origin == Reference.BANKING || !highlight.isSelected() || (origin.needsId() && reference == null)
			|| (origin == Reference.TARGET && (selected == null || target() == Rule.Target.ITEM)))
		{
			return;
		}
		try
		{
			int value = Integer.parseInt(tiles.getText().trim());
			if (value >= 0 && value <= origin.limit())
			{
				range.show(new RangeOverlay.Preview(origin, reference == null ? -1 : reference.id,
					(Rule.Comparison) comparison.getSelectedItem(), value, target(), selected == null ? -1 : selected.id));
			}
		}
		catch (NumberFormatException ignored)
		{
			// The user is still typing. Validate the final value on Save.
		}
	}

	private void refreshNearby()
	{
		if (loading)
		{
			return;
		}
		loading = true;
		refreshNearby.setEnabled(false);
		nearby.removeAllItems();
		nearby.addItem("Loading...");
		lookup.nearby(result ->
		{
			choices = result;
			loading = false;
			populateNearby();
			refreshNearby.setEnabled(true);
		});
	}

	private void populateNearby()
	{
		nearby.removeAllItems();
		if (choices == null)
		{
			nearby.addItem("Log in to see nearby");
			return;
		}
		List<NearbyEntities.Choice> matches = new ArrayList<>();
		for (NearbyEntities.Choice choice : choices)
		{
			if (choice.entity.type == distanceType())
			{
				matches.add(choice);
			}
		}
		nearby.addItem(matches.isEmpty() ? "Nothing nearby" : "Choose nearby...");
		matches.forEach(nearby::addItem);
		refresh(nearby);
	}

	private void changeMenuState()
	{
		Rule.BankState next = distanceType() == Reference.BANKING
			? (Rule.BankState) bankState.getSelectedItem() : null;
		if (menuState != next)
		{
			menuState = next;
			cancelPick();
			if (target() == Rule.Target.ITEM && !id.getText().isBlank())
			{
				load();
			}
		}
	}

	private void changeReference()
	{
		cancelPick();
		referenceFields.removeAll();
		reference = null;
		referenceId.setText("");
		referenceName.setToolTipText(null);
		Reference origin = distanceType();
		conditionFields.removeAll();
		boolean banking = origin == Reference.BANKING;
		type.setEnabled(!banking);
		if (banking)
		{
			if (target() != Rule.Target.ITEM)
			{
				type.setSelectedItem(Rule.Target.ITEM);
			}
			conditionFields.add(bankState);
			conditionFields.add(note("Uses the full bank interface.", DIM));
			changeMenuState();
			preview();
			refresh(conditionFields);
			return;
		}
		if (condition.getSelectedItem() == When.DISTANCE && !legacyTarget)
		{
			JPanel nearest = new JPanel(new BorderLayout(6, 0));
			nearest.setOpaque(false);
			nearest.add(label("Nearest", DIM), BorderLayout.WEST);
			nearest.add(distanceTo, BorderLayout.CENTER);
			conditionFields.add(nearest);
		}
		conditionFields.add(row(comparison, row(tiles, label("tiles", DIM))));
		conditionFields.add(referenceFields);
		conditionFields.add(highlight);
		if (origin == Reference.TILE)
		{
			comparison.setSelectedItem(Rule.Comparison.WITHIN);
			tiles.setText("5");
			referenceName.setText("No tile selected");
			referenceFields.add(referenceName);
			referenceFields.add(button("Use current tile", this::captureTile));
		}
		else if (origin.needsId())
		{
			referenceFields.add(label("Nearby", DIM));
			referenceFields.add(row(nearby, refreshNearby));
			referenceFields.add(pickReference);
			referenceName.setText("Enter an ID and press Find");
			referenceFields.add(row(referenceId, button("Find", this::loadReference)));
			referenceFields.add(referenceName);
			refreshNearby();
		}
		else if (origin == Reference.BANK)
		{
			referenceFields.add(note("Nearest banker, booth or usable bank chest.", DIM));
		}
		changeMenuState();
		preview();
		refresh(conditionFields);
	}

	private void captureTile()
	{
		cancelPick();
		int request = revision;
		lookup.here(entity ->
		{
			if (request == revision)
			{
				if (entity == null)
				{
					message("Log in and stand on the tile you want to save.", RED);
					return;
				}
				useReference(entity);
			}
		});
	}

	private void loadReference()
	{
		cancelPick();
		int number;
		try
		{
			number = Integer.parseInt(referenceId.getText().trim());
		}
		catch (NumberFormatException ex)
		{
			message("Enter a nearby entity ID.", RED);
			return;
		}
		int request = revision;
		lookup.loadReference(distanceType(), number, result ->
		{
			if (request == revision)
			{
				useReference(result);
			}
		});
	}

	private void toggleReferencePicker()
	{
		if (picker.active())
		{
			cancelPick();
			return;
		}
		revision++;
		pickReference.setText("Cancel picker");
		message("Click a nearby NPC, object or ground item to measure distance to it.", GREEN);
		picker.startReference(this::useReference);
	}

	private void useReference(ReferenceEntity entity)
	{
		cancelPick();
		if (entity == null)
		{
			message("Pick a world object, NPC or ground item, or check the ID.", RED);
			return;
		}
		if (entity.type != distanceType())
		{
			// A reference picked in game can be a different kind of entity.
			distanceTo.setSelectedItem(entity.type);
		}
		if (entity.type != Reference.TILE)
		{
			referenceId.setText(Integer.toString(entity.id));
		}
		reference = entity;
		referenceName.setText(entity.name);
		referenceName.setToolTipText(entity.name);
		preview();
		refresh(this);
	}

	private void togglePicker()
	{
		if (picker.active())
		{
			cancelPick();
			return;
		}
		revision++;
		pick.setText("Cancel picker");
		message(menuState == null ? "Click an item or NPC in game. The click selects it without using it."
			: "Click an item in your backpack to select it.", GREEN);
		picker.start(menuState, this::use);
	}

	private void load()
	{
		invalidateTarget();
		int number;
		try
		{
			number = Integer.parseInt(id.getText().trim());
			if (number < 0 || number > 65535)
			{
				throw new NumberFormatException();
			}
		}
		catch (NumberFormatException ex)
		{
			message("Enter an ID from 0 to 65535.", RED);
			return;
		}
		int request = revision;
		message("Loading actions...", DIM);
		Consumer<TargetMenu> callback = result ->
		{
			if (request == revision)
			{
				use(result);
			}
		};
		if (menuState == null)
		{
			lookup.load(target(), number, callback);
		}
		else
		{
			lookup.loadBankItem(number, menuState, callback);
		}
	}

	private void use(TargetMenu menu)
	{
		cancelPick();
		if (menu == null)
		{
			message("No supported actions found. Check the ID or pick an item or NPC while logged in.", RED);
			return;
		}
		if (target() != menu.target)
		{
			type.setSelectedItem(menu.target);
		}
		id.setText(Integer.toString(menu.id));
		selected = menu;
		if (menu.target == Rule.Target.ITEM)
		{
			inventory.select(menu.id);
		}
		preview();
		actions.clear();
		actions.addAll(menu.actions);
		renderActions();
	}

	private void renderActions()
	{
		order.removeAll();
		order.add(label(selected.name + "  #" + selected.id, Color.WHITE));
		order.add(label("Menu order", Color.WHITE));
		if (menuState == Rule.BankState.OPEN)
		{
			order.add(note("Open the bank and press Load for this item's live bank options.", DIM));
		}
		if (selected.target == Rule.Target.GROUND_ITEM && actions.size() == 1)
		{
			order.add(note("Pick the item in game to include any extra ground actions.", DIM));
		}
		JPanel options = card();
		String first = actions.get(0);
		options.add(label("Left-click", actionColor(first)));
		for (int i = 0; i < actions.size(); i++)
		{
			int index = i;
			JLabel name = label(actions.get(i), i == 0 ? actionColor(first) : Color.WHITE);
			options.add(row(name, buttons(arrow(true, i > 0, () -> moveEntry(index, -1)),
				arrow(false, i + 1 < actions.size(), () -> moveEntry(index, 1)))));
		}
		order.add(options);
		JButton submit = button("Save rule", this::submit);
		submit.setForeground(GREEN);
		order.add(submit);
		refresh(this);
	}

	private void moveEntry(int index, int delta)
	{
		Collections.swap(actions, index, index + delta);
		renderActions();
	}

	private static String autoLabel(String name, String primary)
	{
		String label = name + " - " + primary;
		return label.substring(0, Math.min(40, label.length()));
	}

	private void submit()
	{
		String label = title.getText().trim();
		if (label.isEmpty())
		{
			label = autoLabel(selected.name, actions.get(0));
		}
		if (label.length() > 40 || label.contains("<") || label.contains(">"))
		{
			message("Use up to 40 characters without angle brackets.", RED);
			return;
		}

		Reference origin = distanceType();
		if (origin == Reference.BANKING)
		{
			cancelPick();
			save.accept(Rule.banking(selected.id, selected.name, actions, label, menuState));
			return;
		}
		if (origin.needsId() && reference == null)
		{
			message(origin == Reference.TILE ? "Press Use current tile to save a position."
				: "Choose a nearby entity, pick one, or enter its ID and press Find.", RED);
			return;
		}
		if (origin == Reference.TARGET && target() == Rule.Target.ITEM)
		{
			message("Inventory items have no tile. Choose a nearby entity instead.", RED);
			return;
		}
		int distance;
		try
		{
			distance = Integer.parseInt(tiles.getText().trim());
			if (distance < 0 || distance > origin.limit())
			{
				throw new NumberFormatException();
			}
		}
		catch (NumberFormatException ex)
		{
			message("Enter a whole number from 0 to " + origin.limit() + " tiles.", RED);
			return;
		}
		cancelPick();
		save.accept(new Rule(selected.target, selected.id, selected.name,
			(Rule.Comparison) comparison.getSelectedItem(), distance, actions, label, origin,
			reference == null ? -1 : reference.id, reference == null ? "" : reference.name));
	}

	void message(String text, Color color)
	{
		status.removeAll();
		if (!text.isEmpty())
		{
			status.add(note(text, color));
		}
		refresh(status);
	}
}
