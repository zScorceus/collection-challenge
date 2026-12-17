package br.com.codex.survivalcollection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record ChallengeProgressPayload(
		int target,
		boolean teams,
		String groupName,
		List<GoalEntry> goals,
		Set<String> collected
) implements CustomPacketPayload {
	private static final int MAX_GOALS = 50_000;
	public static final Type<ChallengeProgressPayload> TYPE = new Type<>(SurvivalCollectionMod.id("progress"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ChallengeProgressPayload> CODEC =
			StreamCodec.ofMember(ChallengeProgressPayload::write, ChallengeProgressPayload::new);

	public ChallengeProgressPayload {
		goals = List.copyOf(goals);
		collected = Set.copyOf(collected);
	}

	private ChallengeProgressPayload(RegistryFriendlyByteBuf buffer) {
		this(readTarget(buffer), readTeams(buffer), readGroupName(buffer), readGoals(buffer), readCollected(buffer));
	}

	private void write(RegistryFriendlyByteBuf buffer) {
		buffer.writeVarInt(this.target);
		buffer.writeBoolean(this.teams);
		buffer.writeUtf(this.groupName, 64);
		buffer.writeVarInt(this.goals.size());
		for (GoalEntry goal : this.goals) {
			buffer.writeUtf(goal.id(), 256);
			buffer.writeVarInt(goal.category().ordinal());
			buffer.writeIdentifier(goal.itemId());
			buffer.writeUtf(goal.variant(), 256);
		}
		buffer.writeVarInt(this.collected.size());
		for (String goalId : this.collected) {
			buffer.writeUtf(goalId, 256);
		}
	}

	private static int readTarget(RegistryFriendlyByteBuf buffer) {
		return buffer.readVarInt();
	}

	private static boolean readTeams(RegistryFriendlyByteBuf buffer) {
		return buffer.readBoolean();
	}

	private static String readGroupName(RegistryFriendlyByteBuf buffer) {
		return buffer.readUtf(64);
	}

	private static List<GoalEntry> readGoals(RegistryFriendlyByteBuf buffer) {
		int size = checkedSize(buffer.readVarInt());
		List<GoalEntry> goals = new ArrayList<>(size);
		for (int i = 0; i < size; i++) {
			String id = buffer.readUtf(256);
			int categoryId = buffer.readVarInt();
			if (categoryId < 0 || categoryId >= GoalCategory.values().length) {
				throw new IllegalArgumentException("Categoria inválida no progresso da coleção: " + categoryId);
			}
			goals.add(new GoalEntry(id, GoalCategory.values()[categoryId], buffer.readIdentifier(), buffer.readUtf(256)));
		}
		return goals;
	}

	private static Set<String> readCollected(RegistryFriendlyByteBuf buffer) {
		int size = checkedSize(buffer.readVarInt());
		Set<String> collected = new HashSet<>(size);
		for (int i = 0; i < size; i++) {
			collected.add(buffer.readUtf(256));
		}
		return collected;
	}

	private static int checkedSize(int size) {
		if (size < 0 || size > MAX_GOALS) {
			throw new IllegalArgumentException("Tamanho inválido na lista do progresso: " + size);
		}
		return size;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
