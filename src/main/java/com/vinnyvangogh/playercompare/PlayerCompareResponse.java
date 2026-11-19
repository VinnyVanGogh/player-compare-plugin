package com.vinnyvangogh.playercompare;

/**
 * The shape of what comes back, for Gson.
 *
 * <p>Plain fields, no logic. Gson populates these reflectively inside its own
 * library code, which is fine — the rule against reflection is about
 * reflection <em>this plugin</em> performs.
 */
class PlayerCompareResponse
{
	String name;
}
