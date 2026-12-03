package com.HUY.JumpUltimateStars.screen;

import com.HUY.JumpUltimateStars.character.CharacterData;
import com.HUY.JumpUltimateStars.character.CharacterRegistry;
import com.HUY.JumpUltimateStars.character.animation.CharacterAnimationManager;
import com.HUY.JumpUltimateStars.hethong.MainGame;
import com.HUY.JumpUltimateStars.hethong.PlayerSelector;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.scenes.scene2d.utils.ScissorStack;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.ScreenUtils;

/**
 * Màn hình chọn ải. Cuộn dọc (W/S, J để chọn, ESC để quay lại), KHÔNG vòng lặp.
 * Mỗi ải là 1 khung chữ nhật vẽ idle của boss, chữ "ẢI n" bên dưới.
 *  - Ải chưa mở (phải vượt ải trước): idle vẽ đen trắng.
 *  - Ải đã vượt: vẽ dải "ĐÃ VƯỢT" ngang giữa khung.
 *
 * game.getMaxTower() = số ải đã vượt. Ải i (0 = ải 1) mở khi i <= maxTower, đã vượt khi i < maxTower.
 */
public class TowerScreen implements Screen {

    /** Boss của từng ải: ải 1, ải 2, ải 3... Thêm ải mới thì thêm id nhân vật vào đây. */
    public static final String[] BOSSES = {"goku_base", "naruto_base", "goku_ssj"};

    // Bảng nền đen (giống AuthScreen) và vùng danh sách ải nằm trong bảng
    private static final float PANEL_X = 130f, PANEL_Y = 115f, PANEL_W = 740f, PANEL_H = 465f;
    private static final float TITLE_Y = 545f;
    private static final float HINT_Y = 75f;
    private static final float LIST_Y = 125f, LIST_H = 375f;   // phần danh sách bị cắt gọn trong vùng này

    // ===== CHỈNH GIAO DIỆN Ở ĐÂY =====
    private static final float FRAME_W = 250f;      // rộng khung
    private static final float FRAME_H = 280f;      // cao khung
    private static final float SPACING = 350f;      // khoảng cách dọc giữa 2 ải (>= FRAME_H + 80)
    private static final float PREVIEW_SCALE = 3f;  // cỡ nhân vật trong khung
    private static final float FEET_OFFSET = 20f;   // độ cao chân nhân vật so với đáy khung
    private static final float BORDER = 4f;         // độ dày viền trắng quanh khung đang chọn

    private static final Color ORANGE = new Color(1f, 0.5f, 0f, 1f);
    private static final Color HINT_COLOR = new Color(0.8f, 0.8f, 0.8f, 1f);

    private final MainGame game;

    private SpriteBatch batch;
    private ShapeRenderer shapeRenderer;
    private OrthographicCamera camera;
    private Texture backgroundTexture;
    private BitmapFont titleFont, font, smallFont;
    private final GlyphLayout layout = new GlyphLayout();
    private CharacterAnimationManager animManager;
    private ShaderProgram grayShader;

    private PlayerSelector[] previews;   // previews[i] = idle của boss ải i

    private float scrollPosition = 0f;
    private float targetPosition = 0f;
    private float centerX, centerY;

    private final Rectangle clipBounds = new Rectangle();
    private final Rectangle scissors = new Rectangle();

    public TowerScreen(MainGame game) {
        this.game = game;
    }

