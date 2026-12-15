package com.y271727uy.FRMC.integration.almostunified;

import com.almostreliable.unified.config.DuplicationConfig;
import com.almostreliable.unified.recipe.RecipeLink;
import com.almostreliable.unified.utils.JsonCompare;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RecipeDuplicateIndexTest {
    @Test
    void fallsBackWhenOnlyIgnoredFieldsHaveStringFeatures() {
        var settings = new JsonCompare.CompareSettings();
        settings.ignoreField("inputs");
        settings.ignoreField("group");
        var config = new DuplicationConfig(settings, new LinkedHashMap<>(), Set.of(), Set.of(), false);
        var recipes = recipes();
        var index = new RecipeDuplicateIndex(recipes, config);
        assertSame(recipes, index.candidates(recipes.get(0)));
    }

    @Test
    void preservesMastersAndOrderAcrossSanitizationAndRules() {
        for (boolean sanitize : List.of(false, true)) {
            var settings = new JsonCompare.CompareSettings();
            settings.setShouldSanitize(sanitize);
            settings.ignoreField("group");
            settings.addRule("priority", new JsonCompare.HigherRule());
            var config = new DuplicationConfig(settings, new LinkedHashMap<>(), Set.of(), Set.of(), true);
            var baseline = recipes();
            var optimized = recipes();
            var index = new RecipeDuplicateIndex(optimized, config);
            int comparisons = 0;
            for (int i = 0; i < baseline.size(); i++) {
                var current = optimized.get(i);
                var candidates = index.candidates(current);
                comparisons += candidates.size();
                assertEquals(optimized.stream().filter(candidates::contains).toList(), candidates);
                compare(baseline.get(i), baseline, config);
                compare(current, candidates, config);
            }
            // Each ore occurs six times, including the query itself.
            assertEquals(192 * 5, comparisons);
            assertNotNull(baseline.get(0).getDuplicateLink());
            assertEquals(masters(baseline), masters(optimized));
        }
    }

    private static void compare(RecipeLink recipe, List<RecipeLink> others, DuplicationConfig config) {
        var context = config.getCompareContext(recipe);
        for (var other : others) {
            if (recipe != other) recipe.handleDuplicate(other, context);
        }
    }

    private static List<ResourceLocation> masters(List<RecipeLink> recipes) {
        return recipes.stream().map(r -> r.hasDuplicateLink() ? r.getDuplicateLink().getMaster().getId() : null).toList();
    }

    private static List<RecipeLink> recipes() {
        var recipes = new ArrayList<RecipeLink>();
        for (int i = 0; i < 192; i++) {
            String value = "\"test:ore_" + (i % 32) + "\"";
            String input = switch (i / 32 % 3) {
                case 0 -> value;
                case 1 -> "{\"item\":" + value + ",\"count\":1}";
                default -> "{\"tag\":" + value + "}";
            };
            String json = """
                    {"type":"test:mill","inputs":[%s,%s],"priority":%d,"group":"g%d"}
                    """.formatted(input, input, i, i);
            recipes.add(RecipeLink.of(new ResourceLocation("test", "r" + i), JsonParser.parseString(json).getAsJsonObject()));
        }
        return recipes;
    }
}
