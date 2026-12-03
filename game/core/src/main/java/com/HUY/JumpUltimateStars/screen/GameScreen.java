package com.HUY.JumpUltimateStars.screen;

import com.HUY.JumpUltimateStars.account.AuthClient;
import com.HUY.JumpUltimateStars.character.CharacterData;
import com.HUY.JumpUltimateStars.character.CharacterRegistry;
import com.HUY.JumpUltimateStars.character.Fighter;
import com.HUY.JumpUltimateStars.character.animation.CharacterAnimationManager;
import com.HUY.JumpUltimateStars.character.stats.CharacterStats;
import com.HUY.JumpUltimateStars.effect.Effect;
import com.HUY.JumpUltimateStars.hethong.BotController;
import com.HUY.JumpUltimateStars.hethong.FightCamera;
import com.HUY.JumpUltimateStars.hethong.MainGame;
import com.HUY.JumpUltimateStars.hethong.PlayerController;
import com.HUY.JumpUltimateStars.map.MapData;
import com.HUY.JumpUltimateStars.map.MapInfo;
import com.HUY.JumpUltimateStars.map.MapRegistry;
import com.HUY.JumpUltimateStars.ui.HUD;
import com.HUY.JumpUltimateStars.ui.HitCounter;
import com.HUY.JumpUltimateStars.ui.RoundManager;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.ScreenUtils;

/**
 * Màn hình trận đấu. Chỉ điều phối: tạo map + 2 Fighter + camera + HUD + RoundManager,
 * mỗi frame update rồi vẽ.
 *
 * CÁC CHẾ ĐỘ:
 *  - PVP:      2 người chơi thật.
 *  - PVE:      P1 là người, P2 là BotController (tự đánh).
 *  - TRAINING: 2 người chơi thật, hp / energy tự hồi đầy sau TRAINING_REFILL_DELAY giây,
 *              không có K.O nên không kết thúc round.
 *  - ENDLESS:  như PVE, nhưng đối thủ + map random mỗi trận. Hết trận hiện EndlessPanel:
 *              thắng thì chọn tiếp tục (sang trận mới, cộng dồn điểm) hoặc bỏ cuộc,
 *              thua thì chỉ có quay lại. Điểm mỗi trận thắng = số máu còn lại của P1.
 *
 * Tài nguyên tạo trong show() và PHẢI dispose() trong dispose().
 */
public class GameScreen implements Screen {

    private static final String P1_MARKER_PATH = "HUD/1P.png";
    private static final String P2_MARKER_PATH = "HUD/2P.png";

    // Hiệu ứng tối khi ultimate
    private static final float DARK_MAX_ALPHA = 0.8f;
    private static final float DARK_FADE_SPEED = 4f;

    // Luyện tập: yên bao lâu thì tự hồi đầy (giây)
    private static final float TRAINING_REFILL_DELAY = 0.5f;

    private final MainGame game;
    private final CharacterSelectScreen.Mode mode;
    private final String baseP1Id;   // nhân vật P1 lúc chọn (chưa tiến hoá), dùng cho trận vô tận kế tiếp
    private String p1Id;
    private String p2Id;
    private final MapData map;

    private FightCamera fightCam;
    private SpriteBatch batch;
    private ShapeRenderer shapeRenderer;
    private CharacterAnimationManager animManager;
    private HUD hud;
    private RoundManager rounds;
    private HitCounter hitCounter;

    private Fighter fighter1;
    private Fighter fighter2;

    // Bot điều khiển P2, chỉ khác null ở chế độ PVE / ENDLESS
    private BotController bot;

    private float worldW, worldH;

    // Hiệu ứng tối
    private float darkTimer;
    private Fighter darkCaster;
    private float dimAlpha;
    private boolean ult1Was, ult2Was;

