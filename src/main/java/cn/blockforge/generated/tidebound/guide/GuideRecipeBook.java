package cn.blockforge.generated.tidebound.guide;

import cn.blockforge.generated.tidebound.TideboundMod;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * 教程书的配方来源：<b>直接问服务端要</b>。
 *
 * <p>为什么要绕这一圈，而不是把配方抄成一份 JSON 塞进书里：抄写一定会过期。
 * 只要有人改了 {@code data/tidebound/recipes/*.json}，那份手抄表就和游戏对不上了，
 * 玩家照着书摆工作台摆不出来 —— 这正是「教程与配方脱节」。</p>
 *
 * <p>这里的做法是：服务端启动、玩家打开书的时候，从 {@link RecipeManager} 里
 * 把<b>当前真正加载着的配方</b>逐条读出来，包括：</p>
 * <ul>
 *   <li>属于本模组命名空间的配方（{@code tidebound:...}）；</li>
 *   <li>任何产物是本模组物品的配方（别的模组给我们的物品加配方时也算）。</li>
 * </ul>
 * <p>读出来之后拆成 {@link GuideRecipe}，随网络包发给客户端。</p>
 */
public final class GuideRecipeBook {
    private GuideRecipeBook() {
    }

    /**
     * 把当前加载的所有相关配方拆成教程书数据。
     *
     * @param manager 服务端的配方管理器
     * @param access  服务端注册表（取产物物品栈用）
     */
    public static List<GuideRecipe> collect(RecipeManager manager, RegistryAccess access) {
        List<GuideRecipe> recipes = new ArrayList<>();
        if (manager == null) {
            return recipes;
        }
        for (Recipe<?> recipe : manager.getRecipes()) {
            GuideRecipe converted = convert(recipe, access);
            if (converted != null) {
                recipes.add(converted);
            }
        }
        recipes.sort(Comparator
                .comparing((GuideRecipe r) -> r.getOutput().toString())
                .thenComparing(r -> r.getId().toString()));
        return recipes;
    }

    /** 一条配方 → 教程书数据；跟本模组无关的返回 null。 */
    private static GuideRecipe convert(Recipe<?> recipe, RegistryAccess access) {
        if (recipe == null || access == null) {
            return null;
        }
        ItemStack result = recipe.getResultItem(access);
        if (result == null || result.isEmpty()) {
            return null;
        }
        ResourceLocation recipeId = recipe.getId();
        ResourceLocation outputId = ForgeRegistries.ITEMS.getKey(result.getItem());
        if (outputId == null) {
            return null;
        }
        boolean mine = TideboundMod.MOD_ID.equals(recipeId.getNamespace())
                || TideboundMod.MOD_ID.equals(outputId.getNamespace());
        if (!mine) {
            return null;
        }

        String typeId = recipe.getType() == null ? "" : String.valueOf(ForgeRegistries.RECIPE_TYPES.getKey(recipe.getType()));
        if (typeId == null || typeId.isEmpty() || "null".equals(typeId)) {
            typeId = recipe.getSerializer() == null ? "" : String.valueOf(ForgeRegistries.RECIPE_SERIALIZERS.getKey(recipe.getSerializer()));
        }

        if (recipe instanceof ShapedRecipe shaped) {
            List<GuideIngredient> grid = GuideRecipe.convert(shaped.getIngredients());
            if (grid.stream().allMatch(GuideIngredient::isEmpty)) {
                return null;
            }
            return new GuideRecipe(recipeId, GuideRecipe.Kind.SHAPED, shaped.getWidth(), shaped.getHeight(),
                    grid, outputId, result.getCount(), 0, typeId);
        }
        if (recipe instanceof ShapelessRecipe shapeless) {
            List<GuideIngredient> grid = GuideRecipe.convert(shapeless.getIngredients());
            if (grid.isEmpty()) {
                return null;
            }
            return new GuideRecipe(recipeId, GuideRecipe.Kind.SHAPELESS, grid.size(), 1, grid,
                    outputId, result.getCount(), 0, typeId);
        }
        if (recipe instanceof AbstractCookingRecipe cooking) {
            GuideRecipe.Kind kind = cookingKind(recipe.getType());
            NonNullList<Ingredient> input = cooking.getIngredients();
            List<GuideIngredient> grid = GuideRecipe.convert(input);
            if (grid.isEmpty()) {
                return null;
            }
            return new GuideRecipe(recipeId, kind, 1, 1, grid, outputId, result.getCount(),
                    cooking.getCookingTime(), typeId);
        }

        // 不认识的自定义设备：仍然把材料和产物列出来，绝不假装它是工作台配方
        NonNullList<Ingredient> generic = recipe.getIngredients();
        if (generic == null || generic.isEmpty()) {
            return null;
        }
        List<GuideIngredient> grid = GuideRecipe.convert(generic);
        if (grid.stream().allMatch(GuideIngredient::isEmpty)) {
            return null;
        }
        return new GuideRecipe(recipeId, GuideRecipe.Kind.OTHER, grid.size(), 1, grid,
                outputId, result.getCount(), 0, typeId);
    }

    private static GuideRecipe.Kind cookingKind(RecipeType<?> type) {
        if (type == RecipeType.SMOKING) {
            return GuideRecipe.Kind.SMOKING;
        }
        if (type == RecipeType.CAMPFIRE_COOKING) {
            return GuideRecipe.Kind.CAMPFIRE;
        }
        return GuideRecipe.Kind.SMELTING;
    }

    /**
     * 启动时往日志里写一行配方清单，方便以后核对「书里有没有漏」。
     * 不影响游戏，日志出问题也不会拖累启动。
     */
    public static void logSummary(RecipeManager manager, RegistryAccess access) {
        try {
            List<GuideRecipe> recipes = collect(manager, access);
            Map<String, Integer> byKind = new LinkedHashMap<>();
            TreeSet<String> outputs = new TreeSet<>();
            for (GuideRecipe recipe : recipes) {
                byKind.merge(recipe.getKind().name(), 1, Integer::sum);
                outputs.add(recipe.getOutput().toString());
            }
            TideboundMod.LOGGER.info("[Tidebound Guide] 教程书配方：{} 条，{} 种产物，按类型 {}",
                    recipes.size(), outputs.size(), byKind);
            if (!outputs.isEmpty()) {
                TideboundMod.LOGGER.debug("[Tidebound Guide] 产物清单：{}", outputs);
            }
        } catch (RuntimeException exception) {
            TideboundMod.LOGGER.warn("[Tidebound Guide] 配方清单统计失败（教程书仍可正常打开）", exception);
        }
    }
}
