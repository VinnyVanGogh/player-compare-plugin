package com.vinnyvangogh.playercompare;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;
import net.runelite.client.hiscore.HiscoreEndpoint;

/**
 * Throttled, cached hiscores lookups. Every lookup in the plugin goes through
 * here, so the rate limit holds however many players a panel asks for.
 *
 * <ul>
 * <li>One request at a time, at least {@code spacingMs} between the end of one
 *     and the start of the next (the Hub rule: queue, about one per second).
 * <li>Results kept in memory only for {@code ttlMs}; the same player asked
 *     twice, queued or fresh, costs one request.
 * <li>Nothing is persisted, and nothing is fetched except what a caller asked
 *     for: a panel redraw reads {@link #cached}, which never fetches.
 * </ul>
 *
 * <p>Thread-safe. The fetcher runs on whatever thread the {@link Scheduler}
 * uses, never the client thread; futures complete on that same thread.
 */
final class LookupService
{
	/** Blocking fetch of one player; may throw. */
	interface Fetcher
	{
		PlayerStats fetch(String name, HiscoreEndpoint endpoint) throws IOException;
	}

	/** Runs a task after a delay, off the client thread. */
	interface Scheduler
	{
		void schedule(Runnable task, long delayMs);
	}

	private static final class Job
	{
		final String key;
		final String name;
		final HiscoreEndpoint endpoint;
		final CompletableFuture<PlayerStats> future = new CompletableFuture<>();

		Job(String key, String name, HiscoreEndpoint endpoint)
		{
			this.key = key;
			this.name = name;
			this.endpoint = endpoint;
		}
	}

	private final Fetcher fetcher;
	private final Scheduler scheduler;
	private final LongSupplier clock;
	private final long ttlMs;
	private final long spacingMs;

	private final Map<String, PlayerStats> cache;
	private final Map<String, Job> inFlight = new HashMap<>();
	private final Deque<Job> queue = new ArrayDeque<>();
	private boolean running;
	private long lastFinishedMs = Long.MIN_VALUE / 2;
	private boolean closed;

	LookupService(Fetcher fetcher, Scheduler scheduler, LongSupplier clock, long ttlMs, long spacingMs, int maxEntries)
	{
		this.fetcher = fetcher;
		this.scheduler = scheduler;
		this.clock = clock;
		this.ttlMs = ttlMs;
		this.spacingMs = spacingMs;
		this.cache = new LinkedHashMap<String, PlayerStats>(16, 0.75f, true)
		{
			@Override
			protected boolean removeEldestEntry(Map.Entry<String, PlayerStats> eldest)
			{
				return size() > maxEntries;
			}
		};
	}

	private static String key(String name, HiscoreEndpoint endpoint)
	{
		return PlayerName.key(name) + "|" + endpoint.name();
	}

	/** A fresh cached result, or empty. Never fetches. */
	synchronized Optional<PlayerStats> cached(String name, HiscoreEndpoint endpoint)
	{
		PlayerStats s = cache.get(key(name, endpoint));
		if (s == null || clock.getAsLong() - s.fetchedAtMs() >= ttlMs)
		{
			return Optional.empty();
		}
		return Optional.of(s);
	}

	/**
	 * Asks for a player. A fresh cached result completes at once; otherwise the
	 * lookup is queued (or joins an identical one already queued).
	 *
	 * @param name a name already passed through {@link PlayerName#normalize}
	 * @param force skip the cache (the panel's Refresh)
	 */
	synchronized CompletableFuture<PlayerStats> lookup(String name, HiscoreEndpoint endpoint, boolean force)
	{
		if (closed)
		{
			return failed(new CancellationException("lookups stopped"));
		}
		String key = key(name, endpoint);
		if (!force)
		{
			Optional<PlayerStats> hit = cached(name, endpoint);
			if (hit.isPresent())
			{
				return CompletableFuture.completedFuture(hit.get());
			}
		}
		Job pending = inFlight.get(key);
		if (pending != null)
		{
			return pending.future;
		}
		Job job = new Job(key, name, endpoint);
		inFlight.put(key, job);
		queue.add(job);
		startIfIdle();
		return job.future;
	}

	/** Lookups waiting or running. */
	synchronized int pending()
	{
		return inFlight.size();
	}

	/** Cancels everything queued and refuses new work. In-memory data is dropped. */
	void close()
	{
		Deque<Job> dropped;
		synchronized (this)
		{
			closed = true;
			dropped = new ArrayDeque<>(queue);
			queue.clear();
			for (Job j : dropped)
			{
				inFlight.remove(j.key);
			}
			cache.clear();
		}
		for (Job j : dropped)
		{
			j.future.completeExceptionally(new CancellationException("lookups stopped"));
		}
	}

	private void startIfIdle()
	{
		if (running || queue.isEmpty())
		{
			return;
		}
		running = true;
		long wait = Math.max(0, spacingMs - (clock.getAsLong() - lastFinishedMs));
		scheduler.schedule(this::runNext, wait);
	}

	private void runNext()
	{
		Job job;
		synchronized (this)
		{
			job = queue.poll();
			if (job == null)
			{
				running = false;
				return;
			}
		}

		PlayerStats result = null;
		Throwable error = null;
		try
		{
			result = fetcher.fetch(job.name, job.endpoint).at(clock.getAsLong());
		}
		catch (IOException | RuntimeException e)
		{
			error = e;
		}

		synchronized (this)
		{
			inFlight.remove(job.key);
			if (result != null && !closed)
			{
				cache.put(job.key, result);
			}
			lastFinishedMs = clock.getAsLong();
			if (queue.isEmpty())
			{
				running = false;
			}
			else
			{
				scheduler.schedule(this::runNext, spacingMs);
			}
		}

		if (result != null)
		{
			job.future.complete(result);
		}
		else
		{
			job.future.completeExceptionally(error);
		}
	}

	private static CompletableFuture<PlayerStats> failed(Throwable t)
	{
		CompletableFuture<PlayerStats> f = new CompletableFuture<>();
		f.completeExceptionally(t);
		return f;
	}
}
