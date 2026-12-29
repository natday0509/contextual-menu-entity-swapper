package com.contextualmenu;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class ContextualMenuEntitySwapperPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(ContextualMenuEntitySwapperPlugin.class);
		RuneLite.main(args);
	}
}