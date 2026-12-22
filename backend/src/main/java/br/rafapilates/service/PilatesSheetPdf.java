package br.rafapilates.service;

import br.rafapilates.domain.PilatesEvolution;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

@Service
public class PilatesSheetPdf {
  private static final int SESSIONS_PER_PAGE = 3;
  private static final Color INK = new Color(0x2c, 0x2c, 0x2c);
  private static final Color TITLE = new Color(0x8a, 0x6a, 0x32);
  private static final Color LINE = new Color(0x2c, 0x2c, 0x2c);

  public byte[] render(String studentName, List<PilatesEvolution> sessionsNewestFirst) {
    List<PilatesEvolution> sessions = sessionsNewestFirst == null ? List.of() : sessionsNewestFirst;
    try (PDDocument document = new PDDocument();
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      PDType0Font titleFont = loadFont(document, "fonts/PlayfairDisplay-SemiBold.ttf");
      PDType0Font bodyFont = loadFont(document, "fonts/NunitoSans-Regular.ttf");
      PDType0Font bodyBold = loadFont(document, "fonts/NunitoSans-Bold.ttf");
      PDImageXObject logo = loadLogo(document);

      int pageCount = Math.max(1, (sessions.size() + SESSIONS_PER_PAGE - 1) / SESSIONS_PER_PAGE);
      for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
          drawPage(
              stream,
              titleFont,
              bodyFont,
              bodyBold,
              logo,
              studentName == null ? "" : studentName,
              sessions,
              pageIndex);
        }
      }
      document.save(output);
      return output.toByteArray();
    } catch (IOException error) {
      throw new IllegalStateException("Não foi possível gerar a ficha de Pilates.", error);
    }
  }

  private void drawPage(
      PDPageContentStream stream,
      PDType0Font titleFont,
      PDType0Font bodyFont,
      PDType0Font bodyBold,
      PDImageXObject logo,
      String studentName,
      List<PilatesEvolution> sessions,
      int pageIndex)
      throws IOException {
    float pageWidth = PDRectangle.A4.getWidth();
    float pageHeight = PDRectangle.A4.getHeight();
    float margin = 28f;
    float left = margin + 16f;
    float right = pageWidth - margin - 16f;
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
    drawText(stream, titleFont, 13.5f, left, top - 36f, "FICHA DE EVOLUÇÃO DIÁRIA PILATES");

    stream.setNonStrokingColor(INK);
    drawText(stream, bodyBold, 11f, left, top - 62f, "ALUNO:");
    float nameX = left + 52f;
    float nameWidth = right - logoWidthReserve() - nameX;
    String name = fit(bodyFont, 11f, studentName, nameWidth);
    drawText(stream, bodyFont, 11f, nameX, top - 62f, name);
    stream.setStrokingColor(LINE);
    stream.setLineWidth(0.8f);
    stream.moveTo(nameX, top - 66f);
    stream.lineTo(nameX + nameWidth, top - 66f);
    stream.stroke();

    float blocksTop = top - 86f;
    float blocksBottom = margin + 18f;
    float gap = 10f;
    float blockHeight = (blocksTop - blocksBottom - gap * 2) / SESSIONS_PER_PAGE;
    int start = pageIndex * SESSIONS_PER_PAGE;
    for (int slot = 0; slot < SESSIONS_PER_PAGE; slot++) {
      int sessionIndex = start + slot;
      PilatesEvolution session = sessionIndex < sessions.size() ? sessions.get(sessionIndex) : null;
      float blockTop = blocksTop - slot * (blockHeight + gap);
      drawSession(stream, bodyFont, bodyBold, left, right, blockTop, blockHeight, session);
    }
  }

  private void drawSession(
      PDPageContentStream stream,
      PDType0Font bodyFont,
      PDType0Font bodyBold,
      float left,
      float right,
      float blockTop,
      float blockHeight,
      PilatesEvolution session)
      throws IOException {
    Set<String> checked = entradaCodes(session);
    stream.setNonStrokingColor(INK);
    drawText(stream, bodyBold, 10f, left, blockTop - 12f, "ENTRADA:");

    float rowY = blockTop - 30f;
    float rowStep = 15f;
    float leftCol = left;
    float rightCol = left + 108f;

    drawCheck(stream, bodyFont, leftCol, rowY, "CADILAC", checked.contains("CADILAC"));
    drawCheckRow(
        stream,
        bodyFont,
        rightCol,
        rowY,
        right,
        List.of(
            item("ALONG.", checked.contains("ALONG")),
            item("MMSS", checked.contains("MMSS")),
            item("MMII", checked.contains("MMII")),
            item("CADEIA ANT.", checked.contains("CADEIA_ANT")),
            item("CADEIA POST.", checked.contains("CADEIA_POST"))));

    drawCheck(stream, bodyFont, leftCol, rowY - rowStep, "REFORMER", checked.contains("REFORMER"));
    drawCheck(stream, bodyFont, leftCol, rowY - rowStep * 2, "CHAIR", checked.contains("CHAIR"));
    drawCheckRow(
        stream,
        bodyFont,
        rightCol,
        rowY - rowStep * 2,
        right,
        List.of(
            item("FORT.", checked.contains("FORT")),
            item("MMSS", checked.contains("MMSS")),
            item("MMII", checked.contains("MMII")),
            item("GLÚTEO", checked.contains("GLUTEO")),
            item("ABDOMEN", checked.contains("ABDOMEN")),
            item("OUTROS", checked.contains("OUTROS_EXERCICIO"))));

    drawCheck(stream, bodyFont, leftCol, rowY - rowStep * 3, "BARREL", checked.contains("BARREL"));
    drawCheck(stream, bodyFont, leftCol, rowY - rowStep * 4, "SOLO", checked.contains("SOLO"));
    drawCheck(stream, bodyFont, rightCol, rowY - rowStep * 4, "MOBILIZAÇÃO", checked.contains("MOBILIZACAO"));
    drawCheck(stream, bodyFont, leftCol, rowY - rowStep * 5, "OUTROS", checked.contains("OUTROS_APARELHO"));

    float saidaTop = rowY - rowStep * 5 - 22f;
    drawText(stream, bodyBold, 10f, left, saidaTop, "SAÍDA:");
    String saida = session == null || session.getSaida() == null ? "" : session.getSaida().trim();
    float saidaWidth = right - left - 168f;
    List<String> lines = wrap(bodyFont, 9f, saida, saidaWidth, 4);
    float lineY = saidaTop - 16f;
    for (String line : lines) {
      drawText(stream, bodyFont, 9f, left, lineY, line);
      lineY -= 12f;
    }
    stream.setStrokingColor(new Color(0xbb, 0xbb, 0xbb));
    stream.setLineWidth(0.4f);
    for (int i = 0; i < 3; i++) {
      float y = saidaTop - 18f - i * 13f;
      if (y < blockTop - blockHeight + 8f) {
        break;
      }
      stream.moveTo(left, y);
      stream.lineTo(left + saidaWidth, y);
      stream.stroke();
    }

    float signX = right - 150f;
    float signY = blockTop - blockHeight + 36f;
    stream.setNonStrokingColor(INK);
    drawText(stream, bodyFont, 8.5f, signX, signY + 22f, "Assinatura fisioterapeuta");
    String signature =
        session == null || session.getTherapistSignature() == null ? "" : session.getTherapistSignature().trim();
    if (!signature.isBlank()) {
      drawText(stream, bodyFont, 9.5f, signX, signY + 10f, fit(bodyFont, 9.5f, signature, 148f));
    }
    stream.setStrokingColor(LINE);
    stream.setLineWidth(0.6f);
    stream.moveTo(signX, signY + 6f);
    stream.lineTo(signX + 148f, signY + 6f);
    stream.stroke();

    String date = session == null ? "" : formatDate(session.getSessionDate());
    drawText(stream, bodyFont, 8.5f, signX, signY - 8f, "DATA:");
    if (date.isBlank()) {
      drawText(stream, bodyFont, 9f, signX + 36f, signY - 8f, "____ / ____ / ______");
    } else {
      drawText(stream, bodyFont, 9.5f, signX + 36f, signY - 8f, date);
    }
  }

  private void drawCheckRow(
      PDPageContentStream stream,
      PDType0Font font,
      float startX,
      float y,
      float right,
      List<CheckItem> items)
      throws IOException {
    float x = startX;
    for (CheckItem item : items) {
      float width = 14f + textWidth(font, 8f, item.label) + 8f;
      if (x + width > right + 2f) {
        break;
      }
      drawCheck(stream, font, x, y, item.label, item.checked);
      x += width;
    }
  }

  private void drawCheck(
      PDPageContentStream stream, PDType0Font font, float x, float y, String label, boolean checked)
      throws IOException {
    float size = 8f;
    stream.setStrokingColor(INK);
    stream.setLineWidth(0.8f);
    stream.addRect(x, y, size, size);
    stream.stroke();
    if (checked) {
      stream.setLineWidth(1.1f);
      stream.moveTo(x + 1.5f, y + 3.6f);
      stream.lineTo(x + 3.2f, y + 1.6f);
      stream.lineTo(x + 6.6f, y + 6.5f);
      stream.stroke();
    }
    stream.setNonStrokingColor(INK);
    drawText(stream, font, 8f, x + size + 3f, y + 1.1f, label);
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

  private List<String> wrap(PDType0Font font, float size, String text, float width, int maxLines)
      throws IOException {
    List<String> lines = new ArrayList<>();
    if (text == null || text.isBlank()) {
      return lines;
    }
    String remaining = text.replace('\n', ' ').replaceAll("\\s+", " ").trim();
    while (!remaining.isEmpty() && lines.size() < maxLines) {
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
      String line = remaining.substring(0, cut).trim();
      remaining = remaining.substring(cut).trim();
      if (lines.size() == maxLines - 1 && !remaining.isEmpty()) {
        lines.add(fit(font, size, line + " " + remaining, width));
        break;
      }
      lines.add(line);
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

  private Set<String> entradaCodes(PilatesEvolution session) {
    Set<String> codes = new LinkedHashSet<>();
    if (session == null || session.getEntrada() == null || session.getEntrada().isBlank()) {
      return codes;
    }
    for (String part : session.getEntrada().split(",")) {
      if (!part.isBlank()) {
        codes.add(part.trim());
      }
    }
    return codes;
  }

  private String formatDate(String isoDate) {
    if (isoDate == null || isoDate.length() < 10) {
      return isoDate == null ? "" : isoDate;
    }
    return isoDate.substring(8, 10) + "/" + isoDate.substring(5, 7) + "/" + isoDate.substring(0, 4);
  }

  private float logoWidthReserve() {
    return 74f;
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

  private CheckItem item(String label, boolean checked) {
    return new CheckItem(label, checked);
  }

  private record CheckItem(String label, boolean checked) {}
}
