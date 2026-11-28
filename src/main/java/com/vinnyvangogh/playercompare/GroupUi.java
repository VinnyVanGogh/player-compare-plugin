package com.vinnyvangogh.playercompare;

import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.border.EmptyBorder;
import lombok.extern.slf4j.Slf4j;
import net.runelite.client.ui.ColorScheme;

/** The Group source's small Swing building blocks (from GIM Utilities' panel), and its bundled-table reader. */
@Slf4j
final class GroupUi
{
	private GroupUi()
	{
	}

	/**
	 * A vertical BoxLayout panel that left-aligns everything added to it. BoxLayout lines children up on their
	 * alignmentX; JLabel defaults to left and JPanel to centre, so a mix would start labels at the middle.
	 */
	static final class Column extends JPanel
	{
		Column()
		{
			setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		}

		@Override
		protected void addImpl(Component comp, Object constraints, int index)
		{
			if (comp instanceof JComponent)
			{
				((JComponent) comp).setAlignmentX(Component.LEFT_ALIGNMENT);
			}
			super.addImpl(comp, constraints, index);
		}
	}

	/**
	 * The small text the rest of this panel uses: the look and feel's own font at 11pt, as PlayerComparePanel
	 * derives it. Not FontManager, whose fonts fail to load where a test runs without them.
	 */
	static Font small()
	{
		Font f = javax.swing.UIManager.getFont("Label.font");
		return (f == null ? new Font(Font.SANS_SERIF, Font.PLAIN, 11) : f).deriveFont(11f);
	}

	/** A plain label in {@code font}, and in {@code color} unless that is null (the look and feel's own). */
	static JLabel label(String text, Font font, Color color)
	{
		JLabel label = new JLabel(text);
		label.setFont(font);
		if (color != null)
		{
			label.setForeground(color);
		}
		return label;
	}

	/** A small-font button that never takes focus; {@code tooltip} may be null. */
	static JButton button(String text, String tooltip, Runnable action)
	{
		JButton b = new JButton(text);
		b.setFont(small());
		b.setFocusable(false);
		b.setToolTipText(tooltip);
		b.addActionListener(e -> action.run());
		return b;
	}

	/** A small-font toggle that never takes focus, {@code margin} pixels above and below its text. */
	static JToggleButton toggle(String text, boolean selected, int margin)
	{
		JToggleButton b = new JToggleButton(text, selected);
		b.setFont(small());
		b.setFocusable(false);
		b.setMargin(new Insets(margin, 0, margin, 0));
		return b;
	}

	/** {@code c} alone in a row, stretched to its full width. */
	static JPanel wide(JComponent c)
	{
		JPanel row = new JPanel(new GridLayout(1, 1));
		row.add(c);
		return row;
	}

	/** An empty card: a dark box with padding, holding a column. */
	static JPanel card()
	{
		JPanel box = new Column();
		box.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		box.setBorder(BorderFactory.createCompoundBorder(new EmptyBorder(0, 0, 6, 0), new EmptyBorder(6, 6, 6, 6)));
		return box;
	}

	/** Runs {@code action} when {@code c} is pressed, with the hand cursor so it looks clickable. */
	static void clickable(JComponent c, Runnable action)
	{
		c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		c.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				action.run();
			}
		});
	}

	/** Text made safe to put inside a Swing HTML label. */
	static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	/** A bundled text table next to this class, or "" when it is missing. */
	static String resource(String name)
	{
		// getResourceAsStream, never getResource: the resource is inside a jar, not a file.
		try (InputStream stream = GroupUi.class.getResourceAsStream(name))
		{
			if (stream == null)
			{
				log.warn("Bundled table {} is missing", name);
				return "";
			}
			ByteArrayOutputStream out = new ByteArrayOutputStream();
			byte[] buf = new byte[8192];
			int n;
			while ((n = stream.read(buf)) > 0)
			{
				out.write(buf, 0, n);
			}
			return new String(out.toByteArray(), StandardCharsets.UTF_8);
		}
		catch (IOException e)
		{
			log.warn("Could not read bundled table {}", name, e);
			return "";
		}
	}
}
