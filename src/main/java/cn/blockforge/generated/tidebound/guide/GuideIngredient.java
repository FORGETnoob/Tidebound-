package cn.blockforge.generated.tidebound.guide;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 教程书里的「一格材料」。
 *
 * <p>直接抄 {@link Ingredient} 是不行的：它在客户端不存在（配方数据只在服务端加载），
 * 而教程书是画在客户端的。所以服务端把每格材料拆成「可接受的物品 id 列表」发过来，
 * 客户端用这个列表画图标。</p>
 *
 * <p><b>为什么要存整张列表，不只存第一个：</b>很多配方的一格写着标签
 * （比如熏鱼那一格是 {@code #tidebound:fishes}，55 种鱼都算），
 * 只画第一条沙丁鱼就等于告诉玩家「只有沙丁鱼能熏」。列表上限
 * {@link #MAX_OPTIONS} 条，超出的用 {@link #getOptionCount()} 记总数，
 * 界面上画成一个小角标（+N），鼠标放上去能看到「共 N 种」。</p>
 */
public final class GuideIngredient {
    /** 一格最多带多少种物品 id（标签可能几十上百条，不能整批发给客户端）。 */
    public static final int MAX_OPTIONS = 12;

    /** 空格子：工作台图案里的「这里不放东西」。 */
    public static final GuideIngredient EMPTY = new GuideIngredient(List.of(), 0, null);

    private final List<ResourceLocation> options;
    private final int optionCount;
    /** 这一格是不是标签（{@code #tidebound:fishes}）；不是标签就是 null。 */
    private final String tagId;

    private GuideIngredient(List<ResourceLocation> options, int optionCount, String tagId) {
        this.options = options;
        this.optionCount = optionCount;
        this.tagId = tagId;
    }

    /** 从服务端真实的 {@link Ingredient} 拆出来。 */
    public static GuideIngredient of(Ingredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) {
            return EMPTY;
        }
        ItemStack[] items = ingredient.getItems();
        List<ResourceLocation> ids = new ArrayList<>();
        for (ItemStack stack : items) {
            if (ids.size() >= MAX_OPTIONS) {
                break;
            }
            if (stack.isEmpty()) {
                continue;
            }
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
            if (key != null) {
                ids.add(key);
            }
        }
        if (ids.isEmpty()) {
            return EMPTY;
        }
        return new GuideIngredient(List.copyOf(ids), Math.max(items.length, ids.size()), tagOf(ingredient));
    }

    /** 标签 id：只看 {@code {"tag": ...}} 这一种写法，别的写法当普通材料。 */
    private static String tagOf(Ingredient ingredient) {
        try {
            JsonElement json = ingredient.toJson();
            if (json != null && json.isJsonObject()) {
                JsonObject object = json.getAsJsonObject();
                if (object.has("tag") && object.get("tag").isJsonPrimitive()) {
                    return object.get("tag").getAsString();
                }
            }
        } catch (RuntimeException ignored) {
            // 有的模组自定义材料序列化时会抛，教程书不该因为这个崩
        }
        return null;
    }

    public boolean isEmpty() {
        return this.options.isEmpty();
    }

    /** 这一格一共接受几种物品（可能比 {@link #getOptions()} 多）。 */
    public int getOptionCount() {
        return this.optionCount;
    }

    /** 有没有「不止一种」的替换选择。 */
    public boolean isMultiple() {
        return this.optionCount > 1;
    }

    public List<ResourceLocation> getOptions() {
        return this.options;
    }

    public String getTagId() {
        return this.tagId;
    }

    /** 画图标用：第一条物品；这一格是空的就返回空栈。 */
    public ItemStack icon() {
        return stackOf(this.options.isEmpty() ? null : this.options.get(0));
    }

    /** 第 index 条物品，越界返回空栈。 */
    public ItemStack icon(int index) {
        if (index < 0 || index >= this.options.size()) {
            return ItemStack.EMPTY;
        }
        return stackOf(this.options.get(index));
    }

    /** 物品 id → 物品栈，找不到就空栈（不会 null）。 */
    public static ItemStack stackOf(ResourceLocation id) {
        if (id == null) {
            return ItemStack.EMPTY;
        }
        Item item = ForgeRegistries.ITEMS.getValue(id);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeVarInt(this.options.size());
        for (ResourceLocation id : this.options) {
            buffer.writeResourceLocation(id);
        }
        buffer.writeVarInt(this.optionCount);
        buffer.writeBoolean(this.tagId != null);
        if (this.tagId != null) {
            buffer.writeUtf(this.tagId);
        }
    }

    public static GuideIngredient decode(FriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        List<ResourceLocation> ids = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            ids.add(buffer.readResourceLocation());
        }
        int count = buffer.readVarInt();
        String tag = buffer.readBoolean() ? buffer.readUtf() : null;
        return new GuideIngredient(Collections.unmodifiableList(ids), Math.max(count, ids.size()), tag);
    }
}
