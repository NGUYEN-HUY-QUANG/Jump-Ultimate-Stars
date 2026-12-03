package com.HUY.JumpUltimateStars.ui;

import com.HUY.JumpUltimateStars.character.stats.CharacterStats;
import com.HUY.JumpUltimateStars.character.stats.CharacterStatsRegistry;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.IntArray;

/**
 * HUD hàng trên cùng của trận đấu, vẽ theo toạ độ MÀN HÌNH (không theo camera thế giới).
 *
 * Bố cục từ trái sang phải (P2 là bản lật ngược của P1):
 *
 *   [khung+avatar P1][ hp_bar P1 ][ time_bar ][ hp_bar P2 ][khung+avatar P2]
 *
 * Thanh máu gồm 2 rect nằm dưới hp_bar.png (hp_bar.png và khung đè lên):
 *   - rect ĐỎ  : dài tới mức "máu trễ" (trail), tụt dần về máu thật sau TRAIL_DELAY giây
 *   - rect XANH: dài tới máu thật, vẽ đè lên đỏ (phần đỏ lộ ra = máu vừa mất)
 * Số máu còn lại nằm sát mép phải của thanh P1 (trừ HP_TEXT_PAD), P2 đối xứng (mép trái).
 * Ngay dưới số máu là các viên ngọc thắng round (win.png): P1 từ phải sang trái, P2 từ trái sang phải.
 *
 * Góc dưới màn hình: energy của mỗi bên. Rect màu nằm dưới energy_bar.png, 3 lớp xanh dương -> vàng -> đỏ
 * chồng lên nhau, đầy cả 3 thì nhấp nháy 3 màu. Ô icon ghi số thanh đã đầy (0..3).
 *
 * Cách dùng trong GameScreen:
 *   show():    hud = new HUD(p1Id, p2Id, p1Avatar, p2Avatar); hud.resize(w, h);
 *   render():  hud.update(delta); ... vẽ SAU CÙNG: hud.render(batch);
 *   resize():  hud.resize(width, height);
 *   dispose(): hud.dispose();
 *   Khi máu / energy / số trận thắng đổi: setP1Hp / setP2Hp / setP1Energy / setP2Energy / setP1Wins / setP2Wins
 */
public class HUD {

    // ===================== ĐƯỜNG DẪN =====================

    private static final String FRAME_PATH = "HUD/avatar.png";
    private static final String HP_BAR_PATH = "HUD/hp_bar.png";
    private static final String TIME_BAR_PATH = "HUD/time_bar.png";
    private static final String TIME_OVERLAY_PATH = "HUD/time.png";
    private static final String ENERGY_ICON_PATH = "HUD/energy.png";
    private static final String ENERGY_BAR_PATH = "HUD/energy_bar.png";
    private static final String WIN_PATH = "HUD/win.png";

    // ===================== BỐ CỤC CHUNG =====================

    private static final float WIDTH_RATIO = 1f;
    private static final float MARGIN_X = 8f;
    private static final float MARGIN_TOP = 8f;
    private static final float MAX_HEIGHT_RATIO = 0.16f;
    private static final float HUD_SCALE_MULT = 1.2f;

    // ===================== CHỈNH THANH MÁU & time.png =====================

    private static final float HP_STRETCH_X = 1f;

    private static final float FRAME_OFFSET_X = 0f;
    private static final float FRAME_OFFSET_Y = 0f;

    private static final float HP_OFFSET_X = 0f;
    private static final float HP_OFFSET_Y = -5f;

    private static final float TIME_OFFSET_X = 0f;
    private static final float TIME_OFFSET_Y = -5f;

    private static final float TIME_OVERLAY_OFFSET_X = 0f;
    private static final float TIME_OVERLAY_OFFSET_Y = 0f;

    // ===================== MÁU (2 RECT + SỐ) =====================

