package br.com.codex.survivalcollection;

public final class PendingChallenge {
	private static LobbyOptions options;

	private PendingChallenge() {
	}

	public static void set(LobbyOptions next) {
		options = next;
	}

	public static LobbyOptions take() {
		LobbyOptions current = options;
		options = null;
		return current;
	}

	public static void clear() {
		options = null;
	}
}
