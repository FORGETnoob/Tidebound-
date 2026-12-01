package cn.blockforge.generated.tidebound.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;

/**
 * 吃鱼排查用的客户端探针：只回答「当前客户端语言是什么、这个键客户端认不认」。
 *
 * <p>这个类只在客户端加载（服务端通过 {@code DistExecutor} 调用，永远不会实例化）。</p>
 */
public final class FishTextProbe {
    private FishTextProbe() {
    }

    /** 客户端当前语言代码，例如 zh_cn / en_us。 */
    public static String languageCode() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getLanguageManager() == null) {
            return "未知";
        }
        return minecraft.getLanguageManager().getSelected();
    }

    /** 客户端当前语言包里有没有这个键（这是玩家真会看到什么的最准的判断）。 */
    public static boolean has(String key) {
        return key != null && I18n.exists(key);
    }

    /** 一行描述，直接写进日志。 */
    public static String describe(String key) {
        return "语言=" + languageCode() + " 客户端有该键=" + (has(key) ? "是" : "否");
    }
}
