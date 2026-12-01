package com.vinnyvangogh.playercompare;

import java.awt.image.BufferedImage;
import net.runelite.client.util.ImageUtil;

/**
 * The sidebar button icon: the bundled {@code icon.png}, scaled to the 16x16
 * the sidebar draws.
 */
final class NavIcon
{
	static final int SIZE = 16;

	private NavIcon()
	{
	}

	static BufferedImage create()
	{
		BufferedImage icon = ImageUtil.loadImageResource(NavIcon.class, "icon.png");
		return ImageUtil.resizeImage(icon, SIZE, SIZE);
	}
}
