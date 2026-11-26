import com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsHandPainter;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Contact sheet of the counting hands 0-10 (the app's own KidsHandPainter through AWT), on the quiz background:
 * the big picture of the fingers challenge (45% of an 800 px tall screen) and the small answer-button size.
 *
 *   sh tools/hero_snapshots/fingers.sh    (writes tools/hero_snapshots/fingers_contact_sheet.png)
 */
public class FingerSheet {
    private static final int CELL_W = 520;
    private static final int CELL_H = 400; // the hand area: 360 px = 45% of 800
    private static final int COLS = 4;

    public static void main(String[] args) throws Exception {
        int rows = 3;
        BufferedImage image = new BufferedImage(CELL_W * COLS, CELL_H * rows + 240, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x0D3C8C));
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 34));
        for (int n = 0; n <= 10; n++) {
            int x = (n % COLS) * CELL_W;
            int y = (n / COLS) * CELL_H;
            g.setColor(Color.WHITE);
            g.drawString(String.valueOf(n), x + 14, y + 40);
            draw(g, x + 20, y + 30, CELL_W - 40, 360, n);
        }
        // Answer-button size (white rounded buttons, ~150 px tall), "which hand shows 3?"
        int by = CELL_H * rows + 20;
        int[] options = {2, 3, 7};
        for (int i = 0; i < options.length; i++) {
            int bx = 40 + i * 420;
            g.setColor(Color.WHITE);
            g.fill(new RoundRectangle2D.Float(bx, by, 380, 200, 48, 48));
            draw(g, bx + 10, by + 10, 360, 180, options[i]);
        }
        g.dispose();
        File out = new File(args.length > 0 ? args[0] : "tools/hero_snapshots/fingers_contact_sheet.png");
        ImageIO.write(image, "png", out);
        System.out.println(out.getPath());
    }

    private static void draw(Graphics2D g, int x, int y, int w, int h, int fingers) {
        Graphics2D c = (Graphics2D) g.create();
        c.translate(x, y);
        KidsHandPainter.paint(new KidsHandPainter.Pen() {
            @Override
            public void capsule(float x1, float y1, float x2, float y2, float width, int color) {
                c.setColor(new Color(color, true));
                c.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                c.draw(new Line2D.Float(x1, y1, x2, y2));
            }

            @Override
            public void roundRect(float l, float t, float r, float b, float radius, int color) {
                c.setColor(new Color(color, true));
                c.fill(new RoundRectangle2D.Float(l, t, r - l, b - t, radius * 2, radius * 2));
            }
        }, w, h, fingers, new KidsHandPainter.Transform());
        c.dispose();
    }
}
