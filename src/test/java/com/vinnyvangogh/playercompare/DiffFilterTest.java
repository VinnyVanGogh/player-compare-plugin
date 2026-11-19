package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DiffFilterTest
{
	@Test
	public void behindMeansSomeoneElseIsHigher()
	{
		assertTrue(Comparison.behind(5, 9, 1));
		assertFalse(Comparison.behind(9, 5, 1));
		assertFalse(Comparison.behind(5, 5));
	}

	@Test
	public void aheadNeedsAKnownRivalAndBeatingAll()
	{
		assertTrue(Comparison.ahead(9, 5, -1));
		assertFalse(Comparison.ahead(9, -1, -1));
		assertFalse(Comparison.ahead(9, 9));
		assertFalse(Comparison.ahead(9, 5, 12));
	}

	@Test
	public void unknownPlayerOneIsNeitherBehindNorAhead()
	{
		assertFalse(Comparison.behind(-1, 5));
		assertFalse(Comparison.ahead(-1, 5));
	}
}
