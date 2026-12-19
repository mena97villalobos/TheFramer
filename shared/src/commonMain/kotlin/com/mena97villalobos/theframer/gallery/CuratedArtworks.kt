package com.mena97villalobos.theframer.gallery

private const val VAN_GOGH_WHEAT_FIELD_WITH_CYPRESSES = 436535
private const val VAN_GOGH_OLIVE_TREES = 437998
private const val VAN_GOGH_IRISES = 436528
private const val VAN_GOGH_SUNFLOWERS = 436524
private const val HOKUSAI_UNDER_THE_WAVE_OFF_KANAGAWA = 45434
private const val BRUEGEL_THE_ELDER_THE_HARVESTERS = 435809
private const val SEURAT_CIRCUS_SIDESHOW = 437654
private const val CEZANNE_MONT_SAINTE_VICTOIRE = 435878
private const val CEZANNE_THE_GULF_OF_MARSEILLE_SEEN_FROM = 435872
private const val CEZANNE_THE_CARD_PLAYERS = 435868
private const val COLE_VIEW_FROM_MOUNT_HOLYOKE = 10497
private const val COLE_VIEW_ON_THE_CATSKILL_EARLY_AUTUMN = 10501
private const val BIERSTADT_THE_ROCKY_MOUNTAINS_LANDER_S_P = 10154
private const val BIERSTADT_CANADIAN_ROCKIES = 10149
private const val CHURCH_HEART_OF_THE_ANDES = 10481
private const val CONSTABLE_SALISBURY_CATHEDRAL_FROM_THE_B = 435922
private const val TURNER_VENICE_FROM_THE_PORCH_OF_MADONNA = 437853
private const val TURNER_WHALERS = 437854
private const val CANALETTO_THE_GRAND_CANAL_VENICE_LOOKING = 438102
private const val CANALETTO_PIAZZA_SAN_MARCO = 435839
private const val GUARDI_THE_ISLAND_OF_SAN_MICHELE_VENICE = 438117
private const val HOMER_THE_GULF_STREAM = 11122
private const val MANET_BOATING = 436947
private const val MANET_THE_MONET_FAMILY_IN_THEIR_GARDEN_A = 436965
private const val SISLEY_SAHURS_MEADOWS_IN_MORNING_SUN = 437683
private const val PISSARRO_THE_GARDEN_OF_THE_TUILERIES_ON = 437312
private const val PISSARRO_THE_BOULEVARD_MONTMARTRE_ON_A_W = 437310
private const val COROT_VILLE_D_AVRAY = 435988
private const val COURBET_MARINE = 436006
private const val GAUGUIN_THREE_TAHITIAN_WOMEN = 438000
private const val WHISTLER_CREMORNE_GARDENS_NO_2 = 13223
private const val RUBENS_THE_TRIUMPH_OF_HENRY_IV = 437534
private const val BONHEUR_THE_HORSE_FAIR = 435702
private const val LEUTZE_WASHINGTON_CROSSING_THE_DELAWARE = 11417
private const val POUSSIN_THE_ABDUCTION_OF_THE_SABINE_WOME = 437329
private const val DAVID_THE_DEATH_OF_SOCRATES = 436105
private const val FRIEDRICH_TWO_MEN_CONTEMPLATING_THE_MOON = 438417
private const val CARAVAGGIO_THE_MUSICIANS = 435844
private const val EL_GRECO_VIEW_OF_TOLEDO = 436575
private const val VERMEER_YOUNG_WOMAN_WITH_A_WATER_PITCHER = 437881
private const val REMBRANDT_ARISTOTLE_WITH_A_BUST_OF_HOMER = 437394
private const val DEGAS_THE_DANCE_CLASS = 438817

/**
 * Famous paintings at The Met whose object records were checked against the live API on 2026-12-19: each one has
 * `isPublicDomain` true and a non-empty `primaryImage`. Mostly landscape images, since the Frame is 16:9.
 */
