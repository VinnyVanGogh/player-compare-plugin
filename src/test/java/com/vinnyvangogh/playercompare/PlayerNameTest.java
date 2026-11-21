package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class PlayerNameTest
{
	@Test
	public void plainNameIsUnchanged()
	{
		assertEquals("Zezima", PlayerName.normalize("Zezima"));
	}

	@Test
	public void underscoresHyphensAndNbspBecomeSpaces()
	{
		assertEquals("Iron Man", PlayerName.normalize("Iron_Man"));
		assertEquals("Iron Man", PlayerName.normalize("Iron-Man"));
		assertEquals("Iron Man", PlayerName.normalize("Iron Man"));
	}

	@Test
	public void whitespaceCollapsesAndTrims()
	{
		assertEquals("A B", PlayerName.normalize("  A   B  "));
	}

	@Test
	public void tagsAreStripped()
	{
		assertEquals("Zezima", PlayerName.normalize("<img=2>Zezima"));
		assertEquals("Zezima", PlayerName.normalize("<col=ff0000>Zezima</col>"));
	}

	@Test
	public void invalidNamesAreRejected()
	{
		assertNull(PlayerName.normalize(null));
		assertNull(PlayerName.normalize(""));
		assertNull(PlayerName.normalize("   "));
		assertNull(PlayerName.normalize("thirteenchars"));
		assertNull(PlayerName.normalize("bad!name"));
		assertNull(PlayerName.normalize("<img=2>"));
	}

	@Test
	public void twelveCharactersIsTheLimit()
	{
		assertEquals("abcdefghijkl", PlayerName.normalize("abcdefghijkl"));
	}

	@Test
	public void menuTargetsAreCleaned()
	{
		assertEquals("Zezima", PlayerName.fromMenuTarget("<col=ffffff>Zezima<col=ff9040>  (level-126)"));
		assertEquals("Iron Man", PlayerName.fromMenuTarget("<img=2>Iron Man"));
		assertNull(PlayerName.fromMenuTarget(null));
		assertNull(PlayerName.fromMenuTarget("<col=ff9040>Goblin<col=ffff00>  (level-2)<col=ff0000>!"));
	}

	@Test
	public void thirdSlotOnlyWhenOpenedAndSecondIsFull()
	{
		assertEquals(1, PlayerComparePanel.slotFor("", "", false));
		assertEquals(1, PlayerComparePanel.slotFor("A", "", false));
		assertEquals(1, PlayerComparePanel.slotFor("", "", true));
		assertEquals(2, PlayerComparePanel.slotFor("A", "", true));
		assertEquals(1, PlayerComparePanel.slotFor("A", "B", true));
	}

	@Test
	public void keyIsCaseInsensitive()
	{
		assertEquals(PlayerName.key("ZEZIMA"), PlayerName.key("zezima"));
	}
}
