package com.contextualmenu;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

@ConfigGroup(RuleConfig.GROUP)
public interface RuleConfig extends Config
{
	String GROUP = "contextual-menu-entity-swapper";
	String KEY = "rules";

	@ConfigItem(keyName = KEY, name = "Rules", description = "Rules in the sidebar", hidden = true)
	default String rules()
	{
		return "";
	}

	@ConfigItem(keyName = KEY, name = "Rules", description = "Rules in the sidebar", hidden = true)
	void setRules(String json);
}
