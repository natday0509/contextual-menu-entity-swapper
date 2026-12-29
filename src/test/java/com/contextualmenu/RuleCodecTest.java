package com.contextualmenu;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.ObjectID;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

public class RuleCodecTest
{
	private static final String ITEM = "{\"target\":\"ITEM\",\"id\":" + ItemID.LOG_BASKET_CLOSED
		+ ",\"name\":\"Log basket\",\"tiles\":2,\"comparison\":\"OVER\","
		+ "\"actions\":[\"Empty\",\"Fill\"],\"label\":\"Away\"}";
	private static final String BANKING = "{\"bankState\":\"OPEN\",\"target\":\"ITEM\",\"id\":" + ItemID.LOG_BASKET_CLOSED
		+ ",\"name\":\"Log basket\",\"label\":\"At the bank\",\"actions\":[\"Fill\",\"Empty\"],\"reference\":\"BANKING\"}";
	private final RuleCodec codec = new RuleCodec(RuneLiteAPI.GSON);

	@Test
	public void readsVersionOneWithFieldsInAnyOrder()
	{
		List<Rule> rules = codec.decode("{\"rules\":[" + ITEM + "],\"version\":1}");
		assertEquals(1, rules.size());
		Rule rule = rules.get(0);
		assertEquals(Rule.Target.ITEM, rule.target);
		assertEquals(ItemID.LOG_BASKET_CLOSED, rule.id);
		assertEquals("Log basket", rule.name);
		assertEquals("Away", rule.label);
		assertEquals(Rule.Reference.BANK, rule.reference);
		assertEquals(-1, rule.referenceId);
		assertEquals("", rule.referenceName);
		assertEquals(Rule.Comparison.OVER, rule.comparison);
		assertEquals(2, rule.tiles);
		assertEquals(List.of("Empty", "Fill"), rule.actions);
		assertThrows(UnsupportedOperationException.class, rules::clear);
		assertThrows(UnsupportedOperationException.class, rule.actions::clear);
	}

	@Test
	public void bankingSharesRoundTripWithoutDistanceFields()
	{
		List<Rule> rules = codec.decode(document(BANKING + "," + BANKING.replace("OPEN", "CLOSED")));
		String json = codec.encode(rules);
		for (String field : List.of("comparison", "tiles", "referenceId", "referenceName"))
		{
			assertFalse(json.contains("\"" + field + "\""));
		}
		List<Rule> restored = codec.decode(json);
		assertEquals(Rule.BankState.OPEN, restored.get(0).bankState);
		assertEquals(Rule.BankState.CLOSED, restored.get(1).bankState);
		assertEquals(Rule.Reference.BANKING, restored.get(0).reference);
		assertEquals(Rule.Target.ITEM, restored.get(0).target);
		assertEquals(ItemID.LOG_BASKET_CLOSED, restored.get(0).id);
		assertEquals("At the bank", restored.get(0).label);
		assertEquals(List.of("Fill", "Empty"), restored.get(0).actions);
	}

	@Test
	public void bankingAndBankDistanceStayDistinctInOneShare()
	{
		List<Rule> rules = codec.decode(document(ITEM + "," + BANKING));
		List<Rule> restored = codec.decode(codec.encode(rules));
		assertEquals(Rule.Reference.BANK, restored.get(0).reference);
		assertEquals(2, restored.get(0).tiles);
		assertNull(restored.get(0).bankState);
		assertEquals(Rule.Reference.BANKING, restored.get(1).reference);
		assertEquals(Rule.BankState.OPEN, restored.get(1).bankState);
	}

