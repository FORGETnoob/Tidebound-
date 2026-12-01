package cn.blockforge.generated.tidebound.client.audio;

import cn.blockforge.generated.tidebound.entity.ShipEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 客户端船舶音效总控：按船的 UUID 管一个 {@link ShipSoundController}。
 *
 * <p>每客户端 tick 扫一遍身边的船，做三件事：</p>
 * <ul>
 *   <li>在 96 格内的船：拿到（或新建）控制器，更新一次；</li>
 *   <li>这一 tick 没看到、或者已经超过 96 格、或者实体被移除了：控制器关掉，循环声立即停；</li>
 *   <li>世界卸载：全部关掉（换维度、退存档不会把引擎声带到主菜单）。</li>
 * </ul>
 *
 * <p>只在客户端跑，所以服务端、其他玩家不会各播一遍；而每个客户端各自听到的是自己位置上
 * 正确的声音（3D 衰减）。</p>
 */
public final class ShipAudioManager {
    /** 超过这个距离就不再管这艘船的声音（格²） */
    private static final double MAX_DISTANCE_SQR = 96.0D * 96.0D;

    private static final Map<UUID, ShipSoundController> CONTROLLERS = new HashMap<>();

    private ShipAudioManager() {
    }

    /** 客户端 tick 调用（END 阶段） */
    public static void tickAll() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            clear();
            return;
        }
        Vec3 eye = minecraft.gameRenderer.getMainCamera().getPosition();
        Set<UUID> seen = new HashSet<>();
        for (Entity entity : level.entitiesForRendering()) {
            if (!(entity instanceof ShipEntity ship) || ship.isRemoved()) {
                continue;
            }
            if (ship.distanceToSqr(eye.x, eye.y, eye.z) > MAX_DISTANCE_SQR) {
                continue;
            }
            seen.add(ship.getUUID());
            CONTROLLERS.computeIfAbsent(ship.getUUID(), id -> new ShipSoundController()).tick(ship);
        }
        CONTROLLERS.entrySet().removeIf(entry -> {
            if (seen.contains(entry.getKey())) {
                return false;
            }
            entry.getValue().shutdown();
            return true;
        });
    }

    /** 世界卸载 / 断开连接：全部静音并清空 */
    public static void clear() {
        for (ShipSoundController controller : CONTROLLERS.values()) {
            controller.shutdown();
        }
        CONTROLLERS.clear();
    }
}
