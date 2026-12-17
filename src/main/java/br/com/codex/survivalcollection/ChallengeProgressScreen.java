package br.com.codex.survivalcollection;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.List;

public final class ChallengeProgressScreen extends Screen {
	private static final int ROW_HEIGHT = 22;
	private static ChallengeProgressScreen current;
	private ChallengeProgressPayload progress;
	private GoalCategory selectedCategory = GoalCategory.BUILDING;
	private GoalView goalView = GoalView.MISSING;
	private int page;

	private enum GoalView {
		MISSING("progress.view.missing"), COLLECTED("progress.view.collected"), ALL("progress.view.all");

		private final String key;

		GoalView(String key) {
			this.key = key;
		}
	}

	public ChallengeProgressScreen(ChallengeProgressPayload progress) {
		super(ModTexts.component("progress.title"));
		this.progress = progress;
	}

	public static void receive(net.minecraft.client.Minecraft client, ChallengeProgressPayload progress) {
		if (current != null) {
			current.updateProgress(progress);
		} else {
			client.setScreenAndShow(new ChallengeProgressScreen(progress));
		}
	}

	public void updateProgress(ChallengeProgressPayload progress) {
		this.progress = progress;
		int pageCount = Math.max(1, (visibleGoals().size() + rowsPerPage() - 1) / rowsPerPage());
		this.page = Math.min(this.page, pageCount - 1);
		this.rebuildWidgets();
	}

	@Override
	public void added() {
		current = this;
	}

	@Override
	public void removed() {
		if (current == this) {
			current = null;
		}
	}