	@Test
	public void rejectsInvalidBankingTargetsStatesAndDistanceFields()
	{
		reject(BANKING.replace("ITEM", "NPC"));
		reject(BANKING.replace("ITEM", "GROUND_ITEM"));
		reject(BANKING.replace("OPEN", "UNKNOWN"));
		reject(BANKING.replace("\"bankState\":\"OPEN\",", ""));
		reject(BANKING.replace("\"OPEN\"", "true"));
		reject(BANKING.replace("BANKING", "BANK"));
		reject(BANKING.replace("Fill", "<html>"));
		for (String extra : List.of("\"comparison\":\"UNDER\"", "\"tiles\":0", "\"referenceId\":-1",
			"\"referenceName\":\"\"", "\"bankState\":\"CLOSED\""))
		{
			reject(BANKING.replace("}", "," + extra + "}"));
		}
		reject(ITEM.replace("}", ",\"bankState\":\"CLOSED\"}"));
		reject(ITEM.replace("}", ",\"reference\":\"BANK\",\"bankState\":\"OPEN\"}"));
		reject(ITEM.replace("}", ",\"reference\":\"BANKING\",\"bankState\":\"OPEN\"}"));
	}

	@Test
	public void preservesPriorityCaseAndCustomLabels()
	{
		Rule banker = new Rule(Rule.Target.NPC, NpcID.BANKER1, "Banker", Rule.Comparison.EQUAL,
			0, List.of("Talk-to", "Bank"), "Ask \"banker\" & collect");
		Rule ground = new Rule(Rule.Target.GROUND_ITEM, ItemID.LOGS, "Logs", Rule.Comparison.UNDER,
			104, List.of("Take"), "Nearby logs");
		List<Rule> decoded = codec.decode(codec.encode(List.of(banker, ground)));
		assertEquals(2, decoded.size());
		assertEquals(banker.label, decoded.get(0).label);
		assertEquals(banker.actions, decoded.get(0).actions);
		assertEquals(ground.target, decoded.get(1).target);
		assertEquals(104, decoded.get(1).tiles);
		assertEquals(List.of(), codec.decode(codec.encode(List.of())));
	}

	@Test
	public void oldNpcSharesUseTheHoveredTargetAndCanSwitchToTheNearestBank()
	{
		String old = ITEM.replace("\"ITEM\"", "\"NPC\"").replace("Log basket", "Banker")
			.replace(String.valueOf(ItemID.LOG_BASKET_CLOSED), String.valueOf(NpcID.BANKER1))
			.replace("Empty", "Bank").replace("Fill", "Talk-to");
		assertEquals(Rule.Reference.TARGET, codec.decode(document(old)).get(0).reference);
		Rule bank = codec.decode(document(old.replace("}", ",\"reference\":\"BANK\"}"))).get(0);
		Rule restored = codec.decode(codec.encode(List.of(bank))).get(0);
		assertEquals(Rule.Reference.BANK, restored.reference);
		assertEquals(-1, restored.referenceId);
		assertEquals("", restored.referenceName);
	}

	@Test
	public void sharesPreserveCustomDistanceReferences()
	{
		List<Rule> rules = List.of(referenced(Rule.Reference.OBJECT, ObjectID.TREE, "Tree"),
			referenced(Rule.Reference.NPC, NpcID.BANKER1, "Banker"),
			referenced(Rule.Reference.GROUND_ITEM, ItemID.LOGS, "Logs"));
		List<Rule> decoded = codec.decode(codec.encode(rules));
		for (int i = 0; i < rules.size(); i++)
		{
			assertEquals(rules.get(i).reference, decoded.get(i).reference);
			assertEquals(rules.get(i).referenceId, decoded.get(i).referenceId);
			assertEquals(rules.get(i).referenceName, decoded.get(i).referenceName);
		}
	}

	private static Rule referenced(Rule.Reference reference, int id, String name)
	{
		return new Rule(Rule.Target.ITEM, ItemID.LOG_BASKET_CLOSED, "Log basket", Rule.Comparison.OVER,
			2, List.of("Empty", "Fill"), "Away", reference, id, name);
	}

