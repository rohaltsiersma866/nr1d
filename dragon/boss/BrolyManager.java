package dragon.boss;

import dragon.server.Server;
import dragon.server.Util;
import dragon.server.mResources;
import dragon.t.*;
import dragon.server.Service;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Quản lý hệ thống Boss Broly và Super Broly
 * @author NRO_Tori
 */
public class BrolyManager {

    private static BrolyManager instance;

    // Constants
    public static final int MIN_HP_TO_TRANSFORM = 1000000; // 1M HP để biến thành Super Broly
    public static final int MAX_BOSS_HP = 18000000; // 18M HP max
    public static final int MIN_SPAWN_HP = 1000; // Min HP khi spawn
    public static final int MAX_SPAWN_HP = 20000; // Max HP khi spawn
    public static final int MABU_EGG_DROP_RATE = 20; // 20% drop rate cho trứng Mabu

    // Skill damage limits (percentage of boss HP)
    public static final double NORMAL_SKILL_LIMIT = 0.03; // 3% HP cho skill thường
    public static final double SPECIAL_SKILL_LIMIT = 0.30; // 30% HP cho skill đặc biệt

    // Boss regeneration
    public static final double MIN_REGEN_PERCENT = 0.03; // 3% HP regen
    public static final double MAX_REGEN_PERCENT = 0.10; // 10% HP regen

    // Tracking bosses
    private Map<Integer, BossData> activeBosses = new HashMap<>();

    public static BrolyManager getInstance() {
        if (instance == null) {
            instance = new BrolyManager();
        }
        return instance;
    }

    /**
     * Data class để lưu thông tin boss
     */
    public class BossData {
        public int charId;
        public long currentHP;
        public long maxHP;
        public int damage;
        public int mapId;
        public int zoneId;
        public boolean isSuperBroly;

        public BossData(int charId, long hp, long maxHp, int damage, int mapId, int zoneId, boolean isSuper) {
            this.charId = charId;
            this.currentHP = hp;
            this.maxHP = maxHp;
            this.damage = damage;
            this.mapId = mapId;
            this.zoneId = zoneId;
            this.isSuperBroly = isSuper;
        }
    }

