package cn.blockforge.generated.tidebound.ecology;

/**
 * 天气的三档。原版的天气本来就只有「晴 / 雨 / 雷暴」三种，这里只是给它一个
 * 能挂在鱼身上的枚举，不去改动原版天气系统本身。
 */
public enum WeatherKind {
    CLEAR("clear"),
    RAIN("rain"),
    STORM("storm");

    private final String id;

    WeatherKind(String id) {
        this.id = id;
    }

    public String getId() {
        return this.id;
    }

    public String getTranslationKey() {
        return "weather.tidebound." + this.id;
    }

    public static WeatherKind byId(String id) {
        for (WeatherKind kind : values()) {
            if (kind.id.equals(id)) {
                return kind;
            }
        }
        return CLEAR;
    }
}
