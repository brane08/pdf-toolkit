// Writes a small image for each file name given (format from the extension); used by the native scripts.
import java.awt.Color;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

public class SampleImages {
    public static void main(String[] a) throws Exception {
        for (String n : a) {
            String ext = n.substring(n.lastIndexOf('.') + 1);
            var type = n.startsWith("bw") ? BufferedImage.TYPE_BYTE_BINARY : BufferedImage.TYPE_INT_RGB;
            var image = new BufferedImage(60, 40, type);
            var g = image.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, 60, 40);
            g.setColor(Color.BLACK);
            g.fillOval(5, 5, 30, 30);
            g.dispose();
            if (!ImageIO.write(image, ext, new java.io.File(n))) throw new IllegalStateException(n);
        }
    }
}
