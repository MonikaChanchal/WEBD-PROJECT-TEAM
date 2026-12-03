package com.example.portfolio.service;

import com.example.portfolio.dto.Dtos.*;
import com.example.portfolio.util.Texts;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Builds a strict one-page A4 resume with PDFBox. Content that does not fit is dropped, never wrapped to page 2. */
@Service
public class ResumeService {
    private static final float MARGIN = 50f;
    private static final float WIDTH = PDRectangle.A4.getWidth() - 2 * MARGIN;
    private static final float BOTTOM = 50f;

    private final PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private final PDFont oblique = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);

    public byte[] build(PortfolioDto p) {
        try (PDDocument doc = new PDDocument()) {
            PDDocumentInformation info = new PDDocumentInformation();
            info.setTitle(clean(p.displayName()) + " - Resume");
            info.setCreator("GitHub Portfolio Generator");
            doc.setDocumentInformation(info);

            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                Pen pen = new Pen(cs, page.getMediaBox().getHeight() - MARGIN);
                draw(pen, cs, p, page.getMediaBox().getHeight());
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not build resume", e);
        }
    }

    private void draw(Pen pen, PDPageContentStream cs, PortfolioDto p, float pageHeight) throws IOException {
        Color accent = new Color(0x1f, 0x3a, 0x5f);
        Color grey = new Color(0x55, 0x55, 0x55);

        cs.setNonStrokingColor(accent);
        cs.addRect(0, pageHeight - 16, PDRectangle.A4.getWidth(), 16);
        cs.fill();
        cs.setNonStrokingColor(Color.BLACK);

        pen.y -= 8;
        pen.text(bold, 24, clean(p.displayName()), accent);
        pen.y -= 4;
        if (!Texts.blank(p.headline())) pen.paragraph(regular, 11.5f, clean(p.headline()), Color.BLACK, 14);

        List<String> contact = new ArrayList<>();
        if (!Texts.blank(p.location())) contact.add(clean(p.location()));
        if (!Texts.blank(p.githubUrl())) contact.add(clean(p.githubUrl()));
        if (!Texts.blank(p.websiteUrl())) contact.add(clean(p.websiteUrl()));
        if (!contact.isEmpty()) pen.paragraph(regular, 9.5f, String.join("   |   ", contact), grey, 12);

        if (!Texts.blank(p.summary())) {
            pen.section("Summary", accent);
            pen.paragraph(regular, 10f, clean(p.summary()), Color.BLACK, 13);
        }

        if (!p.languages().isEmpty()) {
            pen.section("Languages", accent);
            List<String> langs = new ArrayList<>();
            for (LangShare l : p.languages()) langs.add(clean(l.name()) + " " + Math.round(l.percent()) + "%");
            pen.paragraph(regular, 10f, String.join(",  ", langs), Color.BLACK, 13);
        }

        Set<String> topics = new LinkedHashSet<>();
        for (ProjectDto pr : p.projects()) topics.addAll(pr.topics());
        if (!topics.isEmpty()) {
            pen.section("Technologies", accent);
            List<String> t = new ArrayList<>(topics);
            pen.paragraph(regular, 10f, clean(String.join(",  ", t.subList(0, Math.min(14, t.size())))), Color.BLACK, 13);
        }

        pen.section("Selected projects", accent);
        for (ProjectDto pr : p.projects()) {
            String meta = "";
            if (!Texts.blank(pr.language())) meta += pr.language();
            if (pr.stars() > 0) meta += (meta.isEmpty() ? "" : ", ") + pr.stars() + " stars";
            String head = clean(Texts.cut(pr.title(), 70)) + (meta.isEmpty() ? "" : "  (" + clean(meta) + ")");
            String body = !Texts.blank(pr.blurb()) ? pr.blurb() : pr.description();
            int needed = 40 + (Texts.blank(body) ? 0 : 26) + (Texts.blank(pr.url()) ? 0 : 12);
            if (!pen.fits(needed)) break;
            pen.text(bold, 10.5f, head, Color.BLACK);
            if (!Texts.blank(body)) pen.paragraph(regular, 9.5f, clean(Texts.cut(body, 260)), Color.BLACK, 12);
            if (!Texts.blank(pr.url())) pen.text(oblique, 8.5f, clean(pr.url()), grey);
            pen.y -= 6;
        }
    }

    /** Keeps only characters the built-in WinAnsi Helvetica can encode. */
    static String clean(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            switch (cp) {
                case 0x2018, 0x2019 -> b.append('\'');
                case 0x201C, 0x201D -> b.append('"');
                case 0x2013, 0x2014 -> b.append('-');
                case 0x2022 -> b.append('-');
                case 0x2026 -> b.append("...");
                case '\n', '\r', '\t' -> b.append(' ');
                default -> {
                    if ((cp >= 0x20 && cp <= 0x7E) || (cp >= 0xA1 && cp <= 0xFF)) b.append((char) cp);
                    else if (cp > 0xFF && Character.isLetterOrDigit(cp)) b.append('?');
                }
            }
        }
        return b.toString().replaceAll("\\s+", " ").trim();
    }

    /** Tiny text cursor that writes top-down and refuses to go below the bottom margin. */
    private final class Pen {
        final PDPageContentStream cs;
        float y;

        Pen(PDPageContentStream cs, float y) {
            this.cs = cs;
            this.y = y;
        }

        boolean fits(float height) {
            return y - height > BOTTOM;
        }

        void text(PDFont font, float size, String text, Color color) throws IOException {
            if (!fits(size + 4)) return;
            y -= size;
            cs.beginText();
            cs.setFont(font, size);
            cs.setNonStrokingColor(color);
            cs.newLineAtOffset(MARGIN, y);
            cs.showText(text);
            cs.endText();
            y -= 3;
        }

        void paragraph(PDFont font, float size, String text, Color color, float leading) throws IOException {
            for (String line : wrap(font, size, text)) {
                if (!fits(leading)) return;
                y -= leading;
                cs.beginText();
                cs.setFont(font, size);
                cs.setNonStrokingColor(color);
                cs.newLineAtOffset(MARGIN, y + (leading - size) / 2);
                cs.showText(line);
                cs.endText();
            }
            y -= 2;
        }

        void section(String title, Color accent) throws IOException {
            if (!fits(40)) return;
            y -= 10;
            text(bold, 11, title, accent);
            cs.setStrokingColor(accent);
            cs.setLineWidth(0.7f);
            cs.moveTo(MARGIN, y);
            cs.lineTo(MARGIN + WIDTH, y);
            cs.stroke();
            y -= 3;
        }

        List<String> wrap(PDFont font, float size, String text) throws IOException {
            List<String> lines = new ArrayList<>();
            StringBuilder cur = new StringBuilder();
            for (String word : text.split(" ")) {
                if (word.isEmpty()) continue;
                String test = cur.length() == 0 ? word : cur + " " + word;
                if (font.getStringWidth(test) / 1000f * size > WIDTH && cur.length() > 0) {
                    lines.add(cur.toString());
                    cur = new StringBuilder(word);
                } else {
                    cur = new StringBuilder(test);
                }
            }
            if (cur.length() > 0) lines.add(cur.toString());
            return lines;
        }
    }
}
