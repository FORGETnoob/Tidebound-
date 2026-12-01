package cn.blockforge.generated.tidebound.ecology;

/**
 * 一天里的四个时间段。
 *
 * <p>原版的世界时间 {@code dayTime % 24000}：0 是日出，6000 正午，12000 日落，18000 半夜。
 * 这里切成四段，鱼的活动时间偏好（{@link FishTraits.TimePattern}）就按这个走。
 * 钓鱼结果、活鱼行为、声呐显示、图鉴文案读的都是同一个判断，不会出现
 * 「图鉴说夜里多、实际白天更好钓」这种前后不一致。</p>
 */
public enum TimePhase {
    /** 黎明：天刚亮那一段。 */
    DAWN("dawn"),
    /** 白天。 */
    DAY("day"),
    /** 黄昏。 */
    DUSK("dusk"),
    /** 夜晚。 */
    NIGHT("night");

    private final String id;

    TimePhase(String id) {
        this.id = id;
    }

    public String getId() {
        return this.id;
    }

    public String getTranslationKey() {
        return "time.tidebound." + this.id;
    }

    /** 按世界时间算现在是哪一段。 */
    public static TimePhase of(long dayTime) {
        long time = dayTime % 24000L;
        if (time < 0L) {
            time += 24000L;
        }
        if (time < 2000L) {
            return DAWN;
        }
        if (time < 11000L) {
            return DAY;
        }
        if (time < 13500L) {
            return DUSK;
        }
        return NIGHT;
    }

    /** 天黑了没有（黄昏算半个，这里只把夜算黑）。 */
    public boolean isDark() {
        return this == NIGHT;
    }

    /** 黎明和黄昏：很多鱼在这两个时候出来找食。 */
    public boolean isTwilight() {
        return this == DAWN || this == DUSK;
    }
}
