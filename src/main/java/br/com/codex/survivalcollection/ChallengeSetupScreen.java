package br.com.codex.survivalcollection;

import net.minecraft.server.MinecraftServer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Difficulty;

public final class ChallengeSetupScreen extends Screen {
	private static final int COLUMN_WIDTH = 190;
	private static final int GAP = 12;
	private static final int BUTTON_HEIGHT = 20;
	private final Screen parent;
	private EditBox goalField;
	private Button saveButton;
	private Button teamCountButton;
	private Button spawnDistanceButton;
	private int maximumGoals;
	private boolean teams;
	private int teamCount;
	private int spawnDistance;
	private boolean pvp;
	private boolean sameSpawn;
	private boolean keepInventory;
	private boolean nightVision;
	private boolean startingElytra;
	private Difficulty difficulty;
	private ChallengeRules rules;
	private Component errorMessage;
	private final MinecraftServer server;
	private final LobbyOptions initialOptions;
	private final boolean autoStart;

	public ChallengeSetupScreen(Screen parent, MinecraftServer server, LobbyOptions options) {
		this(parent, server, options, false);
	}

	public ChallengeSetupScreen(Screen parent, MinecraftServer server, LobbyOptions options, boolean autoStart) {
		super(ModTexts.component("setup.title"));
		this.parent = parent;
		this.server = server;
		this.initialOptions = options;
		this.autoStart = autoStart;
		this.teams = "teams".equals(options.mode());
		this.teamCount = options.teamCount();
		this.spawnDistance = options.spawnDistance();
		this.pvp = options.pvp();
		this.sameSpawn = options.sameSpawn();
		this.keepInventory = options.keepInventory();
		this.nightVision = options.nightVision();
		this.startingElytra = options.startingElytra();
		this.difficulty = options.difficulty() == null ? Difficulty.NORMAL : options.difficulty();
		this.rules = options.rules();
	}