    private static final Color HP_FILL_COLOR = new Color(0.2f, 0.8f, 0.2f, 1f);    // xanh: máu thật
    private static final Color HP_TRAIL_COLOR = new Color(0.85f, 0.15f, 0.15f, 1f); // đỏ: máu vừa mất

    /** Chờ bao lâu sau lần dính dame cuối thì đỏ bắt đầu tụt (giây). */
    private static final float TRAIL_DELAY = 0.4f;
    /** Tốc độ đỏ tụt, tính theo % maxHp mỗi giây (1 = hết cả thanh trong 1s). */
    private static final float TRAIL_SPEED = 0.8f;

    /** Số máu cách mép (pixel màn hình): P1 cách mép phải của thanh, P2 cách mép trái. */
    private static final float HP_TEXT_PAD = 20f;
    /** Chiều cao chữ so với chiều cao thanh máu (0.4 = 40%). */
    private static final float HP_TEXT_RATIO = 0.4f;

    // ===================== NGỌC THẮNG ROUND =====================

    /** Chiều cao viên ngọc so với chiều cao thanh máu. */
    private static final float WIN_ICON_RATIO = 0.6f;
    /** Khoảng cách từ đáy thanh máu xuống viên ngọc (pixel màn hình). */
    private static final float WIN_GAP = 2f;
    /** Khoảng cách giữa 2 viên ngọc (pixel màn hình). */
    private static final float WIN_SPACING = 4f;

    // ===================== SCORE (chỉ chế độ Vô tận) =====================
    private static final String SCORE_PATH = "HUD/score.png";
    private static final float SCORE_ICON_RATIO = 0.4f;  // chiều cao chữ score so với thanh máu
    private static final float SCORE_GAP = 2f;           // cách mép trên thanh máu
    private static final float SCORE_PAD_X = 4f;         // cách mép trái thanh máu
    private static final float SCORE_TEXT_GAP = 8f;      // cách giữa chữ score và số điểm

    // ===================== ENERGY (góc dưới) =====================

    private static final float ENERGY_MARGIN = 12f;
    /** Rút ngắn rect màu energy so với energy_bar.png (pixel màn hình). */
    private static final float ENERGY_TRIM = 24f;

    /** Màu thanh 1, 2, 3 (cũng là thứ tự nhấp nháy khi đầy cả 3). */
    private static final Color[] ENERGY_COLORS = {
        new Color(0.2f, 0.5f, 1f, 1f),      // xanh dương
        new Color(1f, 0.85f, 0.1f, 1f),     // vàng
        new Color(0.9f, 0.15f, 0.15f, 1f)   // đỏ
    };
    /** Khi đầy cả 3 thanh: đổi màu mỗi bao nhiêu giây. */
    private static final float ENERGY_FLASH_INTERVAL = 0.12f;

    // ===================== DỮ LIỆU =====================

    private final Texture frameTex;
    private final Texture hpTex;
    private final Texture timeTex;
    private final Texture timeOverlayTex;
    private final Texture energyIconTex;
    private final Texture energyBarTex;
    private final Texture winTex;
    private final Texture whitePx;      // 1 pixel trắng để vẽ rect
    private final Texture scoreTex;
    private boolean showScore;
    private int score;
    private float scoreX, scoreY, scoreW, scoreH;
    private Texture avatar1;
    private Texture avatar2;      // null khi chơi 1 người

    private final BitmapFont font = new BitmapFont();
    private final GlyphLayout glyph = new GlyphLayout();

    private float maxHp1;
    private float maxHp2;
    private float hp1;
    private float hp2;
    private float trail1, trail2;           // máu trễ (đơn vị HP)
    private float trailTimer1, trailTimer2; // đồng hồ chờ trước khi đỏ tụt

    private float energy1, energy2;
    private float flashTime;                // đồng hồ nhấp nháy energy

    private int wins1, wins2;               // số round đã thắng

    private final OrthographicCamera camera = new OrthographicCamera();

