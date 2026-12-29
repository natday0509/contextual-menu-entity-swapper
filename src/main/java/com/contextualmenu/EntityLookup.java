package com.contextualmenu;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.client.callback.ClientThread;

/** Game definitions are read on the client thread and delivered to the editor on the EDT. */
class EntityLookup
{
	private final Client client;
	private final ClientThread clientThread;

	EntityLookup(Client client, ClientThread clientThread)
	{
		this.client = client;
		this.clientThread = clientThread;
	}

	void load(Rule.Target type, int id, Consumer<TargetMenu> callback)
	{
		read(() -> TargetMenu.lookup(client, type, id), callback);
	}

	void inventory(Consumer<List<InventoryItems.Choice>> callback)
	{
		read(() -> InventoryItems.scan(client), callback);
	}

	void loadBankItem(int id, Rule.BankState state, Consumer<TargetMenu> callback)
	{
		read(() -> TargetMenu.banking(client, id, state), callback);
	}

	void loadReference(Rule.Reference type, int id, Consumer<ReferenceEntity> callback)
	{
		read(() -> ReferenceEntity.lookup(client, type, id), callback);
	}

	void here(Consumer<ReferenceEntity> callback)
	{
		read(() -> client.getLocalPlayer() == null ? null : ReferenceEntity.tile(client.getLocalPlayer().getWorldLocation()), callback);
	}

	void nearby(Consumer<List<NearbyEntities.Choice>> callback)
	{
		read(() -> NearbyEntities.scan(client), callback);
	}

	private <T> void read(Supplier<T> lookup, Consumer<T> callback)
	{
		clientThread.invokeLater(() ->
		{
			T result = client.getGameState() == GameState.LOGGED_IN ? lookup.get() : null;
			SwingUtilities.invokeLater(() -> callback.accept(result));
		});
	}
}
