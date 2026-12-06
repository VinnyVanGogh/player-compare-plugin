package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import net.runelite.client.hiscore.HiscoreEndpoint;
import org.junit.Test;

public class LookupServiceTest
{
	private static final long TTL = 600_000;
	private static final long SPACING = 1_000;

	/** Runs scheduled tasks when told to, advancing a fake clock by their delay. */
	static final class Manual implements LookupService.Scheduler
	{
		long now = 1_000_000;
		final List<long[]> delays = new ArrayList<>();
		final List<Runnable> tasks = new ArrayList<>();

		@Override
		public void schedule(Runnable task, long delayMs)
		{
			delays.add(new long[] {delayMs});
			tasks.add(() ->
			{
				now += delayMs;
				task.run();
			});
		}

		boolean runOne()
		{
			if (tasks.isEmpty())
			{
				return false;
			}
			tasks.remove(0).run();
			return true;
		}

		void runAll()
		{
			while (runOne())
			{
				// drain
			}
		}
	}

	private final Manual clock = new Manual();
	private final List<String> fetched = new ArrayList<>();
	private boolean failNext;

	private LookupService service()
	{
		return new LookupService((name, ep) ->
		{
			fetched.add(name);
			if (failNext)
			{
				failNext = false;
				throw new IOException("nope");
			}
			return new PlayerStats(name, Collections.emptyMap(), 0);
		}, clock, () -> clock.now, TTL, SPACING, 3);
	}

	@Test
	public void nothingIsFetchedUntilAsked()
	{
		LookupService s = service();
		assertTrue(fetched.isEmpty());
		assertFalse(s.cached("A", HiscoreEndpoint.NORMAL).isPresent());
		assertTrue(fetched.isEmpty());
	}

	@Test
	public void queuedLookupsRunOneAtATimeAtLeastASecondApart()
	{
		LookupService s = service();
		List<CompletableFuture<PlayerStats>> fs = new ArrayList<>();
		for (String n : new String[] {"A", "B", "C", "D"})
		{
			fs.add(s.lookup(n, HiscoreEndpoint.NORMAL, false));
		}
		assertEquals(4, s.pending());
		// Nothing runs inline: the caller only queued.
		assertTrue(fetched.isEmpty());
		clock.runOne();
		assertEquals(1, fetched.size());
		assertTrue(fs.get(0).isDone());
		assertFalse(fs.get(1).isDone());
		clock.runAll();
		assertEquals(4, fetched.size());
		// Every follow-up was scheduled at least one spacing after the previous.
		for (int i = 1; i < clock.delays.size(); i++)
		{
			assertTrue(clock.delays.get(i)[0] >= SPACING);
		}
		assertEquals(0, s.pending());
	}

	@Test
	public void aBigBatchOnlyEverHasOneScheduledStep()
	{
		LookupService s = service();
		for (int i = 0; i < 400; i++)
		{
			s.lookup("P" + i, HiscoreEndpoint.NORMAL, false);
		}
		assertEquals(1, clock.tasks.size());
		clock.runOne();
		assertEquals(1, clock.tasks.size());
		assertEquals(1, fetched.size());
	}

	@Test
	public void freshCacheAnswersWithoutARequest()
	{
		LookupService s = service();
		s.lookup("Zezima", HiscoreEndpoint.NORMAL, false);
		clock.runAll();
		CompletableFuture<PlayerStats> again = s.lookup("zezima", HiscoreEndpoint.NORMAL, false);
		assertTrue(again.isDone());
		assertEquals(1, fetched.size());
		assertTrue(s.cached("ZEZIMA", HiscoreEndpoint.NORMAL).isPresent());
	}

	@Test
	public void cacheIsPerEndpoint()
	{
		LookupService s = service();
		s.lookup("A", HiscoreEndpoint.NORMAL, false);
		clock.runAll();
		assertFalse(s.cached("A", HiscoreEndpoint.IRONMAN).isPresent());
	}

	@Test
	public void staleEntriesAreRefetched()
	{
		LookupService s = service();
		s.lookup("A", HiscoreEndpoint.NORMAL, false);
		clock.runAll();
		clock.now += TTL;
		assertFalse(s.cached("A", HiscoreEndpoint.NORMAL).isPresent());
		s.lookup("A", HiscoreEndpoint.NORMAL, false);
		clock.runAll();
		assertEquals(2, fetched.size());
	}

	@Test
	public void forceSkipsTheCache()
	{
		LookupService s = service();
		s.lookup("A", HiscoreEndpoint.NORMAL, false);
		clock.runAll();
		s.lookup("A", HiscoreEndpoint.NORMAL, true);
		clock.runAll();
		assertEquals(2, fetched.size());
	}

	@Test
	public void identicalQueuedLookupsShareOneRequest()
	{
		LookupService s = service();
		CompletableFuture<PlayerStats> a = s.lookup("A", HiscoreEndpoint.NORMAL, false);
		CompletableFuture<PlayerStats> b = s.lookup("a", HiscoreEndpoint.NORMAL, false);
		assertSame(a, b);
		clock.runAll();
		assertEquals(1, fetched.size());
	}

	@Test
	public void failureIsReportedNotCachedAndDoesNotStallTheQueue() throws Exception
	{
		LookupService s = service();
		failNext = true;
		CompletableFuture<PlayerStats> bad = s.lookup("Bad", HiscoreEndpoint.NORMAL, false);
		CompletableFuture<PlayerStats> good = s.lookup("Good", HiscoreEndpoint.NORMAL, false);
		clock.runAll();
		assertTrue(bad.isCompletedExceptionally());
		assertTrue(good.isDone() && !good.isCompletedExceptionally());
		assertFalse(s.cached("Bad", HiscoreEndpoint.NORMAL).isPresent());
		try
		{
			bad.get();
		}
		catch (ExecutionException e)
		{
			assertTrue(e.getCause() instanceof IOException);
		}
	}

