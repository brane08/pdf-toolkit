// Writes a small 3-page PDF for each file name given; used by the native scripts.
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
public class SampleDocs {
    public static void main(String[] a) throws Exception {
        for (String n : a) try (var d = new PDDocument()) {
            for (int i = 0; i < 3; i++) {
                var p = new PDPage(); d.addPage(p);
                try (var cs = new PDPageContentStream(d, p)) {
                    cs.beginText(); cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 24);
                    cs.newLineAtOffset(72, 700); cs.showText(n + " " + (i + 1)); cs.endText();
                }
            }
            d.getDocumentInformation().setTitle(n);
            d.save(new java.io.File(n));
        }
    }
}
