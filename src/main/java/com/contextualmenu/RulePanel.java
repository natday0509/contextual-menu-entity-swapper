package com.contextualmenu;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.IconTextField;
import static com.contextualmenu.Sidebar.*;

final class RulePanel extends PluginPanel
{
	private final TargetPicker picker;
	private final RangeOverlay range;
	private Rule shown;
	private final EntityLookup lookup;
	private final RuleCodec codec;
	private final Consumer<List<Rule>> save;
	private final JPanel cards = column(10);
	private final JPanel body = column(9);
	private final JPanel header = new JPanel(new BorderLayout(0, 6));
	private final JScrollPane scroll = new JScrollPane();
	private int lastPosition;
	private final JPanel status = column(3);
	private final IconTextField search = new IconTextField();
	private final Set<Rule> expanded = new HashSet<>();
	private List<Rule> rules;
	private RuleEditor editor;

	RulePanel(TargetPicker picker, RangeOverlay range, EntityLookup lookup, RuleCodec codec, Consumer<List<Rule>> save)
	{
		super(false);
		this.picker = picker;
		this.range = range;
		this.lookup = lookup;
		this.codec = codec;
		this.save = save;
		setLayout(new BorderLayout(0, 10));
		setBorder(new EmptyBorder(9, 10, 10, 10));
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		header.setOpaque(false);

		// Keep the controls fixed and let the viewport constrain long rule names.
		JPanel content = new JPanel(new BorderLayout())
		{
			@Override
			public Dimension getPreferredSize()
			{
				return new Dimension(PANEL_WIDTH - 20, super.getPreferredSize().height);
			}
		};
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);
		content.add(body, BorderLayout.NORTH);
		scroll.setViewportView(content);
		scroll.setBorder(null);
		scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		add(scroll, BorderLayout.CENTER);

