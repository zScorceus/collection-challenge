package br.com.codex.survivalcollection;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Resets the Nether and the End between matches.
 *
 * <p>The overworld keeps moving outward ring by ring, but the Nether is
 * eight times smaller and the End is always the same island: without a
 * reset, the dragon stays dead, End cities stay looted and chests left in
 * the Nether stay reachable in the next match. Deleting a dimension while
 * the world is running is not safe (its chunks are loaded and its files are
 * open), so finishing or stopping a match only leaves a marker file in the
 * world folder. The next time the world opens, before any dimension is
 * loaded, the marker is honoured: the Nether and End folders are moved
 * aside as a one-generation backup and the dimensions regenerate fresh,
 * dragon fight included, since that state is saved inside the End folder.
 *
 * <p>Starting a match without reopening the world clears the marker
 * instead: the reset is skipped for that match rather than wiping the
 * dimensions mid-match on the next reopen.
 */
public final class ChallengeDimensionReset {
	private static final String MARKER_FILE = "survivalcollection-dimension-reset.pending";
	private static final String BACKUP_SUFFIX = ".survivalcollection-backup";
	// Current layout, plus the legacy DIM-1/DIM1 names for older worlds.
	private static final String[][] DIMENSION_FOLDERS = {
			{"dimensions", "minecraft", "the_nether"},
			{"dimensions", "minecraft", "the_end"},
			{"DIM-1"},
			{"DIM1"}
	};

	private static boolean resetAppliedThisBoot;

	private ChallengeDimensionReset() {
	}

	/** Marks the dimensions for reset on the next world opening. */
	public static boolean markPending(MinecraftServer server) {
		Path marker = markerPath(server);
		if (Files.exists(marker)) {
			return false;
		}
		try {
			Files.writeString(marker,
					"Desafio de Coleção: o Nether e o End serão resetados na próxima abertura deste mundo.\n"
							+ "Apague este arquivo para cancelar.\n");
			return true;
		} catch (IOException e) {
			SurvivalCollectionMod.LOGGER.error("Não foi possível marcar o reset das dimensões.", e);
			return false;
		}
	}

	public static boolean isPending(MinecraftServer server) {
		return Files.exists(markerPath(server));
	}

	/**
	 * Drops a pending reset because a match is starting in this session.
	 * Returns true when there was a marker to drop.
	 */
	public static boolean clearPending(MinecraftServer server) {
		try {
			return Files.deleteIfExists(markerPath(server));
		} catch (IOException e) {
			SurvivalCollectionMod.LOGGER.error("Não foi possível cancelar o reset das dimensões.", e);
			return false;
		}
	}

	public static boolean wasResetAppliedThisBoot() {
		return resetAppliedThisBoot;
	}

	/**
	 * Runs while the server is starting, before the dimensions load, so the
	 * dimension folders can be moved aside safely.
	 */
	public static void applyPendingReset(MinecraftServer server) {
		Path marker = markerPath(server);
		if (!Files.exists(marker)) {
			return;
		}
		Path worldRoot = worldRoot(server);
		boolean success = true;
		for (String[] folder : DIMENSION_FOLDERS) {
			Path dimension = worldRoot;
			for (String part : folder) {
				dimension = dimension.resolve(part);
			}
			dimension = dimension.normalize();
			if (!dimension.startsWith(worldRoot) || dimension.equals(worldRoot)) {
				SurvivalCollectionMod.LOGGER.error(
						"Reset das dimensões abortado: caminho inesperado {}.", dimension);
				success = false;
				continue;
			}
			if (!Files.isDirectory(dimension)) {
				continue;
			}
			Path backup = dimension.resolveSibling(
					dimension.getFileName() + BACKUP_SUFFIX).normalize();
			try {
				deleteRecursively(backup);
				Files.move(dimension, backup);
				SurvivalCollectionMod.LOGGER.info(
						"Dimensão {} movida para {} e será regenerada do zero.",
						dimension.getFileName(), backup.getFileName());
			} catch (IOException e) {
				SurvivalCollectionMod.LOGGER.error(
						"Não foi possível resetar a dimensão {}.", dimension.getFileName(), e);
				success = false;
			}
		}
		if (success) {
			resetAppliedThisBoot = true;
			try {
				Files.deleteIfExists(marker);
			} catch (IOException e) {
				SurvivalCollectionMod.LOGGER.error("Não foi possível apagar o marcador de reset.", e);
			}
		}
	}

	private static Path worldRoot(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
	}

	private static Path markerPath(MinecraftServer server) {
		return worldRoot(server).resolve(MARKER_FILE);
	}

	private static void deleteRecursively(Path path) throws IOException {
		if (!Files.exists(path)) {
			return;
		}
		try (Stream<Path> walk = Files.walk(path)) {
			for (Path entry : walk.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(entry);
			}
		}
	}
}
