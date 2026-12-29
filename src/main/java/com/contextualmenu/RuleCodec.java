package com.contextualmenu;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Versioned clipboard and profile format. Never deserialize arbitrary clipboard objects. */
final class RuleCodec
{
	static final int MAX_RULES = 100;
	private static final int MAX_ACTIONS = 200;
	private static final int MAX_CHARS = 512 * 1024;
	private static final int VERSION = 1;
	private static final Set<String> DISTANCE_FIELDS = Set.of("target", "id", "name", "comparison", "tiles", "actions", "label");
	private static final Set<String> BANKING_FIELDS = Set.of("target", "id", "name", "actions", "label", "reference", "bankState");
	private static final Pattern UNSAFE = Pattern.compile("[<>\\p{C}\\p{Zl}\\p{Zp}]");

	private final Gson gson;

	RuleCodec(Gson gson)
	{
		this.gson = gson;
	}

	String encode(List<Rule> rules)
	{
		require(rules != null && rules.size() <= MAX_RULES, "Maximum 100 rules");
		JsonObject root = new JsonObject();
		root.addProperty("version", VERSION);
		JsonArray array = new JsonArray();
		for (Rule rule : rules)
		{
			validate(rule);
			JsonObject data = new JsonObject();
			data.addProperty("target", rule.target.name());
			data.addProperty("id", rule.id);
			data.addProperty("name", rule.name);
			if (rule.reference == Rule.Reference.BANKING)
			{
				data.addProperty("bankState", rule.bankState.name());
			}
			else
			{
				data.addProperty("comparison", rule.comparison.name());
				data.addProperty("tiles", rule.tiles);
			}
			JsonArray actions = new JsonArray();
			rule.actions.forEach(actions::add);
			data.add("actions", actions);
			data.addProperty("label", rule.label);
			data.addProperty("reference", rule.reference.name());
			if (rule.reference != Rule.Reference.BANKING && rule.referenceId >= 0)
			{
				data.addProperty("referenceId", rule.referenceId);
				data.addProperty("referenceName", rule.referenceName);
			}
			array.add(data);
		}
		root.add("rules", array);
		String json = gson.toJson(root);
		require(json.length() <= MAX_CHARS, "Rule data is too large");
		return json;
	}

	List<Rule> decode(String input)
	{
		require(input != null && !input.isBlank(), "No rule data");
		require(input.length() <= MAX_CHARS, "Rule data is too large");
		// Stream only the expected fields so deeply nested and oversized imports fail early.
		try (JsonReader reader = gson.newJsonReader(new StringReader(input)))
		{
			reader.setLenient(false);
			reader.beginObject();
			boolean version = false;
			List<Rule> rules = null;
			while (reader.hasNext())
			{
				switch (reader.nextName())
				{
					case "version":
						require(!version && number(reader) == VERSION, "Unsupported rule version");
						version = true;
						break;
					case "rules":
						require(rules == null, "Duplicate rules field");
						rules = new ArrayList<>();
						reader.beginArray();
						while (reader.hasNext())
						{
							require(rules.size() < MAX_RULES, "Maximum 100 rules");
							rules.add(readRule(reader));
						}
						reader.endArray();
						break;
					default:
						throw new IllegalArgumentException("Unknown import field");
				}
			}
			reader.endObject();
			require(reader.peek() == JsonToken.END_DOCUMENT, "Unexpected extra data");
			require(version && rules != null, "Missing version or rules");
			return List.copyOf(rules);
		}
		catch (IOException | IllegalStateException | NumberFormatException ex)
		{
			throw new IllegalArgumentException("Invalid rule JSON", ex);
		}
	}

