/**
 * Lightweight entity classes for CLDC 1.1 (minimal GC pressure on Nokia 206).
 */
public class Entity {

    public static final int TEAM_PLAYER = 0;
    public static final int TEAM_ENEMY  = 1;

    // For Showdown, each fighter has a unique teamId = 0..9
    public boolean active;
    public boolean isPlayer;
    public boolean isSummon;
    public int summonType; // 1=Bear, 2=Turret, 3=Mortar, 4=TickHead
    public int ownerIdx;

    public int brawlerId;
    public int team;

    // Fixed-point position * 10 (1 tile = 180 units = 18 px)
    public int x, y;
    public int vx, vy;
    public int dirX, dirY; // Normalized * 100
    public int radius;     // in px

    public int hp, maxHp;
    public int ammo;       // 0..300 (100 = 1 bar)
    public int reloadRate; // added per tick
    public int superCharge; // 0..100
    public int powerCubes;
    public int gems;

    public int shieldTicks;
    public int stunTicks;
    public int slowTicks;
    public int dashTicks;
    public int dashVx, dashVy;
    public int spinTicks;
    public int hurtFlash;
    public int respawnTicks;
    public int aiTimer;
    public int aiStrafe;
    public int fireCooldown;
    public int shootAnim;
    public int walkFrame;

    // Spawn coordinates (px)
    public int spawnX, spawnY;

    public void init(int id, int bId, int teamId, int px, int py, boolean player) {
        active = true;
        isPlayer = player;
        isSummon = false;
        summonType = 0;
        ownerIdx = id;
        brawlerId = bId;
        team = teamId;
        x = px * 10;
        y = py * 10;
        spawnX = px;
        spawnY = py;
        vx = 0;
        vy = 0;
        dirX = 0;
        dirY = -100;
        radius = (bId == 18) ? 9 : 7; // Frank slightly larger
        maxHp = BrawlerData.MAX_HP[bId];
        hp = maxHp;
        ammo = 300;
        reloadRate = 100 / Math.max(10, BrawlerData.RELOAD[bId]);
        if (reloadRate < 3) reloadRate = 3;
        superCharge = 0;
        powerCubes = 0;
        gems = 0;
        shieldTicks = 0;
        stunTicks = 0;
        slowTicks = 0;
        dashTicks = 0;
        spinTicks = 0;
        hurtFlash = 0;
        respawnTicks = 0;
        aiTimer = 10;
        aiStrafe = (id % 2 == 0) ? 1 : -1;
        fireCooldown = 0;
        shootAnim = 0;
        walkFrame = 0;
    }

    public int px() { return x / 10; }
    public int py() { return y / 10; }

    public int effectiveMaxHp() {
        return maxHp + powerCubes * 400;
    }

    public int effectiveDmg(int base) {
        return base + (base * powerCubes) / 10;
    }
}
