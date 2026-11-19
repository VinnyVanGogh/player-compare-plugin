package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UpdateNotesTest
{
	@Test
	public void firstRunShowsNotes()
	{
		assertEquals(UpdateNotes.NOTES, UpdateNotes.pending("", false));
		assertEquals(UpdateNotes.NOTES, UpdateNotes.pending(null, false));
		assertTrue(UpdateNotes.shouldRecord("", false));
	}

	@Test
	public void oldVersionShowsNotes()
	{
		assertEquals(UpdateNotes.NOTES, UpdateNotes.pending("0.9.0", false));
		assertTrue(UpdateNotes.shouldRecord("0.9.0", false));
	}

	@Test
	public void currentVersionIsQuiet()
	{
		assertTrue(UpdateNotes.pending(UpdateNotes.VERSION, false).isEmpty());
		assertFalse(UpdateNotes.shouldRecord(UpdateNotes.VERSION, false));
	}

	@Test
	public void devBuildAlwaysShowsAndNeverRecords()
	{
		assertEquals(UpdateNotes.NOTES, UpdateNotes.pending(UpdateNotes.VERSION, true));
		assertFalse(UpdateNotes.shouldRecord("", true));
	}
}
