package br.rafapilates.service;

import br.rafapilates.domain.EvolutionNote;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

@Service
public class PatientRecordPdf {
  private static final Color INK = new Color(0x2c, 0x2c, 0x2c);
  private static final Color TITLE = new Color(0x8a, 0x6a, 0x32);
  private static final Color LINE = new Color(0x2c, 0x2c, 0x2c);
  private static final Color RULE = new Color(0xbb, 0xbb, 0xbb);

  public byte[] render(String patientName, List<EvolutionNote> notesNewestFirst) {
    return render(patientName, notesNewestFirst, null);
  }

  public byte[] render(String patientName, List<EvolutionNote> notesNewestFirst, String dayIso) {
    List<EvolutionNote> notes = notesNewestFirst == null ? List.of() : notesNewestFirst;
    try (PDDocument document = new PDDocument();
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      PDType0Font titleFont = loadFont(document, "fonts/PlayfairDisplay-SemiBold.ttf");
      PDType0Font bodyFont = loadFont(document, "fonts/NunitoSans-Regular.ttf");
      PDType0Font bodyBold = loadFont(document, "fonts/NunitoSans-Bold.ttf");
      PDImageXObject logo = loadLogo(document);

      PageWriter writer =
          new PageWriter(
              document,
              titleFont,
              bodyFont,
              bodyBold,
              logo,
              patientName == null ? "" : patientName,
              dayIso);
      writer.startPage();
      if (notes.isEmpty()) {
        writer.writeMuted("Nenhuma evolução registrada ainda.");
      } else {
        for (EvolutionNote note : notes) {
          writer.writeNote(note);
        }
      }
      writer.close();
      document.save(output);
      return output.toByteArray();
    } catch (IOException error) {
      throw new IllegalStateException("Não foi possível gerar o prontuário.", error);
    }
  }

  private PDType0Font loadFont(PDDocument document, String path) throws IOException {
    try (InputStream input = new ClassPathResource(path).getInputStream()) {
      return PDType0Font.load(document, input, true);
    }
  }

  private PDImageXObject loadLogo(PDDocument document) throws IOException {
    ClassPathResource resource = new ClassPathResource("pdf/logo-movimente.png");
    if (!resource.exists()) {
      return null;
    }
    try (InputStream input = resource.getInputStream()) {
      return PDImageXObject.createFromByteArray(document, input.readAllBytes(), "logo");
    }
  }

  private static final class PageWriter {
    private final PDDocument document;
    private final PDType0Font titleFont;
    private final PDType0Font bodyFont;
    private final PDType0Font bodyBold;
    private final PDImageXObject logo;
    private final String patientName;
    private final String dayIso;
    private PDPageContentStream stream;
    private float y;
    private final float left;
    private final float right;
    private final float bottom;

    PageWriter(
        PDDocument document,
        PDType0Font titleFont,
        PDType0Font bodyFont,
        PDType0Font bodyBold,
        PDImageXObject logo,
        String patientName,
        String dayIso) {
      this.document = document;
      this.titleFont = titleFont;
      this.bodyFont = bodyFont;
      this.bodyBold = bodyBold;
      this.logo = logo;
      this.patientName = patientName;
      this.dayIso = dayIso;
      this.left = 44f;
      this.right = PDRectangle.A4.getWidth() - 44f;
      this.bottom = 48f;
    }

    void startPage() throws IOException {
      closeStream();
      PDPage page = new PDPage(PDRectangle.A4);
      document.addPage(page);
      stream = new PDPageContentStream(document, page);
      float pageWidth = PDRectangle.A4.getWidth();
      float pageHeight = PDRectangle.A4.getHeight();
      float margin = 28f;
      float top = pageHeight - margin;

      stream.setStrokingColor(LINE);
      stream.setLineWidth(1.4f);
      stream.addRect(margin, margin, pageWidth - margin * 2, pageHeight - margin * 2);
      stream.stroke();

      if (logo != null) {
        float logoSize = 62f;
        stream.drawImage(logo, right - logoSize, top - logoSize - 6f, logoSize, logoSize);
      }

      stream.setNonStrokingColor(TITLE);
      drawText(stream, titleFont, 13.5f, left, top - 36f, "PRONTUÁRIO");

      stream.setNonStrokingColor(INK);
      drawText(stream, bodyBold, 11f, left, top - 62f, "PACIENTE:");
      float nameX = left + 68f;
      float nameWidth = right - 74f - nameX;
      String name = fit(bodyFont, 11f, patientName, nameWidth);
      drawText(stream, bodyFont, 11f, nameX, top - 62f, name);
      stream.setStrokingColor(LINE);
      stream.setLineWidth(0.8f);
      stream.moveTo(nameX, top - 66f);
      stream.lineTo(nameX + nameWidth, top - 66f);
      stream.stroke();

      y = top - 96f;
      stream.setNonStrokingColor(INK);
      String heading =
          dayIso == null || dayIso.isBlank()
              ? "HISTÓRICO DE EVOLUÇÃO"
              : "EVOLUÇÃO DE " + formatDate(dayIso);
      drawText(stream, bodyBold, 10f, left, y, heading);
      y -= 18f;
    }

