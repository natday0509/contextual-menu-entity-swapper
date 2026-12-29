package com.contextualmenu;

import java.util.List;
import java.util.Objects;

/** Immutable snapshot. Rules and actions both run in top-to-bottom sidebar order. */
final class Rule
{
	enum Target
	{
		ITEM("Inventory item"), NPC("NPC"), GROUND_ITEM("Ground item");

		final String label;

		Target(String label)
		{
			this.label = label;
		}

		Reference defaultReference()
		{
			return this == ITEM ? Reference.BANK : Reference.TARGET;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	enum Reference
	{
		NPC("NPC"),
		TILE("Location"),
		BANKING("Banking"),
		OBJECT("Object"),
		GROUND_ITEM("Ground item"),
		BANK("Bank distance"),
		TARGET("Original target"); // Older saved rules and shares only.

		final String label;

		Reference(String label)
		{
			this.label = label;
		}

		boolean needsId()
		{
			return this != BANK && this != TARGET && this != BANKING;
		}

		int limit()
		{
			return this == TARGET || this == TILE ? 104 : 20;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	enum BankState
	{
		OPEN("Bank open"), CLOSED("Bank closed");

		private final String label;

		BankState(String label)
		{
			this.label = label;
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	enum Comparison
	{
		OVER("Over"), UNDER("Under"), EQUAL("Equal"), WITHIN("Within");

		final String label;

		Comparison(String label)
		{
			this.label = label;
		}

		boolean matches(int distance, int tiles)
		{
			switch (this)
			{
				case OVER:
					return distance > tiles;
				case WITHIN:
					return distance <= tiles;
				case UNDER:
					return distance < tiles;
				default:
					return distance == tiles;
			}
		}

		@Override
		public String toString()
		{
			return label;
		}
	}

	final Target target;
	final int id;
	final String name;
	final String label;
	final Comparison comparison;
	final int tiles;
	final List<String> actions;
	final Reference reference;
	final BankState bankState;
	final int referenceId;
	final String referenceName;

	Rule(Target target, int id, String name, Comparison comparison, int tiles, List<String> actions)
	{
		this(target, id, name, comparison, tiles, actions, name);
	}

	Rule(Target target, int id, String name, Comparison comparison, int tiles, List<String> actions, String label)
	{
		this(target, id, name, comparison, tiles, actions, label, target.defaultReference(), -1, "");
	}

	Rule(Target target, int id, String name, Comparison comparison, int tiles, List<String> actions,
		String label, Reference reference, int referenceId, String referenceName)
	{
		this(target, id, name, comparison, tiles, actions, label, reference, referenceId, referenceName, null);
	}

	static Rule banking(int id, String name, List<String> actions, String label, BankState state)
	{
		return new Rule(Target.ITEM, id, name, null, 0, actions, label, Reference.BANKING, -1, "",
			Objects.requireNonNull(state));
	}

	private Rule(Target target, int id, String name, Comparison comparison, int tiles, List<String> actions,
		String label, Reference reference, int referenceId, String referenceName, BankState bankState)
	{
		if ((reference == Reference.BANKING) != (bankState != null))
		{
			throw new IllegalArgumentException("Banking requires an open or closed bank state");
		}
		this.bankState = bankState;
		this.label = Objects.requireNonNull(label);
		this.target = Objects.requireNonNull(target);
		this.comparison = bankState == null ? Objects.requireNonNull(comparison) : null;
		this.name = Objects.requireNonNull(name);
		this.actions = List.copyOf(actions);
		this.reference = Objects.requireNonNull(reference);
		this.referenceName = Objects.requireNonNull(referenceName);
		if (id < 0 || id > 65535 || label.isBlank() || label.length() > 40 || name.isBlank()
			|| tiles < 0 || tiles > reference.limit() || actions.isEmpty() || actions.stream().anyMatch(String::isBlank))
		{
			throw new IllegalArgumentException("Invalid target, distance or action order");
		}
		if (reference == Reference.TARGET && target == Target.ITEM)
		{
			throw new IllegalArgumentException("An inventory item has no location. Choose a nearby entity.");
		}
		if (reference == Reference.TILE)
		{
			if (!ReferenceEntity.validTile(referenceId, referenceName))
			{
				throw new IllegalArgumentException("Invalid saved tile");
			}
		}
		else if (reference.needsId() ? referenceId < 0 || referenceId > 65535 || referenceName.isBlank()
			: referenceId != -1 || !referenceName.isEmpty())
		{
			throw new IllegalArgumentException("Invalid distance reference");
		}
		this.referenceId = referenceId;
		this.id = id;
		this.tiles = tiles;
	}

	String distanceLabel()
	{
		if (reference == Reference.TILE)
		{
			return "Tile " + referenceName;
		}
		if (reference == Reference.TARGET)
		{
			return target == Target.NPC ? "Distance to this NPC" : "Distance to this ground item";
		}
		return reference.needsId() ? reference + " distance / " + referenceName + " #" + referenceId : reference.label;
	}
}
