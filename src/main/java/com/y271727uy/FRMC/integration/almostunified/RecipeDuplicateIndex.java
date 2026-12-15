package com.y271727uy.FRMC.integration.almostunified;

import com.almostreliable.unified.config.DuplicationConfig;
import com.almostreliable.unified.recipe.RecipeLink;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.y271727uy.computatio.api.multisetindex.FeatureMultiset;
import com.y271727uy.computatio.api.multisetindex.MultisetIndex;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RecipeDuplicateIndex {
    private final Map<RecipeLink, Integer> positions = new IdentityHashMap<>();
    private final MultisetIndex<RecipeLink> index;
    private final List<RecipeLink> all;
    private final Set<String> ignored;

    public RecipeDuplicateIndex(List<RecipeLink> recipes, DuplicationConfig config) {
        all = recipes;
        ignored = config.getCompareSettings(recipes.get(0).getType()).getIgnoredFields();
        for (RecipeLink recipe : recipes) {
            positions.put(recipe, positions.size());
        }
        index = MultisetIndex.build(recipes, this::features,
                MultisetIndex.Options.<RecipeLink>defaults().supportsParallel(recipe -> false));
    }

    public List<RecipeLink> candidates(RecipeLink current) {
        if (index.indexedSize() < all.size() / 2) return all;
        var candidates = index.findAll(features(current), recipe -> recipe != current);
        if (candidates.size() > all.size() / 2) return all;
        var matches = new ArrayList<>(candidates);
        // AU may change the master of a duplicate group during iteration.
        matches.sort(Comparator.comparingInt(positions::get));
        return matches;
    }

    private FeatureMultiset features(RecipeLink recipe) {
        // Both ordinary and shaped comparisons require JsonCompare.matches in AU 0.11.0.
        var features = new FeatureMultiset();
        for (var entry : recipe.getActual().entrySet()) {
            String field = entry.getKey();
            if (!field.equals("type") && !ignored.contains(field)) {
                addStrings(features, field.hashCode(), entry.getValue());
            }
        }
        return features;
    }

    // AU can equate a bare string with an item, tag or id object. Ignore counts and
    // other properties here. The original comparator still checks every candidate.
    private static void addStrings(FeatureMultiset features, int field, JsonElement value) {
        if (value.isJsonArray()) {
            for (JsonElement element : value.getAsJsonArray()) {
                addStrings(features, field, element);
            }
            return;
        }
        if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            value = object.has("au_sanitized") ? object.get("au_sanitized")
                    : object.has("item") ? object.get("item")
                    : object.has("tag") ? object.get("tag") : object.get("id");
        }
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            features.add(31 * field + value.getAsString().hashCode(), 1);
        }
    }
}
