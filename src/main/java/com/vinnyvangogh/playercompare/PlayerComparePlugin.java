package com.vinnyvangogh.playercompare;

import com.google.inject.Provides;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.events.GameTick;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import okhttp3.HttpUrl;

import net.runelite.api.events.StatChanged;

/**
 * Player Compare.
 *
 * <p>The shape to keep: state is rebuilt once per game tick and published as
 * an immutable snapshot. Anything that renders reads the latest snapshot and
 * computes nothing itself, because rendering runs every frame and the game
 * state it describes only changes on a tick.
 */
@Slf4j
@PluginDescriptor(
	name = "Player Compare",
	// The Plugin Hub name. getPluginDirectory() (the Filepath API, required for
	// new Hub plugins) is .runelite/plugin-data/player-compare. Frozen like the
	// config group: changing it orphans every user's files.
	internalName = "player-compare",
	description = "Look up any player and compare skills, bosses and activities, with friends and clan leaderboards",
	tags = {"hiscores", "compare", "leaderboard", "friends", "clan"}
)
public class PlayerComparePlugin extends Plugin
{
	@Inject
	private Client client;

	@Inject
	private PlayerCompareConfig config;

	@Inject
	private PlayerCompareClient apiClient;

	/** Replaced wholesale, never mutated, so readers always see one moment. */
	private volatile StatSnapshot stats;

	@Provides
	PlayerCompareConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(PlayerCompareConfig.class);
	}

	@Override
	protected void startUp()
	{
		// Everything registered here must be unregistered in shutDown().
	}

	@Override
	protected void shutDown()
	{
		// Mirror of startUp(), in reverse. Never block here: no
		// awaitTermination, no joins, no sleeps.
		stats = null;

	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		// Rebuild the snapshot here. Cheap work only: this runs 100 times a
		// minute. Scanning the whole scene belongs in a spawn/despawn
		// listener that maintains its own collection, not here.
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		// StatChanged fires per skill; rebuilding the whole snapshot is 23
		// map writes and keeps every reader on one consistent moment.
		stats = StatSnapshot.of(client);
	}

}
