package com.vinnyvangogh.playercompare;

import java.awt.Color;

/** Player colours. Pure. Colourblind-safe (Okabe-Ito) so two players are never red against green. */
final class Palette
{
	/** Past this many players a colour per player stops being readable. */
	static final int MAX_COLOURED = 8;

	private static final Color[] COLOURS = {
		new Color(0xE69F00), // orange
		new Color(0x56B4E9), // sky blue
		new Color(0x009E73), // green
		new Color(0xF0E442), // yellow
		new Color(0x0072B2), // blue
		new Color(0xD55E00), // vermilion
		new Color(0xCC79A7), // pink
		new Color(0xBBBBBB), // grey
	};

	private static final Color TOP = new Color(0xE6C84C);
	private static final Color BOTTOM = new Color(0x6F7479);

	private Palette()
	{
	}

	/** The colour for the n-th player of a fixed list (0-based), or null past {@link #MAX_COLOURED}. */
	static Color colourFor(int index)
	{
		return index >= 0 && index < MAX_COLOURED ? COLOURS[index] : null;
	}

	/** A translucent version for cell backgrounds. */
	static Color tint(Color c, int alpha)
	{
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha);
	}

	/**
	 * Shading by rank for lists too long for a colour each: gold at rank 1
	 * fading to grey at the last rank. {@code rank} is 1-based.
	 */
	static Color rankShade(int rank, int total)
	{
		if (total <= 1 || rank <= 1)
		{
			return TOP;
		}
		float t = Math.min(1f, (rank - 1) / (float) (total - 1));
		return new Color(
			Math.round(TOP.getRed() + (BOTTOM.getRed() - TOP.getRed()) * t),
			Math.round(TOP.getGreen() + (BOTTOM.getGreen() - TOP.getGreen()) * t),
			Math.round(TOP.getBlue() + (BOTTOM.getBlue() - TOP.getBlue()) * t));
	}
}