    // Luyện tập: theo dõi để biết khi nào "yên" (index 0 = P1, 1 = P2)
    private final float[] hpTimer = new float[2];
    private final float[] energyTimer = new float[2];
    private final int[] lastHp = new int[2];
    private final float[] lastEnergy = new float[2];

    // Vô tận
    private int endlessScore;          // điểm cộng dồn theo từng round thắng
    private EndlessPanel panel;        // khác null khi đã hết trận vô tận

    private final int towerLevel;

    public GameScreen(MainGame game, CharacterSelectScreen.Mode mode,
                      String p1Id, String p2Id, MapInfo mapInfo) {
        this(game, mode, p1Id, p2Id, mapInfo, 0, 0);
    }

    public GameScreen(MainGame game, CharacterSelectScreen.Mode mode,
                      String p1Id, String p2Id, MapInfo mapInfo, int endlessScore) {
        this(game, mode, p1Id, p2Id, mapInfo, endlessScore, 0);
    }

    public GameScreen(MainGame game, CharacterSelectScreen.Mode mode,
                      String p1Id, String p2Id, MapInfo mapInfo, int endlessScore, int towerLevel) {
        this.game = game;
        this.mode = mode;
        this.baseP1Id = p1Id;
        this.p1Id = p1Id;
        this.p2Id = p2Id;
        this.map = new MapData(mapInfo);
        this.endlessScore = endlessScore;
        this.towerLevel = towerLevel;
    }

    /** Trận vượt ải: map random, P2 là boss của ải. */
    public static GameScreen towerMatch(MainGame game, String p1Id, int level) {
        MapInfo mapInfo = MapRegistry.ALL.get(MathUtils.random(MapRegistry.ALL.size() - 1));
        return new GameScreen(game, CharacterSelectScreen.Mode.TOWER,
            p1Id, TowerScreen.BOSSES[level], mapInfo, 0, level);
    }

    /** Tạo 1 trận vô tận: đối thủ và map random, P1 luôn là nhân vật gốc p1Id. */
    public static GameScreen endlessMatch(MainGame game, String p1Id, int score) {
        MapInfo mapInfo = MapRegistry.ALL.get(MathUtils.random(MapRegistry.ALL.size() - 1));
        return new GameScreen(game, CharacterSelectScreen.Mode.ENDLESS,
            p1Id, CharacterRegistry.ALL.get(MathUtils.random(CharacterRegistry.ALL.size() - 1)).id,
            mapInfo, score);
    }

    @Override
    public void show() {
        batch = new SpriteBatch();
        shapeRenderer = new ShapeRenderer();
        animManager = new CharacterAnimationManager();

        map.load();
        worldW = map.getWorldWidth();
        worldH = map.getWorldHeight();

        fightCam = new FightCamera(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), worldW, worldH);
        createFighters();
        fightCam.snapTo(fighter1, fighter2);

        hud = new HUD(p1Id, p2Id,
            findData(p1Id).avatar,
            p2Id != null ? findData(p2Id).avatar : null);
        hud.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        if (mode == CharacterSelectScreen.Mode.ENDLESS) hud.setScore(endlessScore);

