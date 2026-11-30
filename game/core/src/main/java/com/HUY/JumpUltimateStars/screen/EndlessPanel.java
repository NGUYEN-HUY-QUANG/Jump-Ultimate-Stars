package com.HUY.JumpUltimateStars.screen;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Align;

/**
 * Bảng kết quả chế độ Vô tận, hiện ra khi hết trận. Chia đôi trên / dưới:
 *  - Trên: WINNER (hoặc THẤT BẠI) + dòng điểm.
 *  - Dưới: nút. Thắng: TIẾP TỤC + BỎ CUỘC. Thua: chỉ có QUAY LẠI.
 *
 * Điều khiển: W/S hoặc mũi tên để chọn, J hoặc ENTER để xác nhận, hoặc bấm chuột.
 * Cách dùng: panel.render(batch) rồi panel.update(delta) mỗi frame, update trả về lựa chọn.
 */
public class EndlessPanel {

    public enum Choice { NONE, CONTINUE, QUIT }

    private static final float PANEL_W = 520f, PANEL_H = 340f;
    private static final float BUTTON_W = 300f, BUTTON_H = 44f, BUTTON_GAP = 60f;
    // Chờ một chút mới nhận phím, tránh phím J đang bấm đánh nhau lỡ xác nhận luôn
    private static final float INPUT_DELAY = 0.6f;

    private static final Color ORANGE = new Color(1f, 0.5f, 0f, 1f);
    private static final Color LOSE_COLOR = new Color(1f, 0.4f, 0.4f, 1f);

    private final boolean won;
    private final int score;
    private final String[] labels;
    private final Choice[] choices;
    private final Rectangle[] bounds;

    private int focus = 0;
    private float age = 0f;

    private final ShapeRenderer shapes = new ShapeRenderer();
    private final OrthographicCamera camera = new OrthographicCamera();
    private final GlyphLayout layout = new GlyphLayout();
    private final Vector3 touch = new Vector3();
    private final BitmapFont titleFont, font;

    private final float cx, cy;

    public EndlessPanel(boolean won, int score) {
        this.won = won;
        this.score = score;

        if (won) {
            labels = new String[] { "TIẾP TỤC", "BỎ CUỘC" };
            choices = new Choice[] { Choice.CONTINUE, Choice.QUIT };
        } else {
            labels = new String[] { "QUAY LẠI" };
            choices = new Choice[] { Choice.QUIT };
        }

        float w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
        camera.setToOrtho(false, w, h);
        camera.update();
        cx = w / 2f;
        cy = h / 2f;

        // Nút nằm nửa dưới của bảng
        bounds = new Rectangle[labels.length];
        for (int i = 0; i < bounds.length; i++) {
            float y = cy - 50f - i * BUTTON_GAP;
            bounds[i] = new Rectangle(cx - BUTTON_W / 2f, y - BUTTON_H / 2f, BUTTON_W, BUTTON_H);
        }

        FreeTypeFontGenerator generator = new FreeTypeFontGenerator(Gdx.files.internal("font_chinh.ttf"));
        String characters = AuthScreen.fontCharacters();
        titleFont = AuthScreen.makeFont(generator, characters, 40, 3);
        font = AuthScreen.makeFont(generator, characters, 22, 2);
        generator.dispose();
    }

    /** Gọi mỗi frame. Trả về lựa chọn của người chơi, chưa chọn thì NONE. */
    public Choice update(float delta) {
        age += delta;
        if (age < INPUT_DELAY) return Choice.NONE;

        int n = labels.length;
        if (Gdx.input.isKeyJustPressed(Keys.W) || Gdx.input.isKeyJustPressed(Keys.UP)) {
            focus = (focus - 1 + n) % n;
        }
        if (Gdx.input.isKeyJustPressed(Keys.S) || Gdx.input.isKeyJustPressed(Keys.DOWN)) {
            focus = (focus + 1) % n;
        }
        if (Gdx.input.isKeyJustPressed(Keys.J) || Gdx.input.isKeyJustPressed(Keys.ENTER)
            || Gdx.input.isKeyJustPressed(Keys.NUMPAD_ENTER)) {
            return choices[focus];
        }
        if (Gdx.input.justTouched()) {
            camera.unproject(touch.set(Gdx.input.getX(), Gdx.input.getY(), 0));
            for (int i = 0; i < n; i++) {
                if (bounds[i].contains(touch.x, touch.y)) return choices[i];
            }
        }
        return Choice.NONE;
    }

    /** Vẽ bảng (tự begin/end batch, tự đặt projection theo màn hình). */
    public void render(SpriteBatch batch) {
        shapes.setProjectionMatrix(camera.combined);
        batch.setProjectionMatrix(camera.combined);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.75f);
        shapes.rect(cx - PANEL_W / 2f, cy - PANEL_H / 2f, PANEL_W, PANEL_H);
        shapes.setColor(0.5f, 0.5f, 0.5f, 1f);
        shapes.rect(cx - PANEL_W / 2f + 20f, cy - 1f, PANEL_W - 40f, 2f);   // đường chia đôi trên / dưới
        for (int i = 0; i < bounds.length; i++) {
            Rectangle r = bounds[i];
            if (i == focus) shapes.setColor(ORANGE);
            else shapes.setColor(0.22f, 0.22f, 0.22f, 0.95f);
            shapes.rect(r.x, r.y, r.width, r.height);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.begin();
        drawCentered(batch, titleFont, won ? "WINNER" : "THẤT BẠI", won ? ORANGE : LOSE_COLOR, cx, cy + 110f);
        drawCentered(batch, font, "Score : " + score, Color.WHITE, cx, cy + 45f);
        for (int i = 0; i < bounds.length; i++) {
            Rectangle r = bounds[i];
            drawCentered(batch, font, labels[i], Color.WHITE, r.x + r.width / 2f, r.y + r.height / 2f);
        }
        batch.end();
    }

    private void drawCentered(SpriteBatch batch, BitmapFont f, String text, Color color, float x, float y) {
        layout.setText(f, text, color, 0f, Align.left, false);
        f.draw(batch, layout, x - layout.width / 2f, y + layout.height / 2f);
    }

    public void dispose() {
        shapes.dispose();
        titleFont.dispose();
        font.dispose();
    }
}