	private static Rule readRule(JsonReader reader) throws IOException
	{
		reader.beginObject();
		Set<String> fields = new HashSet<>();
		String name = null, label = null, target = null, comparison = null;
		String reference = null, referenceName = "", bankState = null;
		int id = -1, tiles = -1, referenceId = -1;
		List<String> actions = new ArrayList<>();
		while (reader.hasNext())
		{
			String field = reader.nextName();
			require(fields.add(field), "Duplicate rule field");
			switch (field)
			{
				case "target":
					target = string(reader);
					break;
				case "id":
					id = number(reader);
					break;
				case "name":
					name = string(reader);
					break;
				case "comparison":
					comparison = string(reader);
					break;
				case "tiles":
					tiles = number(reader);
					break;
				case "actions":
					reader.beginArray();
					while (reader.hasNext())
					{
						require(actions.size() < MAX_ACTIONS, "Maximum 200 actions per rule");
						actions.add(string(reader));
					}
					reader.endArray();
					break;
				case "label":
					label = string(reader);
					break;
				case "reference":
					reference = string(reader);
					break;
				case "bankState":
					bankState = string(reader);
					break;
				case "referenceId":
					referenceId = number(reader);
					break;
				case "referenceName":
					referenceName = string(reader);
					break;
				default:
					throw new IllegalArgumentException("Unknown rule field");
			}
		}
		reader.endObject();
		if (Rule.Reference.BANKING.name().equals(reference))
		{
			require(fields.equals(BANKING_FIELDS), "Invalid banking fields");
			require(Rule.Target.ITEM.name().equals(target), "Banking requires an inventory item");
			Rule.BankState state;
			try
			{
				state = Rule.BankState.valueOf(bankState);
			}
			catch (IllegalArgumentException ex)
			{
				throw new IllegalArgumentException("Unknown bank state", ex);
			}
			Rule rule = Rule.banking(id, name, actions, label, state);
			validate(rule);
			return rule;
		}
		require(bankState == null, "Bank state requires a banking rule");
		require(fields.containsAll(DISTANCE_FIELDS), "Incomplete rule");
		require(reference != null || fields.equals(DISTANCE_FIELDS), "Missing distance reference");
		Rule.Target type;
		Rule.Comparison operator;
		Rule.Reference anchor;
		try
		{
			type = Rule.Target.valueOf(target);
			operator = Rule.Comparison.valueOf(comparison);
			anchor = reference == null ? null : Rule.Reference.valueOf(reference);
		}
		catch (IllegalArgumentException ex)
		{
			throw new IllegalArgumentException("Unknown target, comparison or reference", ex);
		}
		// Earlier version 1 shares infer bank or hovered target from the menu type.
		Rule rule = anchor == null
			? new Rule(type, id, name, operator, tiles, actions, label)
			: new Rule(type, id, name, operator, tiles, actions, label, anchor, referenceId, referenceName);
		validate(rule);
		return rule;
	}

	private static void validate(Rule rule)
	{
		require(rule != null && rule.id <= 65535, "Invalid entity ID");
		checkText(rule.name);
		checkText(rule.label);
		if (rule.reference == Rule.Reference.BANKING)
		{
			require(rule.target == Rule.Target.ITEM && rule.bankState != null, "Invalid banking rule");
		}
		else if (rule.reference == Rule.Reference.TILE)
		{
			require(ReferenceEntity.validTile(rule.referenceId, rule.referenceName), "Invalid saved tile");
		}
		else if (rule.reference == Rule.Reference.BANK || rule.reference == Rule.Reference.TARGET)
		{
			require(rule.referenceId == -1 && rule.referenceName.isEmpty(), "Unexpected reference details");
		}
		else
		{
			require(rule.referenceId >= 0 && rule.referenceId <= 65535, "Invalid reference ID");
			checkText(rule.referenceName);
		}
		require(rule.actions.size() <= MAX_ACTIONS, "Maximum 200 actions per rule");
		Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		for (String action : rule.actions)
		{
			checkText(action);
			require(seen.add(action.strip()), "Duplicate action");
			if (rule.target == Rule.Target.NPC)
			{
				require(!"Attack".equalsIgnoreCase(action.strip()) && !"Knock-out".equalsIgnoreCase(action.strip()),
					"Restricted NPC action");
			}
		}
	}

	private static void checkText(String value)
	{
		require(value.length() <= 120 && !UNSAFE.matcher(value).find()
			&& !value.codePoints().allMatch(Character::isSpaceChar), "Invalid rule text");
	}

	private static String string(JsonReader reader) throws IOException
	{
		require(reader.peek() == JsonToken.STRING, "Expected text");
		return reader.nextString();
	}

	private static int number(JsonReader reader) throws IOException
	{
		require(reader.peek() == JsonToken.NUMBER, "Expected a number");
		return Integer.parseInt(reader.nextString());
	}

	private static void require(boolean valid, String message)
	{
		if (!valid)
		{
			throw new IllegalArgumentException(message);
		}
	}
}