    @Override
    public void show() {
        batch = new SpriteBatch();
        shapeRenderer = new ShapeRenderer();
        camera = new OrthographicCamera();
        camera.setToOrtho(false, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        backgroundTexture = new Texture("background/main_screen.jpg");

        // Dùng lại hàm tạo font của AuthScreen (đủ chữ tiếng Việt)
        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.internal("font_chinh.ttf"));
        String characters = AuthScreen.fontCharacters();
        titleFont = AuthScreen.makeFont(generator, characters, 40, 3);
        font = AuthScreen.makeFont(generator, characters, 25, 3);
        smallFont = AuthScreen.makeFont(generator, characters, 17, 2);
        generator.dispose();

        centerX = Gdx.graphics.getWidth() / 2f;
        centerY = 330f;
        clipBounds.set(PANEL_X, LIST_Y, PANEL_W, LIST_H);

        // Mở màn hình là con trỏ nằm ngay ải đang cần đánh (hoặc ải cuối nếu đã vượt hết)
        targetPosition = Math.min(game.getMaxTower(), BOSSES.length - 1);
        scrollPosition = targetPosition;

        // Dùng PlayerSelector chỉ để vẽ preview idle (như màn chọn nhân vật, kiểu P1, không flip)
        animManager = new CharacterAnimationManager();
        previews = new PlayerSelector[BOSSES.length];
        for (int i = 0; i < BOSSES.length; i++) {
            PlayerSelector p = new PlayerSelector(PlayerSelector.Id.P1, Color.WHITE,
                Keys.A, Keys.D, Keys.J, false, 0f, animManager);
            p.setPreviewScale(PREVIEW_SCALE);   // phải gọi TRƯỚC previewCharacter
            p.previewCharacter(findData(BOSSES[i]));
            previews[i] = p;
        }

        // Shader đen trắng cho ải chưa mở
        String vert =
            "attribute vec4 a_position;\n"
                + "attribute vec4 a_color;\n"
                + "attribute vec2 a_texCoord0;\n"
                + "uniform mat4 u_projTrans;\n"
                + "varying vec4 v_color;\n"
                + "varying vec2 v_texCoords;\n"
                + "void main() {\n"
                + "  v_color = a_color;\n"
                + "  v_texCoords = a_texCoord0;\n"
                + "  gl_Position = u_projTrans * a_position;\n"
                + "}";
        String frag =
            "#ifdef GL_ES\nprecision mediump float;\n#endif\n"
                + "varying vec4 v_color;\n"
                + "varying vec2 v_texCoords;\n"
                + "uniform sampler2D u_texture;\n"
                + "void main() {\n"
                + "  vec4 c = v_color * texture2D(u_texture, v_texCoords);\n"
                + "  float g = dot(c.rgb, vec3(0.299, 0.587, 0.114));\n"
                + "  gl_FragColor = vec4(g, g, g, c.a);\n"
                + "}";
        grayShader = new ShaderProgram(vert, frag);
        if (!grayShader.isCompiled()) {
            throw new IllegalStateException("Shader lỗi: " + grayShader.getLog());
        }
    }

    private static CharacterData findData(String id) {
        for (CharacterData d : CharacterRegistry.ALL) {
            if (d.id.equals(id)) return d;
        }
        throw new IllegalArgumentException("Không có nhân vật: " + id);
    }

