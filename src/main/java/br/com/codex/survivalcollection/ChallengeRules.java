package br.com.codex.survivalcollection;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ChallengeRules(
		boolean potionVariants,
		boolean enchantedBooks,
		boolean musicDiscs,
		boolean goatHorns,
		boolean bannerPatterns,
		boolean smithingTemplates
) {
	public static final ChallengeRules DEFAULT = new ChallengeRules(true, false, false, false, false, false);

	public static final Codec<ChallengeRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("potionVariants", true).forGetter(ChallengeRules::potionVariants),
			Codec.BOOL.optionalFieldOf("enchantedBooks", false).forGetter(ChallengeRules::enchantedBooks),
			Codec.BOOL.optionalFieldOf("musicDiscs", false).forGetter(ChallengeRules::musicDiscs),
			Codec.BOOL.optionalFieldOf("goatHorns", false).forGetter(ChallengeRules::goatHorns),
			Codec.BOOL.optionalFieldOf("bannerPatterns", false).forGetter(ChallengeRules::bannerPatterns),
			Codec.BOOL.optionalFieldOf("smithingTemplates", false).forGetter(ChallengeRules::smithingTemplates)
	).apply(instance, ChallengeRules::new));
}