	@Override
	protected void init() {
		int left = Math.max(8, this.width / 2 - 410);
		int categoryWidth = Math.min(180, Math.max(132, this.width / 4));
		int contentX = left + categoryWidth + 12;
		int contentWidth = Math.max(190, this.width - contentX - Math.max(8, left));
		int categoryTop = 55;

		for (GoalCategory category : GoalCategory.values()) {
			int y = categoryTop + category.ordinal() * 23;
			int total = countInCategory(category);
			int done = countCollectedInCategory(category);
			this.addRenderableWidget(Button.builder(
					ModTexts.component("progress.category_button", category.shortLabel(), done, total),
					button -> {
						this.selectedCategory = category;
						this.page = 0;
						this.rebuildWidgets();
					}).bounds(left, y, categoryWidth, 20).build());
		}

		int refreshWidth = Math.min(100, contentWidth);
		int showCollectedWidth = Math.max(70, Math.min(160, contentWidth - refreshWidth - 8));
		int refreshX = contentX + contentWidth - refreshWidth;
		this.addRenderableWidget(Button.builder(
				ModTexts.component("progress.view_button", ModTexts.component(this.goalView.key)),
				button -> {
					this.goalView = GoalView.values()[(this.goalView.ordinal() + 1) % GoalView.values().length];
					this.page = 0;
					this.rebuildWidgets();
					ClientPlayNetworking.send(new RefreshProgressPayload());
				}).bounds(contentX, 52, showCollectedWidth, 20).build());
		this.addRenderableWidget(Button.builder(ModTexts.component("button.refresh"), button ->
				ClientPlayNetworking.send(new RefreshProgressPayload()))
				.bounds(refreshX, 52, refreshWidth, 20).build());

		int navY = this.height - 30;
		this.addRenderableWidget(Button.builder(ModTexts.component("button.previous"), button -> {
			if (this.page > 0) {
				this.page--;
				this.rebuildWidgets();
			}
		}).bounds(contentX, navY, 82, 20).build());
		this.addRenderableWidget(Button.builder(ModTexts.component("button.next"), button -> {
			if ((this.page + 1) * rowsPerPage() < visibleGoals().size()) {
				this.page++;
				this.rebuildWidgets();
			}
		}).bounds(contentX + 88, navY, 82, 20).build());
		this.addRenderableWidget(Button.builder(ModTexts.component("button.close"), button -> this.onClose())
				.bounds(this.width / 2 + 180, navY, 82, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(this.font, ModTexts.string("progress.title"), this.width / 2, 14, 0xFFFFFFFF);
		String groupLabel = ModTexts.string(this.progress.teams() ? "progress.team" : "progress.player");
		graphics.centeredText(this.font,
				ModTexts.string("progress.group_summary", groupLabel, groupDisplayName(),
						this.progress.collected().size(), this.progress.target()),
				this.width / 2, 31, 0xFFE8D58A);

		int left = Math.max(8, this.width / 2 - 410);
		int categoryWidth = Math.min(180, Math.max(132, this.width / 4));
		int contentX = left + categoryWidth + 12;
		int contentWidth = Math.max(190, this.width - contentX - Math.max(8, left));
		int listTop = 91;
		List<GoalEntry> visible = visibleGoals();
		int pageCount = Math.max(1, (visible.size() + rowsPerPage() - 1) / rowsPerPage());
		String summary = ModTexts.string("progress.category_summary", this.selectedCategory.label(),
				countCollectedInCategory(this.selectedCategory), countInCategory(this.selectedCategory));
		graphics.text(this.font, summary, contentX, 77, 0xFFFFFFFF);

		int start = this.page * rowsPerPage();
		int end = Math.min(visible.size(), start + rowsPerPage());
		if (visible.isEmpty()) {
			String message = ModTexts.string(switch (this.goalView) {
				case MISSING -> "progress.empty.missing";
				case COLLECTED -> "progress.empty.collected";
				case ALL -> "progress.empty.all";
			});
			graphics.text(this.font, message, contentX + 8, listTop + 8, 0xFFE8D58A);
		} else {
			for (int i = start; i < end; i++) {
				GoalEntry goal = visible.get(i);
				int y = listTop + (i - start) * ROW_HEIGHT;
				boolean collected = this.progress.collected().contains(goal.id());
				graphics.fill(contentX, y, contentX + contentWidth, y + 20, collected ? 0xA02F6339 : 0xA0303030);
				Item item = BuiltInRegistries.ITEM.getValue(goal.itemId());
				if (item != null) {
					graphics.item(new ItemStack(item), contentX + 3, y + 2);
				}
				String label = (collected ? "✓  " : "") + displayName(goal);
				int maxWidth = Math.max(20, contentWidth - 30);
				graphics.text(this.font, this.font.plainSubstrByWidth(label, maxWidth), contentX + 26, y + 6,
						collected ? 0xFFB9F6CA : 0xFFE6E6E6);
			}
		}
		graphics.centeredText(this.font, ModTexts.string("progress.page", this.page + 1, pageCount),
				contentX + 175, this.height - 24, 0xFFCCCCCC);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		this.minecraft.setScreenAndShow(null);
	}

	private List<GoalEntry> visibleGoals() {
		return this.progress.goals().stream()
				.filter(goal -> goal.category() == this.selectedCategory)
				.filter(goal -> switch (this.goalView) {
					case MISSING -> !this.progress.collected().contains(goal.id());
					case COLLECTED -> this.progress.collected().contains(goal.id());
					case ALL -> true;
				})
				.toList();
	}

	private int countInCategory(GoalCategory category) {
		return (int) this.progress.goals().stream().filter(goal -> goal.category() == category).count();
	}

	private int countCollectedInCategory(GoalCategory category) {
		return (int) this.progress.goals().stream()
				.filter(goal -> goal.category() == category && this.progress.collected().contains(goal.id())).count();
	}

	private int rowsPerPage() {
		return Math.max(1, Math.min(12, (this.height - 145) / ROW_HEIGHT));
	}

	private String groupDisplayName() {
		if (this.progress.groupName().startsWith("player:")) {
			return this.progress.groupName().substring("player:".length());
		}
		if (this.progress.teams()) {
			return ModTexts.string("team.name", ModTexts.string("color." + this.progress.groupName()));
		}
		return this.progress.groupName();
	}

	private String displayName(GoalEntry goal) {
		if (this.minecraft.level == null) {
			Item item = BuiltInRegistries.ITEM.getValue(goal.itemId());
			return item == null ? goal.itemId().toString() : new ItemStack(item).getHoverName().getString();
		}
		return GoalCatalog.displayName(goal.id(), this.minecraft.level.registryAccess()).getString();
	}
}
