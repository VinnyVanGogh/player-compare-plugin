package com.vinnyvangogh.playercompare;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * The sidebar button icon, drawn in code. A bundled resource would have to be
 * loaded through the plugin classloader, which a sideloaded build cannot
 * always do, and a draw cannot return null.
 */
final class NavIcon
{
	static final int SIZE = 32;

	private NavIcon()
	{
	}

	static BufferedImage create()
	{
		BufferedImage img = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		try
		{
			// Two bars of different height with a baseline: a comparison.
			g.setColor(new Color(240, 190, 40));
			g.fillRect(5, 11, 8, 17);
			g.setColor(new Color(70, 160, 230));
			g.fillRect(19, 5, 8, 23);
			g.setColor(new Color(200, 200, 200));
			g.fillRect(3, 28, 26, 2);
		}
		finally
		{
			g.dispose();
		}
		return img;
	}
}
