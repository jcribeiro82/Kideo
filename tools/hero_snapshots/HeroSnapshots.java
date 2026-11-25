import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroPainter;
import com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroRig;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * SmartTube Kids PT-PT - renders the hero poses with the app's own rig/painter (pure Java) through AWT.
 * Frames are 1280x800 (the tablet in landscape), hero area = 55% of the width like the break screen.
 *
 *   sh tools/hero_snapshots/run.sh     (writes build/hero-snapshots/*.png)
 */
public class HeroSnapshots {
    private static final int W = 1280;
    private static final int H = 800;
    private static final int[] ACTIONS = {KidsHeroRig.IDLE, KidsHeroRig.STRETCH_UP, KidsHeroRig.JUMP, KidsHeroRig.TOUCH_TOES,
            KidsHeroRig.TURN, KidsHeroRig.CLAP, KidsHeroRig.SHAKE_ARMS, KidsHeroRig.MARCH, KidsHeroRig.WAVE_BYE,
            KidsHeroRig.YAWN, KidsHeroRig.SHRUG, KidsHeroRig.POINT, KidsHeroRig.CHEER, KidsHeroRig.SHAKE_HEAD};
    private static final String[] NAMES = {"idle", "stretch_up", "jump", "touch_toes", "turn", "clap", "shake_arms",
            "march", "wave_bye", "yawn", "shrug", "point", "cheer", "shake_head"};

    public static void main(String[] args) throws Exception {
        File dir = new File(args.length > 0 ? args[0] : "build/hero-snapshots");
        dir.mkdirs();

        for (int i = 0; i < ACTIONS.length; i++) {
            BufferedImage frame = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = frame.createGraphics();
            g.setColor(new Color(0x0D3C8C));
            g.fillRect(0, 0, W, H);
            float t = KidsHeroPainter.keyTime(ACTIONS[i]);
            draw(g, ACTIONS[i], t == 0 ? 1 : t, (W - W * 0.55f) / 2, 0, W * 0.55f, H, false);
            draw(g, ACTIONS[i], 0, 20, H * 0.32f, H * 0.3f, H * 0.3f, true); // pictogram on the left
            g.dispose();
            ImageIO.write(frame, "png", new File(dir, NAMES[i] + ".png"));
        }

        float[] times = {0.15f, 0.4f, 0.8f, 1.5f};
        int cw = 200;
        int ch = 150;
        BufferedImage sheet = new BufferedImage(cw * 5, ch * ACTIONS.length, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(0x0D3C8C));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        for (int i = 0; i < ACTIONS.length; i++) {
            for (int k = 0; k < times.length; k++) {
                draw(g, ACTIONS[i], times[k], k * cw, i * ch, cw, ch, false);
            }
            draw(g, ACTIONS[i], 0, 4 * cw, i * ch, cw, ch, true);
            g.setColor(Color.WHITE);
            g.drawString(NAMES[i], 4, i * ch + 14);
        }
        g.dispose();
        ImageIO.write(sheet, "png", new File(dir, "contact_sheet.png"));
        System.out.println("written to " + dir.getAbsolutePath());
    }

    private static void draw(Graphics2D g, int action, float t, float x, float y, float w, float h, boolean pictogram) {
        float vh = KidsHeroPainter.VIEW_BOTTOM - KidsHeroPainter.VIEW_TOP;
        float scale = Math.min(h / vh, w / (2 * KidsHeroPainter.VIEW_HALF_W));
        float ox = x + w / 2;
        float oy = y + (h - vh * scale) / 2 - KidsHeroPainter.VIEW_TOP * scale;
        Graphics2D c = (Graphics2D) g.create();
        c.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (pictogram) {
            c.setColor(new Color(0x1E88E5));
            c.fill(new Ellipse2D.Float(x, y, w, h));
        }
        c.translate(ox, oy);
        c.scale(scale, scale);
        AwtPen pen = new AwtPen(c);
        if (pictogram) {
            KidsHeroPainter.paintPictogram(action, pen);
        } else {
            KidsHeroPainter.paint(KidsHeroRig.solve(KidsHeroRig.pose(action, t, 40, -90)), pen);
        }
        c.dispose();
    }

    private static final class AwtPen implements KidsHeroPainter.Pen {
        private final Graphics2D g;

        AwtPen(Graphics2D g) {
            this.g = g;
        }

        private void color(int argb) {
            g.setColor(new Color(argb, true));
        }

        public void line(float x1, float y1, float x2, float y2, float width, int color) {
            color(color);
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new Line2D.Float(x1, y1, x2, y2));
        }

        public void circle(float cx, float cy, float r, int color) {
            color(color);
            g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
        }

        public void ring(float cx, float cy, float r, float width, int color) {
            color(color);
            g.setStroke(new BasicStroke(width));
            g.draw(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
        }

        public void oval(float left, float top, float right, float bottom, int color) {
            color(color);
            g.fill(new Ellipse2D.Float(left, top, right - left, bottom - top));
        }

        public void poly(float[] xy, int color) {
            color(color);
            Path2D.Float path = new Path2D.Float();
            path.moveTo(xy[0], xy[1]);
            for (int i = 2; i < xy.length; i += 2) {
                path.lineTo(xy[i], xy[i + 1]);
            }
            path.closePath();
            g.fill(path);
        }

        public void arc(float left, float top, float right, float bottom, float startDeg, float sweepDeg, float width, int color) {
            color(color);
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            // Android: degrees clockwise from 3 o'clock (y down); AWT: counter-clockwise
            g.draw(new Arc2D.Float(left, top, right - left, bottom - top, -startDeg, -sweepDeg, Arc2D.OPEN));
        }
    }
}