        rounds = new RoundManager();
        rounds.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());

        hitCounter = new HitCounter();
        hitCounter.resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
    }

    /** Tạo (hoặc tạo lại) 2 fighter với máu đầy, đúng chỗ xuất phát. */
    private void createFighters() {
        if (fighter1 != null) fighter1.dispose();
        if (fighter2 != null) fighter2.dispose();
        bot = null;

        fighter1 = new Fighter(animManager, p1Id, PlayerController.p1(), map.getP1SpawnX(), false);
        fighter1.setMap(map);
        fighter1.setGroundY(map.getGroundY());
        fighter1.setMarker(P1_MARKER_PATH);

        if (p2Id != null) {
            // PVE / ENDLESS: P2 do bot điều khiển. Còn lại: người chơi thật
            PlayerController c2;
            if (mode == CharacterSelectScreen.Mode.PVE || mode == CharacterSelectScreen.Mode.ENDLESS || mode == CharacterSelectScreen.Mode.TOWER) {
                bot = new BotController(BotController.Difficulty.HARD);
                c2 = bot;
            } else {
                c2 = PlayerController.p2();
            }

            fighter2 = new Fighter(animManager, p2Id, c2, map.getP2SpawnX(), true);
            fighter2.setMap(map);
            fighter2.setGroundY(map.getGroundY());
            fighter2.setMarker(P2_MARKER_PATH);

            fighter1.setOpponent(fighter2);
            fighter2.setOpponent(fighter1);

            if (bot != null) {
                bot.setSelf(fighter2);
                bot.setTarget(fighter1);
                bot.setMap(map);
            }
        }

        // Reset hiệu ứng tối
        darkTimer = 0f;
        dimAlpha = 0f;
        darkCaster = null;
        ult1Was = false;
        ult2Was = false;

        // Reset theo dõi luyện tập
        for (int i = 0; i < 2; i++) {
            hpTimer[i] = 0f;
            energyTimer[i] = 0f;
            lastHp[i] = -1;
            lastEnergy[i] = -1f;
        }

        if (hitCounter != null) hitCounter.reset();
    }

    /** Sang round mới: tạo lại fighter nhưng giữ nguyên energy của 2 bên. */
    private void startNextRound() {
        float e1 = fighter1.getEnergy();
        float e2 = fighter2 != null ? fighter2.getEnergy() : 0f;

        createFighters();
        fighter1.addEnergy(e1);
        if (fighter2 != null) fighter2.addEnergy(e2);

        fightCam.clearFocus();
        fightCam.snapTo(fighter1, fighter2);
    }

    /** Giữ dạng hiện tại khi tạo Fighter mới ở round tiếp theo và đồng bộ HUD. */
    private void syncCharacterForms() {
        String currentP1Id = fighter1.getCharId();
        if (!p1Id.equals(currentP1Id)) {
            p1Id = currentP1Id;
            hud.setP1Character(p1Id, findData(p1Id).avatar);
        }

        if (fighter2 != null) {
            String currentP2Id = fighter2.getCharId();
            if (!p2Id.equals(currentP2Id)) {
                p2Id = currentP2Id;
                hud.setP2Character(p2Id, findData(p2Id).avatar);
            }
        }
    }

    private static CharacterData findData(String id) {
        for (CharacterData d : CharacterRegistry.ALL) {
            if (d.id.equals(id)) return d;
        }
        throw new IllegalArgumentException("Không có nhân vật: " + id);
    }

    private static void applyEffectHits(Fighter attacker, Fighter target) {
        Array<Effect> effects = attacker.getEffects();
        for (int i = 0; i < effects.size; i++) {
            if (target.isInvulnerable()) continue;

            Effect e = effects.get(i);
            int dmg = e.checkHit(target.getHurtbox());
            if (dmg > 0) {
                target.takeDamage(dmg, attacker.getCenterX(), e.isKnockdown());
                attacker.addEnergy(e.getEnergy());
                attacker.addHitCount();
            }
        }
    }

    private void startDark(Fighter f) {
        if (darkTimer > 0f) return;
        float t = f.getUltimateDarkTime();
        if (t > 0f) {
            darkTimer = t;
            darkCaster = f;
        }
    }

    /** Luyện tập: mất máu / dùng energy xong, yên TRAINING_REFILL_DELAY giây thì tự đầy lại. */
    private void trainingRefill(Fighter f, int i, float delta) {
        float maxEnergy = CharacterStats.ENERGY_PER_BAR * CharacterStats.MAX_ENERGY_BARS;

        // Máu
        if (f.getHp() < f.getMaxHp()) {
            if (f.getHp() != lastHp[i]) hpTimer[i] = 0f;   // vừa đổi -> đếm lại từ đầu
            hpTimer[i] += delta;
            if (hpTimer[i] >= TRAINING_REFILL_DELAY) f.restoreHp();
        } else {
            hpTimer[i] = 0f;
        }
        lastHp[i] = f.getHp();

        // Energy
        if (f.getEnergy() < maxEnergy) {
            if (f.getEnergy() != lastEnergy[i]) energyTimer[i] = 0f;
            energyTimer[i] += delta;
            if (energyTimer[i] >= TRAINING_REFILL_DELAY) f.addEnergy(maxEnergy);   // addEnergy tự kẹp max
        } else {
            energyTimer[i] = 0f;
        }
        lastEnergy[i] = f.getEnergy();
    }

    /** Hai nhân vật không được chồng lên nhau. Nhảy qua đầu hoặc lướt thì qua được. */
    private void separateFighters() {
        if (fighter2 == null) return;
        if (fighter1.isPhasing() || fighter2.isPhasing()) return;

        // Khác độ cao (nhảy qua đầu) thì không chặn
        if (Math.abs(fighter1.getFeetY() - fighter2.getFeetY()) >= fighter1.getBodyHeight()) return;

        float dx = fighter2.getCenterX() - fighter1.getCenterX();
        float overlap = (fighter1.getBodyWidth() + fighter2.getBodyWidth()) / 2f - Math.abs(dx);
        if (overlap <= 0f) return;

        float dir = dx >= 0f ? 1f : -1f;   // hướng từ P1 sang P2
        fighter1.pushX(-dir * overlap / 2f);
        fighter2.pushX(dir * overlap / 2f);
    }

    /* ========================= VÔ TẬN ========================= */

    /** Hết trận vô tận: mở bảng kết quả. Điểm round đã được cộng ngay khi P1 thắng round. */
    private void openEndlessPanel() {
        boolean won = rounds.isWinnerP1();
        hud.setScore(endlessScore);
        panel = new EndlessPanel(won, endlessScore);
    }

    /** Cộng điểm vô tận ngay khi kết thúc một round P1 thắng. */
    private void addEndlessRoundScore() {
        if (mode == CharacterSelectScreen.Mode.ENDLESS) {
            endlessScore += Math.max(0, (int) fighter1.getHp());
            hud.setScore(endlessScore);
        }
    }

    /** Bỏ cuộc hoặc thua: lưu điểm. Cập nhật máy khách ngay, rồi gửi lên backend. */
    private void saveEndlessScore() {
        if (endlessScore > game.getMaxScore()) game.setMaxScore(endlessScore);

        String user = game.getLoggedInUser();
        if (user == null) return;
        new AuthClient().submitScore(user, endlessScore, new AuthClient.Callback() {
            @Override public void onSuccess(JsonValue body) {}
            @Override public void onError(String message) {
                System.out.println("Không lưu được điểm lên máy chủ: " + message);
            }
        });
    }

    /** Thắng ải: cập nhật máy khách ngay, rồi gửi lên backend. */
    private void saveTowerProgress() {
        int cleared = towerLevel + 1;   // số ải đã vượt
        if (cleared <= game.getMaxTower()) return;
        game.setMaxTower(cleared);

        String user = game.getLoggedInUser();
        if (user == null) return;
        new AuthClient().submitTower(user, cleared, new AuthClient.Callback() {
            @Override public void onSuccess(JsonValue body) {}
            @Override public void onError(String message) {
                System.out.println("Không lưu được tiến độ ải: " + message);
            }
        });
    }

    @Override
    public void render(float delta) {
        // --- Luồng round ---
        if (fighter2 != null) {
            Fighter winner = rounds.isWinnerP1() ? fighter1 : fighter2;
            rounds.setWinnerStatus(winner.isReadyForWinPose(), winner.isWinPoseDone());
        }

        rounds.update(delta);
        if (rounds.isMatchOver()) {
            if (mode != CharacterSelectScreen.Mode.ENDLESS) {
                if (mode == CharacterSelectScreen.Mode.TOWER && rounds.isWinnerP1()) saveTowerProgress();
                game.setScreen(new MainScreen(game));
                dispose();
                return;
            }
            // Vô tận: dừng lại ở đoạn winner, hiện bảng kết quả (cảnh vẫn tiếp tục vẽ bên dưới)
            if (panel == null) openEndlessPanel();
        }
        if (rounds.consumeNextRound()) startNextRound();

        if (rounds.consumeWinPose() && fighter2 != null) {
            (rounds.isWinnerP1() ? fighter1 : fighter2).playWinPose();
        }

        // Chưa PLAYING thì khóa phím của cả 2 (bot cũng bị khóa vì Fighter bỏ qua input)
        boolean locked = !rounds.isPlaying();
        fighter1.setInputLocked(locked);
        if (fighter2 != null) fighter2.setInputLocked(locked);

        // --- Hiệu ứng tối khi ultimate ---
        boolean ultimateDark = darkTimer > 0f;
        if (ultimateDark) {
            darkTimer -= delta;
            if (darkCaster != null && !darkCaster.isUsingUltimate() && !darkCaster.isTransforming()) {
                darkTimer = 0f;
            }
            ultimateDark = darkTimer > 0f;
        }
        fighter1.setUltimateDark(ultimateDark);
        if (fighter2 != null) fighter2.setUltimateDark(ultimateDark);

        // --- Bot quyết định TRƯỚC khi fighter update ---
        if (bot != null) bot.update(delta);

        // --- Cập nhật ---
        boolean transform1 = fighter1.isTransforming();
        boolean transform2 = fighter2 != null && fighter2.isTransforming();
        boolean dark = ultimateDark || transform1 || transform2;
        if (!dark || darkCaster == fighter1 || transform1) fighter1.update(delta, worldW);
        if (fighter2 != null && (!dark || darkCaster == fighter2 || transform2)) {
            fighter2.update(delta, worldW);
        }
        separateFighters();   // Fighter update xong mới biết vị trí cuối -> tách nhau ra
        syncCharacterForms();

        // Phát hiện ai vừa bắt đầu ultimate
        boolean u1 = fighter1.isUsingUltimate();
        if (u1 && !ult1Was) startDark(fighter1);
        ult1Was = u1;
        if (fighter2 != null) {
            boolean u2 = fighter2.isUsingUltimate();
            if (u2 && !ult2Was) startDark(fighter2);
            ult2Was = u2;
        }

        if (fighter1.isTransforming()) darkCaster = fighter1;
        else if (fighter2 != null && fighter2.isTransforming()) darkCaster = fighter2;
        dark = darkTimer > 0f || fighter1.isTransforming()
            || (fighter2 != null && fighter2.isTransforming());
        dimAlpha = dark ? Math.min(dimAlpha + DARK_FADE_SPEED * delta, DARK_MAX_ALPHA)
            : Math.max(dimAlpha - DARK_FADE_SPEED * delta, 0f);

        boolean training = mode == CharacterSelectScreen.Mode.TRAINING;

        // Va chạm effect, hồi đầy (luyện tập), K.O, rồi đẩy máu + energy lên HUD
        if (fighter2 != null) {
            if (!dark && rounds.isPlaying()) {
                applyEffectHits(fighter1, fighter2);
                applyEffectHits(fighter2, fighter1);
            }

            if (training) {
                trainingRefill(fighter1, 0, delta);
                trainingRefill(fighter2, 1, delta);
            }

            // Luyện tập thì không có K.O
            if (rounds.isPlaying() && !training) {
                if (fighter1.getHp() <= 0) {
                    fighter1.knockOut();
                    rounds.onKnockout(true);
                } else if (fighter2.getHp() <= 0) {
                    fighter2.knockOut();
                    rounds.onKnockout(false);
                    addEndlessRoundScore();
                }
            }
            hud.setP2Hp(fighter2.getHp());
            hud.setP2Energy(fighter2.getEnergy());
        }
        hud.setP1Hp(fighter1.getHp());
        hud.setP1Energy(fighter1.getEnergy());
        hud.setP1Wins(rounds.getP1Wins());
        hud.setP2Wins(rounds.getP2Wins());
        hud.update(delta);
        hitCounter.update(fighter1.getHitsDealt(), fighter2 != null ? fighter2.getHitsDealt() : 0, delta);

        // Camera
        if (rounds.isZoomPhase() && fighter2 != null) {
            fightCam.setFocus(rounds.isWinnerP1() ? fighter1 : fighter2);
        } else if (fighter1.isTransforming()) {
            fightCam.setFocus(fighter1);
        } else if (fighter2 != null && fighter2.isTransforming()) {
            fightCam.setFocus(fighter2);
        } else {
            fightCam.clearFocus();
        }
        fightCam.update(delta, fighter1, fighter2);

        // --- Vẽ ---
        OrthographicCamera camera = fightCam.getCamera();

        if (MapData.DEBUG_PLATFORMS && Gdx.input.justTouched()) {
            Vector3 v = camera.unproject(new Vector3(Gdx.input.getX(), Gdx.input.getY(), 0f));
            float[] px = map.worldToImagePixel(v.x, v.y);
            System.out.println("Pixel ảnh: x = " + Math.round(px[0]) + ", y(từ dưới lên) = " + Math.round(px[1]));
        }

        ScreenUtils.clear(0f, 0f, 0f, 1f);
        batch.setProjectionMatrix(camera.combined);
        shapeRenderer.setProjectionMatrix(camera.combined);

        batch.begin();
        map.renderBg(batch);
        map.renderMap(batch);
        batch.end();

        shapeRenderer.begin(ShapeType.Filled);
        map.renderPlaceholder(shapeRenderer);
        shapeRenderer.end();

        if (dimAlpha > 0f) {
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapeRenderer.begin(ShapeType.Filled);
            shapeRenderer.setColor(0f, 0f, 0f, dimAlpha);
            shapeRenderer.rect(0f, 0f, worldW, worldH);
            shapeRenderer.end();
        }

        batch.begin();
        fighter1.draw(batch);
        if (fighter2 != null) fighter2.draw(batch);
        fighter1.drawMarker(batch);
        if (fighter2 != null) fighter2.drawMarker(batch);
        fighter1.drawEffects(batch);
        if (fighter2 != null) fighter2.drawEffects(batch);
        map.renderFront(batch);
        batch.end();

        if (rounds.isHudVisible()) {
            hud.render(batch);
            hitCounter.render(batch);
        }
        rounds.render(batch);

        // Bảng kết quả vô tận vẽ trên cùng
        if (panel != null) {
            panel.render(batch);
            EndlessPanel.Choice choice = panel.update(delta);
            if (choice == EndlessPanel.Choice.CONTINUE) {
                // Trận mới: đối thủ + map random lại, P1 về nhân vật gốc (chưa tiến hoá)
                game.setScreen(endlessMatch(game, baseP1Id, endlessScore));
                dispose();
            } else if (choice == EndlessPanel.Choice.QUIT) {
                saveEndlessScore();
                game.setScreen(new MainScreen(game));
                dispose();
            }
        }
    }

    @Override
    public void resize(int width, int height) {
        fightCam.resize(width, height);
        hud.resize(width, height);
        rounds.resize(width, height);
        hitCounter.resize(width, height);
    }

    @Override public void pause() {}
    @Override public void resume() {}
    @Override public void hide() {}

    @Override
    public void dispose() {
        batch.dispose();
        shapeRenderer.dispose();
        animManager.dispose();
        fighter1.dispose();
        if (fighter2 != null) fighter2.dispose();
        map.dispose();
        hud.dispose();
        rounds.dispose();
        hitCounter.dispose();
        if (panel != null) panel.dispose();
    }
}