	@Test
	public void rejectsInvalidOrPartialDistanceReferences()
	{
		String anchor = "\"reference\":\"OBJECT\"";
		String id = "\"referenceId\":" + ObjectID.TREE;
		String name = "\"referenceName\":\"Tree\"";
		String custom = ITEM.replace("}", "," + anchor + "," + id + "," + name + "}");
		reject(custom.replace("OBJECT", "PLAYER"));
		reject(custom.replace("OBJECT", "BANK"));
		reject(custom.replace(anchor + ",", ""));
		reject(custom.replace(id + ",", ""));
		reject(custom.replace("," + name, ""));
		reject(custom.replace(id, "\"referenceId\":-1"));
		reject(custom.replace(id, "\"referenceId\":65536"));
		reject(custom.replace("Tree", "  "));
		reject(custom.replace("Tree", "<html>"));
		reject(custom.replace("Tree", "test\\nname"));
	}

	@Test
	public void rejectsMalformedIncompleteDuplicateAndNestedInput()
	{
		for (String invalid : new String[]{null, "", "null", "[]", "{}", "{version:1,rules:[]}",
			"{\"version\":2,\"rules\":[]}", "{\"version\":1,\"rules\":[],\"rules\":[]}",
			"{\"version\":1,\"rules\":[]}{", "{\"version\":1,\"rules\":" + "[".repeat(50000)})
		{
			assertThrows(IllegalArgumentException.class, () -> codec.decode(invalid));
		}
		reject(ITEM + ",{}");
		reject(ITEM.replace("\"tiles\":2,", ""));
		reject(ITEM.replace("\"tiles\":2", "\"tiles\":2,\"tiles\":3"));
		reject(ITEM.replace("\"tiles\":2", "\"tiles\":\"2\""));
		reject(ITEM.replace("\"tiles\":2", "\"tiles\":1.5"));
		reject(ITEM.replace("\"Away\"", "false"));
		reject(ITEM.replace("OVER", "NEAR"));
		reject(ITEM.replace("ITEM", "PLAYER"));
		reject(ITEM.replace("\"tiles\":2", "\"tiles\":21"));
		reject(ITEM.replace("\"tiles\":2", "\"tiles\":-1"));
		reject(ITEM.replace(String.valueOf(ItemID.LOG_BASKET_CLOSED), "-1"));
		reject(ITEM.replace(String.valueOf(ItemID.LOG_BASKET_CLOSED), "65536"));
	}

	@Test
	public void rejectsDangerousTextAndUnsafeActions()
	{
		for (String text : List.of("  ", "<html>Bad", "\\u003cimg src=x\\u003e", "bad\\nname", "a\\u202eb"))
		{
			reject(ITEM.replace("Away", text));
			reject(ITEM.replace("Log basket", text));
			reject(ITEM.replace("Fill", text));
		}
		reject(ITEM.replace("Away", "a".repeat(41)));
		reject(ITEM.replace("Fill", "eMpty"));
		reject(ITEM.replace("\"Empty\",\"Fill\"", ""));
		reject(ITEM.replace("ITEM", "NPC").replace("Empty", "attack"));
		reject(ITEM.replace("ITEM", "NPC").replace("Fill", "Knock-out"));
	}

	@Test
	public void enforcesSizeLimitsOnBothImportAndExport()
	{
		String batch = String.join(",", Collections.nCopies(RuleCodec.MAX_RULES, ITEM));
		List<Rule> rules = codec.decode(document(batch));
		assertEquals(RuleCodec.MAX_RULES, rules.size());
		reject(batch + "," + ITEM);
		assertThrows(IllegalArgumentException.class,
			() -> codec.encode(Collections.nCopies(RuleCodec.MAX_RULES + 1, rules.get(0))));
		String actions = IntStream.range(0, 201).mapToObj(i -> "\"Action " + i + "\"").collect(Collectors.joining(","));
		reject(ITEM.replace("\"Empty\",\"Fill\"", actions));
		reject(ITEM + " ".repeat(600000));
	}

	private static String document(String rules)
	{
		return "{\"version\":1,\"rules\":[" + rules + "]}";
	}

	private void reject(String rules)
	{
		assertThrows(IllegalArgumentException.class, () -> codec.decode(document(rules)));
	}
}
