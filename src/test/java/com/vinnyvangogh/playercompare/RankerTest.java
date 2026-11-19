package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class RankerTest
{
	private static Ranker.Entry e(String p, long v)
	{
		return new Ranker.Entry(p, v);
	}

	@Test
	public void ordersHighestFirst()
	{
		List<Ranker.Ranked> r = Ranker.rank(Arrays.asList(e("a", 5), e("b", 9), e("c", 7)));
		assertEquals("b", r.get(0).player);
		assertEquals("c", r.get(1).player);
		assertEquals("a", r.get(2).player);
		assertEquals(3, r.get(2).rank);
	}

	@Test
	public void tiesShareARankAndKeepInputOrder()
	{
		List<Ranker.Ranked> r = Ranker.rank(Arrays.asList(e("a", 5), e("b", 9), e("c", 9), e("d", 1)));
		assertEquals(1, r.get(0).rank);
		assertEquals(1, r.get(1).rank);
		assertEquals("b", r.get(0).player);
		assertEquals("c", r.get(1).player);
		assertEquals(3, r.get(2).rank);
		assertEquals(4, r.get(3).rank);
	}

	@Test
	public void unknownValuesGoLastAndTakeNoRank()
	{
		List<Ranker.Ranked> r = Ranker.rank(Arrays.asList(e("x", -1), e("a", 0), e("b", 3), e("y", -1)));
		assertEquals("b", r.get(0).player);
		assertEquals("a", r.get(1).player);
		assertEquals(2, r.get(1).rank);
		assertEquals(Ranker.UNRANKED, r.get(2).rank);
		assertEquals(Ranker.UNRANKED, r.get(3).rank);
		assertEquals("x", r.get(2).player);
	}

	@Test
	public void zeroIsKnownAndOutranksUnknown()
	{
		List<Ranker.Ranked> r = Ranker.rank(Arrays.asList(e("u", -1), e("z", 0)));
		assertEquals("z", r.get(0).player);
		assertEquals(1, r.get(0).rank);
	}

	@Test
	public void allUnknownAndEmpty()
	{
		assertTrue(Ranker.rank(Collections.emptyList()).isEmpty());
		List<Ranker.Ranked> r = Ranker.rank(Arrays.asList(e("a", -1), e("b", -1)));
		assertEquals(Ranker.UNRANKED, r.get(0).rank);
		assertEquals(Ranker.UNRANKED, r.get(1).rank);
	}
}