		search.setPreferredSize(new Dimension(0, 30));
		search.setMinimumSize(new Dimension(0, 30));
		search.setIcon(IconTextField.Icon.SEARCH);
		search.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		search.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		search.setToolTipText("Search rules, actions or IDs");
		listen(search.getDocument(), () ->
		{
			scroll.getVerticalScrollBar().setValue(0);
			renderCards();
		});
	}

	void load(List<Rule> rules)
	{
		this.rules = List.copyOf(rules);
		expanded.clear();
		shown = null;
		range.show(null);
		search.setText("");
		lastPosition = 0;
		showList();
	}

	@Override
	public void onActivate()
	{
		if (editor != null)
		{
			editor.refreshInventory();
			editor.preview();
		}
	}

	void inventoryChanged()
	{
		if (editor != null)
		{
			editor.refreshInventory();
		}
	}

	@Override
	public void onDeactivate()
	{
		if (editor != null)
		{
			editor.cancelPick();
			range.showRule(shown);
		}
	}

	private void resetView()
	{
		onDeactivate();
		editor = null;
		status.removeAll();
		status.setVisible(false);
		if (header.getParent() == this)
		{
			lastPosition = scroll.getVerticalScrollBar().getValue();
			remove(header);
			header.removeAll();
		}
		body.removeAll();
		scroll.getVerticalScrollBar().setValue(0);
	}

	private void showList()
	{
		resetView();
		JButton help = RuleIcon.HELP.button("Help", RuleIcon.MUTED, this::showHelp);
		help.setPreferredSize(new Dimension(18, 18));
		JLabel headingText = new JLabel("Menu rules");
		headingText.setForeground(Color.WHITE);
		JPanel heading = row(headingText, help);
		JButton expand = RuleIcon.EXPAND.button("Expand all", RuleIcon.MUTED, () -> toggleAll(true));
		JButton collapse = RuleIcon.COLLAPSE.button("Collapse all", RuleIcon.MUTED, () -> toggleAll(false));
		JButton export = RuleIcon.EXPORT.button("Export all", Color.WHITE, () -> export(rules));
		expand.setEnabled(!rules.isEmpty());
		collapse.setEnabled(!rules.isEmpty());
		export.setEnabled(!rules.isEmpty());
		JPanel tools = strip(expand, collapse, export,
			RuleIcon.IMPORT.button("Import", RuleIcon.CREATE, this::showImport),
			RuleIcon.ADD.button("Add rule", RuleIcon.CREATE, () -> edit(-1)));
		JPanel controls = column(2);
		controls.add(heading);
		controls.add(tools);
		header.add(controls, BorderLayout.NORTH);
		header.add(search, BorderLayout.CENTER);
		header.add(status, BorderLayout.SOUTH);
		add(header, BorderLayout.NORTH);
		body.add(cards);
		renderCards();
		refresh(this);
		if (lastPosition > 0)
		{
			SwingUtilities.invokeLater(() ->
			{
				if (header.getParent() == this)
				{
					scroll.getVerticalScrollBar().setValue(lastPosition);
				}
			});
		}
	}

	private static JPanel strip(JButton... actions)
	{
		JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
		panel.setOpaque(false);
		for (JButton action : actions)
		{
			panel.add(action);
		}
		return panel;
	}

	private void toggleAll(boolean open)
	{
		expanded.clear();
		if (open)
		{
			expanded.addAll(rules);
		}
		renderCards();
	}

	private void showHelp()
	{
		resetView();
		body.add(row(label("Menu rules", Color.WHITE), link("Back", DIM, this::showList)));
		body.add(note("The first matching rule wins. Use the arrows to change priority.", DIM));
		body.add(hint(RuleIcon.ADD, "Add a rule"));
		body.add(hint(RuleIcon.EXPAND, "Expand all rules"));
		body.add(hint(RuleIcon.COLLAPSE, "Collapse all rules"));
		body.add(hint(RuleIcon.DETAILS, "Show the condition and menu order"));
		body.add(hint(RuleIcon.RANGE, "Preview the range in game"));
		body.add(hint(RuleIcon.EXPORT, "Copy one rule or all rules"));
		body.add(hint(RuleIcon.IMPORT, "Preview and import shared rules"));
		body.add(hint(RuleIcon.DELETE, "Delete a rule after confirmation"));
		refresh(this);
	}

	private static JPanel hint(RuleIcon icon, String text)
	{
		JPanel panel = new JPanel(new BorderLayout(8, 0));
		panel.setOpaque(false);
		JLabel symbol = new JLabel(icon);
		symbol.setForeground(icon == RuleIcon.DELETE ? RuleIcon.REMOVE : Color.WHITE);
		panel.add(symbol, BorderLayout.WEST);
		panel.add(note(text, DIM), BorderLayout.CENTER);
		return panel;
	}

	private void renderCards()
	{
		cards.removeAll();
		String query = search.getText().trim().toLowerCase(Locale.ROOT);
		for (int i = 0; i < rules.size(); i++)
		{
			Rule rule = rules.get(i);
			String terms = rule.label + " " + rule.name + " " + rule.id + " " + rule.target
				+ " " + condition(rule) + " " + rule.distanceLabel() + " " + String.join(" ", rule.actions);
			if (terms.toLowerCase(Locale.ROOT).contains(query))
			{
				cards.add(ruleCard(i, rule));
			}
		}
		if (rules.isEmpty())
		{
			cards.add(note("Click + to add your first rule.", DIM));
		}
		else if (cards.getComponentCount() == 0)
		{
			cards.add(label("No matching rules", DIM));
		}
		refresh(cards);
	}

	private JPanel ruleCard(int index, Rule rule)
	{
		JPanel card = column(0);
		card.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		card.setOpaque(true);
		boolean open = expanded.contains(rule);
		Runnable toggle = () ->
		{
			if (!expanded.remove(rule))
			{
				expanded.add(rule);
			}
			renderCards();
		};
		JButton title = link(rule.label, Color.WHITE, toggle);
		title.setHorizontalAlignment(SwingConstants.LEFT);
		title.setToolTipText(rule.label);
		JPanel name = row(title, link("Edit", RuleIcon.MUTED, () -> edit(index)));
		name.setBorder(new EmptyBorder(0, 6, 0, 8));
		name.setPreferredSize(new Dimension(0, 26));
		card.add(name);

		JButton details = RuleIcon.DETAILS.button(open ? "Hide details" : "Show details",
			open ? GREEN : Color.WHITE, toggle);
		JButton up = RuleIcon.UP.button("Move up", RuleIcon.MUTED, () -> moveEntry(index, -1));
		JButton down = RuleIcon.DOWN.button("Move down", RuleIcon.MUTED, () -> moveEntry(index, 1));
		up.setEnabled(index > 0);
		down.setEnabled(index + 1 < rules.size());
		JPanel tools = strip();
		if (rule.reference != Rule.Reference.BANKING)
		{
			boolean preview = shown == rule;
			tools.add(RuleIcon.RANGE.button(preview ? "Hide range" : "Show range", preview ? GREEN : Color.WHITE, () ->
			{
				shown = shown == rule ? null : rule;
				range.showRule(shown);
				renderCards();
			}));
		}
		JButton export = RuleIcon.EXPORT.button("Export " + rule.label, Color.WHITE, () -> export(List.of(rule)));
		JButton delete = RuleIcon.DELETE.button("Delete " + rule.label, RuleIcon.REMOVE, () -> confirmDelete(index));
		tools.add(export);
		tools.add(delete);
		JPanel actions = row(strip(details, up, down), tools);
		actions.setBorder(divider(7, 2, 8, 3));
		card.add(actions);
		if (open)
		{
			card.add(ruleDetails(rule));
		}
		return card;
	}

	private static Border divider(int top, int left, int bottom, int right)
	{
		return BorderFactory.createCompoundBorder(
			BorderFactory.createMatteBorder(1, 0, 0, 0, ColorScheme.DARK_GRAY_COLOR),
			new EmptyBorder(top, left, bottom, right));
	}

	private static JPanel ruleDetails(Rule rule)
	{
		JPanel details = column(3);
		details.setBorder(divider(6, 7, 8, 7));
		details.add(label(condition(rule), Color.WHITE));
		String reference = rule.reference == Rule.Reference.BANKING ? "" : rule.distanceLabel() + "\n";
		JTextArea target = note(reference + rule.target + "  #" + rule.id + "\n" + rule.name, DIM);
		target.setBorder(null);
		details.add(target);
		details.add(label("Menu order", Color.WHITE));
		for (int i = 0; i < rule.actions.size(); i++)
		{
			String action = rule.actions.get(i);
			details.add(label((i + 1) + ".  " + action, i == 0 ? actionColor(action) : DIM));
		}
		return details;
	}

	private void confirmDelete(int index)
	{
		resetView();
		body.add(note("Delete '" + rules.get(index).label + "'?", Color.WHITE));
		JButton remove = button("Delete", () ->
		{
			List<Rule> next = new ArrayList<>(rules);
			next.remove(index);
			commit(next);
		});
		remove.setForeground(RuleIcon.REMOVE);
		body.add(buttons(button("Cancel", this::showList), remove));
		refresh(this);
	}

	private void moveEntry(int index, int delta)
	{
		List<Rule> next = new ArrayList<>(rules);
		Collections.swap(next, index, index + delta);
		commit(next);
	}

	private void edit(int index)
	{
		resetView();
		Rule existing = index < 0 ? null : rules.get(index);
		editor = new RuleEditor(existing, picker, range, lookup, rule ->
		{
			List<Rule> next = new ArrayList<>(rules);
			if (existing == null)
			{
				next.add(rule);
			}
			else
			{
				next.set(index, rule);
			}
			commit(next);
		}, this::showList);
		body.add(editor);
		refresh(this);
	}

	private void commit(List<Rule> next)
	{
		try
		{
			List<Rule> snapshot = List.copyOf(next);
			save.accept(snapshot);
			rules = snapshot;
			if (shown != null && !rules.contains(shown))
			{
				shown = null;
				range.show(null);
			}
			expanded.retainAll(rules);
			search.setText("");
			showList();
		}
		catch (IllegalArgumentException ex)
		{
			if (editor == null)
			{
				notice(ex.getMessage(), RED);
			}
			else
			{
				editor.message(ex.getMessage(), RED);
			}
		}
	}

	private void export(List<Rule> selected)
	{
		try
		{
			StringSelection data = new StringSelection(codec.encode(selected));
			Toolkit.getDefaultToolkit().getSystemClipboard().setContents(data, null);
			notice(selected.size() == 1 ? "Rule copied to clipboard." : selected.size() + " rules copied to clipboard.", GREEN);
		}
		catch (IllegalStateException | IllegalArgumentException ex)
		{
			notice("Couldn't copy rules. Please try again.", RED);
		}
	}

	private void showImport()
	{
		resetView();
		body.add(row(label("Import rules", Color.WHITE), link("Cancel", DIM, this::showList)));
		body.add(note("Paste exported rules to review them before adding them to your list.", DIM));
		JTextArea input = new JTextArea(5, 12);
		input.setLineWrap(true);
		body.add(new JScrollPane(input));
		body.add(button("Preview", () -> preview(input.getText())));
		body.add(status);
		listen(input.getDocument(), () -> notice("", DIM));
		refresh(this);
	}

	private void preview(String text)
	{
		try
		{
			List<Rule> incoming = codec.decode(text);
			if (incoming.isEmpty() || rules.size() + incoming.size() > RuleCodec.MAX_RULES)
			{
				notice("Import at least one rule. The list holds up to " + RuleCodec.MAX_RULES + ".", RED);
				return;
			}
			notice("Check each ID and left click. Imported rules go below your existing rules.", DIM);
			for (Rule rule : incoming)
			{
				JPanel card = card();
				card.add(label(rule.label, Color.WHITE));
				card.add(note(rule.target + "  #" + rule.id + "\n" + rule.name + " / " + condition(rule) + "\n" + rule.distanceLabel(), DIM));
				String first = rule.actions.get(0);
				card.add(note("Left-click  " + first, actionColor(first)));
				if (actionColor(first) == RED)
				{
					card.add(note("Warning! This action can remove your item.", RED));
				}
				status.add(card);
			}
			status.add(button("Import " + incoming.size() + (incoming.size() == 1 ? " rule" : " rules"), () ->
			{
				List<Rule> next = new ArrayList<>(rules);
				next.addAll(incoming);
				commit(next);
			}));
			refresh(status);
		}
		catch (IllegalArgumentException ex)
		{
			notice(ex.getMessage(), RED);
		}
	}

	void notice(String text, Color color)
	{
		status.removeAll();
		status.setVisible(!text.isEmpty());
		if (!text.isEmpty())
		{
			status.add(note(text, color));
		}
		refresh(status);
	}
}
