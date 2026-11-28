package com.vinnyvangogh.playercompare;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * One group member's boss personal bests as GIM Utilities shares them: boss name to best time in seconds.
 *
 * <p>Built only through {@link #of}, which drops anything a hostile or newer sender could use to hurt a receiver:
 * non-finite or non-positive times, times over a day, blank or overlong names, and more than {@link #MAX_BOSSES}
 * entries.
 */
final class PersonalBests
{
	static final int MAX_BOSSES = 200;
	static final double MAX_SECONDS = 24 * 60 * 60;
	static final int MAX_NAME = 60;
	static final PersonalBests EMPTY = new PersonalBests(new TreeMap<>());

	private final Map<String, Double> best;

	private PersonalBests(Map<String, Double> best)
	{
		this.best = Collections.unmodifiableMap(best);
	}

	static PersonalBests of(Map<String, Double> in)
	{
		Map<String, Double> out = new TreeMap<>();
		if (in != null)
		{
			// Sorted first so the cap keeps the same bosses whatever order the sender's map had.
			for (Map.Entry<String, Double> e : new TreeMap<>(in).entrySet())
			{
				String name = e.getKey() == null ? "" : e.getKey().trim();
				Double t = e.getValue();
				if (out.size() >= MAX_BOSSES)
				{
					break;
				}
				if (name.isEmpty() || name.length() > MAX_NAME || t == null || Double.isNaN(t)
					|| Double.isInfinite(t) || t <= 0 || t > MAX_SECONDS)
				{
					continue;
				}
				out.put(name, t);
			}
		}
		return new PersonalBests(out);
	}

	Map<String, Double> all()
	{
		return best;
	}

	Double get(String boss)
	{
		return best.get(boss);
	}

	boolean isEmpty()
	{
		return best.isEmpty();
	}

	/** "1:05.0" under an hour, "1:02:03" from an hour. */
	static String format(double seconds)
	{
		if (seconds >= 3600)
		{
			long s = Math.round(seconds);
			return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
		}
		long tenths = Math.round(seconds * 10);
		return String.format(Locale.ROOT, "%d:%02d.%d", tenths / 600, tenths / 10 % 60, tenths % 10);
	}

	@Override
	public boolean equals(Object o)
	{
		return o instanceof PersonalBests && best.equals(((PersonalBests) o).best);
	}

	@Override
	public int hashCode()
	{
		return best.hashCode();
	}
}
