/**
 * Tile-based arena map generator for all 5 Brawl Stars modes.
 * Tile size: 18x18 px. Map grid: 20x24 (360x432 px scrollable arena).
 */
public class GameMap {

    public static final int TILE_SIZE = 18;
    public static final int COLS = 20;
    public static final int ROWS = 24;
    public static final int WORLD_W = COLS * TILE_SIZE;
    public static final int WORLD_H = ROWS * TILE_SIZE;

    public static final byte T_EMPTY   = 0;
    public static final byte T_WALL    = 1;
    public static final byte T_CRATE   = 2; // Breakable wall / block
    public static final byte T_BUSH    = 3; // Hides brawlers
    public static final byte T_WATER   = 4; // Blocks walk, allows shots
    public static final byte T_BOX     = 5; // Showdown Power Cube box
    public static final byte T_ZONE    = 6; // Hot Zone circle tile
    public static final byte T_GOAL_B  = 7; // Blue team goal (bottom)
    public static final byte T_GOAL_R  = 8; // Red team goal (top)
    public static final byte T_MINE    = 9; // Gem Mine center

    public static final int MODE_SHOWDOWN  = 0;
    public static final int MODE_BRAWLBALL = 1;
    public static final int MODE_GEMGRAB   = 2;
    public static final int MODE_KNOCKOUT  = 3;
    public static final int MODE_HOTZONE   = 4;

    public static final String[] MODE_NAMES = {
        "STOLKNOVENIE",
        "BROUBOL",
        "ZAHVAT KR.",
        "NOKAUT",
        "ZAHVAT ZONY"
    };

    public static final String[] MODE_SHORT = {
        "SHD", "BALL", "GEMS", "KO", "ZONE"
    };

    public static final int[] MODE_COLORS = {
        0x4CD944, // Green Showdown
        0x2CA8FF, // Blue Brawl Ball
        0xB54CFF, // Purple Gem Grab
        0xFF8C1A, // Orange Knockout
        0xFF3E6C  // Pink/Red Hot Zone
    };

    public byte[][] tiles;
    public int[][] boxHp;
    public int mode;

    // Showdown poison gas bounds (in px)
    public int gasMargin;
    public int gasTimer;

    // Theme ground colors
    public int colGroundA, colGroundB, colWall, colWallTop;

    public GameMap() {
        tiles = new byte[ROWS][COLS];
        boxHp = new int[ROWS][COLS];
    }

