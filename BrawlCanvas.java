import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.game.GameCanvas;
import javax.microedition.media.Manager;
import javax.microedition.rms.RecordStore;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.Random;

/**
 * Main game engine, renderer, AI, HUD, and menus for Brawl 206 (240x320).
 * Optimized for Nokia 206 (Series 40, CLDC 1.1, MIDP 2.0).
 */
public class BrawlCanvas extends GameCanvas implements Runnable {

    public static final int W = 240;
    public static final int H = 320;

    private static final int STATE_SPLASH = 0;
    private static final int STATE_LOBBY  = 1;
    private static final int STATE_SELECT = 2;
    private static final int STATE_PLAY   = 3;
    private static final int STATE_PAUSE  = 4;
    private static final int STATE_RESULT = 5;

    private static final int MAX_ENTITIES = 16;
    private static final int MAX_PROJ     = 48;
    private static final int MAX_ITEMS    = 24; // gems, power cubes, mines, puddles
    private static final int MAX_FX       = 36; // particles & dmg numbers

    private static final String RS_NAME = "Brawl206Save";

    private BrawlMIDlet midlet;
    private Thread gameThread;
    private volatile boolean running;
    private volatile boolean paused;

    private Random rng = new Random();
    private Font fSmall = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_SMALL);
    private Font fMed   = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_MEDIUM);
    private Font fLarge = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE);

    private Image imgSplash;
    private Image imgLogo;

    private int state = STATE_SPLASH;
    private int tick = 0;
    private int splashTicks = 0;

    // Saved progress
    private int trophies = 0;
    private int wins = 0;
    private int selectedBrawler = 0;
    private int selectedMode = GameMap.MODE_SHOWDOWN;
    private boolean soundOn = true;

    // Lobby / Select cursor
    private int selectCursor = 0;

    // World
    private GameMap map = new GameMap();
    private Entity[] ents = new Entity[MAX_ENTITIES];
    private int entCount = 0;

    // Projectiles (parallel arrays = zero GC on CLDC 1.1)
    private boolean[] pActive = new boolean[MAX_PROJ];
    private int[] pX = new int[MAX_PROJ];
    private int[] pY = new int[MAX_PROJ];
    private int[] pVx = new int[MAX_PROJ];
    private int[] pVy = new int[MAX_PROJ];
    private int[] pDmg = new int[MAX_PROJ];
    private int[] pTeam = new int[MAX_PROJ];
    private int[] pOwner = new int[MAX_PROJ];
    private int[] pLife = new int[MAX_PROJ];
    private int[] pMaxLife = new int[MAX_PROJ];
    private int[] pRadius = new int[MAX_PROJ];
    private int[] pColor = new int[MAX_PROJ];
    private int[] pKind = new int[MAX_PROJ]; // 0=normal,1=pierce,2=bounce,3=throw,4=splash,5=stun,6=sniper,7=boomerang,8=spikeball,9=wallbreak,10=slowzone
    private boolean[] pReturn = new boolean[MAX_PROJ];

    // Ground items (gems, power cubes, mines, acid puddles, slow zones)
    private boolean[] iActive = new boolean[MAX_ITEMS];
    private int[] iX = new int[MAX_ITEMS];
    private int[] iY = new int[MAX_ITEMS];
    private int[] iType = new int[MAX_ITEMS]; // 1=gem, 2=cube, 3=mine, 4=acid, 5=slowzone
    private int[] iTeam = new int[MAX_ITEMS];
    private int[] iLife = new int[MAX_ITEMS];

    // Visual effects / floating numbers
    private boolean[] fxActive = new boolean[MAX_FX];
    private int[] fxX = new int[MAX_FX];
    private int[] fxY = new int[MAX_FX];
    private int[] fxVy = new int[MAX_FX];
    private int[] fxLife = new int[MAX_FX];
    private int[] fxColor = new int[MAX_FX];
    private String[] fxText = new String[MAX_FX];

    // Camera
    private int camX = 0, camY = 0;

    // Mode-specific state
    private int matchTimer = 0;
    private int gemSpawnTimer = 0;
    private int gemsBlue = 0, gemsRed = 0;
    private int countdownTeam = -1;
    private int countdownTicks = 0;

    private int goalsBlue = 0, goalsRed = 0;
    private int ballX, ballY, ballVx, ballVy;
    private int ballCarrier = -1;
    private int goalResetTicks = 0;
    private String bannerText = "";
    private int bannerTicks = 0;

    private int koRound = 1, koWinsBlue = 0, koWinsRed = 0;
    private int koResetTicks = 0;

    private int zoneBlue = 0, zoneRed = 0; // 0..1000 (1000 = 100%)

    private int lastResultPlace = 1;
    private int lastResultTrophyDelta = 0;
    private boolean lastResultWin = false;
    private int aliveShowdown = 10;

    // Input flags
    private boolean keyUp, keyDown, keyLeft, keyRight, keyFire, keySuper;
    private int lastKeyPressed = 0;

    public BrawlCanvas(BrawlMIDlet midlet) {
        super(false); // Receive standard key events cleanly on Nokia Series 40
        setFullScreenMode(true);
        this.midlet = midlet;

        for (int i = 0; i < MAX_ENTITIES; i++) {
            ents[i] = new Entity();
        }
        loadAssets();
        loadProgress();
        selectCursor = selectedBrawler;
    }

    private void loadAssets() {
        try { imgSplash = Image.createImage("/splash.png"); } catch (Exception e) { imgSplash = null; }
        try { imgLogo   = Image.createImage("/logo.png");   } catch (Exception e) { imgLogo = null; }
    }

    public synchronized void start() {
        paused = false;
        if (!running) {
            running = true;
            gameThread = new Thread(this);
            gameThread.start();
        }
    }

    public synchronized void pause() {
        paused = true;
    }

    public synchronized void stop() {
        running = false;
    }

    public void run() {
        while (running) {
            long t0 = System.currentTimeMillis();
            if (!paused) {
                update();
                Graphics g = getGraphics();
                render(g);
                flushGraphics();
            }
            long dt = System.currentTimeMillis() - t0;
            long sleep = 50 - dt; // ~20 FPS locked for smooth Nokia 206 performance
            if (sleep < 8) sleep = 8;
            try { Thread.sleep(sleep); } catch (InterruptedException e) {}
        }
    }

    private void playTone(int note, int dur) {
        if (!soundOn) return;
        try { Manager.playTone(note, dur, 40); } catch (Exception e) {}
    }

    // ==================== INPUT ====================

    protected void keyPressed(int keyCode) {
        lastKeyPressed = keyCode;
        int ga = 0;
        try { ga = getGameAction(keyCode); } catch (Exception e) {}

        // Soft key codes on Nokia Series 40: Left = -6, Right = -7
        if (state == STATE_SPLASH) {
            state = STATE_LOBBY;
            playTone(72, 60);
            return;
        }

        if (state == STATE_LOBBY) {
            if (ga == LEFT || keyCode == KEY_NUM4) {
                selectedBrawler = (selectedBrawler + BrawlerData.COUNT - 1) % BrawlerData.COUNT;
                selectCursor = selectedBrawler;
                playTone(68, 35);
            } else if (ga == RIGHT || keyCode == KEY_NUM6) {
                selectedBrawler = (selectedBrawler + 1) % BrawlerData.COUNT;
                selectCursor = selectedBrawler;
                playTone(72, 35);
            } else if (ga == UP || keyCode == KEY_NUM2) {
                selectedMode = (selectedMode + 4) % 5;
                playTone(65, 35);
            } else if (ga == DOWN || keyCode == KEY_NUM8) {
                selectedMode = (selectedMode + 1) % 5;
                playTone(70, 35);
            } else if (ga == FIRE || keyCode == KEY_NUM5 || keyCode == -7) {
                startMatch();
            } else if (keyCode == KEY_STAR || keyCode == -6) {
                selectCursor = selectedBrawler;
                state = STATE_SELECT;
                playTone(74, 45);
            } else if (keyCode == KEY_POUND) {
                soundOn = !soundOn;
                playTone(80, 40);
            } else if (keyCode == KEY_NUM0) {
                midlet.exitGame();
            }
            return;
        }

        if (state == STATE_SELECT) {
            if (ga == LEFT || keyCode == KEY_NUM4) {
                selectCursor = (selectCursor + BrawlerData.COUNT - 1) % BrawlerData.COUNT;
                playTone(68, 30);
            } else if (ga == RIGHT || keyCode == KEY_NUM6) {
                selectCursor = (selectCursor + 1) % BrawlerData.COUNT;
                playTone(72, 30);
            } else if (ga == UP || keyCode == KEY_NUM2) {
                selectCursor = (selectCursor + BrawlerData.COUNT - 4) % BrawlerData.COUNT;
                playTone(65, 30);
            } else if (ga == DOWN || keyCode == KEY_NUM8) {
                selectCursor = (selectCursor + 4) % BrawlerData.COUNT;
                playTone(70, 30);
            } else if (ga == FIRE || keyCode == KEY_NUM5 || keyCode == -7) {
                selectedBrawler = selectCursor;
                state = STATE_LOBBY;
                saveProgress();
                playTone(78, 60);
            } else if (keyCode == -6 || keyCode == KEY_STAR || keyCode == KEY_NUM0) {
                state = STATE_LOBBY;
            }
            return;
        }

        if (state == STATE_PAUSE) {
            if (ga == FIRE || keyCode == KEY_NUM5 || keyCode == -6) {
                state = STATE_PLAY;
            } else if (keyCode == -7 || keyCode == KEY_NUM0) {
                state = STATE_LOBBY;
            }
            return;
        }

        if (state == STATE_RESULT) {
            if (ga == FIRE || keyCode == KEY_NUM5 || keyCode == -7) {
                startMatch();
            } else if (keyCode == -6 || keyCode == KEY_NUM0 || keyCode == KEY_STAR) {
                state = STATE_LOBBY;
            }
            return;
        }

        // STATE_PLAY
        if (ga == UP || keyCode == KEY_NUM2)    keyUp = true;
        if (ga == DOWN || keyCode == KEY_NUM8)  keyDown = true;
        if (ga == LEFT || keyCode == KEY_NUM4)  keyLeft = true;
        if (ga == RIGHT || keyCode == KEY_NUM6) keyRight = true;
        if (ga == FIRE || keyCode == KEY_NUM5 || keyCode == KEY_NUM0) keyFire = true;
        if (keyCode == KEY_NUM1 || keyCode == KEY_NUM3 || keyCode == KEY_STAR || keyCode == -7) keySuper = true;
        if (keyCode == -6) {
            clearKeys();
            state = STATE_PAUSE;
        }
        if (keyCode == KEY_POUND) {
            soundOn = !soundOn;
        }
    }

    protected void keyReleased(int keyCode) {
        int ga = 0;
        try { ga = getGameAction(keyCode); } catch (Exception e) {}
        if (ga == UP || keyCode == KEY_NUM2)    keyUp = false;
        if (ga == DOWN || keyCode == KEY_NUM8)  keyDown = false;
        if (ga == LEFT || keyCode == KEY_NUM4)  keyLeft = false;
        if (ga == RIGHT || keyCode == KEY_NUM6) keyRight = false;
        if (ga == FIRE || keyCode == KEY_NUM5 || keyCode == KEY_NUM0) keyFire = false;
        if (keyCode == KEY_NUM1 || keyCode == KEY_NUM3 || keyCode == KEY_STAR || keyCode == -7) keySuper = false;
    }

    private void clearKeys() {
        keyUp = keyDown = keyLeft = keyRight = keyFire = keySuper = false;
    }

    // ==================== MATCH SETUP ====================

    private void startMatch() {
        clearKeys();
        map.build(selectedMode);
        for (int i = 0; i < MAX_ENTITIES; i++) ents[i].active = false;
        for (int i = 0; i < MAX_PROJ; i++) pActive[i] = false;
        for (int i = 0; i < MAX_ITEMS; i++) iActive[i] = false;
        for (int i = 0; i < MAX_FX; i++) fxActive[i] = false;

        matchTimer = 0;
        gemSpawnTimer = 30;
        gemsBlue = 0; gemsRed = 0;
        countdownTeam = -1; countdownTicks = 0;
        goalsBlue = 0; goalsRed = 0;
        goalResetTicks = 0;
        koRound = 1; koWinsBlue = 0; koWinsRed = 0; koResetTicks = 0;
        zoneBlue = 0; zoneRed = 0;
        bannerText = GameMap.MODE_NAMES[selectedMode];
        bannerTicks = 32;

        if (selectedMode == GameMap.MODE_SHOWDOWN) {
            entCount = 10;
            int[][] spawns = {
                {180, 360}, // Player bottom center
                {60, 60}, {300, 60}, {180, 50},
                {45, 190}, {315, 190},
                {55, 340}, {305, 340},
                {110, 120}, {250, 290}
            };
            ents[0].init(0, selectedBrawler, 0, spawns[0][0], spawns[0][1], true);
            for (int i = 1; i < 10; i++) {
                int botB = Math.abs(rng.nextInt()) % BrawlerData.COUNT;
                ents[i].init(i, botB, i, spawns[i][0], spawns[i][1], false);
            }
            aliveShowdown = 10;
        } else {
            entCount = 6;
            spawn3v3();
            if (selectedMode == GameMap.MODE_BRAWLBALL) {
                resetBall();
            }
        }

        state = STATE_PLAY;
        playTone(64, 50);
        playTone(76, 80);
    }

    private void spawn3v3() {
        // Blue team (bottom, team 0)
        int[][] bluePos = { {180, 360}, {108, 360}, {252, 360} };
        // Red team (top, team 1)
        int[][] redPos  = { {180, 72},  {108, 72},  {252, 72}  };

        ents[0].init(0, selectedBrawler, Entity.TEAM_PLAYER, bluePos[0][0], bluePos[0][1], true);
        for (int i = 1; i < 3; i++) {
            int b = Math.abs(rng.nextInt()) % BrawlerData.COUNT;
            ents[i].init(i, b, Entity.TEAM_PLAYER, bluePos[i][0], bluePos[i][1], false);
        }
        for (int i = 3; i < 6; i++) {
            int b = Math.abs(rng.nextInt()) % BrawlerData.COUNT;
            ents[i].init(i, b, Entity.TEAM_ENEMY, redPos[i - 3][0], redPos[i - 3][1], false);
        }
    }

    private void resetBall() {
        ballX = GameMap.WORLD_W / 2 * 10;
        ballY = GameMap.WORLD_H / 2 * 10;
        ballVx = 0;
        ballVy = 0;
        ballCarrier = -1;
    }

    // ==================== UPDATE LOOP ====================

    private void update() {
        tick++;
        if (state == STATE_SPLASH) {
            splashTicks++;
            if (splashTicks >= 34) {
                state = STATE_LOBBY;
            }
            return;
        }
        if (state != STATE_PLAY) return;

        matchTimer++;
        if (bannerTicks > 0) bannerTicks--;

        // Brawl Ball goal pause
        if (goalResetTicks > 0) {
            goalResetTicks--;
            if (goalResetTicks == 0) {
                if (goalsBlue >= 2) { finishMatch(true, 1); return; }
                if (goalsRed >= 2)  { finishMatch(false, 2); return; }
                resetPositions3v3();
                resetBall();
            }
            updateFX();
            return;
        }

        // Knockout round pause
        if (koResetTicks > 0) {
            koResetTicks--;
            if (koResetTicks == 0) {
                if (koWinsBlue >= 2) { finishMatch(true, 1); return; }
                if (koWinsRed >= 2)  { finishMatch(false, 2); return; }
                koRound++;
                bannerText = "RAUND " + koRound;
                bannerTicks = 30;
                resetPositions3v3();
            }
            updateFX();
            return;
        }

        // Update entities
        for (int i = 0; i < MAX_ENTITIES; i++) {
            Entity e = ents[i];
            if (!e.active) {
                if (e.respawnTicks > 0 && selectedMode != GameMap.MODE_SHOWDOWN && selectedMode != GameMap.MODE_KNOCKOUT) {
                    e.respawnTicks--;
                    if (e.respawnTicks == 0) {
                        e.active = true;
                        e.x = e.spawnX * 10;
                        e.y = e.spawnY * 10;
                        e.hp = e.effectiveMaxHp();
                        e.ammo = 300;
                        e.shieldTicks = 30;
                        spawnFX(e.px(), e.py(), 0xFFFFFF, "SPAWN");
                    }
                }
                continue;
            }

            if (e.hurtFlash > 0) e.hurtFlash--;
            if (e.shieldTicks > 0) e.shieldTicks--;
            if (e.stunTicks > 0) { e.stunTicks--; continue; }
            if (e.slowTicks > 0) e.slowTicks--;
            if (e.fireCooldown > 0) e.fireCooldown--;
            if (e.shootAnim > 0) e.shootAnim--;

            // Reload ammo
            if (!e.isSummon && e.ammo < 300) {
                e.ammo += e.reloadRate;
                if (e.ammo > 300) e.ammo = 300;
            }

            // Passive health regen (when not hit recently)
            if (!e.isSummon && e.hp < e.effectiveMaxHp() && (tick % 16 == 0) && e.hurtFlash == 0) {
                e.hp += e.effectiveMaxHp() / 16;
                if (e.hp > e.effectiveMaxHp()) e.hp = e.effectiveMaxHp();
            }

            // Dash or Whirlwind spin
            if (e.dashTicks > 0) {
                e.dashTicks--;
                moveEntity(e, e.dashVx, e.dashVy);
                if (e.dashTicks % 2 == 0) spawnFX(e.px(), e.py(), 0xFFE066, "");
                checkDashHit(e);
            } else if (e.spinTicks > 0) {
                e.spinTicks--;
                if (e.spinTicks % 4 == 0) {
                    areaDamage(e.px(), e.py(), 28, e.effectiveDmg(420), e.team, i, false);
                }
                if (e.isPlayer) controlPlayer(i, e);
                else controlAI(i, e);
            } else if (e.isSummon) {
                controlSummon(i, e);
            } else if (e.isPlayer) {
                controlPlayer(i, e);
            } else {
                controlAI(i, e);
            }
        }

        updateProjectiles();
        updateItems();
        updateModeRules();
        updateFX();

        // Smooth camera follow player
        int tx = ents[0].px() - W / 2;
        int ty = ents[0].py() - H / 2;
        if (tx < 0) tx = 0;
        if (ty < 0) ty = 0;
        if (tx > GameMap.WORLD_W - W) tx = GameMap.WORLD_W - W;
        if (ty > GameMap.WORLD_H - H) ty = GameMap.WORLD_H - H;
        camX += (tx - camX) / 3;
        camY += (ty - camY) / 3;
    }

    private void resetPositions3v3() {
        for (int i = 0; i < 6; i++) {
            ents[i].active = true;
            ents[i].x = ents[i].spawnX * 10;
            ents[i].y = ents[i].spawnY * 10;
            ents[i].hp = ents[i].effectiveMaxHp();
            ents[i].ammo = 300;
            ents[i].respawnTicks = 0;
            ents[i].dashTicks = 0;
            ents[i].stunTicks = 0;
        }
        for (int i = 6; i < MAX_ENTITIES; i++) ents[i].active = false;
        for (int i = 0; i < MAX_PROJ; i++) pActive[i] = false;
    }

    private void controlPlayer(int idx, Entity e) {
        int spd = BrawlerData.SPEED[e.brawlerId];
        if (e.slowTicks > 0) spd = (spd * 6) / 10;
        int dx = 0, dy = 0;
        if (keyLeft)  dx -= 1;
        if (keyRight) dx += 1;
        if (keyUp)    dy -= 1;
        if (keyDown)  dy += 1;
        if (dx != 0 || dy != 0) {
            int len = (dx != 0 && dy != 0) ? 14 : 10;
            e.dirX = (dx * 1000) / len;
            e.dirY = (dy * 1000) / len;
            moveEntity(e, (dx * spd * 10) / len, (dy * spd * 10) / len);
            e.walkFrame++;
        }

        if (keySuper && e.superCharge >= 100) {
            useSuper(idx, e);
            keySuper = false;
        } else if (keyFire && e.fireCooldown == 0) {
            if (selectedMode == GameMap.MODE_BRAWLBALL && ballCarrier == idx) {
                kickBall(e, 95);
                e.fireCooldown = 10;
            } else if (e.ammo >= 100) {
                autoAim(idx, e);
                firePrimary(idx, e);
                e.ammo -= 100;
                e.fireCooldown = 8;
            }
        }
    }

    private void controlAI(int idx, Entity e) {
        int spd = BrawlerData.SPEED[e.brawlerId] - 3;
        if (e.slowTicks > 0) spd = (spd * 6) / 10;

        // Pick target entity
        int targetIdx = findNearestEnemy(idx, e, 160);
        int goalX = e.px(), goalY = e.py();
        boolean hasGoal = false;

        if (selectedMode == GameMap.MODE_BRAWLBALL) {
            if (ballCarrier == idx) {
                goalX = GameMap.WORLD_W / 2;
                goalY = (e.team == Entity.TEAM_PLAYER) ? 20 : GameMap.WORLD_H - 20;
                hasGoal = true;
                if (Math.abs(e.py() - goalY) < 75) {
                    aimAt(e, goalX, goalY);
                    kickBall(e, 85);
                }
            } else {
                goalX = ballX / 10;
                goalY = ballY / 10;
                hasGoal = true;
            }
        } else if (selectedMode == GameMap.MODE_GEMGRAB) {
            int gemIdx = findNearestItem(e.px(), e.py(), 1);
            if (gemIdx >= 0 && (e.gems < 4 || targetIdx < 0)) {
                goalX = iX[gemIdx] / 10;
                goalY = iY[gemIdx] / 10;
                hasGoal = true;
            } else {
                goalX = GameMap.WORLD_W / 2;
                goalY = GameMap.WORLD_H / 2;
                hasGoal = true;
            }
        } else if (selectedMode == GameMap.MODE_HOTZONE) {
            goalX = GameMap.WORLD_W / 2;
            goalY = (idx % 2 == 0) ? 120 : 300;
            hasGoal = true;
        } else if (selectedMode == GameMap.MODE_SHOWDOWN) {
            // Stay away from poison gas
            int gm = map.gasMargin + 22;
            if (e.px() < gm || e.px() > GameMap.WORLD_W - gm || e.py() < gm || e.py() > GameMap.WORLD_H - gm) {
                goalX = GameMap.WORLD_W / 2;
                goalY = GameMap.WORLD_H / 2;
                hasGoal = true;
            } else {
                int cubeIdx = findNearestItem(e.px(), e.py(), 2);
                if (cubeIdx >= 0) {
                    goalX = iX[cubeIdx] / 10;
                    goalY = iY[cubeIdx] / 10;
                    hasGoal = true;
                }
            }
        }

        e.aiTimer--;
        if (e.aiTimer <= 0) {
            e.aiTimer = 18 + (Math.abs(rng.nextInt()) % 18);
            e.aiStrafe = -e.aiStrafe;
        }

        if (targetIdx >= 0) {
            Entity t = ents[targetIdx];
            int dist = distPx(e.px(), e.py(), t.px(), t.py());
            aimAt(e, t.px(), t.py());

            int range = BrawlerData.RANGE[e.brawlerId];
            if (dist < range && e.fireCooldown == 0 && e.ammo >= 100) {
                if (e.superCharge >= 100) {
                    useSuper(idx, e);
                } else {
                    firePrimary(idx, e);
                    e.ammo -= 100;
                    e.fireCooldown = 14 + (Math.abs(rng.nextInt()) % 6);
                }
            }

            // Strafe/approach
            if (!hasGoal || selectedMode == GameMap.MODE_KNOCKOUT || (selectedMode == GameMap.MODE_SHOWDOWN && dist < 90)) {
                int mx = 0, my = 0;
                if (dist > (range * 6) / 10) {
                    mx = (e.dirX * spd) / 100;
                    my = (e.dirY * spd) / 100;
                } else if (dist < 32 && BrawlerData.ATK_TYPE[e.brawlerId] != BrawlerData.ATK_MELEE) {
                    mx = -(e.dirX * spd) / 100;
                    my = -(e.dirY * spd) / 100;
                } else {
                    mx = (-e.dirY * e.aiStrafe * spd) / 100;
                    my = (e.dirX * e.aiStrafe * spd) / 100;
                }
                moveEntity(e, mx, my);
                e.walkFrame++;
                return;
            }
        }

        if (hasGoal) {
            int dx = goalX - e.px();
            int dy = goalY - e.py();
            int d = isqrt(dx * dx + dy * dy);
            if (d > 8) {
                int mx = (dx * spd) / d;
                int my = (dy * spd) / d;
                moveEntity(e, mx, my);
                e.dirX = (dx * 100) / d;
                e.dirY = (dy * 100) / d;
                e.walkFrame++;
            }
        }
    }

    private void controlSummon(int idx, Entity e) {
        int targetIdx = findNearestEnemy(idx, e, 150);
        if (targetIdx < 0) return;
        Entity t = ents[targetIdx];
        int dist = distPx(e.px(), e.py(), t.px(), t.py());
        aimAt(e, t.px(), t.py());

        if (e.summonType == 1) { // Nita's Bear
            if (dist > 14) {
                moveEntity(e, (e.dirX * 19) / 100, (e.dirY * 19) / 100);
                e.walkFrame++;
            } else if (e.fireCooldown == 0) {
                damageEntity(targetIdx, 360, e.ownerIdx);
                e.fireCooldown = 14;
            }
        } else if (e.summonType == 2) { // Jessie's Turret
            if (dist < 105 && e.fireCooldown == 0) {
                spawnProj(e.px(), e.py(), (e.dirX * 52) / 100, (e.dirY * 52) / 100, 260, e.team, e.ownerIdx, 22, 3, 0xFFDD33, 0);
                e.fireCooldown = 10;
            }
        } else if (e.summonType == 3) { // Penny's Mortar
            if (dist < 130 && e.fireCooldown == 0) {
                spawnProj(e.px(), e.py(), (e.dirX * 36) / 100, (e.dirY * 36) / 100, 680, e.team, e.ownerIdx, 34, 5, 0xFF5522, 3);
                e.fireCooldown = 36;
            }
        } else if (e.summonType == 4) { // Tick's Running Head
            moveEntity(e, (e.dirX * 30) / 100, (e.dirY * 30) / 100);
            if (dist < 16) {
                areaDamage(e.px(), e.py(), 28, 1200, e.team, e.ownerIdx, true);
                e.active = false;
            }
        }
    }

    private void moveEntity(Entity e, int dx, int dy) {
        int nx = e.x + dx;
        int ny = e.y;
        if (!collidesMap(nx / 10, ny / 10, e.radius)) {
            e.x = nx;
        }
        nx = e.x;
        ny = e.y + dy;
        if (!collidesMap(nx / 10, ny / 10, e.radius)) {
            e.y = ny;
        }
    }

    private boolean collidesMap(int px, int py, int r) {
        if (map.isSolidForWalk(map.getTileAtPx(px - r, py - r))) return true;
        if (map.isSolidForWalk(map.getTileAtPx(px + r, py - r))) return true;
        if (map.isSolidForWalk(map.getTileAtPx(px - r, py + r))) return true;
        if (map.isSolidForWalk(map.getTileAtPx(px + r, py + r))) return true;
        return false;
    }

    private void autoAim(int idx, Entity e) {
        int t = findNearestEnemy(idx, e, BrawlerData.RANGE[e.brawlerId] + 24);
        if (t >= 0) aimAt(e, ents[t].px(), ents[t].py());
    }

    private void aimAt(Entity e, int tx, int ty) {
        int dx = tx - e.px();
        int dy = ty - e.py();
        int d = isqrt(dx * dx + dy * dy);
        if (d > 0) {
            e.dirX = (dx * 100) / d;
            e.dirY = (dy * 100) / d;
        }
    }

    // ==================== COMBAT: 20 BRAWLERS ====================

    private void firePrimary(int idx, Entity e) {
        int b = e.brawlerId;
        int atk = BrawlerData.ATK_TYPE[b];
        int dmg = e.effectiveDmg(BrawlerData.DMG[b]);
        int pellets = BrawlerData.PELLETS[b];
        int range = BrawlerData.RANGE[b];
        int col = BrawlerData.COLOR_ACCENT[b];
        e.shootAnim = 6;
        playTone(76 - (b % 10), 25);

        if (atk == BrawlerData.ATK_SHOTGUN || atk == BrawlerData.ATK_TRIPLE) {
            int spread = (atk == BrawlerData.ATK_SHOTGUN) ? 14 : 18;
            for (int p = 0; p < pellets; p++) {
                int ang = (p - pellets / 2) * spread;
                int vx = (rotX(e.dirX, e.dirY, ang) * 52) / 100;
                int vy = (rotY(e.dirX, e.dirY, ang) * 52) / 100;
                int kind = (atk == BrawlerData.ATK_TRIPLE) ? 4 : 0;
                spawnProj(e.px(), e.py(), vx, vy, dmg, e.team, idx, Math.max(8, range / 5), 3, col, kind);
            }
        } else if (atk == BrawlerData.ATK_BURST) {
            for (int p = 0; p < pellets; p++) {
                int off = (p - 1) * 4;
                int vx = (e.dirX * 62) / 100;
                int vy = (e.dirY * 62) / 100;
                int kind = (b == 13) ? 2 : 0; // Rico bounces!
                spawnProj(e.px() + (e.dirX * off) / 100, e.py() + (e.dirY * off) / 100, vx, vy, dmg, e.team, idx, range / 6, 2, col, kind);
            }
        } else if (atk == BrawlerData.ATK_WAVE || atk == BrawlerData.ATK_SHOCK) {
            int rad = (atk == BrawlerData.ATK_SHOCK) ? 11 : 8;
            int kind = (atk == BrawlerData.ATK_SHOCK) ? 1 : 1; // pierces enemies
            spawnProj(e.px(), e.py(), (e.dirX * 48) / 100, (e.dirY * 48) / 100, dmg, e.team, idx, range / 5, rad, col, kind);
        } else if (atk == BrawlerData.ATK_ORBS) {
            spawnProj(e.px(), e.py(), (e.dirX * 52) / 100, (e.dirY * 52) / 100, dmg, e.team, idx, range / 5, 4, 0x33EEFF, 2);
        } else if (atk == BrawlerData.ATK_ROCKET) {
            spawnProj(e.px(), e.py(), (e.dirX * 56) / 100, (e.dirY * 56) / 100, dmg, e.team, idx, range / 5, 4, 0xFF7722, 4);
        } else if (atk == BrawlerData.ATK_THROW) {
            for (int p = 0; p < pellets; p++) {
                int ang = (p - pellets / 2) * 16;
                int vx = (rotX(e.dirX, e.dirY, ang) * 34) / 100;
                int vy = (rotY(e.dirX, e.dirY, ang) * 34) / 100;
                spawnProj(e.px(), e.py(), vx, vy, dmg, e.team, idx, range / 4, 4, 0xFF4422, 3);
            }
        } else if (atk == BrawlerData.ATK_SPLASH_BOT) {
            spawnProj(e.px(), e.py(), (e.dirX * 36) / 100, (e.dirY * 36) / 100, dmg, e.team, idx, range / 4, 5, 0x77FF44, 3);
        } else if (atk == BrawlerData.ATK_MELEE) {
            for (int p = 0; p < pellets; p++) {
                int ang = (p - pellets / 2) * 12;
                int vx = (rotX(e.dirX, e.dirY, ang) * 44) / 100;
                int vy = (rotY(e.dirX, e.dirY, ang) * 44) / 100;
                spawnProj(e.px(), e.py(), vx, vy, dmg, e.team, idx, range / 4, 5, col, 1);
            }
        } else if (atk == BrawlerData.ATK_SNIPER) {
            spawnProj(e.px(), e.py(), (e.dirX * 72) / 100, (e.dirY * 72) / 100, dmg, e.team, idx, range / 7, 3, 0xFFFFFF, 6);
        } else if (atk == BrawlerData.ATK_BOOMERANG) {
            spawnProj(e.px(), e.py(), (e.dirX * 56) / 100, (e.dirY * 56) / 100, dmg, e.team, idx, range / 5, 5, 0xFFD000, 7);
        } else if (atk == BrawlerData.ATK_SPIKE) {
            spawnProj(e.px(), e.py(), (e.dirX * 48) / 100, (e.dirY * 48) / 100, dmg, e.team, idx, range / 5, 5, 0x45D949, 8);
        }
    }

    private void useSuper(int idx, Entity e) {
        e.superCharge = 0;
        int sup = BrawlerData.SUP_TYPE[e.brawlerId];
        int dmg = e.effectiveDmg(BrawlerData.DMG[e.brawlerId]);
        spawnFX(e.px(), e.py() - 10, 0xFFE000, "SUPER!");
        playTone(84, 70);

        if (sup == BrawlerData.SUP_BLAST) { // Shelly
            for (int p = -3; p <= 3; p++) {
                int ang = p * 10;
                spawnProj(e.px(), e.py(), (rotX(e.dirX, e.dirY, ang) * 60) / 100, (rotY(e.dirX, e.dirY, ang) * 60) / 100, 420, e.team, idx, 16, 4, 0xFFE033, 9);
            }
        } else if (sup == BrawlerData.SUP_VOLLEY) { // Colt / Rico
            int kind = (e.brawlerId == 13) ? 2 : 9;
            for (int p = 0; p < 6; p++) {
                int ang = (p % 3 - 1) * 5;
                spawnProj(e.px(), e.py(), (rotX(e.dirX, e.dirY, ang) * 66) / 100, (rotY(e.dirX, e.dirY, ang) * 66) / 100, 360, e.team, idx, 22, 3, 0xFFD000, kind);
            }
        } else if (sup == BrawlerData.SUP_SUMMON_BR) { // Nita Bear
            spawnSummon(idx, e, 1, 3200);
        } else if (sup == BrawlerData.SUP_TURRET) { // Jessie Turret
            spawnSummon(idx, e, 2, 2400);
        } else if (sup == BrawlerData.SUP_MORTAR) { // Penny Mortar
            spawnSummon(idx, e, 3, 2200);
        } else if (sup == BrawlerData.SUP_HEAD) { // Tick Head
            spawnSummon(idx, e, 4, 1600);
        } else if (sup == BrawlerData.SUP_DASH || sup == BrawlerData.SUP_LEAP) { // Bull, Darryl, El Primo, Piper
            e.dashTicks = 12;
            e.dashVx = (e.dirX * 58) / 100;
            e.dashVy = (e.dirY * 58) / 100;
            if (e.brawlerId == 9 || e.brawlerId == 17) {
                areaDamage(e.px(), e.py(), 30, 800, e.team, idx, true);
            }
        } else if (sup == BrawlerData.SUP_RAIN) { // Brock / Barley
            for (int p = -2; p <= 2; p++) {
                int ang = p * 18;
                spawnProj(e.px(), e.py(), (rotX(e.dirX, e.dirY, ang) * 40) / 100, (rotY(e.dirX, e.dirY, ang) * 40) / 100, 680, e.team, idx, 22, 5, 0xFF6622, 3);
            }
        } else if (sup == BrawlerData.SUP_BIG_BOMB) { // Dynamike
            spawnProj(e.px(), e.py(), (e.dirX * 36) / 100, (e.dirY * 36) / 100, 1800, e.team, idx, 22, 8, 0xFF2222, 9);
        } else if (sup == BrawlerData.SUP_MINES) { // Bo
            for (int m = -1; m <= 1; m++) {
                spawnItem(e.px() + (e.dirX * 26) / 100 + m * 12, e.py() + (e.dirY * 26) / 100, 3, e.team, 400);
            }
        } else if (sup == BrawlerData.SUP_HEAL) { // Poco
            for (int i = 0; i < entCount; i++) {
                if (ents[i].active && ents[i].team == e.team) {
                    ents[i].hp = Math.min(ents[i].effectiveMaxHp(), ents[i].hp + 1600);
                    spawnFX(ents[i].px(), ents[i].py() - 8, 0x44FF66, "+1600");
                }
            }
        } else if (sup == BrawlerData.SUP_SHIELD) { // Rosa
            e.shieldTicks = 80;
            spawnFX(e.px(), e.py() - 8, 0x44FFFF, "SHIT!");
        } else if (sup == BrawlerData.SUP_WHIRL) { // Carl
            e.spinTicks = 40;
            spawnFX(e.px(), e.py() - 8, 0xFFD000, "VIHR!");
        } else if (sup == BrawlerData.SUP_STUN) { // Frank
            spawnProj(e.px(), e.py(), (e.dirX * 50) / 100, (e.dirY * 50) / 100, 1200, e.team, idx, 16, 12, 0xCC66FF, 5);
        } else if (sup == BrawlerData.SUP_SLOW_ZONE) { // Spike
            spawnItem(e.px() + (e.dirX * 50) / 100, e.py() + (e.dirY * 50) / 100, 5, e.team, 100);
        } else {
            spawnProj(e.px(), e.py(), (e.dirX * 54) / 100, (e.dirY * 54) / 100, dmg, e.team, idx, 20, 6, 0xFFE033, 9);
        }
    }

    private void spawnSummon(int ownerIdx, Entity owner, int sType, int hp) {
        for (int i = 6; i < MAX_ENTITIES; i++) {
            if (selectedMode == GameMap.MODE_SHOWDOWN && i < 10) continue;
            if (!ents[i].active) {
                Entity s = ents[i];
                s.init(i, owner.brawlerId, owner.team, owner.px() + (owner.dirX * 14) / 100, owner.py() + (owner.dirY * 14) / 100, false);
                s.isSummon = true;
                s.summonType = sType;
                s.ownerIdx = ownerIdx;
                s.maxHp = hp;
                s.hp = hp;
                s.radius = 6;
                spawnFX(s.px(), s.py(), 0xFFFF00, "PRIZYV");
                return;
            }
        }
    }

    private void checkDashHit(Entity e) {
        for (int i = 0; i < MAX_ENTITIES; i++) {
            Entity t = ents[i];
            if (!t.active || t.team == e.team) continue;
            if (distPx(e.px(), e.py(), t.px(), t.py()) < e.radius + t.radius + 4) {
                damageEntity(i, 520, e.ownerIdx);
                t.stunTicks = Math.max(t.stunTicks, 8);
            }
        }
    }

    private void spawnProj(int px, int py, int vx, int vy, int dmg, int team, int owner, int life, int rad, int col, int kind) {
        for (int i = 0; i < MAX_PROJ; i++) {
            if (!pActive[i]) {
                pActive[i] = true;
                pX[i] = px * 10;
                pY[i] = py * 10;
                pVx[i] = vx;
                pVy[i] = vy;
                pDmg[i] = dmg;
                pTeam[i] = team;
                pOwner[i] = owner;
                pLife[i] = life;
                pMaxLife[i] = life;
                pRadius[i] = rad;
                pColor[i] = col;
                pKind[i] = kind;
                pReturn[i] = false;
                return;
            }
        }
    }

    private void updateProjectiles() {
        for (int i = 0; i < MAX_PROJ; i++) {
            if (!pActive[i]) continue;
            pLife[i]--;

            // Boomerang return
            if (pKind[i] == 7 && pLife[i] == pMaxLife[i] / 2) {
                pReturn[i] = true;
            }
            if (pReturn[i] && ents[pOwner[i]].active) {
                int dx = ents[pOwner[i]].x - pX[i];
                int dy = ents[pOwner[i]].y - pY[i];
                int d = isqrt((dx / 10) * (dx / 10) + (dy / 10) * (dy / 10));
                if (d < 8) { pActive[i] = false; continue; }
                pVx[i] = (dx * 6) / Math.max(1, d * 10);
                pVy[i] = (dy * 6) / Math.max(1, d * 10);
            }

            int nx = pX[i] + pVx[i];
            int ny = pY[i] + pVy[i];
            int px = nx / 10, py = ny / 10;

            if (pKind[i] != 3) { // Throwers fly over walls
                byte t = map.getTileAtPx(px, py);
                if (map.isSolidForShot(t)) {
                    if (t == GameMap.T_BOX) {
                        damageBox(px, py, pDmg[i]);
                    }
                    if (pKind[i] == 9) { // Wall-breaker
                        map.destroyCrateAtPx(px, py);
                        areaDamage(px, py, 22, pDmg[i], pTeam[i], pOwner[i], true);
                        pActive[i] = false;
                        continue;
                    } else if (pKind[i] == 2) { // Bounce
                        if (map.isSolidForShot(map.getTileAtPx(pX[i] / 10, py))) pVy[i] = -pVy[i];
                        else pVx[i] = -pVx[i];
                        spawnFX(px, py, 0xFFFFFF, "");
                    } else if (pKind[i] == 8) { // Spike burst
                        spawnSpikeBurst(px, py, pTeam[i], pOwner[i]);
                        pActive[i] = false;
                        continue;
                    } else {
                        if (pKind[i] == 4) areaDamage(px, py, 20, pDmg[i] / 2, pTeam[i], pOwner[i], false);
                        pActive[i] = false;
                        continue;
                    }
                }
            }

            pX[i] = nx;
            pY[i] = ny;

            if (pLife[i] <= 0) {
                if (pKind[i] == 3) { // Thrower lands
                    areaDamage(px, py, 22, pDmg[i], pTeam[i], pOwner[i], false);
                    spawnItem(px, py, 4, pTeam[i], 30); // Brief acid/fire puddle
                } else if (pKind[i] == 8) {
                    spawnSpikeBurst(px, py, pTeam[i], pOwner[i]);
                }
                pActive[i] = false;
                continue;
            }

            // Entity hit detection
            if (pKind[i] != 3) {
                for (int eIdx = 0; eIdx < MAX_ENTITIES; eIdx++) {
                    Entity e = ents[eIdx];
                    if (!e.active || e.team == pTeam[i]) continue;
                    if (distPx(px, py, e.px(), e.py()) <= e.radius + pRadius[i]) {
                        int d = pDmg[i];
                        if (pKind[i] == 6) { // Piper scales with distance traveled
                            int pct = 100 - (pLife[i] * 60) / Math.max(1, pMaxLife[i]);
                            d = (d * Math.max(40, pct)) / 100;
                        }
                        damageEntity(eIdx, d, pOwner[i]);
                        if (pKind[i] == 5) e.stunTicks = 28; // Frank stun
                        if (pKind[i] == 4) areaDamage(px, py, 18, d / 2, pTeam[i], pOwner[i], false);
                        if (pKind[i] == 8) spawnSpikeBurst(px, py, pTeam[i], pOwner[i]);
                        if (pKind[i] != 1 && pKind[i] != 7 && pKind[i] != 9) {
                            pActive[i] = false;
                            break;
                        }
                    }
                }
            }
        }
    }

    private void spawnSpikeBurst(int px, int py, int team, int owner) {
        for (int a = 0; a < 360; a += 60) {
            int vx = (rotX(100, 0, a) * 44) / 100;
            int vy = (rotY(100, 0, a) * 44) / 100;
            spawnProj(px, py, vx, vy, 340, team, owner, 8, 2, 0x45FF49, 0);
        }
    }

    private void damageBox(int px, int py, int dmg) {
        int c = px / GameMap.TILE_SIZE;
        int r = py / GameMap.TILE_SIZE;
        if (r < 0 || r >= GameMap.ROWS || c < 0 || c >= GameMap.COLS) return;
        if (map.tiles[r][c] == GameMap.T_BOX) {
            map.boxHp[r][c] -= dmg;
            spawnFX(px, py - 6, 0xFFD000, "-" + dmg);
            if (map.boxHp[r][c] <= 0) {
                map.tiles[r][c] = GameMap.T_EMPTY;
                spawnItem(c * GameMap.TILE_SIZE + 9, r * GameMap.TILE_SIZE + 9, 2, -1, 999);
                playTone(72, 40);
            }
        }
    }

    private void areaDamage(int px, int py, int rad, int dmg, int team, int owner, boolean breakWalls) {
        spawnFX(px, py, 0xFF8800, "BOOM!");
        if (breakWalls) {
            for (int oy = -rad; oy <= rad; oy += 14) {
                for (int ox = -rad; ox <= rad; ox += 14) {
                    map.destroyCrateAtPx(px + ox, py + oy);
                }
            }
        }
        for (int i = 0; i < MAX_ENTITIES; i++) {
            Entity e = ents[i];
            if (!e.active || e.team == team) continue;
            if (distPx(px, py, e.px(), e.py()) <= rad + e.radius) {
                damageEntity(i, dmg, owner);
            }
        }
    }

    private void damageEntity(int targetIdx, int dmg, int ownerIdx) {
        Entity t = ents[targetIdx];
        if (!t.active) return;
        if (t.shieldTicks > 0) dmg = dmg / 3; // Rosa shield reduces damage
        t.hp -= dmg;
        t.hurtFlash = 5;
        spawnFX(t.px(), t.py() - 9, t.isPlayer ? 0xFF5555 : 0xFFFFFF, "" + dmg);

        // Charge attacker's Super
        if (ownerIdx >= 0 && ownerIdx < MAX_ENTITIES && ents[ownerIdx].active && !ents[ownerIdx].isSummon) {
            ents[ownerIdx].superCharge = Math.min(100, ents[ownerIdx].superCharge + 18);
        }

        if (t.hp <= 0) {
            t.active = false;
            spawnFX(t.px(), t.py(), 0xFFCC00, "KO!");
            playTone(52, 80);

            if (selectedMode == GameMap.MODE_BRAWLBALL && ballCarrier == targetIdx) {
                ballCarrier = -1;
            }
            if (selectedMode == GameMap.MODE_GEMGRAB && t.gems > 0) {
                for (int g = 0; g < t.gems; g++) {
                    int ox = (rng.nextInt() % 18);
                    int oy = (rng.nextInt() % 18);
                    spawnItem(t.px() + ox, t.py() + oy, 1, -1, 999);
                }
                t.gems = 0;
            }
            if (selectedMode == GameMap.MODE_SHOWDOWN && !t.isSummon) {
                spawnItem(t.px(), t.py(), 2, -1, 999);
                aliveShowdown--;
                if (targetIdx == 0) {
                    finishMatch(false, aliveShowdown + 1);
                } else if (aliveShowdown <= 1) {
                    finishMatch(true, 1);
                }
            } else if (!t.isSummon && selectedMode != GameMap.MODE_KNOCKOUT) {
                t.respawnTicks = 45;
            }
        }
    }

    // ==================== ITEMS & MODE RULES ====================

    private void spawnItem(int px, int py, int type, int team, int life) {
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!iActive[i]) {
                iActive[i] = true;
                iX[i] = px * 10;
                iY[i] = py * 10;
                iType[i] = type;
                iTeam[i] = team;
                iLife[i] = life;
                return;
            }
        }
    }

    private void updateItems() {
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!iActive[i]) continue;
            iLife[i]--;
            if (iLife[i] <= 0) { iActive[i] = false; continue; }
            int px = iX[i] / 10, py = iY[i] / 10;
            int t = iType[i];

            for (int eIdx = 0; eIdx < MAX_ENTITIES; eIdx++) {
                Entity e = ents[eIdx];
                if (!e.active || e.isSummon) continue;
                int dist = distPx(px, py, e.px(), e.py());
                if (t == 1 && dist < 14) { // Gem
                    e.gems++;
                    iActive[i] = false;
                    spawnFX(px, py, 0xE066FF, "+1");
                    playTone(82, 40);
                    break;
                } else if (t == 2 && dist < 14) { // Power cube
                    e.powerCubes++;
                    e.hp = Math.min(e.effectiveMaxHp(), e.hp + 400);
                    iActive[i] = false;
                    spawnFX(px, py, 0x44FF44, "+1 CUBE");
                    playTone(79, 45);
                    break;
                } else if (t == 3 && e.team != iTeam[i] && dist < 16) { // Mine
                    areaDamage(px, py, 24, 900, iTeam[i], -1, true);
                    iActive[i] = false;
                    break;
                } else if (t == 4 && e.team != iTeam[i] && dist < 18 && (tick % 8 == 0)) { // Acid puddle
                    damageEntity(eIdx, 220, -1);
                } else if (t == 5 && e.team != iTeam[i] && dist < 24) { // Slow zone
                    e.slowTicks = 6;
                    if (tick % 10 == 0) damageEntity(eIdx, 180, -1);
                }
            }
        }
    }

    private void updateModeRules() {
        if (selectedMode == GameMap.MODE_SHOWDOWN) {
            map.gasTimer++;
            if (map.gasTimer > 120 && map.gasTimer % 18 == 0 && map.gasMargin < 130) {
                map.gasMargin += 2;
            }
            if (tick % 16 == 0) {
                for (int i = 0; i < 10; i++) {
                    Entity e = ents[i];
                    if (!e.active) continue;
                    if (e.px() < map.gasMargin || e.px() > GameMap.WORLD_W - map.gasMargin ||
                        e.py() < map.gasMargin || e.py() > GameMap.WORLD_H - map.gasMargin) {
                        damageEntity(i, 380, -1);
                    }
                }
            }
        } else if (selectedMode == GameMap.MODE_GEMGRAB) {
            gemSpawnTimer--;
            if (gemSpawnTimer <= 0) {
                gemSpawnTimer = 65;
                spawnItem(GameMap.WORLD_W / 2 + (rng.nextInt() % 18), GameMap.WORLD_H / 2 + (rng.nextInt() % 12), 1, -1, 999);
            }
            gemsBlue = 0; gemsRed = 0;
            for (int i = 0; i < 6; i++) {
                if (ents[i].active) {
                    if (ents[i].team == Entity.TEAM_PLAYER) gemsBlue += ents[i].gems;
                    else gemsRed += ents[i].gems;
                }
            }
            int leader = -1;
            if (gemsBlue >= 10 && gemsBlue > gemsRed) leader = Entity.TEAM_PLAYER;
            else if (gemsRed >= 10 && gemsRed > gemsBlue) leader = Entity.TEAM_ENEMY;
            if (leader != -1) {
                if (countdownTeam != leader) {
                    countdownTeam = leader;
                    countdownTicks = 240; // ~12 sec exciting countdown
                    bannerText = (leader == 0) ? "OBR.OTSCHET!" : "VRAG VEDET!";
                    bannerTicks = 30;
                } else {
                    countdownTicks--;
                    if (countdownTicks <= 0) {
                        finishMatch(leader == Entity.TEAM_PLAYER, leader == 0 ? 1 : 2);
                    }
                }
            } else {
                countdownTeam = -1;
            }
        } else if (selectedMode == GameMap.MODE_BRAWLBALL) {
            if (ballCarrier >= 0) {
                Entity c = ents[ballCarrier];
                if (!c.active) { ballCarrier = -1; }
                else {
                    ballX = c.x + c.dirX * 1;
                    ballY = c.y + c.dirY * 1;
                }
            } else {
                int nx = ballX + ballVx;
                int ny = ballY + ballVy;
                byte tile = map.getTileAtPx(nx / 10, ny / 10);
                if (tile == GameMap.T_GOAL_R) {
                    goalsBlue++;
                    bannerText = "GOL! SINIE!";
                    bannerTicks = 36;
                    goalResetTicks = 36;
                    playTone(84, 100);
                    return;
                } else if (tile == GameMap.T_GOAL_B) {
                    goalsRed++;
                    bannerText = "GOL! KRASNYE!";
                    bannerTicks = 36;
                    goalResetTicks = 36;
                    playTone(48, 100);
                    return;
                } else if (map.isSolidForShot(tile)) {
                    if (map.isSolidForShot(map.getTileAtPx(ballX / 10, ny / 10))) ballVy = -ballVy;
                    else ballVx = -ballVx;
                } else {
                    ballX = nx; ballY = ny;
                }
                ballVx = (ballVx * 9) / 10;
                ballVy = (ballVy * 9) / 10;
                for (int i = 0; i < 6; i++) {
                    if (ents[i].active && distPx(ballX / 10, ballY / 10, ents[i].px(), ents[i].py()) < 12) {
                        ballCarrier = i;
                        break;
                    }
                }
            }
        } else if (selectedMode == GameMap.MODE_KNOCKOUT) {
            int aliveB = 0, aliveR = 0;
            for (int i = 0; i < 6; i++) {
                if (ents[i].active) {
                    if (ents[i].team == Entity.TEAM_PLAYER) aliveB++;
                    else aliveR++;
                }
            }
            if (aliveR == 0) {
                koWinsBlue++;
                bannerText = "RAUND ZA NAMI!";
                bannerTicks = 34;
                koResetTicks = 34;
            } else if (aliveB == 0) {
                koWinsRed++;
                bannerText = "RAUND VRAGU!";
                bannerTicks = 34;
                koResetTicks = 34;
            }
        } else if (selectedMode == GameMap.MODE_HOTZONE) {
            if (tick % 4 == 0) {
                boolean bIn = false, rIn = false;
                for (int i = 0; i < 6; i++) {
                    if (!ents[i].active) continue;
                    if (map.getTileAtPx(ents[i].px(), ents[i].py()) == GameMap.T_ZONE) {
                        if (ents[i].team == Entity.TEAM_PLAYER) bIn = true;
                        else rIn = true;
                    }
                }
                if (bIn) zoneBlue += 12;
                if (rIn) zoneRed += 12;
                if (zoneBlue >= 1000) finishMatch(true, 1);
                else if (zoneRed >= 1000) finishMatch(false, 2);
            }
        }
    }

    private void kickBall(Entity e, int power) {
        ballCarrier = -1;
        ballVx = (e.dirX * power) / 100;
        ballVy = (e.dirY * power) / 100;
        playTone(62, 40);
    }

    private void finishMatch(boolean win, int place) {
        lastResultWin = win;
        lastResultPlace = place;
        if (selectedMode == GameMap.MODE_SHOWDOWN) {
            if (place == 1) lastResultTrophyDelta = 10;
            else if (place == 2) lastResultTrophyDelta = 8;
            else if (place <= 4) lastResultTrophyDelta = 4;
            else if (place <= 6) lastResultTrophyDelta = 0;
            else lastResultTrophyDelta = -4;
        } else {
            lastResultTrophyDelta = win ? 8 : -4;
        }
        trophies = Math.max(0, trophies + lastResultTrophyDelta);
        if (win) wins++;
        saveProgress();
        state = STATE_RESULT;
        playTone(win ? 82 : 45, 140);
    }

    // ==================== FX & HELPERS ====================

    private void spawnFX(int px, int py, int color, String text) {
        for (int i = 0; i < MAX_FX; i++) {
            if (!fxActive[i]) {
                fxActive[i] = true;
                fxX[i] = px;
                fxY[i] = py;
                fxVy[i] = -1;
                fxLife[i] = (text.length() > 0) ? 16 : 8;
                fxColor[i] = color;
                fxText[i] = text;
                return;
            }
        }
    }

    private void updateFX() {
        for (int i = 0; i < MAX_FX; i++) {
            if (!fxActive[i]) continue;
            fxY[i] += fxVy[i];
            fxLife[i]--;
            if (fxLife[i] <= 0) fxActive[i] = false;
        }
    }

    private int findNearestEnemy(int selfIdx, Entity e, int maxDist) {
        int best = -1, bestD = maxDist;
        for (int i = 0; i < MAX_ENTITIES; i++) {
            if (i == selfIdx) continue;
            Entity o = ents[i];
            if (!o.active || o.team == e.team) continue;
            int d = distPx(e.px(), e.py(), o.px(), o.py());
            // Bush stealth
            if (map.getTileAtPx(o.px(), o.py()) == GameMap.T_BUSH && d > 36 && o.shootAnim == 0) continue;
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    private int findNearestItem(int px, int py, int type) {
        int best = -1, bestD = 9999;
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!iActive[i] || iType[i] != type) continue;
            int d = distPx(px, py, iX[i] / 10, iY[i] / 10);
            if (d < bestD) { bestD = d; best = i; }
        }
        return best;
    }

    private int distPx(int x1, int y1, int x2, int y2) {
        int dx = x2 - x1, dy = y2 - y1;
        return isqrt(dx * dx + dy * dy);
    }

    private int isqrt(int n) {
        if (n <= 0) return 0;
        int x = n;
        int y = (x + 1) >> 1;
        while (y < x) {
            x = y;
            y = (x + n / x) >> 1;
        }
        return x;
    }

    // Approximate rotation for small spread angles (degrees)
    private int rotX(int dx, int dy, int deg) {
        int s = (deg * 17) / 10; // sin*100 approx
        int c = 100 - (s * s) / 200;
        return (dx * c - dy * s) / 100;
    }

    private int rotY(int dx, int dy, int deg) {
        int s = (deg * 17) / 10;
        int c = 100 - (s * s) / 200;
        return (dx * s + dy * c) / 100;
    }

    // ==================== RENDERING ====================

    private void render(Graphics g) {
        if (state == STATE_SPLASH) {
            if (imgSplash != null) {
                g.drawImage(imgSplash, 0, 0, Graphics.TOP | Graphics.LEFT);
            } else {
                drawBrawlBg(g);
                drawOutlinedText(g, "BRAWL 206", W / 2, H / 2 - 12, 0xFFD824, 0x181826, fLarge, Graphics.HCENTER | Graphics.TOP);
            }
            return;
        }

        if (state == STATE_LOBBY)  { renderLobby(g); return; }
        if (state == STATE_SELECT) { renderSelect(g); return; }
        if (state == STATE_RESULT) { renderResult(g); return; }

        renderWorld(g);
        renderHUD(g);

        if (state == STATE_PAUSE) {
            g.setColor(0x000000);
            g.fillRoundRect(36, 98, W - 72, 110, 12, 12);
            g.setColor(0xFFD000);
            g.drawRoundRect(36, 98, W - 72, 110, 12, 12);
            drawOutlinedText(g, "PAUZA", W / 2, 116, 0xFFE033, 0x000000, fLarge, Graphics.HCENTER | Graphics.TOP);
            drawOutlinedText(g, "5/L.S. - PRODOLZHIT", W / 2, 154, 0xFFFFFF, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
            drawOutlinedText(g, "0/P.S. - V MENU", W / 2, 176, 0xFF8888, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
        }
    }

    private void drawBrawlBg(Graphics g) {
        g.setColor(0x1655C4);
        g.fillRect(0, 0, W, H);
        // Animated diagonal stripes like Brawl Stars lobby
        int off = (tick * 2) % 32;
        g.setColor(0x1E6AE0);
        for (int i = -H; i < W + H; i += 32) {
            g.fillTriangle(i + off, 0, i + 16 + off, 0, i - 60 + off, H);
            g.fillTriangle(i + 16 + off, 0, i - 44 + off, H, i - 60 + off, H);
        }
    }

    private void renderLobby(Graphics g) {
        drawBrawlBg(g);

        // Top bar: Trophies + Wins + Sound
        g.setColor(0x0E2E6E);
        g.fillRect(0, 0, W, 28);
        g.setColor(0xFFD000);
        g.fillRect(0, 27, W, 2);
        // Trophy badge
        g.setColor(0xFFAA00);
        g.fillRoundRect(6, 5, 68, 18, 6, 6);
        g.setColor(0x181826);
        g.drawRoundRect(6, 5, 68, 18, 6, 6);
        drawOutlinedText(g, "KUB: " + trophies, 40, 7, 0xFFFFFF, 0x181826, fSmall, Graphics.HCENTER | Graphics.TOP);

        drawOutlinedText(g, "POB: " + wins, 128, 7, 0xFFE066, 0x181826, fSmall, Graphics.HCENTER | Graphics.TOP);
        drawOutlinedText(g, soundOn ? "ZVUK" : "TIHO", W - 26, 7, soundOn ? 0x66FF66 : 0xFF6666, 0x181826, fSmall, Graphics.HCENTER | Graphics.TOP);

        // Logo
        if (imgLogo != null) {
            g.drawImage(imgLogo, W / 2, 34, Graphics.HCENTER | Graphics.TOP);
        } else {
            drawOutlinedText(g, "BRAWL 206", W / 2, 38, 0xFFD824, 0x141428, fLarge, Graphics.HCENTER | Graphics.TOP);
        }

        // Center Hero Pedestal
        int cx = W / 2, cy = 148;
        int rCol = BrawlerData.getRarityColor(BrawlerData.RARITY[selectedBrawler]);
        g.setColor(0x0E2D6B);
        g.fillArc(cx - 50, cy + 16, 100, 32, 0, 360);
        g.setColor(rCol);
        g.drawArc(cx - 48, cy + 18, 96, 28, 0, 360);

        drawBrawlerPortrait(g, selectedBrawler, cx, cy - 2, 26);

        // Arrows left/right to swap brawler
        drawOutlinedText(g, "<", 34, cy - 10, 0xFFE033, 0x181826, fLarge, Graphics.HCENTER | Graphics.TOP);
        drawOutlinedText(g, ">", W - 34, cy - 10, 0xFFE033, 0x181826, fLarge, Graphics.HCENTER | Graphics.TOP);

        // Brawler name & rarity
        drawOutlinedText(g, BrawlerData.NAMES[selectedBrawler] + " (" + BrawlerData.ROLES[selectedBrawler] + ")", cx, 198, 0xFFFFFF, 0x181826, fMed, Graphics.HCENTER | Graphics.TOP);
        drawOutlinedText(g, BrawlerData.getRarityName(BrawlerData.RARITY[selectedBrawler]) + " | HP:" + BrawlerData.MAX_HP[selectedBrawler], cx, 217, rCol, 0x181826, fSmall, Graphics.HCENTER | Graphics.TOP);

        // Mode Selector Pill
        int mCol = GameMap.MODE_COLORS[selectedMode];
        g.setColor(0x181826);
        g.fillRoundRect(22, 238, W - 44, 30, 10, 10);
        g.setColor(mCol);
        g.fillRoundRect(24, 240, W - 48, 26, 8, 8);
        drawOutlinedText(g, "^ " + GameMap.MODE_NAMES[selectedMode] + " v", cx, 246, 0xFFFFFF, 0x181826, fSmall, Graphics.HCENTER | Graphics.TOP);

        // Big yellow PLAY button
        g.setColor(0x181826);
        g.fillRoundRect(114, 276, 114, 36, 10, 10);
        g.setColor(0xFFA500);
        g.fillRoundRect(116, 278, 110, 32, 8, 8);
        g.setColor(0xFFD824);
        g.fillRoundRect(116, 278, 110, 26, 8, 8);
        drawOutlinedText(g, "IGRAT! [5]", 171, 286, 0xFFFFFF, 0x181826, fMed, Graphics.HCENTER | Graphics.TOP);

        // Left button: 20 Brawlers list
        g.setColor(0x181826);
        g.fillRoundRect(12, 276, 94, 36, 10, 10);
        g.setColor(0x3B8EFF);
        g.fillRoundRect(14, 278, 90, 32, 8, 8);
        drawOutlinedText(g, "BOICY (20)", 59, 288, 0xFFFFFF, 0x181826, fSmall, Graphics.HCENTER | Graphics.TOP);
    }

    private void renderSelect(Graphics g) {
        drawBrawlBg(g);
        drawOutlinedText(g, "VYBERI BOICA (20)", W / 2, 6, 0xFFD824, 0x181826, fMed, Graphics.HCENTER | Graphics.TOP);

        // 4 columns x 5 rows grid
        int cellW = 54, cellH = 38;
        int startX = 12, startY = 28;
        for (int i = 0; i < BrawlerData.COUNT; i++) {
            int col = i % 4;
            int row = i / 4;
            int bx = startX + col * (cellW + 2);
            int by = startY + row * (cellH + 2);
            int rCol = BrawlerData.getRarityColor(BrawlerData.RARITY[i]);

            g.setColor(i == selectCursor ? 0xFFE033 : 0x181826);
            g.fillRoundRect(bx - 1, by - 1, cellW + 2, cellH + 2, 6, 6);
            g.setColor(rCol);
            g.fillRoundRect(bx + 1, by + 1, cellW - 2, cellH - 2, 5, 5);
            g.setColor(0x1E2A44);
            g.fillRoundRect(bx + 3, by + 3, cellW - 6, cellH - 13, 3, 3);

            drawBrawlerPortrait(g, i, bx + cellW / 2, by + 14, 9);
            g.setFont(fSmall);
            g.setColor(0xFFFFFF);
            String shortName = BrawlerData.NAMES[i];
            if (shortName.length() > 6) shortName = shortName.substring(0, 6);
            g.drawString(shortName, bx + cellW / 2, by + cellH - 12, Graphics.HCENTER | Graphics.TOP);
        }

        // Info panel at bottom
        int b = selectCursor;
        g.setColor(0x102040);
        g.fillRoundRect(8, 232, W - 16, 82, 8, 8);
        g.setColor(BrawlerData.getRarityColor(BrawlerData.RARITY[b]));
        g.drawRoundRect(8, 232, W - 16, 82, 8, 8);

        drawOutlinedText(g, BrawlerData.NAMES[b] + " - " + BrawlerData.ROLES[b], 16, 238, 0xFFD824, 0x000000, fSmall, Graphics.LEFT | Graphics.TOP);
        g.setColor(0xFFFFFF);
        g.setFont(fSmall);
        g.drawString("HP:" + BrawlerData.MAX_HP[b] + "  DMG:" + (BrawlerData.DMG[b] * BrawlerData.PELLETS[b]), 16, 254, Graphics.LEFT | Graphics.TOP);
        g.drawString("RNG:" + BrawlerData.RANGE[b] + "  SPD:" + BrawlerData.SPEED[b], 16, 268, Graphics.LEFT | Graphics.TOP);
        g.setColor(0xFFE066);
        g.drawString("SUP: " + BrawlerData.SUPERS[b], 16, 282, Graphics.LEFT | Graphics.TOP);
        drawOutlinedText(g, "L.S. NAZAD     [5] VYBRAT", W / 2, 297, 0x66FF88, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
    }

    private void renderWorld(Graphics g) {
        int ts = GameMap.TILE_SIZE;
        int cStart = Math.max(0, camX / ts);
        int cEnd   = Math.min(GameMap.COLS - 1, (camX + W) / ts + 1);
        int rStart = Math.max(0, camY / ts);
        int rEnd   = Math.min(GameMap.ROWS - 1, (camY + H) / ts + 1);

        // Ground & tiles
        for (int r = rStart; r <= rEnd; r++) {
            for (int c = cStart; c <= cEnd; c++) {
                int sx = c * ts - camX;
                int sy = r * ts - camY;
                g.setColor(((r + c) & 1) == 0 ? map.colGroundA : map.colGroundB);
                g.fillRect(sx, sy, ts, ts);

                byte t = map.tiles[r][c];
                if (t == GameMap.T_WALL || t == GameMap.T_CRATE) {
                    g.setColor(map.colWall);
                    g.fillRect(sx, sy, ts, ts);
                    g.setColor(t == GameMap.T_CRATE ? 0xC99044 : map.colWallTop);
                    g.fillRect(sx + 1, sy, ts - 2, ts - 5);
                    g.setColor(0x1E1E28);
                    g.drawRect(sx, sy, ts - 1, ts - 1);
                } else if (t == GameMap.T_WATER) {
                    g.setColor(0x2B95E8);
                    g.fillRect(sx, sy, ts, ts);
                    g.setColor(0x64C2FF);
                    g.drawLine(sx + 2, sy + 5 + ((tick / 6) % 4), sx + ts - 4, sy + 5 + ((tick / 6) % 4));
                } else if (t == GameMap.T_BUSH) {
                    g.setColor(0x228833);
                    g.fillRoundRect(sx + 1, sy + 1, ts - 2, ts - 2, 5, 5);
                    g.setColor(0x44BB44);
                    g.fillArc(sx + 3, sy + 2, 8, 8, 0, 360);
                    g.fillArc(sx + 8, sy + 6, 7, 7, 0, 360);
                } else if (t == GameMap.T_BOX) {
                    g.setColor(0x5B3A18);
                    g.fillRect(sx + 1, sy + 1, ts - 2, ts - 2);
                    g.setColor(0xD9A02E);
                    g.fillRect(sx + 3, sy + 3, ts - 6, ts - 6);
                    g.setColor(0x3D260F);
                    g.drawLine(sx + 3, sy + 3, sx + ts - 4, sy + ts - 4);
                } else if (t == GameMap.T_ZONE) {
                    g.setColor(((tick / 8) & 1) == 0 ? 0xFF6688 : 0xFF3E6C);
                    g.fillRect(sx, sy, ts, ts);
                    g.setColor(0xFFCCDD);
                    g.drawRect(sx + 2, sy + 2, ts - 4, ts - 4);
                } else if (t == GameMap.T_GOAL_B) {
                    g.setColor(0x2288FF);
                    g.fillRect(sx, sy, ts, ts);
                    g.setColor(0xFFFFFF);
                    g.drawRect(sx, sy, ts - 1, ts - 1);
                } else if (t == GameMap.T_GOAL_R) {
                    g.setColor(0xFF3344);
                    g.fillRect(sx, sy, ts, ts);
                    g.setColor(0xFFFFFF);
                    g.drawRect(sx, sy, ts - 1, ts - 1);
                } else if (t == GameMap.T_MINE) {
                    g.setColor(0x331144);
                    g.fillRect(sx, sy, ts, ts);
                    g.setColor(0xCC55FF);
                    g.fillArc(sx + 4, sy + 4, ts - 8, ts - 8, 0, 360);
                }
            }
        }

        // Ground items
        for (int i = 0; i < MAX_ITEMS; i++) {
            if (!iActive[i]) continue;
            int sx = iX[i] / 10 - camX;
            int sy = iY[i] / 10 - camY;
            if (iType[i] == 1) { // Purple Gem
                g.setColor(0xE055FF);
                g.fillTriangle(sx, sy - 6, sx - 5, sy, sx + 5, sy);
                g.fillTriangle(sx, sy + 6, sx - 5, sy, sx + 5, sy);
                g.setColor(0xFFFFFF);
                g.drawLine(sx - 2, sy - 2, sx, sy - 4);
            } else if (iType[i] == 2) { // Green Power Cube
                g.setColor(0x1E441E);
                g.fillRect(sx - 5, sy - 5, 10, 10);
                g.setColor(0x44FF44);
                g.fillRect(sx - 4, sy - 4, 8, 8);
            } else if (iType[i] == 3) { // Bo mine
                if (iTeam[i] == Entity.TEAM_PLAYER || (tick % 10 < 3)) {
                    g.setColor(0xFF3333);
                    g.fillArc(sx - 4, sy - 4, 8, 8, 0, 360);
                }
            } else if (iType[i] == 4) { // Acid puddle
                g.setColor(0x66EE22);
                g.fillArc(sx - 12, sy - 9, 24, 18, 0, 360);
            } else if (iType[i] == 5) { // Spike slow zone
                g.setColor(0xCC44AA);
                g.fillArc(sx - 18, sy - 14, 36, 28, 0, 360);
            }
        }

        // Brawl Ball
        if (selectedMode == GameMap.MODE_BRAWLBALL) {
            int bx = ballX / 10 - camX;
            int by = ballY / 10 - camY;
            g.setColor(0x181826);
            g.fillArc(bx - 6, by - 6, 12, 12, 0, 360);
            g.setColor(0xFFFFFF);
            g.fillArc(bx - 5, by - 5, 10, 10, 0, 360);
            g.setColor(0x181826);
            g.fillArc(bx - 2, by - 2, 4, 4, 0, 360);
        }

        // Entities
        for (int i = 0; i < MAX_ENTITIES; i++) {
            Entity e = ents[i];
            if (!e.active) continue;
            int sx = e.px() - camX;
            int sy = e.py() - camY;
            if (sx < -24 || sx > W + 24 || sy < -24 || sy > H + 24) continue;

            // Bush stealth hide enemies from player
            if (e.team != Entity.TEAM_PLAYER && map.getTileAtPx(e.px(), e.py()) == GameMap.T_BUSH) {
                if (distPx(e.px(), e.py(), ents[0].px(), ents[0].py()) > 36 && e.shootAnim == 0) continue;
            }

            // Team ring (Super ring glows yellow when ready!)
            if (e.isPlayer && e.superCharge >= 100) {
                g.setColor(0xFFE000);
                g.drawArc(sx - 12, sy - 7, 24, 14, 0, 360);
            }
            g.setColor(e.team == Entity.TEAM_PLAYER ? 0x33EE66 : 0xFF3344);
            g.drawArc(sx - 10, sy - 5, 20, 11, 0, 360);

            if (e.isSummon) {
                g.setColor(e.team == 0 ? 0x33AAFF : 0xFF4444);
                g.fillRoundRect(sx - 6, sy - 6, 12, 12, 4, 4);
                g.setColor(0x181826);
                g.drawRoundRect(sx - 6, sy - 6, 12, 12, 4, 4);
            } else {
                drawBrawlerPortrait(g, e.brawlerId, sx, sy - 4, e.radius + 1);
            }

            // Shield aura
            if (e.shieldTicks > 0) {
                g.setColor(0x44FFFF);
                g.drawArc(sx - 12, sy - 14, 24, 22, 0, 360);
            }

            // Health bar above brawler
            int bw = 20;
            int maxH = e.effectiveMaxHp();
            int fill = Math.max(0, (e.hp * bw) / Math.max(1, maxH));
            g.setColor(0x14141E);
            g.fillRect(sx - bw / 2 - 1, sy - 18, bw + 2, 5);
            g.setColor(e.hurtFlash > 0 ? 0xFFFFFF : (e.team == Entity.TEAM_PLAYER ? 0x44EE55 : 0xFF3344));
            g.fillRect(sx - bw / 2, sy - 17, fill, 3);
            if (e.gems > 0) {
                drawOutlinedText(g, "G" + e.gems, sx, sy - 27, 0xEE77FF, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
            }
            if (e.powerCubes > 0) {
                drawOutlinedText(g, "+" + e.powerCubes, sx + 12, sy - 26, 0x66FF66, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
            }
        }

        // Projectiles
        for (int i = 0; i < MAX_PROJ; i++) {
            if (!pActive[i]) continue;
            int sx = pX[i] / 10 - camX;
            int sy = pY[i] / 10 - camY;
            int r = pRadius[i];
            g.setColor(0x181826);
            g.fillArc(sx - r - 1, sy - r - 1, r * 2 + 2, r * 2 + 2, 0, 360);
            g.setColor(pColor[i]);
            g.fillArc(sx - r, sy - r, r * 2, r * 2, 0, 360);
        }

        // Showdown Poison Gas Ring
        if (selectedMode == GameMap.MODE_SHOWDOWN && map.gasMargin > 0) {
            int m = map.gasMargin;
            g.setColor(0x33CC33);
            // Left, right, top, bottom borders
            g.fillRect(0, 0, Math.max(0, m - camX), H);
            g.fillRect(Math.min(W, GameMap.WORLD_W - m - camX), 0, W, H);
            g.fillRect(0, 0, W, Math.max(0, m - camY));
            g.fillRect(0, Math.min(H, GameMap.WORLD_H - m - camY), W, H);
        }

        // Floating FX / Damage Numbers
        for (int i = 0; i < MAX_FX; i++) {
            if (!fxActive[i]) continue;
            int sx = fxX[i] - camX;
            int sy = fxY[i] - camY;
            if (fxText[i].length() > 0) {
                drawOutlinedText(g, fxText[i], sx, sy, fxColor[i], 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
            } else {
                g.setColor(fxColor[i]);
                g.fillRect(sx - 2, sy - 2, 4, 4);
            }
        }
    }

    private void renderHUD(Graphics g) {
        // Top mode bar
        g.setColor(0x141A2E);
        g.fillRect(0, 0, W, 24);
        g.setColor(GameMap.MODE_COLORS[selectedMode]);
        g.fillRect(0, 23, W, 2);

        if (selectedMode == GameMap.MODE_SHOWDOWN) {
            drawOutlinedText(g, "ZHIVYH: " + aliveShowdown + "/10", W / 2, 5, 0x66FF66, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
        } else if (selectedMode == GameMap.MODE_BRAWLBALL) {
            drawOutlinedText(g, "SINIE " + goalsBlue + " : " + goalsRed + " KRASNYE", W / 2, 5, 0xFFFFFF, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
        } else if (selectedMode == GameMap.MODE_GEMGRAB) {
            drawOutlinedText(g, "KR: " + gemsBlue + " - " + gemsRed, W / 2, 5, 0xEE77FF, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
            if (countdownTeam >= 0) {
                drawOutlinedText(g, "" + (countdownTicks / 20 + 1), W / 2, 28, 0xFFE033, 0x000000, fLarge, Graphics.HCENTER | Graphics.TOP);
            }
        } else if (selectedMode == GameMap.MODE_KNOCKOUT) {
            drawOutlinedText(g, "R" + koRound + " | " + koWinsBlue + ":" + koWinsRed, W / 2, 5, 0xFFAA44, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
        } else {
            drawOutlinedText(g, "ZONA: " + (zoneBlue / 10) + "% - " + (zoneRed / 10) + "%", W / 2, 5, 0xFF6688, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
        }

        // Mode announcement banner
        if (bannerTicks > 0 && bannerText.length() > 0) {
            g.setColor(0x181826);
            g.fillRoundRect(24, 56, W - 48, 26, 8, 8);
            g.setColor(0xFFD000);
            g.drawRoundRect(24, 56, W - 48, 26, 8, 8);
            drawOutlinedText(g, bannerText, W / 2, 62, 0xFFE033, 0x000000, fMed, Graphics.HCENTER | Graphics.TOP);
        }

        // Bottom Controls HUD: Ammo bars & Super charge button
        Entity p = ents[0];
        g.setColor(0x141A2E);
        g.fillRect(0, H - 30, W, 30);

        // 3 Orange Ammo Pips
        for (int a = 0; a < 3; a++) {
            int bx = 8 + a * 34;
            int by = H - 20;
            g.setColor(0x333344);
            g.fillRect(bx, by, 30, 8);
            int fill = Math.max(0, Math.min(100, p.ammo - a * 100));
            g.setColor(fill == 100 ? 0xFFA500 : 0xCC6600);
            g.fillRect(bx, by, (fill * 30) / 100, 8);
            g.setColor(0x000000);
            g.drawRect(bx, by, 30, 8);
        }
        drawOutlinedText(g, "PAUZA[L]", 42, H - 30, 0xCCCCCC, 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);

        // Super Gauge Button
        int sc = p.superCharge;
        g.setColor(sc >= 100 ? 0xFFE000 : 0x444466);
        g.fillRoundRect(W - 86, H - 26, 80, 22, 8, 8);
        g.setColor(0x000000);
        g.drawRoundRect(W - 86, H - 26, 80, 22, 8, 8);
        drawOutlinedText(g, sc >= 100 ? "SUPER [*]" : ("SUP " + sc + "%"), W - 46, H - 22, sc >= 100 ? 0x181826 : 0xFFFFFF, sc >= 100 ? 0xFFFFFF : 0x000000, fSmall, Graphics.HCENTER | Graphics.TOP);
    }

    private void renderResult(Graphics g) {
        drawBrawlBg(g);
        String head = lastResultWin ? "POBEDA!" : "PORAZHENIE";
        if (selectedMode == GameMap.MODE_SHOWDOWN) {
            head = "MESTO #" + lastResultPlace;
        }
        drawOutlinedText(g, head, W / 2, 54, lastResultWin ? 0xFFD824 : 0xFF5566, 0x181826, fLarge, Graphics.HCENTER | Graphics.TOP);
        drawBrawlerPortrait(g, selectedBrawler, W / 2, 128, 28);
        drawOutlinedText(g, BrawlerData.NAMES[selectedBrawler], W / 2, 174, 0xFFFFFF, 0x181826, fMed, Graphics.HCENTER | Graphics.TOP);

        String dStr = (lastResultTrophyDelta >= 0 ? "+" : "") + lastResultTrophyDelta + " KUBKOV";
        drawOutlinedText(g, dStr, W / 2, 206, lastResultTrophyDelta >= 0 ? 0x66FF66 : 0xFF5555, 0x181826, fMed, Graphics.HCENTER | Graphics.TOP);
        drawOutlinedText(g, "VSEGO: " + trophies, W / 2, 228, 0xFFD824, 0x181826, fSmall, Graphics.HCENTER | Graphics.TOP);

        g.setColor(0xFFA500);
        g.fillRoundRect(114, 266, 114, 34, 8, 8);
        drawOutlinedText(g, "ESHCHE [5]", 171, 275, 0xFFFFFF, 0x181826, fSmall, Graphics.HCENTER | Graphics.TOP);

        g.setColor(0x3B8EFF);
        g.fillRoundRect(12, 266, 94, 34, 8, 8);
        drawOutlinedText(g, "V MENU", 59, 275, 0xFFFFFF, 0x181826, fSmall, Graphics.HCENTER | Graphics.TOP);
    }

    /**
     * Stylized Brawl Stars vector portrait drawn cleanly at any scale.
     */
    private void drawBrawlerPortrait(Graphics g, int id, int cx, int cy, int r) {
        int body = BrawlerData.COLOR_BODY[id];
        int acc  = BrawlerData.COLOR_ACCENT[id];
        int skin = BrawlerData.COLOR_SKIN[id];

        // Thick outer comic outline
        g.setColor(0x161622);
        g.fillArc(cx - r - 2, cy - r - 2, (r + 2) * 2, (r + 2) * 2, 0, 360);

        // Body/Torso base
        g.setColor(body);
        g.fillArc(cx - r, cy - r, r * 2, r * 2, 0, 360);

        // Face / Skin inside
        int fr = (r * 7) / 10;
        g.setColor(skin);
        g.fillArc(cx - fr, cy - fr + 1, fr * 2, fr * 2, 0, 360);

        // Hat / Hair / Accent helmet
        g.setColor(acc);
        g.fillArc(cx - r + 1, cy - r, r * 2 - 2, r + 2, 0, 180);

        // Expressive eyes
        int er = Math.max(1, r / 6);
        g.setColor(0x161622);
        g.fillArc(cx - fr / 2 - er, cy - er / 2, er * 2, er * 2 + 1, 0, 360);
        g.fillArc(cx + fr / 2 - er, cy - er / 2, er * 2, er * 2 + 1, 0, 360);
    }

    private void drawOutlinedText(Graphics g, String s, int x, int y, int fg, int bg, Font f, int anchor) {
        g.setFont(f);
        g.setColor(bg);
        g.drawString(s, x - 1, y, anchor);
        g.drawString(s, x + 1, y, anchor);
        g.drawString(s, x, y - 1, anchor);
        g.drawString(s, x, y + 1, anchor);
        g.setColor(fg);
        g.drawString(s, x, y, anchor);
    }

    // ==================== PERSISTENCE (RecordStore) ====================

    public void saveProgress() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RS_NAME, true);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(baos);
            dos.writeInt(trophies);
            dos.writeInt(wins);
            dos.writeInt(selectedBrawler);
            dos.writeInt(selectedMode);
            dos.writeBoolean(soundOn);
            byte[] data = baos.toByteArray();
            if (rs.getNumRecords() == 0) rs.addRecord(data, 0, data.length);
            else rs.setRecord(1, data, 0, data.length);
        } catch (Exception e) {
        } finally {
            try { if (rs != null) rs.closeRecordStore(); } catch (Exception e) {}
        }
    }

    private void loadProgress() {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(RS_NAME, true);
            if (rs.getNumRecords() > 0) {
                byte[] data = rs.getRecord(1);
                DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
                trophies = dis.readInt();
                wins = dis.readInt();
                selectedBrawler = dis.readInt() % BrawlerData.COUNT;
                selectedMode = dis.readInt() % 5;
                soundOn = dis.readBoolean();
            }
        } catch (Exception e) {
        } finally {
            try { if (rs != null) rs.closeRecordStore(); } catch (Exception e) {}
        }
    }
}
