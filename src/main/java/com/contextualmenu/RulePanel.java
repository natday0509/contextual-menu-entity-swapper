package com.contextualmenu;

import java.awt.Color;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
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
	private final JPanel cards = column(8);
	private final JPanel status = column(3);
	private final IconTextField search = new IconTextField();
	private final Set<Rule> expanded = new HashSet<>();
	private List<Rule> rules;
	private RuleEditor editor;

	RulePanel(TargetPicker picker, RangeOverlay range, EntityLookup lookup, RuleCodec codec, Consumer<List<Rule>> save)
	{
		this.picker = picker;
		this.range = range;
		this.lookup = lookup;
		this.codec = codec;
		this.save = save;
		setLayout(new DynamicGridLayout(0, 1, 0, 9));
		search.setIcon(IconTextField.Icon.SEARCH);
		search.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		search.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		search.setToolTipText("Search rules, actions or IDs");
		listen(search.getDocument(), this::renderCards);
	}

	void load(List<Rule> rules)
	{
		this.rules = List.copyOf(rules);
		expanded.clear();
		shown = null;
		range.show(null);
		search.setText("");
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
		removeAll();
		getScrollPane().getVerticalScrollBar().setValue(0);
	}

	private void showList()
	{
		resetView();
		add(row(label("Menu rules", Color.WHITE), link("+ Add rule", GREEN, () -> edit(-1))));
		JButton export = link("Export all", DIM, () -> export(rules));
		export.setEnabled(!rules.isEmpty());
		JButton share = link("Import", DIM, this::showImport);
		share.setHorizontalAlignment(SwingConstants.LEFT);
		add(row(share, export));
		add(search);
		add(status);
		add(cards);
		renderCards();
		refresh(this);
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
			cards.add(note("Add a rule to change an item or NPC's left click.", DIM));
		}
		else if (cards.getComponentCount() == 0)
		{
			cards.add(label("No matching rules", DIM));
		}
		else if (rules.size() > 1)
		{
			cards.add(note("The first matching rule wins.", DIM));
		}
		refresh(cards);
	}

	private JPanel ruleCard(int index, Rule rule)
	{
		JPanel card = card();
		boolean open = expanded.contains(rule);
		JButton header = link(rule.label, Color.WHITE, () ->
		{
			if (open)
			{
				expanded.remove(rule);
			}
			else
			{
				expanded.add(rule);
			}
			renderCards();
		});
		header.setIcon(disclosure(open));
		header.setHorizontalAlignment(SwingConstants.LEFT);
		header.setToolTipText(rule.label);
		card.add(row(header, link("Edit", DIM, () -> edit(index))));
		String first = rule.actions.get(0);
		card.add(row(label(condition(rule), DIM), label(first, actionColor(first))));
		if (!open && rule.reference.needsId())
		{
			card.add(label(rule.distanceLabel(), DIM));
		}
		if (open)
		{
			card.add(note(rule.name + "  #" + rule.id + "\n" + rule.target + "\n" + rule.distanceLabel(), DIM));
			card.add(label("Menu order", Color.WHITE));
			for (int i = 0; i < rule.actions.size(); i++)
			{
				card.add(label((i + 1) + ".  " + rule.actions.get(i), i == 0 ? actionColor(first) : DIM));
			}
			if (rule.reference != Rule.Reference.BANKING)
			{
				card.add(button(shown == rule ? "Hide range" : "Show range", () ->
				{
					shown = shown == rule ? null : rule;
					range.showRule(shown);
					renderCards();
				}));
			}
			card.add(row(label("Priority", DIM), buttons(arrow(true, index > 0, () -> moveEntry(index, -1)),
				arrow(false, index + 1 < rules.size(), () -> moveEntry(index, 1)))));
		}
		JButton delete = link("×", Color.WHITE, () -> confirmDelete(index));
		delete.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
		delete.setToolTipText("Delete " + rule.label);
		delete.getAccessibleContext().setAccessibleName("Delete " + rule.label);
		JButton export = link("Export", Color.WHITE, () -> export(List.of(rule)));
		card.add(row(label(rule.target.label, DIM), row(export, delete)));
		return card;
	}

	private void confirmDelete(int index)
	{
		resetView();
		add(note("Delete '" + rules.get(index).label + "'?", Color.WHITE));
		JButton remove = button("Delete", () ->
		{
			List<Rule> next = new ArrayList<>(rules);
			next.remove(index);
			commit(next);
		});
		remove.setForeground(RED);
		add(buttons(button("Cancel", this::showList), remove));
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
		add(editor);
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
		add(row(label("Import rules", Color.WHITE), link("Cancel", DIM, this::showList)));
		add(note("Paste exported rules to review them before adding them to your list.", DIM));
		JTextArea input = new JTextArea(5, 12);
		input.setLineWrap(true);
		add(new JScrollPane(input));
		add(button("Preview", () -> preview(input.getText())));
		add(status);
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
		if (!text.isEmpty())
		{
			status.add(note(text, color));
		}
		refresh(status);
	}
}
