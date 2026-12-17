package br.com.codex.survivalcollection;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ChallengeCatalogScreen extends Screen {
	private static final int COLUMN_WIDTH = 190;
	private static final int GAP = 12;
	private static final int BUTTON_HEIGHT = 20;
	private final ChallengeSetupScreen parent;
	private boolean potionVariants;
	private boolean enchantedBooks;
	private boolean musicDiscs;
	private boolean goatHorns;
	private boolean bannerPatterns;
	private boolean smithingTemplates;

	public ChallengeCatalogScreen(ChallengeSetupScreen parent, ChallengeRules rules) {
		super(ModTexts.component("catalog.title"));
		this.parent = parent;
		this.potionVariants = rules.potionVariants();
		this.enchantedBooks = rules.enchantedBooks();
		this.musicDiscs = rules.musicDiscs();
		this.goatHorns = rules.goatHorns();
		this.bannerPatterns = rules.bannerPatterns();
		this.smithingTemplates = rules.smithingTemplates();
	}

	@Override
	protected void init() {
		int left = (this.width - COLUMN_WIDTH * 2 - GAP) / 2;
		int right = left + COLUMN_WIDTH + GAP;
		int top = this.height / 2 - 58;

		this.addRenderableWidget(toggle(left, top, "catalog.potion_variants", () -> this.potionVariants,
				value -> this.potionVariants = value));
		this.addRenderableWidget(toggle(right, top, "catalog.enchanted_books", () -> this.enchantedBooks,
				value -> this.enchantedBooks = value));
		this.addRenderableWidget(toggle(left, top + 28, "catalog.music_discs", () -> this.musicDiscs,
				value -> this.musicDiscs = value));
		this.addRenderableWidget(toggle(right, top + 28, "catalog.goat_horns", () -> this.goatHorns,
				value -> this.goatHorns = value));
		this.addRenderableWidget(toggle(left, top + 56, "catalog.banner_patterns", () -> this.bannerPatterns,
				value -> this.bannerPatterns = value));
		this.addRenderableWidget(toggle(right, top + 56, "catalog.smithing_templates", () -> this.smithingTemplates,
				value -> this.smithingTemplates = value));

		this.addRenderableWidget(Button.builder(ModTexts.component("button.save_options"), button -> save())
				.bounds(left, top + 92, COLUMN_WIDTH * 2 + GAP, BUTTON_HEIGHT).build());
		this.addRenderableWidget(Button.builder(ModTexts.component("button.cancel"), button -> this.minecraft.setScreenAndShow(this.parent))
				.bounds(left, top + 120, COLUMN_WIDTH * 2 + GAP, BUTTON_HEIGHT).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(this.font, ModTexts.string("catalog.title"), this.width / 2, this.height / 2 - 103, 0xFFFFFFFF);
		graphics.centeredText(this.font, ModTexts.string("catalog.banner_note"),
				this.width / 2, this.height / 2 - 81, 0xFFCCCCCC);
	}

	private Button toggle(int x, int y, String labelKey, java.util.function.BooleanSupplier get,
			java.util.function.Consumer<Boolean> set) {
		return Button.builder(toggleLabel(labelKey, get.getAsBoolean()), button -> {
			boolean next = !get.getAsBoolean();
			set.accept(next);
			button.setMessage(toggleLabel(labelKey, next));
		}).bounds(x, y, COLUMN_WIDTH, BUTTON_HEIGHT).build();
	}

	private void save() {
		this.parent.setRules(new ChallengeRules(this.potionVariants, this.enchantedBooks, this.musicDiscs,
				this.goatHorns, this.bannerPatterns, this.smithingTemplates));
		this.minecraft.setScreenAndShow(this.parent);
	}

	private static Component toggleLabel(String labelKey, boolean enabled) {
		return ModTexts.component("setup.toggle", ModTexts.component(labelKey),
				ModTexts.component(enabled ? "state.on" : "state.off"));
	}
}