    /**
     * Spawn Broly với HP random
     */
    public void spawnBroly(int mapId, int zoneId, int x, int y) {
        try {
            // Random HP từ 1000 đến 20000
            int randomHP = Util.gI().nextInt(MIN_SPAWN_HP, MAX_SPAWN_HP);

            Map map = Map.getMapServer(mapId);
            if (map != null && zoneId < map.zones.size()) {
                ZoneMap zone = map.zones.get(zoneId);

                // Tạo boss Broly (ID 13)
                Char broly = Player.addBoss(13, 0, randomHP, -1, true, x, y, zone, -1, -1);

                if (broly != null) {
                    // Lưu thông tin boss
                    BossData data = new BossData(broly.charID, randomHP, randomHP,
                                                 broly.cDamGoc, mapId, zoneId, false);
                    activeBosses.put(broly.charID, data);

                    // Thông báo
                    Server.gI().chatVip(String.format(mResources.BOSS_HAVE,
                                                      broly.cName + " (HP: " + randomHP + ")",
                                                      zone.mapTemplate.mapName));
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Xử lý khi boss bị tấn công - giới hạn damage và regen HP
     */
    public long processBossDamage(Char boss, Char attacker, long damage, byte skillId) {
        if (boss == null || attacker == null) return damage;

        BossData data = activeBosses.get(boss.charID);
        if (data == null) return damage;

        // Kiểm tra skill và giới hạn damage
        long maxDamage = calculateMaxDamage(boss, skillId);
        if (damage > maxDamage) {
            damage = maxDamage;
        }

        // Boss regeneration sau khi bị tấn công
        if (data.currentHP < MAX_BOSS_HP) {
            long regenAmount = calculateRegen(data.currentHP);
            long newHP = Math.min(data.currentHP + regenAmount, MAX_BOSS_HP);

            // Update HP boss
            boss.cHP = newHP;
            boss.cHPGoc = newHP;
            data.currentHP = newHP;
            data.maxHP = Math.max(data.maxHP, newHP);

            // Gửi update HP cho players
            if (boss.zoneMap != null) {
                boss.zoneMap.service.updateHP(boss);
            }
        }

        return damage;
    }

    /**
     * Tính damage tối đa dựa trên skill
     */
    private long calculateMaxDamage(Char boss, byte skillId) {
        long bossHP = boss.cHPGoc;

        // Skill đặc biệt - 30% HP
        if (isSpecialSkill(skillId)) {
            return (long)(bossHP * SPECIAL_SKILL_LIMIT);
        }
        // Skill thường - 3% HP
        else if (isNormalSkill(skillId)) {
            return (long)(bossHP * NORMAL_SKILL_LIMIT);
        }

        // Không giới hạn cho các skill khác
        return Long.MAX_VALUE;
    }

    /**
     * Kiểm tra skill thường (3% limit)
     */
    private boolean isNormalSkill(byte skillId) {
        // Đấm (0-6), Đẻ trứng (12), Kamejoko (1), Antomic (2),
        // Masenko (3), Kaioken (28)
        return skillId >= 0 && skillId <= 6 || // Các skill đấm
               skillId == 12 || // Đẻ trứng
               skillId == 1 || // Kamejoko
               skillId == 2 || // Antomic
               skillId == 3 || // Masenko
               skillId == 28; // Kaioken
    }

    /**
     * Kiểm tra skill đặc biệt (30% limit)
     */
    private boolean isSpecialSkill(byte skillId) {
        // Tự phát nổ (11), Quả cầu kênh khí (17), Skill đặc biệt Namek (26)
        return skillId == 11 || // Tự phát nổ
               skillId == 17 || // Quả cầu kênh khí
               skillId == 26; // Skill đặc biệt Namek
    }

    /**
     * Tính lượng HP regeneration
     */
    private long calculateRegen(long currentHP) {
        double regenPercent = MIN_REGEN_PERCENT +
                             (Math.random() * (MAX_REGEN_PERCENT - MIN_REGEN_PERCENT));
        return (long)(currentHP * regenPercent);
    }

    /**
     * Xử lý khi Broly chết
     */
    public void handleBrolyDeath(Char broly, Char killer) {
        if (broly == null || broly.cTemplateId != 13) return;

        BossData data = activeBosses.get(broly.charID);
        if (data == null) return;

        // Kiểm tra HP để transform
        if (data.currentHP >= MIN_HP_TO_TRANSFORM) {
            // Spawn Super Broly
            spawnSuperBroly(data, broly, killer);
        }

        // Xóa khỏi tracking
        activeBosses.remove(broly.charID);
    }

    /**
     * Spawn Super Broly từ Broly
     */
    private void spawnSuperBroly(BossData brolyData, Char broly, Char killer) {
        try {
            ZoneMap zone = broly.zoneMap;
            if (zone == null) return;

            // Random vị trí trong map
            int randomX = Util.gI().nextInt(100, zone.mapTemplate.pxw - 100);
            int randomY = zone.mapTemplate.touchY(randomX, 150);

            // Tạo Super Broly (ID 14) với HP và damage từ Broly
            Char superBroly = Player.addBoss(14, 0, brolyData.currentHP, -1, true,
                                            randomX, randomY, zone, -1, -1);

            if (superBroly != null) {
                // Set damage từ Broly
                superBroly.cDamGoc = brolyData.damage;
                superBroly.cDam = brolyData.damage;

                // Lưu thông tin
                BossData superData = new BossData(superBroly.charID, brolyData.currentHP,
                                                  brolyData.currentHP, brolyData.damage,
                                                  brolyData.mapId, brolyData.zoneId, true);
                activeBosses.put(superBroly.charID, superData);

                // Thông báo
                Server.gI().chatVip(String.format("Super %s đã xuất hiện với %d HP tại %s",
                                                  superBroly.cName, brolyData.currentHP,
                                                  zone.mapTemplate.mapName));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Xử lý khi Super Broly chết
     */
    public void handleSuperBrolyDeath(Char superBroly, Player killer) {
        if (superBroly == null || superBroly.cTemplateId != 14) return;

        try {
            // Tặng đệ tử cho người last hit
            if (killer != null) {
                givePetMabu(killer);

                // 20% drop trứng Mabu
                if (Util.gI().nextInt(100) < MABU_EGG_DROP_RATE) {
                    dropMabuEgg(superBroly, killer);
                }
            }

            // Xóa khỏi tracking
            activeBosses.remove(superBroly.charID);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Tặng pet Mabu cho player
     */
    private void givePetMabu(Player player) {
        if (player == null || player.myCharz() == null) return;

        // Kiểm tra nếu đã có pet
        if (player.myCharz().myPet != null) {
            player.addInfo1("Bạn đã có đệ tử rồi!");
            return;
        }

        // Tạo pet Mabu
        Player.petInfo(player, Util.gI().nextInt(3));
        player.myPetz().cx = Util.gI().nextInt(player.cx - 24, player.cx + 24);
        player.myPetz().cy = player.cy;
        player.zoneMap.join(player.myPetz(), 0);
        player.session.service.chat(player.myPetz().charID, mResources.XIN_HAY_NHAN);

        player.addInfo1("Chúc mừng bạn nhận được đệ tử Mabu!");
    }

    /**
     * Drop trứng Mabu (có thể giao dịch)
     */
    private void dropMabuEgg(Char boss, Player killer) {
        try {
            ZoneMap zone = boss.zoneMap;
            if (zone == null) return;

            // Tạo item trứng Mabu (ID 568)
            Item mabuEgg = new Item(568, false, 1, ItemOption.getOption(568, 0, -1),
                                   "Trứng Mabu", "Sử dụng để nhận đệ tử Mabu sau 30 ngày",
                                   "");

            // Thêm option có thể giao dịch
            mabuEgg.isLock = false;

            // Drop item
            int toX = Util.gI().nextInt(boss.cx - 50, boss.cx + 50);
            int toY = zone.mapTemplate.touchY(toX, boss.cy);

            ItemMap itemMap = zone.addItemMap(killer.charID, mabuEgg, toX, toY, 0, -1);

            if (itemMap != null) {
                killer.addInfo1("Trứng Mabu đã rơi!");
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Initialize Broly bosses khi server start
     */
    public void initializeBroly() {
        int[] arrMap = new int[] {5, 6, 10, 13, 19, 20, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38};

        for (int i = 0; i < 10; i++) { // Spawn 10 Broly
            int mapId = arrMap[Util.gI().nextInt(arrMap.length)];
            Map map = Map.getMapServer(mapId);

            if (map != null && map.zones.size() > 0) {
                int zoneId = Util.gI().nextInt(Math.min(5, map.zones.size()));
                ZoneMap zone = map.zones.get(zoneId);

                int x = Util.gI().nextInt(100, zone.mapTemplate.pxw - 100);
                int y = zone.mapTemplate.touchY(x, 150);

                spawnBroly(mapId, zoneId, x, y);
            }
        }
    }
}