    private float frameW, frameH, hpW, hpH, timeW, timeH;
    private float overlayW, overlayH;
    private float frameY, hpY, timeY, overlayY;
    private float p1FrameX, p1BarX, timeX, p2BarX, p2FrameX, overlayX;

    // Energy
    private float eIconW, eIconH, eBarW, eBarH, eIconY, eBarY;
    private float p1EIconX, p1EBarX, p2EIconX, p2EBarX;

    public HUD(String p1Id, String p2Id, TextureRegion p1Avatar, TextureRegion p2Avatar) {
        frameTex = new Texture(Gdx.files.internal(FRAME_PATH));
        frameTex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        hpTex = new Texture(Gdx.files.internal(HP_BAR_PATH));
        timeTex = new Texture(Gdx.files.internal(TIME_BAR_PATH));
        timeOverlayTex = new Texture(Gdx.files.internal(TIME_OVERLAY_PATH));
        energyIconTex = new Texture(Gdx.files.internal(ENERGY_ICON_PATH));
        energyIconTex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        energyBarTex = new Texture(Gdx.files.internal(ENERGY_BAR_PATH));
        winTex = new Texture(Gdx.files.internal(WIN_PATH));
        scoreTex = new Texture(Gdx.files.internal(SCORE_PATH));

        Pixmap px = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        px.setColor(Color.WHITE);
        px.fill();
        whitePx = new Texture(px);
        px.dispose();

        FileHandle frameFile = Gdx.files.internal(FRAME_PATH);
        avatar1 = buildAvatar(frameFile, p1Avatar, false);
        avatar2 = p2Id != null ? buildAvatar(frameFile, p2Avatar, true) : null;

        maxHp1 = CharacterStatsRegistry.get(p1Id).maxHp;
        maxHp2 = p2Id != null ? CharacterStatsRegistry.get(p2Id).maxHp : 1f;
        hp1 = maxHp1;
        hp2 = maxHp2;
        trail1 = hp1;
        trail2 = hp2;
    }

    // ===================== API =====================

    /** Đặt máu hiện tại của P1 (tự kẹp trong 0..maxHp). */
    public void setP1Hp(float hp) {
        float nh = MathUtils.clamp(hp, 0f, maxHp1);
        if (nh < hp1) trailTimer1 = TRAIL_DELAY;   // vừa dính dame -> reset chờ
        if (nh > trail1) trail1 = nh;              // hồi máu: kéo đỏ lên theo
        hp1 = nh;
    }

    /** Đặt máu hiện tại của P2 (tự kẹp trong 0..maxHp). */
    public void setP2Hp(float hp) {
        float nh = MathUtils.clamp(hp, 0f, maxHp2);
        if (nh < hp2) trailTimer2 = TRAIL_DELAY;
        if (nh > trail2) trail2 = nh;
        hp2 = nh;
    }

    /** Đặt energy hiện tại (0 .. ENERGY_PER_BAR * MAX_ENERGY_BARS). */
    public void setP1Energy(float e) { energy1 = e; }
    public void setP2Energy(float e) { energy2 = e; }

    /** Cập nhật ảnh đại diện và máu tối đa khi nhân vật đổi dạng. */
    public void setP1Character(String charId, TextureRegion avatar) {
        Texture nextAvatar = buildAvatar(Gdx.files.internal(FRAME_PATH), avatar, false);
        avatar1.dispose();
        avatar1 = nextAvatar;
        maxHp1 = CharacterStatsRegistry.get(charId).maxHp;
        hp1 = Math.min(hp1, maxHp1);
        trail1 = Math.max(hp1, Math.min(trail1, maxHp1));
    }

    /** Cập nhật ảnh đại diện và máu tối đa khi nhân vật đổi dạng. */
    public void setP2Character(String charId, TextureRegion avatar) {
        if (avatar2 == null) return;
        Texture nextAvatar = buildAvatar(Gdx.files.internal(FRAME_PATH), avatar, true);
        avatar2.dispose();
        avatar2 = nextAvatar;
        maxHp2 = CharacterStatsRegistry.get(charId).maxHp;
        hp2 = Math.min(hp2, maxHp2);
        trail2 = Math.max(hp2, Math.min(trail2, maxHp2));
    }

