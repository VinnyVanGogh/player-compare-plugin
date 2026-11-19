package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.runelite.client.hiscore.HiscoreEndpoint;
import org.junit.Test;

public class AccountDetectorTest
{
	private final List<String> asked = new ArrayList<>();

	/** Runs every scheduled task at once; the fake fetcher is instant. */
	private LookupService service(HiscoreEndpoint onlyOn)
	{
		return new LookupService((name, ep) ->
		{
			asked.add(ep.name());
			if (ep != onlyOn)
			{
				throw new IOException("404");
			}
			return new PlayerStats(name, Collections.emptyMap(), 0);
		}, (task, delay) -> task.run(), () -> 1L, 600_000, 0, 10);
	}

	@Test
	public void asksMostSpecificFirstAndStopsAtTheMatch() throws Exception
	{
		Map<String, HiscoreEndpoint> known = new HashMap<>();
		AccountDetector.Found f = AccountDetector.detect(service(HiscoreEndpoint.HARDCORE_IRONMAN), "Zezima", known, false).get();
		assertEquals(HiscoreEndpoint.HARDCORE_IRONMAN, f.endpoint);
		assertEquals(java.util.Arrays.asList("ULTIMATE_IRONMAN", "HARDCORE_IRONMAN"), asked);
		assertEquals(HiscoreEndpoint.HARDCORE_IRONMAN, known.get(PlayerName.key("Zezima")));
	}

	@Test
	public void fallsBackToNormal() throws Exception
	{
		AccountDetector.Found f = AccountDetector.detect(service(HiscoreEndpoint.NORMAL), "Zezima", new HashMap<>(), false).get();
		assertEquals(HiscoreEndpoint.NORMAL, f.endpoint);
		assertEquals(4, asked.size());
	}

	@Test
	public void rememberedTypeIsTriedFirst() throws Exception
	{
		Map<String, HiscoreEndpoint> known = new HashMap<>();
		known.put(PlayerName.key("Zezima"), HiscoreEndpoint.IRONMAN);
		AccountDetector.detect(service(HiscoreEndpoint.IRONMAN), "Zezima", known, false).get();
		assertEquals(java.util.Collections.singletonList("IRONMAN"), asked);
	}

	@Test
	public void failsWhenNoHiscoresHaveThem()
	{
		CompletableFuture<AccountDetector.Found> f = AccountDetector.detect(service(null), "Nobody", new HashMap<>(), false);
		assertTrue(f.isCompletedExceptionally());
	}
}
