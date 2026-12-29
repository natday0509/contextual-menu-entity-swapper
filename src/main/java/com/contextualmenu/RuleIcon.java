package com.contextualmenu;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.ColorScheme;

/** Shared vector icons stay sharp at the client's display scale. */
enum RuleIcon implements Icon
{
	HELP, EXPAND, COLLAPSE, IMPORT, EXPORT, ADD, DETAILS, UP, DOWN, RANGE, DELETE;

	private static final int SIZE = 18;
	static final Color MUTED = new Color(135, 135, 135);
	static final Color REMOVE = new Color(255, 78, 78);
	static final Color CREATE = new Color(0, 164, 69);

	JButton button(String name, Color color, Runnable action)
	{
		JButton button = Sidebar.link("", color, action);
		button.setIcon(this);
		button.setDisabledIcon(this);
		button.setPreferredSize(new Dimension(22, 22));
		button.setBorder(new EmptyBorder(0, 0, 0, 0));
		button.setToolTipText(name);
		button.getAccessibleContext().setAccessibleName(name);
		button.setRolloverEnabled(true);
		return button;
	}

	@Override
	public int getIconWidth()
	{
		return SIZE;
	}

	@Override
	public int getIconHeight()
	{
		return SIZE;
	}

	@Override
	public void paintIcon(Component component, Graphics graphics, int x, int y)
	{
		Graphics2D g = (Graphics2D) graphics.create(x, y, SIZE, SIZE);
		try
		{
			Color color = component.getForeground();
			if (!component.isEnabled())
			{
				color = Color.DARK_GRAY;
			}
			else if (component instanceof JButton && ((JButton) component).getModel().isRollover())
			{
				color = Color.WHITE.equals(color) ? Sidebar.GREEN : Color.WHITE;
				if (this == DELETE)
				{
					color = Sidebar.RED;
				}
			}
			g.setColor(color);
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
			g.setStroke(new BasicStroke(2, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
			draw(g);
		}
		finally
		{
			g.dispose();
		}
	}

	private void draw(Graphics2D g)
	{
		switch (this)
		{
			case HELP:
				g.fillOval(1, 1, 15, 15);
				g.setColor(ColorScheme.DARK_GRAY_COLOR);
				g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
				g.drawString("?", 8 - g.getFontMetrics().stringWidth("?") / 2, 13);
				break;
			case ADD:
				g.fillRect(8, 2, 2, 14);
				g.fillRect(2, 8, 14, 2);
				break;
			case IMPORT:
			case EXPORT:
				g.drawPolyline(new int[]{3, 1, 1, 17, 17, 15}, new int[]{7, 7, 16, 16, 7, 7}, 6);
				if (this == IMPORT)
				{
					g.translate(0, 13);
					g.scale(1, -1);
				}
				g.drawLine(9, 2, 9, 11);
				g.drawPolyline(new int[]{6, 9, 12}, new int[]{5, 2, 5}, 3);
				break;
			case RANGE:
				Path2D eye = new Path2D.Double();
				eye.moveTo(1, 9);
				eye.curveTo(5, 2, 13, 2, 17, 9);
				eye.curveTo(13, 16, 5, 16, 1, 9);
				g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g.draw(eye);
				g.fillOval(6, 6, 6, 6);
				break;
			case DELETE:
				g.drawLine(3, 3, 15, 15);
				g.drawLine(15, 3, 3, 15);
				break;
			case UP:
			case DOWN:
				if (this == DOWN)
				{
					g.rotate(Math.PI, 9, 9);
				}
				g.drawLine(9, 4, 9, 15);
				g.drawPolyline(new int[]{4, 9, 14}, new int[]{8, 3, 8}, 3);
				break;
			case DETAILS:
				for (int y = 3; y <= 13; y += 5)
				{
					g.fillRect(2, y, 2, 2);
					g.fillRect(6, y, 10, 2);
				}
				break;
			case EXPAND:
			case COLLAPSE:
				g.fillRect(2, 8, 14, 2);
				int edge = this == EXPAND ? 5 : 2;
				g.drawPolyline(new int[]{6, 9, 12}, new int[]{edge, 7 - edge, edge}, 3);
				g.drawPolyline(new int[]{6, 9, 12}, new int[]{18 - edge, 11 + edge, 18 - edge}, 3);
				break;
		}
	}
}
