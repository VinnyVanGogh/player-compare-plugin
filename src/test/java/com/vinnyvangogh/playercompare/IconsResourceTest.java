package com.vinnyvangogh.playercompare;

import static org.junit.Assert.assertNotNull;

import org.junit.Test;

/** The icons the panel asks for are bundled in this plugin's own jar, so a sideloaded build shows them. */
public class IconsResourceTest
{
	@Test
	public void everyRequestedIconIsBundled()
	{
		for (String name : new String[]{"overall", "combat", "normal", "ironman", "hardcore_ironman", "ultimate_ironman"})
		{
			assertNotNull(name + ".png is missing from the plugin resources",
				Icons.class.getResource("/com/vinnyvangogh/playercompare/icons/" + name + ".png"));
		}
	}
}
