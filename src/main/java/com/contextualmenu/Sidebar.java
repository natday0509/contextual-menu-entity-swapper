package com.contextualmenu;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.image.BufferedImage;
import java.util.Locale;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.Document;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.util.SwingUtil;

final class Sidebar
{
	static final Color GREEN = new Color(87, 201, 119);
	static final Color DIM = new Color(175, 175, 175);
	static final Color ORANGE = ColorScheme.BRAND_ORANGE;
	static final Color RED = new Color(255, 134, 120);

	private Sidebar()
	{
	}

	static JPanel column(int gap)
	{
		JPanel panel = new JPanel(new DynamicGridLayout(0, 1, 0, gap));
		panel.setOpaque(false);
		return panel;
	}

	static JPanel card()
	{
		JPanel panel = column(4);
		panel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		panel.setOpaque(true);
		panel.setBorder(new EmptyBorder(6, 7, 6, 7));
		return panel;
	}

	static JPanel row(Component left, Component right)
	{
		JPanel row = new JPanel(new BorderLayout(5, 0));
		row.setOpaque(false);
		row.add(left, BorderLayout.CENTER);
		row.add(right, BorderLayout.EAST);
		return row;
	}

	static JPanel buttons(JButton... buttons)
	{
		JPanel panel = new JPanel(new GridLayout(1, buttons.length, 4, 0));
		panel.setOpaque(false);
		for (JButton button : buttons)
		{
			panel.add(button);
		}
		return panel;
	}

	static JButton button(String text, Runnable action)
	{
		JButton button = new JButton(text);
		button.setMargin(new Insets(4, 6, 4, 6));
		button.setFocusable(false);
		button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		button.addActionListener(event -> action.run());
		return button;
	}

	static JButton link(String name, Color color, Runnable action)
	{
		JButton button = button(name, action);
		SwingUtil.removeButtonDecorations(button);
		button.setForeground(color);
		button.setBorder(new EmptyBorder(2, 1, 2, 1));
		return button;
	}

	static ImageIcon disclosure(boolean open)
	{
		BufferedImage icon = new BufferedImage(9, 9, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = icon.createGraphics();
		g.setColor(DIM);
		if (open)
		{
			g.rotate(Math.PI / 2, 4.5, 4.5);
		}
		g.fillPolygon(new int[]{2, 7, 2}, new int[]{0, 4, 9}, 3);
		g.dispose();
		return new ImageIcon(icon);
	}

	static JButton arrow(boolean up, boolean enabled, Runnable action)
	{
		JButton button = link(up ? "▲" : "▼", DIM, action);
		button.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 11));
		button.setToolTipText(up ? "Move up" : "Move down");
		button.setPreferredSize(new Dimension(21, 21));
		button.setEnabled(enabled);
		return button;
	}

	static JLabel label(String text, Color color)
	{
		JLabel label = new JLabel(text);
		label.setForeground(color);
		label.setToolTipText(text);
		return label;
	}

	static JTextArea note(String text, Color color)
	{
		JTextArea note = new JTextArea(text);
		note.setFont(new JLabel().getFont());
		note.setForeground(color);
		note.setOpaque(false);
		note.setEditable(false);
		note.setFocusable(false);
		note.setLineWrap(true);
		note.setWrapStyleWord(true);
		note.setSize(187, Short.MAX_VALUE);
		return note;
	}

	static String condition(Rule rule)
	{
		if (rule.reference == Rule.Reference.BANKING)
		{
			return rule.bankState.toString();
		}
		return rule.comparison + " " + rule.tiles + (rule.tiles == 1 ? " tile" : " tiles");
	}

	static Color actionColor(String option)
	{
		switch (option.toLowerCase(Locale.ROOT))
		{
			case "drop":
			case "destroy":
			case "release":
			case "dismantle":
				return RED;
			default:
				return ORANGE;
		}
	}

	static void refresh(JComponent panel)
	{
		panel.revalidate();
		panel.repaint();
	}

	static void listen(Document document, Runnable action)
	{
		document.addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent event)
			{
				action.run();
			}

			@Override
			public void removeUpdate(DocumentEvent event)
			{
				action.run();
			}

			@Override
			public void changedUpdate(DocumentEvent event)
			{
				action.run();
			}
		});
	}
}
