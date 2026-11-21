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
	private LookupService service(HiscoreEndpoint... listedOn)
	{
		List<HiscoreEndpoint> on = java.util.Arrays.asList(listedOn);
		return new LookupService((name, ep) ->
		{
			asked.add(ep.name());
			if (!on.contains(ep))
			{
				throw new IOException("404");
			}
			return new PlayerStats(name, Collections.emptyMap(), 0);
		}, (task, delay) -> task.run(), () -> 1L, 600_000, 0, 10);
	}

	@Test
	public void normalAccountIsTwoCalls() throws Exception
	{
		Map<String, HiscoreEndpoint> known = new HashMap<>();
		AccountDetector.Found f = AccountDetector.detect(service(HiscoreEndpoint.NORMAL), "Zezima", known, false).get();
		assertEquals(HiscoreEndpoint.NORMAL, f.endpoint);
		assertEquals(java.util.Arrays.asList("NORMAL", "IRONMAN"), asked);
		assertEquals(HiscoreEndpoint.NORMAL, known.get(PlayerName.key("Zezima")));
	}

	@Test
	public void plainIronmanStopsAfterTheHardcoreAndUltimateMiss() throws Exception
	{
		AccountDetector.Found f = AccountDetector.detect(service(HiscoreEndpoint.NORMAL, HiscoreEndpoint.IRONMAN), "Zezima", new HashMap<>(), false).get();
		assertEquals(HiscoreEndpoint.IRONMAN, f.endpoint);
		assertEquals(java.util.Arrays.asList("NORMAL", "IRONMAN", "HARDCORE_IRONMAN", "ULTIMATE_IRONMAN"), asked);
	}

	@Test
	public void hardcoreAndUltimateAreOnlyAskedWhenTheAccountIsAnIronman() throws Exception
	{
		AccountDetector.Found f = AccountDetector.detect(
			service(HiscoreEndpoint.NORMAL, HiscoreEndpoint.IRONMAN, HiscoreEndpoint.HARDCORE_IRONMAN), "Zezima", new HashMap<>(), false).get();
		assertEquals(HiscoreEndpoint.HARDCORE_IRONMAN, f.endpoint);
		assertEquals(java.util.Arrays.asList("NORMAL", "IRONMAN", "HARDCORE_IRONMAN"), asked);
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
		CompletableFuture<AccountDetector.Found> f = AccountDetector.detect(service(), "Nobody", new HashMap<>(), false);
		assertTrue(f.isCompletedExceptionally());
		assertEquals(java.util.Collections.singletonList("NORMAL"), asked);
	}
}