object CuratedArtworks {
    val ids: List<Int> = listOf(
        VAN_GOGH_WHEAT_FIELD_WITH_CYPRESSES, // Van Gogh, Wheat Field with Cypresses
        VAN_GOGH_OLIVE_TREES, // Van Gogh, Olive Trees
        VAN_GOGH_IRISES, // Van Gogh, Irises
        VAN_GOGH_SUNFLOWERS, // Van Gogh, Sunflowers
        HOKUSAI_UNDER_THE_WAVE_OFF_KANAGAWA, // Hokusai, Under the Wave off Kanagawa (The Great Wave)
        BRUEGEL_THE_ELDER_THE_HARVESTERS, // Bruegel the Elder, The Harvesters
        SEURAT_CIRCUS_SIDESHOW, // Seurat, Circus Sideshow
        CEZANNE_MONT_SAINTE_VICTOIRE, // Cezanne, Mont Sainte-Victoire
        CEZANNE_THE_GULF_OF_MARSEILLE_SEEN_FROM, // Cezanne, The Gulf of Marseille Seen from L'Estaque
        CEZANNE_THE_CARD_PLAYERS, // Cezanne, The Card Players
        COLE_VIEW_FROM_MOUNT_HOLYOKE, // Cole, View from Mount Holyoke (The Oxbow)
        COLE_VIEW_ON_THE_CATSKILL_EARLY_AUTUMN, // Cole, View on the Catskill, Early Autumn
        BIERSTADT_THE_ROCKY_MOUNTAINS_LANDER_S_P, // Bierstadt, The Rocky Mountains, Lander's Peak
        BIERSTADT_CANADIAN_ROCKIES, // Bierstadt, Canadian Rockies (Lake Louise)
        CHURCH_HEART_OF_THE_ANDES, // Church, Heart of the Andes
        CONSTABLE_SALISBURY_CATHEDRAL_FROM_THE_B, // Constable, Salisbury Cathedral from the Bishop's Grounds
        TURNER_VENICE_FROM_THE_PORCH_OF_MADONNA, // Turner, Venice, from the Porch of Madonna della Salute
        TURNER_WHALERS, // Turner, Whalers
        CANALETTO_THE_GRAND_CANAL_VENICE_LOOKING, // Canaletto, The Grand Canal, Venice, Looking Southeast
        CANALETTO_PIAZZA_SAN_MARCO, // Canaletto, Piazza San Marco
        GUARDI_THE_ISLAND_OF_SAN_MICHELE_VENICE, // Guardi, The Island of San Michele, Venice
        HOMER_THE_GULF_STREAM, // Homer, The Gulf Stream
        MANET_BOATING, // Manet, Boating
        MANET_THE_MONET_FAMILY_IN_THEIR_GARDEN_A, // Manet, The Monet Family in Their Garden at Argenteuil
        SISLEY_SAHURS_MEADOWS_IN_MORNING_SUN, // Sisley, Sahurs Meadows in Morning Sun
        PISSARRO_THE_GARDEN_OF_THE_TUILERIES_ON, // Pissarro, The Garden of the Tuileries on a Winter Afternoon
        PISSARRO_THE_BOULEVARD_MONTMARTRE_ON_A_W, // Pissarro, The Boulevard Montmartre on a Winter Morning
        COROT_VILLE_D_AVRAY, // Corot, Ville-d'Avray
        COURBET_MARINE, // Courbet, Marine: The Waterspout
        GAUGUIN_THREE_TAHITIAN_WOMEN, // Gauguin, Three Tahitian Women
        WHISTLER_CREMORNE_GARDENS_NO_2, // Whistler, Cremorne Gardens, No. 2
        RUBENS_THE_TRIUMPH_OF_HENRY_IV, // Rubens, The Triumph of Henry IV
        BONHEUR_THE_HORSE_FAIR, // Bonheur, The Horse Fair
        LEUTZE_WASHINGTON_CROSSING_THE_DELAWARE, // Leutze, Washington Crossing the Delaware
        POUSSIN_THE_ABDUCTION_OF_THE_SABINE_WOME, // Poussin, The Abduction of the Sabine Women
        DAVID_THE_DEATH_OF_SOCRATES, // David, The Death of Socrates
        FRIEDRICH_TWO_MEN_CONTEMPLATING_THE_MOON, // Friedrich, Two Men Contemplating the Moon
        CARAVAGGIO_THE_MUSICIANS, // Caravaggio, The Musicians
        EL_GRECO_VIEW_OF_TOLEDO, // El Greco, View of Toledo
        VERMEER_YOUNG_WOMAN_WITH_A_WATER_PITCHER, // Vermeer, Young Woman with a Water Pitcher
        REMBRANDT_ARISTOTLE_WITH_A_BUST_OF_HOMER, // Rembrandt, Aristotle with a Bust of Homer
        DEGAS_THE_DANCE_CLASS, // Degas, The Dance Class
    )
}
