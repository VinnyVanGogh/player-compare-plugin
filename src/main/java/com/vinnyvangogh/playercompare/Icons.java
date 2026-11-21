package com.vinnyvangogh.playercompare;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;

/**
 * Small icons bundled in this plugin's own resources (a sideloaded plugin
 * cannot read the client's). A missing or unreadable file falls back to a
 * drawn badge, so a caller never gets null and nothing here can throw.
 */
final class Icons
{
	static final int SIZE = 16;
	private static final String BASE = "/com/vinnyvangogh/playercompare/icons/";

	private Icons()
	{
	}

	/** Loads {@code name.png} from the bundled icons, or a badge showing {@code fallbackText}. */
	static BufferedImage load(String name, String fallbackText, Color fallbackColour)
	{
		try (InputStream in = Icons.class.getResourceAsStream(BASE + name + ".png"))
		{
			if (in != null)
			{
				BufferedImage img = ImageIO.read(in);
				if (img != null)
				{
					return img;
				}
			}
		}
		catch (IOException | RuntimeException ignored)
		{
			// fall through to the badge
		}
		return badge(fallbackText, fallbackColour);
	}

	/** The account-type icon for a hiscores endpoint name (NORMAL, IRONMAN, ...). */
	static BufferedImage account(String endpointName)
	{
		switch (endpointName)
		{
			case "IRONMAN":
				return load("ironman", "IM", new Color(0x8A8D91));
			case "HARDCORE_IRONMAN":
				return load("hardcore_ironman", "HC", new Color(0xB03A3A));
			case "ULTIMATE_IRONMAN":
				return load("ultimate_ironman", "UIM", new Color(0xC9C9C9));
			case "NORMAL":
				return load("normal", "N", new Color(0x4F8FBF));
			default:
				return load(endpointName.toLowerCase(java.util.Locale.ROOT), "GIM", new Color(0x4FA36A));
		}
	}

	/** A circular arrow, drawn: the refresh button. */
	static BufferedImage refresh()
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(new Color(0xDCDCDC));
			g.setStroke(new java.awt.BasicStroke(2f));
			g.drawArc(3, 3, 10, 10, 40, 280);
			g.fillPolygon(new int[]{9, 15, 14}, new int[]{0, 2, 7}, 3);
		}
		finally
		{
			g.dispose();
		}
		return img;
	}

	/** The clue scroll icon, from RuneLite's scroll teleport sprite. */
	static BufferedImage clue()
	{
		return load("clue", "C", new Color(0xC8B27A));
	}

	/** The boss icon, from RuneLite's skull sceptre sprite. */
	static BufferedImage boss()
	{
		return load("boss", "B", new Color(0xB03A3A));
	}

	/** A die, drawn: RuneLite ships no minigame icon. */
	static BufferedImage minigame()
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(new Color(0xE8E8E8));
			g.fillRoundRect(1, 1, SIZE - 2, SIZE - 2, 5, 5);
			g.setColor(new Color(0x2B2B2B));
			int[][] dots = {{4, 4}, {10, 4}, {7, 7}, {4, 10}, {10, 10}};
			for (int[] d : dots)
			{
				g.fillOval(d[0], d[1], 3, 3);
			}
		}
		finally
		{
			g.dispose();
		}
		return img;
	}

	/** Statistics icon for the Skilling tab: RuneLite's Overall sprite. */
	static BufferedImage skilling()
	{
		return load("overall", "Σ", new Color(0xC8B27A));
	}

	/** A rounded square with up to three letters, for anything with no bundled icon. */
	static BufferedImage badge(String text, Color colour)
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setColor(colour);
			g.fillRoundRect(0, 1, SIZE, SIZE - 2, 5, 5);
			g.setColor(Color.BLACK);
			g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, text.length() > 2 ? 7 : 9));
			int w = g.getFontMetrics().stringWidth(text);
			g.drawString(text, (SIZE - w) / 2, 11);
		}
		finally
		{
			g.dispose();
		}
		return img;
	}
}