    @Override
    public void render(float delta) {
        if (handleInput()) return;   // đã chuyển màn hình
        scrollPosition = MathUtils.lerp(scrollPosition, targetPosition, 5f * delta);

        ScreenUtils.clear(0f, 0f, 0f, 1f);
        camera.update();
        batch.setProjectionMatrix(camera.combined);
        shapeRenderer.setProjectionMatrix(camera.combined);

        // Lớp 1: ảnh nền
        batch.begin();
        batch.draw(backgroundTexture, 0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        batch.end();

        // Lớp 2: bảng nền đen
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapeRenderer.begin(ShapeType.Filled);
        shapeRenderer.setColor(0f, 0f, 0f, 0.65f);
        shapeRenderer.rect(PANEL_X, PANEL_Y, PANEL_W, PANEL_H);
        shapeRenderer.end();

        // Lớp 3: các ải, cắt gọn trong vùng danh sách để ải ở xa không tràn ra ngoài bảng
        ScissorStack.calculateScissors(camera, batch.getTransformMatrix(), clipBounds, scissors);
        boolean clipped = ScissorStack.pushScissors(scissors);
        for (int i = 0; i < BOSSES.length; i++) {
            drawLevel(i, delta);
        }
        if (clipped) ScissorStack.popScissors();

        // Viền trắng quanh khung đang chọn (đứng yên ở giữa)
        shapeRenderer.begin(ShapeType.Filled);
        shapeRenderer.setColor(Color.WHITE);
        float bx = centerX - FRAME_W / 2f - BORDER, by = centerY - FRAME_H / 2f - BORDER;
        float bw = FRAME_W + BORDER * 2, bh = FRAME_H + BORDER * 2;
        shapeRenderer.rect(bx, by, bw, BORDER);
        shapeRenderer.rect(bx, by + bh - BORDER, bw, BORDER);
        shapeRenderer.rect(bx, by, BORDER, bh);
        shapeRenderer.rect(bx + bw - BORDER, by, BORDER, bh);
        shapeRenderer.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        // Lớp 4: tiêu đề + gợi ý phím
        batch.begin();
        drawCentered(titleFont, "VƯỢT ẢI", ORANGE, centerX, TITLE_Y);
        drawCentered(smallFont, "W / S: chọn ải     J: vào ải     ESC: quay lại", HINT_COLOR, centerX, HINT_Y);
        batch.end();
    }

    /** Vẽ ải thứ i: khung, idle boss (đen trắng nếu khóa), dải "ĐÃ VƯỢT", chữ "ẢI n". */
    private void drawLevel(int i, float delta) {
        float d = i - scrollPosition;   // không vòng lặp nên không cần tính khoảng cách vòng tròn
        if (Math.abs(d) > 1.5f) return;

        float y = centerY - d * SPACING;   // tâm khung
        float fx = centerX - FRAME_W / 2f;
        float fy = y - FRAME_H / 2f;
        boolean locked = i > game.getMaxTower();
        boolean cleared = i < game.getMaxTower();

        // Nền khung
        shapeRenderer.begin(ShapeType.Filled);
        shapeRenderer.setColor(0.15f, 0.15f, 0.2f, 1f);
        shapeRenderer.rect(fx, fy, FRAME_W, FRAME_H);
        shapeRenderer.end();

        // Idle của boss (ải khóa thì vẽ đen trắng)
        previews[i].update(delta);
        previews[i].positionPreview(centerX, fy + FEET_OFFSET);
        batch.begin();
        if (locked) batch.setShader(grayShader);
        previews[i].draw(batch);
        batch.setShader(null);   // trả về shader mặc định
        batch.end();

        // Ải đã vượt: dải xanh "ĐÃ VƯỢT"
        if (cleared) {
            shapeRenderer.begin(ShapeType.Filled);
            shapeRenderer.setColor(0.1f, 0.6f, 0.2f, 0.9f);
            shapeRenderer.rect(fx, y - 20f, FRAME_W, 40f);
            shapeRenderer.end();
        }

        batch.begin();
        if (cleared) drawCentered(font, "ĐÃ VƯỢT", Color.WHITE, centerX, y);
        drawCentered(font, "ẢI " + (i + 1), Color.WHITE, centerX, fy - 25f);
        batch.end();
    }

    /** Trả về true nếu vừa chuyển sang màn hình khác (và đã dispose màn này). */
    private boolean handleInput() {
        // S = xuống ải sau, W = lên ải trước. Kẹp trong 0..số ải-1 (không vòng lặp)
        if (Gdx.input.isKeyJustPressed(Input.Keys.S)) {
            targetPosition = Math.min(targetPosition + 1, BOSSES.length - 1);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.W)) {
            targetPosition = Math.max(targetPosition - 1, 0);
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.J)) {
            int level = Math.round(targetPosition);
            if (level > game.getMaxTower()) return false;   // ải chưa mở
            game.setScreen(new CharacterSelectScreen(game, CharacterSelectScreen.Mode.TOWER, level));
            dispose();
            return true;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            game.setScreen(new MainScreen(game));
            dispose();
            return true;
        }
        return false;
    }

    private void drawCentered(BitmapFont f, String text, Color color, float x, float y) {
        layout.setText(f, text, color, 0f, Align.left, false);
        f.draw(batch, layout, x - layout.width / 2f, y + layout.height / 2f);
    }

    @Override public void resize(int width, int height) {}
    @Override public void pause() {}
    @Override public void resume() {}
    @Override public void hide() {}

    @Override
    public void dispose() {
        batch.dispose();
        shapeRenderer.dispose();
        backgroundTexture.dispose();
        titleFont.dispose();
        font.dispose();
        smallFont.dispose();
        animManager.dispose();
        grayShader.dispose();
    }
}
