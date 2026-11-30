package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * Every companion plugin is complete on its own, so nothing a player can read in this one names the plugin that
 * calls it. Internal identifiers, comments and the read-only settings import are fine; string literals and bundled
 * text are what a player can see.
 */
public class NoGimWordingTest
{
	private static final Path MAIN = Paths.get("src", "main");
	private static final Pattern LITERAL = Pattern.compile("\"((?:[^\"\\\\\\n]|\\\\.)*)\"");
	private static final Pattern BANNED = Pattern.compile("GIM|Group Ironman|group ironman");

	/** The text of every string literal on a code line (comment lines are skipped). */
	static List<String> literals(String source)
	{
		List<String> out = new ArrayList<>();
		boolean inBlock = false;
		for (String line : source.split("\n"))
		{
			String t = line.trim();
			if (inBlock)
			{
				inBlock = !t.contains("*/");
				continue;
			}
			if (t.startsWith("/*"))
			{
				inBlock = !t.contains("*/");
				continue;
			}
			if (t.startsWith("//") || t.startsWith("*"))
			{
				continue;
			}
			Matcher m = LITERAL.matcher(line);
			while (m.find())
			{
				out.add(m.group(1));
			}
		}
		return out;
	}

	@Test
	public void theScannerFindsALiteralAndSkipsComments()
	{
		String src = "/** GIM in javadoc */\n// GIM here\nString a = \"No GIM here\"; // GIM\nString b = \"ok\";\n";
		assertEquals(java.util.Arrays.asList("No GIM here", "ok"), literals(src));
	}

	@Test
	public void noPlayerFacingStringNamesGim() throws IOException
	{
		List<String> hits = new ArrayList<>();
		List<Path> files;
		try (Stream<Path> walk = Files.walk(MAIN))
		{
			files = walk.filter(Files::isRegularFile).collect(Collectors.toList());
		}
		assertTrue("no sources found; run from the project root", files.size() > 10);
		for (Path file : files)
		{
			String name = file.toString();
			String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
			List<String> candidates;
			if (name.endsWith(".java"))
			{
				candidates = literals(text);
			}
			else if (name.endsWith(".txt") || name.endsWith(".json") || name.endsWith(".properties"))
			{
				candidates = java.util.Arrays.asList(text.split("\n"));
			}
			else
			{
				continue;
			}
			for (String c : candidates)
			{
				if (BANNED.matcher(c).find())
				{
					hits.add(file + ": " + c);
				}
			}
		}
		assertTrue("player-facing text names GIM or Group Ironman:\n" + String.join("\n", hits), hits.isEmpty());
	}
}