    void writeMuted(String text) throws IOException {
      ensureSpace(16f);
      stream.setNonStrokingColor(INK);
      drawText(stream, bodyFont, 10f, left, y, text);
      y -= 16f;
    }

    void writeNote(EvolutionNote note) throws IOException {
      String date = formatDate(note.getRecordedAt());
      String professional = note.getProfessional() == null ? "" : note.getProfessional().trim();
      String header = date;
      if (!professional.isBlank()) {
        header = header.isBlank() ? professional : header + "  -  " + professional;
      }
      if (note.getPainLevel() != null) {
        header =
            header.isBlank()
                ? "Dor " + note.getPainLevel() + "/10"
                : header + "  -  Dor " + note.getPainLevel() + "/10";
      }

      List<String> contentLines = wrapContent(bodyFont, 10f, note.getContent(), right - left);
      float needed = 16f + contentLines.size() * 13f + 14f;
      if (needed > y - bottom && y < PDRectangle.A4.getHeight() - 160f) {
        startPage();
      }
      ensureSpace(28f);

      stream.setNonStrokingColor(INK);
      if (!header.isBlank()) {
        drawText(stream, bodyBold, 10f, left, y, fit(bodyBold, 10f, header, right - left));
        y -= 14f;
      }

      if (contentLines.isEmpty()) {
        contentLines = List.of("");
      }
      for (String line : contentLines) {
        ensureSpace(13f);
        stream.setNonStrokingColor(INK);
        if (!line.isEmpty()) {
          drawText(stream, bodyFont, 10f, left, y, line);
        }
        y -= 13f;
      }

      y -= 6f;
      ensureSpace(10f);
      stream.setStrokingColor(RULE);
      stream.setLineWidth(0.4f);
      stream.moveTo(left, y + 6f);
      stream.lineTo(right, y + 6f);
      stream.stroke();
      y -= 12f;
    }

    void close() throws IOException {
      closeStream();
    }

    private void ensureSpace(float height) throws IOException {
      if (y - height < bottom) {
        startPage();
      }
    }

    private void closeStream() throws IOException {
      if (stream != null) {
        stream.close();
        stream = null;
      }
    }

    private List<String> wrapContent(PDType0Font font, float size, String text, float width) throws IOException {
      List<String> lines = new ArrayList<>();
      if (text == null || text.isBlank()) {
        return lines;
      }
      String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
      for (String paragraph : normalized.split("\n", -1)) {
        if (paragraph.isBlank()) {
          lines.add("");
          continue;
        }
        String remaining = paragraph.replaceAll("\\s+", " ").trim();
        while (!remaining.isEmpty()) {
          if (textWidth(font, size, remaining) <= width) {
            lines.add(remaining);
            break;
          }
          int cut = remaining.length();
          while (cut > 1 && textWidth(font, size, remaining.substring(0, cut)) > width) {
            cut--;
          }
          int space = remaining.lastIndexOf(' ', cut);
          if (space >= Math.max(8, cut / 3)) {
            cut = space;
          }
          lines.add(remaining.substring(0, cut).trim());
          remaining = remaining.substring(cut).trim();
        }
      }
      while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
        lines.remove(lines.size() - 1);
      }
      return lines;
    }

    private String fit(PDType0Font font, float size, String text, float width) throws IOException {
      if (text == null) {
        return "";
      }
      if (textWidth(font, size, text) <= width) {
        return text;
      }
      String ellipsis = "…";
      int cut = text.length();
      while (cut > 0 && textWidth(font, size, text.substring(0, cut) + ellipsis) > width) {
        cut--;
      }
      return text.substring(0, cut) + ellipsis;
    }

    private float textWidth(PDType0Font font, float size, String text) throws IOException {
      return font.getStringWidth(text) / 1000f * size;
    }

    private void drawText(
        PDPageContentStream stream, PDType0Font font, float size, float x, float y, String text)
        throws IOException {
      if (text == null || text.isEmpty()) {
        return;
      }
      stream.beginText();
      stream.setFont(font, size);
      stream.newLineAtOffset(x, y);
      stream.showText(text);
      stream.endText();
    }

    private String formatDate(String isoDate) {
      if (isoDate == null || isoDate.length() < 10) {
        return isoDate == null ? "" : isoDate;
      }
      return isoDate.substring(8, 10) + "/" + isoDate.substring(5, 7) + "/" + isoDate.substring(0, 4);
    }
  }
}