    /** Đặt số round đã thắng (số viên ngọc hiện ra). */
    public void setP1Wins(int w) { wins1 = w; }
    public void setP2Wins(int w) { wins2 = w; }

    /** Bật hiển thị điểm vô tận (chỉ P1) và đặt số điểm. */
    public void setScore(int s) { showScore = true; score = s; }

    /** Gọi mỗi frame (trước render) để rect đỏ tụt dần về máu thật và energy nhấp nháy. */
    public void update(float delta) {
        flashTime += delta;
        trailTimer1 -= delta;
        if (trailTimer1 <= 0f && trail1 > hp1) {
            trail1 = Math.max(hp1, trail1 - TRAIL_SPEED * maxHp1 * delta);
        }
        trailTimer2 -= delta;
        if (trailTimer2 <= 0f && trail2 > hp2) {
            trail2 = Math.max(hp2, trail2 - TRAIL_SPEED * maxHp2 * delta);
        }
    }

    /** Gọi khi cửa sổ đổi kích thước (và 1 lần trong show()). */
    public void resize(int width, int height) {
        camera.setToOrtho(false, width, height);
        layout(width, height);
    }

    private void drawScore(SpriteBatch batch) {
        batch.setColor(Color.WHITE);
        batch.draw(scoreTex, scoreX, scoreY, scoreW, scoreH);
        glyph.setText(font, String.valueOf(score));
        font.setColor(Color.WHITE);
        font.draw(batch, glyph, scoreX + scoreW + SCORE_TEXT_GAP, scoreY + (scoreH + glyph.height) / 2f);
    }

    /** Vẽ HUD. Tự begin/end batch và tự đặt projection theo màn hình. */
    public void render(SpriteBatch batch) {
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        batch.setColor(Color.WHITE);

        drawSide(batch, avatar1, p1FrameX, p1BarX, false, hp1, trail1, maxHp1, wins1);
        if (avatar2 != null) drawSide(batch, avatar2, p2FrameX, p2BarX, true, hp2, trail2, maxHp2, wins2);
        if (showScore) drawScore(batch);

        batch.draw(timeTex, timeX, timeY, timeW, timeH);
        batch.draw(timeOverlayTex, overlayX, overlayY, overlayW, overlayH);

        drawEnergy(batch, p1EIconX, p1EBarX, false, energy1);
        if (avatar2 != null) drawEnergy(batch, p2EIconX, p2EBarX, true, energy2);

        batch.setColor(Color.WHITE);
        batch.end();
    }

    public void dispose() {
        frameTex.dispose();
        hpTex.dispose();
        timeTex.dispose();
        timeOverlayTex.dispose();
        energyIconTex.dispose();
        energyBarTex.dispose();
        winTex.dispose();
        whitePx.dispose();
        font.dispose();
        avatar1.dispose();
        if (avatar2 != null) avatar2.dispose();
        scoreTex.dispose();
    }

    // ===================== BỐ CỤC =====================

