package com.vinnyvangogh.playercompare;

/** Which of your own lists a leaderboard draws from. */
public enum SourceMode
{
	FRIENDS("Friends"),
	CLAN("Clan chat"),
	BOTH("Friends and clan");

	private final String label;

	SourceMode(String label)
	{
		this.label = label;
	}

	@Override
	public String toString()
	{
		return label;
	}
}
