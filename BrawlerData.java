/**
 * Database of 20 authentic Brawl Stars-inspired brawlers.
 * Pure CLDC 1.1 (no enums, no generics, static final constants & arrays).
 */
public class BrawlerData {

    public static final int COUNT = 20;

    // Rarity tiers
    public static final int RARITY_START   = 0; // Trophy Road / Starter (Light Blue)
    public static final int RARITY_RARE    = 1; // Rare (Green)
    public static final int RARITY_SUPER   = 2; // Super Rare (Blue)
    public static final int RARITY_EPIC    = 3; // Epic (Purple)
    public static final int RARITY_MYTHIC  = 4; // Mythic (Red/Pink)
    public static final int RARITY_LEGEND  = 5; // Legendary (Gold)

    // Attack types
    public static final int ATK_SHOTGUN    = 0; // Spread pellets
    public static final int ATK_BURST      = 1; // Rapid line volley
    public static final int ATK_WAVE       = 2; // Wide piercing wave
    public static final int ATK_ORBS       = 3; // Bouncing energy orb
    public static final int ATK_ROCKET     = 4; // Explosive splash projectile
    public static final int ATK_THROW      = 5; // Lob over walls (delayed explode)
    public static final int ATK_TRIPLE     = 6; // 3 spread explosive arrows
    public static final int ATK_MELEE      = 7; // Short-range multi punch
    public static final int ATK_SPLASH_BOT = 8; // Lob acid puddle
    public static final int ATK_SNIPER     = 9; // Long fast shot (dmg scales w/ dist)
    public static final int ATK_BOOMERANG  = 10; // Returns to owner
    public static final int ATK_SHOCK      = 11; // Heavy wide cone smash
    public static final int ATK_SPIKE      = 12; // Ball that splits into 6 spikes

    // Super types
    public static final int SUP_BLAST      = 0; // Huge wall-breaking shotgun blast
    public static final int SUP_VOLLEY     = 1; // Long piercing bullet storm
    public static final int SUP_SUMMON_BR  = 2; // Summon Bear (Bruce)
    public static final int SUP_DASH       = 3; // Long dash dealing dmg
    public static final int SUP_TURRET     = 4; // Place auto-turret (Scrappy)
    public static final int SUP_RAIN       = 5; // Rocket barrage
    public static final int SUP_BIG_BOMB   = 6; // Huge wall-breaking bomb
    public static final int SUP_MINES      = 7; // Plant 3 hidden mines
    public static final int SUP_HEAD       = 8; // Summon running bomb head
    public static final int SUP_LEAP       = 9; // Jump slam with AoE
    public static final int SUP_HEAL       = 10; // Heal self & allies
    public static final int SUP_SHIELD     = 11; // Damage reduction shield
    public static final int SUP_MORTAR     = 12; // Long-range lobbing mortar
    public static final int SUP_WHIRL      = 13; // Spinning axe whirlwind
    public static final int SUP_STUN       = 14; // Wide stun shockwave
    public static final int SUP_SLOW_ZONE  = 15; // Slowing poison cactus zone

    public static final String[] NAMES = {
        "SHELLY", "COLT", "NITA", "BULL", "JESSIE",
        "BROCK", "DYNAMIKE", "BO", "TICK", "EL PRIMO",
        "BARLEY", "POCO", "ROSA", "RICO", "DARRYL",
        "PENNY", "CARL", "PIPER", "FRANK", "SPIKE"
    };

    public static final String[] ROLES = {
        "Drobovik", "Strelok", "Prizyv", "Tank", "Inzhener",
        "Raketshik", "Metatel", "Ohotnik", "Miner", "Boec",
        "Alhimik", "Lechitel", "Zashitnik", "Rikoshet", "Pirat",
        "Mortira", "Bumerang", "Snayper", "Gigant", "Kaktus"
    };

    public static final String[] SUPERS = {
        "SUPER-ZARYAD", "PULYA-SHTORM", "MEDVED BRYUS", "TARAN-RYVOK", "TUREL",
        "RAKETN.DOZHD", "MEGA-BOMBA", "3 MINY", "GOLOVA-BOMBA", "LOKOT-PRYZHOK",
        "OGN.BURYA", "LECHENIE", "SHIT ROZY", "SUPER-RIKOSHT", "BOCHKA-KAT",
        "MORTIRA", "VIHR KIRKI", "PRYZHOK-GRN", "OGLUSHENIE", "ZONA-SHIPOV"
    };

    public static final int[] RARITY = {
        RARITY_START, RARITY_START, RARITY_START, RARITY_START, RARITY_START,
        RARITY_START, RARITY_START, RARITY_START, RARITY_START, RARITY_RARE,
        RARITY_RARE, RARITY_RARE, RARITY_RARE, RARITY_SUPER, RARITY_SUPER,
        RARITY_SUPER, RARITY_SUPER, RARITY_EPIC, RARITY_EPIC, RARITY_LEGEND
    };