    private void layout(int screenW, int screenH) {
        float fw = frameTex.getWidth(), fh = frameTex.getHeight();
        float hw = hpTex.getWidth() * HP_STRETCH_X, hh = hpTex.getHeight();
        float tw = timeTex.getWidth(), th = timeTex.getHeight();

        float totalW = 2f * (fw + hw) + tw;
        float maxH = Math.max(fh, Math.max(hh, th));

        float scale = Math.min(
            (screenW - 2f * MARGIN_X) / totalW,
            screenH * MAX_HEIGHT_RATIO / maxH
        );

        scale = Math.min(scale * HUD_SCALE_MULT, scale);

        frameW = fw * scale; frameH = fh * scale;
        hpW = hw * scale;    hpH = hh * scale;
        timeW = tw * scale;  timeH = th * scale;
        overlayW = timeOverlayTex.getWidth() * scale;
        overlayH = timeOverlayTex.getHeight() * scale;

        float rowH = maxH * scale;
        float rowY = screenH - MARGIN_TOP - rowH;
        frameY = rowY + (rowH - frameH) / 2f + FRAME_OFFSET_Y * scale;
        hpY = rowY + (rowH - hpH) / 2f + HP_OFFSET_Y * scale;
        timeY = rowY + (rowH - timeH) / 2f + TIME_OFFSET_Y * scale;

        float left = (screenW - totalW * scale) / 2f;
        float baseP1Frame = left;
        float baseP1Bar = baseP1Frame + frameW;
        float baseTime = baseP1Bar + hpW;
        float baseP2Bar = baseTime + timeW;
        float baseP2Frame = baseP2Bar + hpW;

        p1FrameX = baseP1Frame + FRAME_OFFSET_X * scale;
        p2FrameX = baseP2Frame - FRAME_OFFSET_X * scale;
        p1BarX = baseP1Bar + HP_OFFSET_X * scale;
        p2BarX = baseP2Bar - HP_OFFSET_X * scale;
        timeX = baseTime + TIME_OFFSET_X * scale;

        overlayX = timeX + (timeW - overlayW) / 2f + TIME_OVERLAY_OFFSET_X * scale;
        overlayY = timeY + (timeH - overlayH) / 2f + TIME_OVERLAY_OFFSET_Y * scale;

        // Energy
        eIconW = energyIconTex.getWidth() * scale;  eIconH = energyIconTex.getHeight() * scale;
        eBarW = energyBarTex.getWidth() * scale;    eBarH = energyBarTex.getHeight() * scale;
        float eRowH = Math.max(eIconH, eBarH);
        eIconY = ENERGY_MARGIN + (eRowH - eIconH) / 2f;
        eBarY = ENERGY_MARGIN + (eRowH - eBarH) / 2f;

        p1EIconX = ENERGY_MARGIN;                      p1EBarX = p1EIconX + eIconW;
        p2EIconX = screenW - ENERGY_MARGIN - eIconW;   p2EBarX = p2EIconX - eBarW;

        // Cỡ chữ số theo chiều cao thanh máu (dùng chung cho số máu và số energy)
        font.getData().setScale(1f);
        font.getData().setScale(hpH * HP_TEXT_RATIO / font.getCapHeight());

        scoreH = hpH * SCORE_ICON_RATIO;
        scoreW = scoreTex.getWidth() * scoreH / scoreTex.getHeight();
        scoreX = p1BarX + SCORE_PAD_X;
        scoreY = Math.min(hpY + hpH + SCORE_GAP, screenH - scoreH - 2f);   // kẹp để không tràn khỏi màn hình
    }

    // ===================== VẼ =====================

