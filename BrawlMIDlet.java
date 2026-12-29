import javax.microedition.midlet.MIDlet;
import javax.microedition.midlet.MIDletStateChangeException;
import javax.microedition.lcdui.Display;

/**
 * Brawl 206 - Java ME (MIDP 2.0 / CLDC 1.1) for Nokia 206 (240x320).
 * 5 Game Modes: Showdown, Brawl Ball, Gem Grab, Knockout, Hot Zone.
 * 20 Unique Brawlers inspired by Brawl Stars.
 */
public class BrawlMIDlet extends MIDlet {

    private BrawlCanvas canvas;
    private Display display;

    public BrawlMIDlet() {
        display = Display.getDisplay(this);
        canvas = new BrawlCanvas(this);
    }

    protected void startApp() throws MIDletStateChangeException {
        display.setCurrent(canvas);
        canvas.start();
    }

    protected void pauseApp() {
        canvas.pause();
    }

    protected void destroyApp(boolean unconditional) {
        canvas.stop();
        canvas.saveProgress();
    }

    public void exitGame() {
        destroyApp(true);
        notifyDestroyed();
    }
}