    public void build(int gameMode) {
        this.mode = gameMode;
        gasMargin = 0;
        gasTimer = 0;

        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                tiles[r][c] = T_EMPTY;
                boxHp[r][c] = 0;
            }
        }

        // Border walls
        for (int r = 0; r < ROWS; r++) {
            tiles[r][0] = T_WALL;
            tiles[r][COLS - 1] = T_WALL;
        }
        for (int c = 0; c < COLS; c++) {
            tiles[0][c] = T_WALL;
            tiles[ROWS - 1][c] = T_WALL;
        }

        if (gameMode == MODE_SHOWDOWN) {
            colGroundA = 0xD9A95B;
            colGroundB = 0xCC9C4E;
            colWall    = 0x7E5734;
            colWallTop = 0xA87A4F;
            buildShowdown();
        } else if (gameMode == MODE_BRAWLBALL) {
            colGroundA = 0x4EA945;
            colGroundB = 0x449A3C;
            colWall    = 0x3D6A9E;
            colWallTop = 0x6292C9;
            buildBrawlBall();
        } else if (gameMode == MODE_GEMGRAB) {
            colGroundA = 0x9C6CB0;
            colGroundB = 0x8F5FA3;
            colWall    = 0x4A2E66;
            colWallTop = 0x714D94;
            buildGemGrab();
        } else if (gameMode == MODE_KNOCKOUT) {
            colGroundA = 0xD48A5A;
            colGroundB = 0xC67B4C;
            colWall    = 0x6A3A2A;
            colWallTop = 0x945742;
            buildKnockout();
        } else {
            colGroundA = 0x4E8E9E;
            colGroundB = 0x448090;
            colWall    = 0x2F4F5E;
            colWallTop = 0x4F788C;
            buildHotZone();
        }
    }

    private void buildShowdown() {
        // Bushes in center rings
        for (int r = 9; r <= 14; r++) {
            for (int c = 7; c <= 12; c++) {
                if ((r == 9 || r == 14) && (c >= 8 && c <= 11)) tiles[r][c] = T_BUSH;
                if ((c == 7 || c == 12) && (r >= 10 && r <= 13)) tiles[r][c] = T_BUSH;
            }
        }
        // Symmetric cover walls & crates
        int[][] crates = {
            {4,4},{4,5},{5,4}, {4,15},{4,14},{5,15},
            {19,4},{19,5},{18,4}, {19,15},{19,14},{18,15},
            {8,3},{9,3},{8,16},{9,16},
            {14,3},{15,3},{14,16},{15,16},
            {11,9},{11,10},{12,9},{12,10}
        };
        for (int i = 0; i < crates.length; i++) {
            tiles[crates[i][0]][crates[i][1]] = T_CRATE;
        }
        // Corner bushes
        for (int r = 2; r <= 3; r++) {
            tiles[r][8] = T_BUSH; tiles[r][11] = T_BUSH;
            tiles[ROWS - 1 - r][8] = T_BUSH; tiles[ROWS - 1 - r][11] = T_BUSH;
        }
        // Water ponds
        tiles[6][9] = T_WATER; tiles[6][10] = T_WATER;
        tiles[17][9] = T_WATER; tiles[17][10] = T_WATER;

        // Power Cube boxes (5000 HP style -> 2400 for fast pace)
        int[][] boxes = {
            {10,9},{10,10},{13,9},{13,10},
            {6,5},{6,14},{17,5},{17,14},
            {3,10},{20,9},{11,4},{12,15}
        };
        for (int i = 0; i < boxes.length; i++) {
            int r = boxes[i][0], c = boxes[i][1];
            tiles[r][c] = T_BOX;
            boxHp[r][c] = 2200;
        }
    }

    private void buildBrawlBall() {
        // Goals top (Red) & bottom (Blue)
        for (int c = 7; c <= 12; c++) {
            tiles[0][c] = T_GOAL_R;
            tiles[1][c] = T_GOAL_R;
            tiles[ROWS - 1][c] = T_GOAL_B;
            tiles[ROWS - 2][c] = T_GOAL_B;
        }
        // Goalposts
        tiles[2][6] = T_CRATE; tiles[2][13] = T_CRATE;
        tiles[ROWS - 3][6] = T_CRATE; tiles[ROWS - 3][13] = T_CRATE;

        // Midfield walls & bushes
        tiles[6][4] = T_CRATE; tiles[6][5] = T_CRATE;
        tiles[6][14] = T_CRATE; tiles[6][15] = T_CRATE;
        tiles[17][4] = T_CRATE; tiles[17][5] = T_CRATE;
        tiles[17][14] = T_CRATE; tiles[17][15] = T_CRATE;

        for (int r = 10; r <= 13; r++) {
            tiles[r][2] = T_BUSH; tiles[r][3] = T_BUSH;
            tiles[r][16] = T_BUSH; tiles[r][17] = T_BUSH;
        }
        tiles[11][7] = T_CRATE; tiles[12][12] = T_CRATE;
    }

    private void buildGemGrab() {
        // Central Gem Mine
        tiles[11][9] = T_MINE; tiles[11][10] = T_MINE;
        tiles[12][9] = T_MINE; tiles[12][10] = T_MINE;

        // Classic symmetric lanes
        for (int c = 4; c <= 7; c++) {
            tiles[6][c] = T_CRATE;
            tiles[17][COLS - 1 - c] = T_CRATE;
        }
        for (int c = 12; c <= 15; c++) {
            tiles[6][c] = T_CRATE;
            tiles[17][COLS - 1 - c] = T_CRATE;
        }
        // Side bushes
        for (int r = 8; r <= 15; r++) {
            tiles[r][2] = T_BUSH; tiles[r][3] = T_BUSH;
            tiles[r][16] = T_BUSH; tiles[r][17] = T_BUSH;
        }
        tiles[10][6] = T_WALL; tiles[13][13] = T_WALL;
        tiles[10][13] = T_WALL; tiles[13][6] = T_WALL;
    }

    private void buildKnockout() {
        // River with narrow bridge
        for (int c = 1; c < COLS - 1; c++) {
            if (c < 8 || c > 11) {
                tiles[11][c] = T_WATER;
                tiles[12][c] = T_WATER;
            }
        }
        // Cover walls
        tiles[7][5] = T_CRATE; tiles[7][6] = T_CRATE;
        tiles[7][13] = T_CRATE; tiles[7][14] = T_CRATE;
        tiles[16][5] = T_CRATE; tiles[16][6] = T_CRATE;
        tiles[16][13] = T_CRATE; tiles[16][14] = T_CRATE;
        // Center bush ambush
        for (int c = 8; c <= 11; c++) {
            tiles[9][c] = T_BUSH;
            tiles[14][c] = T_BUSH;
        }
        tiles[4][9] = T_WALL; tiles[4][10] = T_WALL;
        tiles[19][9] = T_WALL; tiles[19][10] = T_WALL;
    }

    private void buildHotZone() {
        // Two capture zones: top-center and bottom-center
        for (int r = 5; r <= 8; r++) {
            for (int c = 8; c <= 11; c++) {
                tiles[r][c] = T_ZONE;
            }
        }
        for (int r = 15; r <= 18; r++) {
            for (int c = 8; c <= 11; c++) {
                tiles[r][c] = T_ZONE;
            }
        }
        // Divider walls & side bushes
        tiles[11][5] = T_WALL; tiles[11][6] = T_WALL;
        tiles[12][13] = T_WALL; tiles[12][14] = T_WALL;
        tiles[7][3] = T_CRATE; tiles[7][16] = T_CRATE;
        tiles[16][3] = T_CRATE; tiles[16][16] = T_CRATE;
        for (int r = 9; r <= 14; r++) {
            tiles[r][2] = T_BUSH;
            tiles[r][17] = T_BUSH;
        }
    }

    public byte getTileAtPx(int px, int py) {
        int c = px / TILE_SIZE;
        int r = py / TILE_SIZE;
        if (c < 0 || c >= COLS || r < 0 || r >= ROWS) return T_WALL;
        return tiles[r][c];
    }

    public boolean isSolidForWalk(byte t) {
        return t == T_WALL || t == T_CRATE || t == T_WATER || t == T_BOX;
    }

    public boolean isSolidForShot(byte t) {
        return t == T_WALL || t == T_CRATE || t == T_BOX;
    }

    public void destroyCrateAtPx(int px, int py) {
        int c = px / TILE_SIZE;
        int r = py / TILE_SIZE;
        if (c <= 0 || c >= COLS - 1 || r <= 0 || r >= ROWS - 1) return;
        if (tiles[r][c] == T_CRATE) {
            tiles[r][c] = T_EMPTY;
        }
    }
}