    /**
     * Vẽ 1 bên: avatar -> rect đỏ -> rect xanh -> hp_bar.png -> khung avatar -> ngọc thắng -> số máu.
     * mirror = true cho P2. Máu mất từ mép NGOÀI vào, mép trong (sát time_bar) cố định.
     * Rect to bằng hp_bar.png và nằm đúng chỗ hp_bar.png.
     */
    private void drawSide(SpriteBatch batch, Texture avatar, float frameX, float barX,
                          boolean mirror, float hp, float trail, float maxHp, int wins) {
        // Avatar
        batch.setColor(Color.WHITE);
        batch.draw(avatar, frameX, frameY, frameW, frameH);

        float hpRatio = MathUtils.clamp(hp / maxHp, 0f, 1f);
        float trailRatio = MathUtils.clamp(trail / maxHp, 0f, 1f);

        // Rect đỏ: tới mức máu trễ
        float trailW = hpW * trailRatio;
        batch.setColor(HP_TRAIL_COLOR);
        batch.draw(whitePx, mirror ? barX : barX + hpW - trailW, hpY, trailW, hpH);

        // Rect xanh: tới mức máu thật, đè lên đỏ
        float curW = hpW * hpRatio;
        batch.setColor(HP_FILL_COLOR);
        batch.draw(whitePx, mirror ? barX : barX + hpW - curW, hpY, curW, hpH);

        // hp_bar.png rồi khung avatar đè lên các rect
        batch.setColor(Color.WHITE);
        batch.draw(hpTex, barX, hpY, hpW, hpH, 0, 0, hpTex.getWidth(), hpTex.getHeight(), mirror, false);
        batch.draw(frameTex, frameX, frameY, frameW, frameH,
            0, 0, frameTex.getWidth(), frameTex.getHeight(), mirror, false);

        // Ngọc thắng: dưới thanh máu, P1 từ mép phải đi sang trái, P2 từ mép trái đi sang phải
        float wh = hpH * WIN_ICON_RATIO;
        float ww = winTex.getWidth() * wh / winTex.getHeight();
        float wy = hpY - wh - WIN_GAP;
        for (int i = 0; i < wins; i++) {
            float off = i * (ww + WIN_SPACING);
            float wx = mirror ? barX + HP_TEXT_PAD + off : barX + hpW - HP_TEXT_PAD - ww - off;
            batch.draw(winTex, wx, wy, ww, wh);
        }

        // Số máu còn lại: P1 sát mép phải thanh (trừ HP_TEXT_PAD), P2 sát mép trái (cộng HP_TEXT_PAD)
        glyph.setText(font, String.valueOf((int) Math.ceil(hp)));
        float tx = mirror ? barX + HP_TEXT_PAD : barX + hpW - HP_TEXT_PAD - glyph.width;
        float ty = hpY + (hpH + glyph.height) / 2f;
        font.setColor(Color.WHITE);
        font.draw(batch, glyph, tx, ty);
    }

    /**
     * Vẽ energy 1 bên: các lớp màu (xanh -> vàng -> đỏ, lớp sau đè lớp trước) -> energy_bar.png
     * -> icon -> số thanh đã đầy ghi giữa icon. Đầy cả 3 thanh thì cả thanh nhấp nháy 3 màu.
     * P1 đầy từ trái sang, P2 đầy từ phải sang.
     */
    private void drawEnergy(SpriteBatch batch, float iconX, float barX, boolean mirror, float energy) {
        float per = CharacterStats.ENERGY_PER_BAR;
        int maxBars = CharacterStats.MAX_ENERGY_BARS;
        int fullBars = Math.min((int) (energy / per), maxBars);

        if (fullBars >= maxBars) {
            int idx = (int) (flashTime / ENERGY_FLASH_INTERVAL) % ENERGY_COLORS.length;
            drawEnergyRect(batch, barX, mirror, 1f, ENERGY_COLORS[idx]);
        } else {
            for (int i = 0; i <= fullBars; i++) {
                float ratio = MathUtils.clamp((energy - i * per) / per, 0f, 1f);
                if (ratio > 0f) drawEnergyRect(batch, barX, mirror, ratio, ENERGY_COLORS[i]);
            }
        }

        batch.setColor(Color.WHITE);
        batch.draw(energyBarTex, barX, eBarY, eBarW, eBarH,
            0, 0, energyBarTex.getWidth(), energyBarTex.getHeight(), mirror, false);
        batch.draw(energyIconTex, iconX, eIconY, eIconW, eIconH,
            0, 0, energyIconTex.getWidth(), energyIconTex.getHeight(), mirror, false);

        glyph.setText(font, String.valueOf(fullBars));
        font.setColor(Color.WHITE);
        font.draw(batch, glyph,
            iconX + (eIconW - glyph.width) / 2f,
            eIconY + (eIconH + glyph.height) / 2f);
    }

