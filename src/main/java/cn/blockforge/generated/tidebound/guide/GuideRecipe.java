package cn.blockforge.generated.tidebound.guide;

import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.ArrayList;
import java.util.List;

/**
 * 教程书里的「一条真实配方」。
 *
 * <p><b>这不是手写的表。</b>本类只负责装数据，真正的数据来源是
 * {@link GuideRecipeBook#collect}：服务端把 {@code RecipeManager} 里当前真正加载的
 * 每一条配方读出来，拆成这个结构再发给客户端。所以以后加配方、改配方、删配方，
 * 书里跟着变，不会出现「书上写着能合、游戏里合不出来」。</p>
 *
 * <p>五种形状：工作台有序（3×3 有图案）、工作台无序、熔炉、烟熏炉、营火。
 * 不认识的自定义配方降级成 {@link Kind#OTHER}：只列材料 + 产物，
 * 不假装它是工作台配方。</p>
 */
public final class GuideRecipe {
    /** 配方的形状，客户端按这个决定怎么画。 */
    public enum Kind {
        /** 工作台有序合成：有长宽和排列。 */
        SHAPED,
        /** 工作台无序合成：材料全摆出来，位置无所谓。 */
        SHAPELESS,
        /** 熔炉。 */
        SMELTING,
        /** 烟熏炉。 */
        SMOKING,
        /** 营火。 */
        CAMPFIRE,
        /** 其它（自定义设备 / 不认识的配方类型）：只画材料 → 产物。 */
        OTHER
    }

    private final ResourceLocation id;
    private final Kind kind;
    private final int width;
    private final int height;
    private final List<GuideIngredient> grid;
    private final ResourceLocation output;
    private final int outputCount;
    private final int cookingTime;
    private final String typeId;

    public GuideRecipe(ResourceLocation id, Kind kind, int width, int height, List<GuideIngredient> grid,
                       ResourceLocation output, int outputCount, int cookingTime, String typeId) {
        this.id = id;
        this.kind = kind;
        this.width = width;
        this.height = height;
        this.grid = List.copyOf(grid);
        this.output = output;
        this.outputCount = outputCount;
        this.cookingTime = cookingTime;
        this.typeId = typeId;
    }

    public ResourceLocation getId() {
        return this.id;
    }

    public Kind getKind() {
        return this.kind;
    }

    public int getWidth() {
        return this.width;
    }

    public int getHeight() {
        return this.height;
    }

    public List<GuideIngredient> getGrid() {
        return this.grid;
    }

    public ResourceLocation getOutput() {
        return this.output;
    }

    public int getOutputCount() {
        return this.outputCount;
    }

    /** 加工时间（tick）；不是加工配方就是 0。 */
    public int getCookingTime() {
        return this.cookingTime;
    }

    /** 配方类型 id，例如 {@code minecraft:crafting_shaped}。 */
    public String getTypeId() {
        return this.typeId;
    }

    public boolean isCooking() {
        return this.kind == Kind.SMELTING || this.kind == Kind.SMOKING || this.kind == Kind.CAMPFIRE;
    }

    /** 产物物品栈。 */
    public ItemStack outputStack() {
        ItemStack stack = GuideIngredient.stackOf(this.output);
        if (!stack.isEmpty()) {
            stack.setCount(Math.max(1, this.outputCount));
        }
        return stack;
    }

    /** 非空的那几格材料（加工配方用它画输入）。 */
    public List<GuideIngredient> materialSlots() {
        List<GuideIngredient> list = new ArrayList<>();
        for (GuideIngredient slot : this.grid) {
            if (!slot.isEmpty()) {
                list.add(slot);
            }
        }
        return list;
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(this.id);
        buffer.writeVarInt(this.kind.ordinal());
        buffer.writeVarInt(this.width);
        buffer.writeVarInt(this.height);
        buffer.writeVarInt(this.grid.size());
        for (GuideIngredient slot : this.grid) {
            slot.encode(buffer);
        }
        buffer.writeResourceLocation(this.output);
        buffer.writeVarInt(this.outputCount);
        buffer.writeVarInt(this.cookingTime);
        buffer.writeUtf(this.typeId == null ? "" : this.typeId, 64);
    }

    public static GuideRecipe decode(FriendlyByteBuf buffer) {
        ResourceLocation id = buffer.readResourceLocation();
        int kindIndex = buffer.readVarInt();
        Kind[] kinds = Kind.values();
        Kind kind = kindIndex >= 0 && kindIndex < kinds.length ? kinds[kindIndex] : Kind.OTHER;
        int width = buffer.readVarInt();
        int height = buffer.readVarInt();
        int size = buffer.readVarInt();
        List<GuideIngredient> grid = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            grid.add(GuideIngredient.decode(buffer));
        }
        ResourceLocation output = buffer.readResourceLocation();
        int count = buffer.readVarInt();
        int time = buffer.readVarInt();
        String typeId = buffer.readUtf(64);
        return new GuideRecipe(id, kind, width, height, grid, output, count, time, typeId);
    }

    /** 把 vanilla 的 {@link Ingredient} 列表整段拆成可发送的形状。 */
    static List<GuideIngredient> convert(NonNullList<Ingredient> ingredients) {
        List<GuideIngredient> list = new ArrayList<>(ingredients.size());
        for (Ingredient ingredient : ingredients) {
            list.add(GuideIngredient.of(ingredient));
        }
        return list;
    }
}
