package com.sagemode;

import java.util.Random;

/** Picks one of several phrasings, so Sage Aldric doesn't sound like a machine repeating itself. */
final class Say
{
	private static final Random RANDOM = new Random();

	private Say()
	{
	}

	static String pick(String... options)
	{
		return options[RANDOM.nextInt(options.length)];
	}
}