    private void drawEnergyRect(SpriteBatch batch, float barX, boolean mirror, float ratio, Color color) {
        float w = (eBarW - ENERGY_TRIM) * ratio;
        batch.setColor(color);
        batch.draw(whitePx, mirror ? barX + eBarW - w : barX, eBarY, w, eBarH);
    }

    // ===================== AVATAR ĐỤC THEO KHUNG =====================

    private static Texture buildAvatar(FileHandle frameFile, TextureRegion avatar, boolean mirror) {
        Pixmap frame = new Pixmap(frameFile);

        TextureData td = avatar.getTexture().getTextureData();
        if (!td.isPrepared()) td.prepare();
        Pixmap src = td.consumePixmap();
        boolean disposeSrc = td.disposePixmap();
        int rx = avatar.getRegionX(), ry = avatar.getRegionY();
        int rw = avatar.getRegionWidth(), rh = avatar.getRegionHeight();
        int W = frame.getWidth(), H = frame.getHeight();

        boolean[] outside = new boolean[W * H];
        IntArray stack = new IntArray();
        for (int x = 0; x < W; x++) {
            pushOutside(frame, outside, stack, x, 0, W);
            pushOutside(frame, outside, stack, x, H - 1, W);
        }
        for (int y = 0; y < H; y++) {
            pushOutside(frame, outside, stack, 0, y, W);
            pushOutside(frame, outside, stack, W - 1, y, W);
        }
        while (stack.size > 0) {
            int p = stack.pop();
            int x = p % W, y = p / W;
            if (x > 0)     pushOutside(frame, outside, stack, x - 1, y, W);
            if (x < W - 1) pushOutside(frame, outside, stack, x + 1, y, W);
            if (y > 0)     pushOutside(frame, outside, stack, x, y - 1, W);
            if (y < H - 1) pushOutside(frame, outside, stack, x, y + 1, W);
        }

        int cw = rw, ch = rh;
        float aspect = (float) W / H;
        if (aspect > 1f) ch = Math.round(cw / aspect); else cw = Math.round(ch * aspect);
        int sx = rx + (rw - cw) / 2;
        int sy = ry + (rh - ch) / 2 + Math.round(rh * 0.06f);
        sx = MathUtils.clamp(sx, rx, rx + rw - cw);
        sy = MathUtils.clamp(sy, ry, ry + rh - ch);

        Pixmap cur = new Pixmap(cw, ch, Pixmap.Format.RGBA8888);
        cur.drawPixmap(src, 0, 0, sx, sy, cw, ch);
        while (cur.getWidth() >= W * 2 && cur.getHeight() >= H * 2) {
            Pixmap half = new Pixmap(cur.getWidth() / 2, cur.getHeight() / 2, Pixmap.Format.RGBA8888);
            half.setFilter(Pixmap.Filter.BiLinear);
            half.drawPixmap(cur, 0, 0, cur.getWidth(), cur.getHeight(), 0, 0, half.getWidth(), half.getHeight());
            cur.dispose();
            cur = half;
        }
        Pixmap out = new Pixmap(W, H, Pixmap.Format.RGBA8888);
        out.setFilter(Pixmap.Filter.BiLinear);
        out.drawPixmap(cur, 0, 0, cur.getWidth(), cur.getHeight(), 0, 0, W, H);

        out.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                int fx = mirror ? W - 1 - x : x;
                if (outside[y * W + fx]) out.drawPixel(x, y, 0);
            }
        }

        Texture tex = new Texture(out);
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        frame.dispose();
        if (disposeSrc) src.dispose();
        cur.dispose();
        out.dispose();
        return tex;
    }

    private static void pushOutside(Pixmap frame, boolean[] outside, IntArray stack, int x, int y, int W) {
        int i = y * W + x;
        if (!outside[i] && (frame.getPixel(x, y) & 0xff) < 40) {
            outside[i] = true;
            stack.add(i);
        }
    }
}
