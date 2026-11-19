package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class RosterTest
{
	private final Roster roster = Roster.of("Me Myself",
		Arrays.asList("Amy", "bob", "Me_Myself", "bad!name"),
		Arrays.asList("BOB", "Cy", "amy ", "Dee"));

	@Test
	public void dropsYouInvalidNamesAndRepeats()
	{
		assertEquals(Arrays.asList("Amy", "bob"), roster.friends);
		assertEquals(Arrays.asList("BOB", "Cy", "amy", "Dee"), roster.clan);
	}

	@Test
	public void sourceModeChoosesTheLists()
	{
		assertEquals(Arrays.asList("Amy", "bob"), roster.names(SourceMode.FRIENDS));
		assertEquals(Arrays.asList("BOB", "Cy", "amy", "Dee"), roster.names(SourceMode.CLAN));
	}

	@Test
	public void bothMergesWithoutRepeats()
	{
		assertEquals(Arrays.asList("Amy", "bob", "Cy", "Dee"), roster.names(SourceMode.BOTH));
	}

	@Test
	public void emptyBeforeLogin()
	{
		assertNull(Roster.EMPTY.self);
		assertEquals(Collections.emptyList(), Roster.EMPTY.names(SourceMode.BOTH));
		assertNull(Roster.of(null, Collections.emptyList(), Collections.emptyList()).self);
	}

	@Test
	public void selfIsNormalised()
	{
		assertEquals("Me Myself", roster.self);
	}
}