	@Test
	public void cacheIsBounded()
	{
		LookupService s = service();
		for (String n : new String[] {"A", "B", "C", "D"})
		{
			s.lookup(n, HiscoreEndpoint.NORMAL, false);
		}
		clock.runAll();
		assertFalse(s.cached("A", HiscoreEndpoint.NORMAL).isPresent());
		assertTrue(s.cached("D", HiscoreEndpoint.NORMAL).isPresent());
	}

	@Test
	public void closeCancelsQueuedWorkAndDropsTheCache()
	{
		LookupService s = service();
		s.lookup("A", HiscoreEndpoint.NORMAL, false);
		clock.runAll();
		CompletableFuture<PlayerStats> waiting = s.lookup("B", HiscoreEndpoint.NORMAL, false);
		s.close();
		assertTrue(waiting.isCompletedExceptionally());
		assertFalse(s.cached("A", HiscoreEndpoint.NORMAL).isPresent());
		CompletableFuture<PlayerStats> after = s.lookup("C", HiscoreEndpoint.NORMAL, false);
		assertTrue(after.isCompletedExceptionally());
		try
		{
			after.join();
		}
		catch (CancellationException expected)
		{
			// join rethrows the cancellation itself, unwrapped
		}
	}

	private LookupService asyncService(List<CompletableFuture<PlayerStats>> inflight)
	{
		return LookupService.async((name, ep) ->
		{
			fetched.add(name);
			CompletableFuture<PlayerStats> f = new CompletableFuture<>();
			inflight.add(f);
			return f;
		}, clock, () -> clock.now, TTL, SPACING, 3);
	}

	@Test
	public void asyncFetcherDoesNotBlockSchedulerAndSpacesAfterCompletion() throws Exception
	{
		List<CompletableFuture<PlayerStats>> inflight = new ArrayList<>();
		LookupService s = asyncService(inflight);

		CompletableFuture<PlayerStats> first = s.lookup("A", HiscoreEndpoint.NORMAL, false);
		CompletableFuture<PlayerStats> second = s.lookup("B", HiscoreEndpoint.NORMAL, false);

		assertTrue(clock.runOne());
		assertEquals(Collections.singletonList("A"), fetched);
		assertFalse("first lookup stays open until async fetch completes", first.isDone());
		assertTrue("next lookup is not scheduled until the current async fetch completes", clock.tasks.isEmpty());

		clock.now += 250;
		inflight.get(0).complete(new PlayerStats("A", Collections.emptyMap(), 0));

		assertTrue(first.isDone());
		assertEquals(clock.now, first.get().fetchedAtMs());
		assertTrue(s.cached("A", HiscoreEndpoint.NORMAL).isPresent());
		assertFalse(second.isDone());
		assertEquals(1, clock.tasks.size());
		assertTrue(clock.delays.get(clock.delays.size() - 1)[0] >= SPACING);

		assertTrue(clock.runOne());
		assertEquals(2, fetched.size());
		assertFalse(second.isDone());
		inflight.get(1).complete(new PlayerStats("B", Collections.emptyMap(), 0));
		assertTrue(second.isDone());
		assertEquals(0, s.pending());
	}

	@Test
	public void asyncFailureUnwrapsCompletionExceptionAndDoesNotStallTheQueue() throws Exception
	{
		List<CompletableFuture<PlayerStats>> inflight = new ArrayList<>();
		LookupService s = asyncService(inflight);

		CompletableFuture<PlayerStats> bad = s.lookup("Bad", HiscoreEndpoint.NORMAL, false);
		CompletableFuture<PlayerStats> good = s.lookup("Good", HiscoreEndpoint.NORMAL, false);

		assertTrue(clock.runOne());
		inflight.get(0).completeExceptionally(new CompletionException(new IOException("404")));

		assertTrue(bad.isCompletedExceptionally());
		assertFalse(s.cached("Bad", HiscoreEndpoint.NORMAL).isPresent());
		try
		{
			bad.get();
		}
		catch (ExecutionException e)
		{
			assertTrue("expected unwrapped IOException, got " + e.getCause(), e.getCause() instanceof IOException);
		}

		assertEquals(1, clock.tasks.size());
		assertTrue(clock.runOne());
		inflight.get(1).complete(new PlayerStats("Good", Collections.emptyMap(), 0));
		assertTrue(good.isDone() && !good.isCompletedExceptionally());
		assertEquals(0, s.pending());
	}

	@Test
	public void closeCancelsInFlightAsyncLookupWithoutBlocking()
	{
		List<CompletableFuture<PlayerStats>> inflight = new ArrayList<>();
		LookupService s = asyncService(inflight);

		CompletableFuture<PlayerStats> running = s.lookup("A", HiscoreEndpoint.NORMAL, false);
		CompletableFuture<PlayerStats> waiting = s.lookup("B", HiscoreEndpoint.NORMAL, false);
		assertTrue(clock.runOne());
		assertFalse(running.isDone());

		s.close();

		assertTrue(running.isCompletedExceptionally());
		assertTrue(waiting.isCompletedExceptionally());
		assertEquals(0, s.pending());

		// Late completion after close must not cache or schedule anything.
		inflight.get(0).complete(new PlayerStats("A", Collections.emptyMap(), 0));
		assertFalse(s.cached("A", HiscoreEndpoint.NORMAL).isPresent());
		assertTrue(clock.tasks.isEmpty());
	}
}