    // Base HP (scaled for fast exciting matches)
    public static final int[] MAX_HP = {
        3800, 2800, 4000, 5000, 3200,
        2600, 2800, 3600, 2200, 6000,
        2400, 4000, 5400, 2600, 5300,
        3200, 4400, 2400, 7000, 2400
    };

    // Move speed in pixels per tick * 10 (fixed point)
    public static final int[] SPEED = {
        26, 25, 25, 27, 25,
        25, 26, 25, 25, 28,
        25, 25, 27, 25, 27,
        25, 26, 25, 27, 25
    };

    // Damage per projectile/hit
    public static final int[] DMG = {
        320, 320, 880, 400, 960,
        1120, 760, 560, 640, 380,
        700, 700, 460, 320, 260,
        900, 660, 1520, 1200, 560
    };

    // Reload ticks (lower = faster; ~20 ticks/sec)
    public static final int[] RELOAD = {
        24, 24, 22, 26, 28,
        32, 26, 26, 30, 16,
        30, 25, 18, 20, 26,
        28, 22, 34, 30, 30
    };

    // Attack range in pixels (map tiles are 18px)
    public static final int[] RANGE = {
        76, 108, 72, 62, 102,
        112, 92, 98, 106, 46,
        96, 82, 48, 106, 64,
        102, 92, 126, 74, 96
    };

    public static final int[] PELLETS = {
        5, 4, 1, 5, 1,
        1, 2, 3, 3, 4,
        1, 1, 3, 4, 5,
        1, 1, 1, 1, 1
    };

    public static final int[] ATK_TYPE = {
        ATK_SHOTGUN, ATK_BURST, ATK_WAVE, ATK_SHOTGUN, ATK_ORBS,
        ATK_ROCKET, ATK_THROW, ATK_TRIPLE, ATK_THROW, ATK_MELEE,
        ATK_SPLASH_BOT, ATK_WAVE, ATK_MELEE, ATK_BURST, ATK_SHOTGUN,
        ATK_ROCKET, ATK_BOOMERANG, ATK_SNIPER, ATK_SHOCK, ATK_SPIKE
    };

    public static final int[] SUP_TYPE = {
        SUP_BLAST, SUP_VOLLEY, SUP_SUMMON_BR, SUP_DASH, SUP_TURRET,
        SUP_RAIN, SUP_BIG_BOMB, SUP_MINES, SUP_HEAD, SUP_LEAP,
        SUP_RAIN, SUP_HEAL, SUP_SHIELD, SUP_VOLLEY, SUP_DASH,
        SUP_MORTAR, SUP_WHIRL, SUP_LEAP, SUP_STUN, SUP_SLOW_ZONE
    };

    // Distinct RGB colors for authentic Brawl Stars look (body, accent/hat, skin/face)
    public static final int[] COLOR_BODY = {
        0x7D3CC9, 0xD93838, 0xD14B32, 0x3A4E6E, 0xE67E22,
        0x3498DB, 0xC0392B, 0x2E86AB, 0x3C4858, 0x2B7AC9,
        0x4E8E3E, 0xF1C40F, 0x9B59B6, 0x2ECC71, 0xC07D3A,
        0xD83A6E, 0xE6B800, 0x3498DB, 0x5D6D7E, 0x45B549
    };

    public static final int[] COLOR_ACCENT = {
        0xFFCD24, 0x2980B9, 0x8B572A, 0x1F2833, 0x2980B9,
        0xF39C12, 0xF1C40F, 0x27AE60, 0xE74C3C, 0xE74C3C,
        0xE6E6E6, 0xE74C3C, 0x2ECC71, 0xF1C40F, 0x2C3E50,
        0xF1C40F, 0x2980B9, 0xFFFFFF, 0x9B59B6, 0xE91E63
    };

    public static final int[] COLOR_SKIN = {
        0xE5A073, 0xF5CBA7, 0xC68642, 0xD69C72, 0xFAD7B5,
        0x7D4F32, 0xF0C29A, 0xB87A4F, 0x7F8C8D, 0xC68642,
        0x5D6D7E, 0xF4F4F4, 0x9C6442, 0xBDC3C7, 0x7F8C8D,
        0xF5CBA7, 0xF4D03F, 0xFCE4CC, 0x9FA8DA, 0x67C955
    };

    public static int getRarityColor(int rarity) {
        switch (rarity) {
            case RARITY_START:  return 0x5EC9FF;
            case RARITY_RARE:   return 0x4EE44E;
            case RARITY_SUPER:  return 0x3399FF;
            case RARITY_EPIC:   return 0xB94DFF;
            case RARITY_MYTHIC: return 0xFF4567;
            case RARITY_LEGEND: return 0xFFD000;
            default:            return 0xFFFFFF;
        }
    }

    public static String getRarityName(int rarity) {
        switch (rarity) {
            case RARITY_START:  return "START";
            case RARITY_RARE:   return "REDKIY";
            case RARITY_SUPER:  return "S.REDK";
            case RARITY_EPIC:   return "EPIK";
            case RARITY_MYTHIC: return "MIFIK";
            case RARITY_LEGEND: return "LEGEND";
            default:            return "";
        }
    }
}