	@Override
	protected void init() {
		this.maximumGoals = GoalCatalog.count(this.rules);
		String savedGoal = this.goalField == null ? Integer.toString(this.initialOptions.goal()) : this.goalField.getValue();
		try {
			if (Integer.parseInt(savedGoal) > this.maximumGoals) {
				savedGoal = Integer.toString(this.maximumGoals);
			}
		} catch (NumberFormatException ignored) {
			// Keep an incomplete or invalid edit visible so the user can correct it.
		}
		int left = (this.width - COLUMN_WIDTH * 2 - GAP) / 2;
		int right = left + COLUMN_WIDTH + GAP;
		int top = this.height / 2 - 96;

		this.goalField = new EditBox(this.font, left, top, COLUMN_WIDTH, BUTTON_HEIGHT,
				ModTexts.component("setup.goal_field"));
		this.goalField.setMaxLength(5);
		if ("1000".equals(savedGoal) && this.maximumGoals < 1000) {
			savedGoal = Integer.toString(this.maximumGoals);
		}
		this.goalField.setValue(savedGoal);
		this.goalField.setHint(ModTexts.component("setup.goal_hint"));
		this.goalField.setResponder(value -> updateGoalValidation());
		this.addRenderableWidget(this.goalField);

		this.addRenderableWidget(Button.builder(modeLabel(), button -> {
			this.teams = !this.teams;
			button.setMessage(modeLabel());
			updateTeamOptions();
		}).bounds(right, top, COLUMN_WIDTH, BUTTON_HEIGHT).build());

		this.addRenderableWidget(toggleButton(left, top + 30, "setup.keep_inventory", () -> this.keepInventory,
				value -> this.keepInventory = value));
		this.addRenderableWidget(toggleButton(right, top + 30, "setup.night_vision", () -> this.nightVision,
				value -> this.nightVision = value));

		this.addRenderableWidget(toggleButton(left, top + 60, "setup.starting_elytra", () -> this.startingElytra,
				value -> this.startingElytra = value));
		this.addRenderableWidget(Button.builder(difficultyLabel(), button -> {
			this.difficulty = nextDifficulty(this.difficulty);
			button.setMessage(difficultyLabel());
		}).bounds(right, top + 60, COLUMN_WIDTH, BUTTON_HEIGHT).build());

		this.addRenderableWidget(Button.builder(ModTexts.component("setup.catalog_button"),
				button -> this.minecraft.setScreenAndShow(new ChallengeCatalogScreen(this, this.rules)))
				.bounds(left, top + 90, COLUMN_WIDTH * 2 + GAP, BUTTON_HEIGHT).build());
		this.teamCountButton = Button.builder(teamCountLabel(), button -> {
			this.teamCount = this.teamCount >= 8 ? 2 : this.teamCount + 1;
			button.setMessage(teamCountLabel());
		}).bounds(left, top + 118, COLUMN_WIDTH, BUTTON_HEIGHT).build();
		this.addRenderableWidget(this.teamCountButton);
		this.spawnDistanceButton = Button.builder(spawnDistanceLabel(), button -> {
			this.spawnDistance = switch (this.spawnDistance) {
				case 5000 -> 10000;
				case 10000 -> 15000;
				case 15000 -> 20000;
				default -> 5000;
			};
			button.setMessage(spawnDistanceLabel());
		}).bounds(right, top + 118, COLUMN_WIDTH, BUTTON_HEIGHT).build();
		this.addRenderableWidget(this.spawnDistanceButton);
		updateTeamOptions();
		this.addRenderableWidget(toggleButton(left, top + 148, "setup.pvp", () -> this.pvp,
				value -> this.pvp = value));
		this.addRenderableWidget(toggleButton(right, top + 148, "setup.same_spawn", () -> this.sameSpawn,
				value -> this.sameSpawn = value));
		this.saveButton = Button.builder(ModTexts.component("button.save_configuration"), button -> saveConfiguration())
				.bounds(left, top + 178, COLUMN_WIDTH * 2 + GAP, 24).build();
		this.addRenderableWidget(this.saveButton);
		updateGoalValidation();
		this.addRenderableWidget(Button.builder(ModTexts.component("button.back"), button -> this.minecraft.setScreenAndShow(this.parent))
				.bounds(left, top + 208, COLUMN_WIDTH * 2 + GAP, BUTTON_HEIGHT).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(this.font, ModTexts.string("setup.title"), this.width / 2, this.height / 2 - 140, 0xFFFFFFFF);
		graphics.centeredText(this.font, ModTexts.string("setup.maximum_goals", this.maximumGoals),
				this.width / 2, this.height / 2 - 123, 0xFFCCCCCC);
		graphics.text(this.font, ModTexts.string("setup.goal_label"), (this.width - COLUMN_WIDTH * 2 - GAP) / 2,
				this.height / 2 - 108, 0xFFFFFFFF);
		graphics.centeredText(this.font, ModTexts.string("setup.host_note"),
				this.width / 2, this.height / 2 + 142, 0xFFCCCCCC);
		if (this.errorMessage != null) {
			graphics.centeredText(this.font, this.errorMessage.getString(), this.width / 2, this.height / 2 + 158, 0xFFFF5555);
		}
	}

	void setRules(ChallengeRules rules) {
		this.rules = rules;
		this.maximumGoals = GoalCatalog.count(rules);
		if (this.goalField != null) {
			int requested;
			try {
				requested = Integer.parseInt(this.goalField.getValue());
			} catch (NumberFormatException exception) {
				requested = 1;
			}
			if (requested > this.maximumGoals) {
				this.goalField.setValue(Integer.toString(this.maximumGoals));
			}
			updateGoalValidation();
		}
	}

	private Button toggleButton(int x, int y, String labelKey, java.util.function.BooleanSupplier get,
			java.util.function.Consumer<Boolean> set) {
		return Button.builder(toggleLabel(labelKey, get.getAsBoolean()), button -> {
			boolean next = !get.getAsBoolean();
			set.accept(next);
			button.setMessage(toggleLabel(labelKey, next));
		}).bounds(x, y, COLUMN_WIDTH, BUTTON_HEIGHT).build();
	}

	private Component modeLabel() {
		return ModTexts.component("setup.mode", ModTexts.component(this.teams ? "mode.teams" : "mode.individual"));
	}

	private Component teamCountLabel() {
		return this.teams ? ModTexts.component("setup.team_count", this.teamCount)
				: ModTexts.component("setup.team_count_disabled");
	}

	private Component spawnDistanceLabel() {
		return ModTexts.component("setup.spawn_distance", this.spawnDistance);
	}

	private void updateTeamOptions() {
		if (this.teamCountButton != null) {
			this.teamCountButton.active = this.teams;
			this.teamCountButton.setMessage(teamCountLabel());
		}
	}

	private Component difficultyLabel() {
		String difficultyKey = switch (this.difficulty) {
			case PEACEFUL -> "difficulty.peaceful";
			case EASY -> "difficulty.easy";
			case NORMAL -> "difficulty.normal";
			case HARD -> "difficulty.hard";
		};
		return ModTexts.component("setup.difficulty", ModTexts.component(difficultyKey));
	}

	private static Component toggleLabel(String labelKey, boolean enabled) {
		return ModTexts.component("setup.toggle", ModTexts.component(labelKey),
				ModTexts.component(enabled ? "state.on" : "state.off"));
	}

	private static Difficulty nextDifficulty(Difficulty current) {
		return switch (current) {
			case PEACEFUL -> Difficulty.EASY;
			case EASY -> Difficulty.NORMAL;
			case NORMAL -> Difficulty.HARD;
			case HARD -> Difficulty.PEACEFUL;
		};
	}

	private void saveConfiguration() {
		int target;
		try {
			target = Integer.parseInt(this.goalField.getValue());
		} catch (NumberFormatException exception) {
			this.errorMessage = goalRangeMessage();
			return;
		}

		if (target < 1 || target > this.maximumGoals) {
			this.errorMessage = goalRangeMessage();
			return;
		}

		LobbyOptions options = new LobbyOptions(target, this.teams ? "teams" : "individual",
				this.keepInventory, this.nightVision, this.startingElytra, this.difficulty, this.rules,
				this.teamCount, this.spawnDistance, this.pvp, this.sameSpawn);
		if (this.server != null) {
			this.server.execute(() -> {
				if (ChallengeLobby.updateOptions(this.server, options) && this.autoStart) {
					ChallengeLobby.beginSelectionOrCountdown(this.server);
				}
			});
		} else {
			// Dedicated server: the server validates and applies these.
			net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
					new SaveChallengeSetupPayload(options, this.autoStart));
		}
		this.minecraft.setScreenAndShow(this.parent);
	}

	private void updateGoalValidation() {
		if (this.goalField == null) {
			return;
		}

		int target;
		try {
			target = Integer.parseInt(this.goalField.getValue());
		} catch (NumberFormatException exception) {
			target = 0;
		}

		boolean valid = target >= 1 && target <= this.maximumGoals;
		if (this.saveButton != null) {
			this.saveButton.active = valid;
		}
		this.errorMessage = valid ? null : goalRangeMessage();
	}

	private Component goalRangeMessage() {
		return ModTexts.component("setup.goal_range_error", this.maximumGoals);
	}
}
