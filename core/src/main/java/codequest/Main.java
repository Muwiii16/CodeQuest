package codequest;

import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import codequest.audio.Audio;
import codequest.screens.IntroScreen;
import codequest.screens.PixelFonts;
import codequest.screens.PlayScreen;

/** {@link com.badlogic.gdx.ApplicationListener} implementation shared by all platforms. */
public class Main extends Game {

    /** The window the game returns to when full screen is switched off. */
    private static final int WINDOW_WIDTH = 1280;
    private static final int WINDOW_HEIGHT = 720;

    /** How this platform puts the game's window in front of other programs; set by the launcher. */
    private Runnable windowRaiser = () -> { };

    /** For the short "Volume 70%" note after a sound key; made the first time it is needed. */
    private SpriteBatch noteBatch;
    private OrthographicCamera noteCamera;
    private Texture notePixel;

    public Main() {
    }

    public Main(Runnable windowRaiser) {
        this.windowRaiser = windowRaiser;
    }

    /** Brings the game back in front, for example after signing in through the browser. Call on the render thread. */
    public void bringToFront() {
        windowRaiser.run();
    }

    @Override
    public void create() {
        Audio.init();
        setScreen(new IntroScreen(this));
    }

    /**
     * F11, or Alt+Enter, switches between full screen and a window (the game starts full screen). F9 turns the sound off and
     * on, F7 and F8 turn it down and up.
     */
    @Override
    public void render() {
        boolean altEnter = Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
                && (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT));
        if (Gdx.input.isKeyJustPressed(Input.Keys.F11) || altEnter) {
            toggleFullscreen();
        }
        Audio.handleKeys();
        Audio.update(Gdx.graphics.getDeltaTime());
        super.render();
        drawSoundNote();
    }

    private static void toggleFullscreen() {
        if (Gdx.graphics.isFullscreen()) {
            Gdx.graphics.setWindowedMode(WINDOW_WIDTH, WINDOW_HEIGHT);
        } else {
            Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
        }
    }

    /** A small dark label in the bottom-left corner while a sound key's answer is still showing. */
    private void drawSoundNote() {
        String text = Audio.notice();
        if (text == null) {
            return;
        }
        if (noteBatch == null) {
            noteBatch = new SpriteBatch();
            noteCamera = new OrthographicCamera();
            noteCamera.setToOrtho(false, 1920f, 1080f); // the game's own 1920 x 1080 design space
            Pixmap pixel = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            pixel.setColor(Color.WHITE);
            pixel.fill();
            notePixel = new Texture(pixel);
            pixel.dispose();
        }
        BitmapFont font = PixelFonts.font(PixelFonts.Face.SANS, 1.9f); // big enough to read across a room
        GlyphLayout layout = new GlyphLayout(font, text);
        float alpha = Audio.noticeAlpha();
        float w = layout.width + 56f;
        float h = layout.height + 36f;
        Color before = font.getColor().cpy();
        noteBatch.setProjectionMatrix(noteCamera.combined);
        noteBatch.begin();
        noteBatch.setColor(0.04f, 0.06f, 0.15f, 0.86f * alpha);
        noteBatch.draw(notePixel, 28f, 28f, w, h);
        noteBatch.setColor(0.35f, 0.8f, 1f, alpha);
        noteBatch.draw(notePixel, 28f, 28f, 6f, h); // a cyan edge, like the game's other chips
        font.setColor(1f, 1f, 1f, alpha);
        font.draw(noteBatch, text, 28f + 28f, 28f + h - 18f);
        noteBatch.end();
        noteBatch.setColor(Color.WHITE);
        font.setColor(before);
    }

    @Override
    public void dispose() {
        super.dispose();
        Audio.dispose();
        if (noteBatch != null) {
            noteBatch.dispose();
            notePixel.dispose();
        }
        codequest.screens.Assets.disposeAll();
        codequest.game.SchoolRoomPainter.disposeAll();
    }

    /**
     * Disposes the outgoing screen's textures once the new one has taken over. Every screen except a lesson plays the menu
     * music (it carries on without a break from one screen to the next); a lesson chooses its own.
     */
    @Override
    public void setScreen(Screen screen) {
        Screen previous = getScreen();
        super.setScreen(screen);
        if (!(screen instanceof PlayScreen)) {
            Audio.music(Audio.Track.MENU);
        }
        if (previous != null) {
            previous.dispose();
        }
    }
}
