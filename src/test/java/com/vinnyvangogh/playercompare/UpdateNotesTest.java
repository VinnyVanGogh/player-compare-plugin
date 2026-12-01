package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import org.junit.Test;

public class UpdateNotesTest
{
	@Test
	public void freshInstallGetsOnlyTheWelcomeLine()
	{
		assertEquals(Collections.singletonList(UpdateNotes.WELCOME), UpdateNotes.pending("", false));
		assertEquals(Collections.singletonList(UpdateNotes.WELCOME), UpdateNotes.pending(null, false));
		assertTrue(UpdateNotes.isFreshInstall("", false));
		assertTrue(UpdateNotes.shouldRecord("", false));
	}

	@Test
	public void oldVersionShowsHeaderAndNotes()
	{
		java.util.List<String> lines = UpdateNotes.pending("0.9.0", false);
		assertEquals(UpdateNotes.NOTES.size() + 1, lines.size());
		assertEquals(UpdateNotes.TITLE, lines.get(0));
		assertTrue(lines.get(0).contains(UpdateNotes.VERSION));
		assertEquals(UpdateNotes.NOTES.get(0), lines.get(1));
		assertFalse(UpdateNotes.isFreshInstall("0.9.0", false));
		assertTrue(UpdateNotes.shouldRecord("0.9.0", false));
	}

	@Test
	public void chatLinesMatchQuestRouteFormat()
	{
		// Title in the HIGHLIGHT theme colour, each note in NORMAL, nothing else.
		assertEquals("<colHIGHLIGHT>" + UpdateNotes.TITLE, UpdateNotes.format(UpdateNotes.TITLE));
		for (String note : UpdateNotes.NOTES)
		{
			assertEquals("<colNORMAL>" + note, UpdateNotes.format(note));
		}
	}

	@Test
	public void noHardCodedColours()
	{
		for (String line : UpdateNotes.pending("0.9.0", false))
		{
			String formatted = UpdateNotes.format(line);
			assertFalse(formatted, formatted.matches("(?s).*<col=.*"));
		}
	}

	@Test
	public void currentVersionIsQuiet()
	{
		assertTrue(UpdateNotes.pending(UpdateNotes.VERSION, false).isEmpty());
		assertFalse(UpdateNotes.shouldRecord(UpdateNotes.VERSION, false));
	}

	@Test
	public void devBuildAlwaysShowsNotesAndNeverRecords()
	{
		assertEquals(UpdateNotes.NOTES.size() + 1, UpdateNotes.pending(UpdateNotes.VERSION, true).size());
		// A dev build with nothing recorded still shows the notes, not the welcome line.
		assertEquals(UpdateNotes.NOTES.size() + 1, UpdateNotes.pending("", true).size());
		assertFalse(UpdateNotes.isFreshInstall("", true));
		assertFalse(UpdateNotes.shouldRecord("", true));
	}
}
