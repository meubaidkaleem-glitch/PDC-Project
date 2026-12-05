package org.districompute.app.report;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/**
 * A small flowing layout on A4 pages with PDFBox: headings, wrapped paragraphs, key-value lists, tables that repeat
 * their header on a new page, horizontal bar charts, and line charts on linear or logarithmic axes. Text is set in the standard Helvetica and Courier fonts;
 * characters they cannot encode (outside Windows-1252) are replaced by '?', which {@code docs/reports.md} states.
 */
final class PdfReport {

    private static final float MARGIN = 48;
    private static final float WIDTH = PDRectangle.A4.getWidth() - 2 * MARGIN;
    private static final float TOP = PDRectangle.A4.getHeight() - MARGIN;
    private static final float BOTTOM = MARGIN + 24;
    private static final Color INK = new Color(0x0f, 0x17, 0x2a);
    private static final Color MUTED = new Color(0x47, 0x55, 0x69);
    private static final Color RULE = new Color(0xe2, 0xe8, 0xf0);
    private static final Color HEADER_FILL = new Color(0xf1, 0xf5, 0xf9);
    private static final Color BAR = new Color(0x2a, 0x78, 0xd6);
    /** Series colours of line charts, in order. */
    private static final Color[] SERIES = {BAR, new Color(0xe8, 0x71, 0x0a), new Color(0x1a, 0x9e, 0x5c),
        new Color(0x8b, 0x5c, 0xf6), new Color(0xd9, 0x3f, 0x3f), new Color(0x0f, 0x9f, 0xb5)};

    private final PDDocument document = new PDDocument();
    private final PDFont regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private final PDFont bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private final PDFont mono = new PDType1Font(Standard14Fonts.FontName.COURIER);
    private final Map<PDFont, Map<Character, Boolean>> encodable = new HashMap<>();
    private final String footer;
    private PDPageContentStream content;
    private float y;

    PdfReport(String title, String subtitle, String footer, Calendar created) {
        this.footer = footer;
        PDDocumentInformation info = document.getDocumentInformation();
        info.setTitle(safe(title, regular));
        info.setCreator("DistriCompute");
        info.setProducer("DistriCompute with Apache PDFBox");
        info.setCreationDate(created);
        newPage();
        text(title, bold, 18, MARGIN, y - 18, INK);
        y -= 26;
        if (subtitle != null && !subtitle.isBlank()) {
            for (String line : wrap(subtitle, regular, 11, WIDTH)) {
                text(line, regular, 11, MARGIN, y - 11, MUTED);
                y -= 15;
            }
        }
        y -= 6;
        rule();
    }

    /** Starts a section. */
    void heading(String text) {
        heading(text, 0);
    }

    /**
     * Starts a section whose first block needs {@code keepWithNext} points, so that the heading never ends a page
     * while its content starts the next one.
     */
    void heading(String text, float keepWithNext) {
        ensure(40 + keepWithNext);
        y -= 12;
        text(text, bold, 12.5f, MARGIN, y - 12.5f, INK);
        y -= 20;
    }

    /** A wrapped paragraph. */
    void paragraph(String text) {
        lines(text, regular, 9.5f, INK, 0);
        y -= 4;
    }

    /** A wrapped paragraph in smaller, muted type. */
    void note(String text) {
        lines(text, regular, 8, MUTED, 0);
        y -= 4;
    }

    /** A bulleted item. */
    void bullet(String text) {
        List<String> wrapped = wrap(text, regular, 9.5f, WIDTH - 12);
        for (int i = 0; i < wrapped.size(); i++) {
            ensure(13);
            if (i == 0) {
                text("•", regular, 9.5f, MARGIN, y - 9.5f, INK);
            }
            text(wrapped.get(i), regular, 9.5f, MARGIN + 12, y - 9.5f, INK);
            y -= 13;
        }
        y -= 2;
    }

    /** Two columns: names in muted type, values wrapped. */
    void keyValues(List<String[]> items) {
        float keyWidth = 150;
        for (String[] item : items) {
            List<String> values = wrap(item[1] == null ? "-" : item[1], regular, 9.5f, WIDTH - keyWidth);
            ensure(13 * Math.min(values.size(), 3));
            text(item[0], regular, 9.5f, MARGIN, y - 9.5f, MUTED);
            for (String line : values) {
                ensure(13);
                text(line, regular, 9.5f, MARGIN + keyWidth, y - 9.5f, INK);
                y -= 13;
            }
        }
        y -= 4;
    }

    /**
     * A table; cells wrap, the header repeats after a page break.
     *
     * @param headers column titles
     * @param widths relative column widths
     * @param rows rows of cells
     * @param monospaced columns set in Courier (for digests and ids)
     */
    void table(String[] headers, float[] widths, List<String[]> rows, boolean... monospaced) {
        float total = 0;
        for (float w : widths) {
            total += w;
        }
        float[] cols = new float[widths.length];
        for (int i = 0; i < widths.length; i++) {
            cols[i] = widths[i] / total * WIDTH;
        }
        float size = 8.5f;
        tableHeader(headers, cols, size);
        for (String[] row : rows) {
            List<List<String>> cells = new ArrayList<>();
            int height = 1;
            for (int i = 0; i < cols.length; i++) {
                PDFont font = i < monospaced.length && monospaced[i] ? mono : regular;
                List<String> lines = wrap(i < row.length && row[i] != null ? row[i] : "-", font, size, cols[i] - 6);
                cells.add(lines);
                height = Math.max(height, lines.size());
            }
            float rowHeight = height * 11 + 5;
            if (y - rowHeight < BOTTOM) {
                newPage();
                tableHeader(headers, cols, size);
            }
            float x = MARGIN;
            for (int i = 0; i < cols.length; i++) {
                PDFont font = i < monospaced.length && monospaced[i] ? mono : regular;
                float lineY = y - 3 - size;
                for (String line : cells.get(i)) {
                    text(line, font, size, x + 3, lineY, INK);
                    lineY -= 11;
                }
                x += cols[i];
            }
            y -= rowHeight;
            line(MARGIN, y, MARGIN + WIDTH, y, RULE, 0.5f);
        }
        y -= 8;
    }

    /**
     * Horizontal bars, one per label, scaled to the largest value; the value is printed after each bar. The title
     * starts on the same page as the bars.
     *
     * @param title caption above the chart
     * @param labels bar labels
     * @param values values (non-negative)
     * @param format formats a value for printing
     * @param reference a value to mark with a dashed line (for example 1 for speedups), or null
     */
    void barChart(String title, List<String> labels, List<Double> values,
            java.util.function.DoubleFunction<String> format, Double reference) {
        float labelWidth = 150;
        float valueWidth = 70;
        float plot = WIDTH - labelWidth - valueWidth;
        double max = values.stream().mapToDouble(Double::doubleValue).max().orElse(1);
        if (reference != null) {
            max = Math.max(max, reference);
        }
        max = max <= 0 ? 1 : max;
        float barHeight = 12;
        float gap = 6;
        ensure(Math.min(labels.size(), 10) * (barHeight + gap) + 30);
        lines(title, regular, 9.5f, INK, 0);
        y -= 4;
        float chartTop = y;
        for (int i = 0; i < labels.size(); i++) {
            if (y - barHeight - gap < BOTTOM) {
                newPage();
                chartTop = y;
            }
            String label = wrap(labels.get(i), regular, 8.5f, labelWidth - 8).get(0);
            text(label, regular, 8.5f, MARGIN, y - 10, INK);
            float length = (float) (values.get(i) / max * plot);
            content(c -> {
                c.setNonStrokingColor(BAR);
                c.addRect(MARGIN + labelWidth, y - barHeight, Math.max(1, length), barHeight);
                c.fill();
            });
            text(format.apply(values.get(i)), regular, 8.5f, MARGIN + labelWidth + length + 4, y - 10, MUTED);
            y -= barHeight + gap;
        }
        if (reference != null) {
            float x = MARGIN + labelWidth + (float) (reference / max * plot);
            float top = chartTop + 2;
            float bottom = y + gap - 2;
            content(c -> {
                c.setStrokingColor(MUTED);
                c.setLineWidth(0.75f);
                c.setLineDashPattern(new float[] {3, 3}, 0);
                c.moveTo(x, top);
                c.lineTo(x, bottom);
                c.stroke();
                c.setLineDashPattern(new float[] {}, 0);
            });
            text(format.apply(reference), regular, 7.5f, x + 2, bottom - 9, MUTED);
            y -= 10;
        }
        y -= 6;
    }

    /**
     * A series of a line chart.
     *
     * @param name legend label
     * @param points {x, y} pairs
     * @param dashed whether the line is dashed (a model rather than a measurement); a dashed series has no markers
     */
    record Series(String name, List<double[]> points, boolean dashed) {
    }

    private static final float PLOT_HEIGHT = 165;

    /** The height a line chart with this many series needs on one page: caption, plot, axis labels and legend. */
    static float lineChartHeight(int seriesCount) {
        return PLOT_HEIGHT + 70 + (float) Math.ceil(seriesCount / 3.0) * 12;
    }

    /**
     * A line chart with a legend. Points that a logarithmic axis cannot show (zero or negative) are left out.
     *
     * @param title caption above the chart
     * @param series the series, coloured in order
     * @param logX whether the x axis is logarithmic
     * @param logY whether the y axis is logarithmic
     * @param xLabel x axis label
     * @param yLabel y axis label
     * @param xFormat formats x tick labels
     * @param yFormat formats y tick labels
     */
    void lineChart(String title, List<Series> series, boolean logX, boolean logY, String xLabel, String yLabel,
            java.util.function.DoubleFunction<String> xFormat, java.util.function.DoubleFunction<String> yFormat) {
        List<List<double[]>> shown = new ArrayList<>();
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        for (Series s : series) {
            List<double[]> kept = s.points().stream().filter(p -> Double.isFinite(p[0]) && Double.isFinite(p[1])
                    && (!logX || p[0] > 0) && (!logY || p[1] > 0)).sorted((a, b) -> Double.compare(a[0], b[0]))
                    .toList();
            shown.add(kept);
            for (double[] p : kept) {
                minX = Math.min(minX, p[0]);
                maxX = Math.max(maxX, p[0]);
                minY = Math.min(minY, p[1]);
                maxY = Math.max(maxY, p[1]);
            }
        }
        if (minX > maxX) {
            return;
        }
        if (!logY) {
            minY = Math.min(0, minY);
        }
        double[] xRange = range(minX, maxX, logX);
        double[] yRange = range(minY, maxY, logY);
        float plotHeight = PLOT_HEIGHT;
        float axisWidth = 52;
        ensure(lineChartHeight(series.size()));
        lines(title, regular, 9.5f, INK, 0);
        y -= 16;
        float left = MARGIN + axisWidth;
        float width = WIDTH - axisWidth - 8;
        float top = y;
        float bottom = y - plotHeight;
        content(c -> {
            c.setStrokingColor(RULE);
            c.setLineWidth(0.75f);
            c.addRect(left, bottom, width, plotHeight);
            c.stroke();
        });
        float labelEnd = Float.NEGATIVE_INFINITY;
        for (double tick : xTicks(shown, xRange, logX)) {
            float x = left + (float) (position(tick, xRange, logX) * width);
            line(x, bottom, x, bottom - 3, MUTED, 0.5f);
            String label = xFormat.apply(tick);
            float labelWidth = width(safe(label, regular), regular, 7.5f);
            if (x - labelWidth / 2 >= labelEnd + 4) {
                // Labels of values too close to the previous one are left out rather than drawn over it.
                text(label, regular, 7.5f, x - labelWidth / 2, bottom - 12, MUTED);
                labelEnd = x + labelWidth / 2;
            }
        }
        for (double tick : ticks(yRange, logY)) {
            float ty = bottom + (float) (position(tick, yRange, logY) * plotHeight);
            line(left, ty, left + width, ty, RULE, 0.5f);
            String label = yFormat.apply(tick);
            text(label, regular, 7.5f, left - 4 - width(safe(label, regular), regular, 7.5f), ty - 2.5f, MUTED);
        }
        for (int i = 0; i < series.size(); i++) {
            List<double[]> points = shown.get(i);
            Color color = SERIES[i % SERIES.length];
            boolean dashed = series.get(i).dashed();
            float[] xs = new float[points.size()];
            float[] ys = new float[points.size()];
            for (int k = 0; k < points.size(); k++) {
                xs[k] = left + (float) (position(points.get(k)[0], xRange, logX) * width);
                ys[k] = bottom + (float) (position(points.get(k)[1], yRange, logY) * plotHeight);
            }
            content(c -> {
                c.setStrokingColor(color);
                c.setNonStrokingColor(color);
                c.setLineWidth(dashed ? 1f : 1.5f);
                if (dashed) {
                    c.setLineDashPattern(new float[] {4, 3}, 0);
                }
                for (int k = 0; k < xs.length; k++) {
                    if (k == 0) {
                        c.moveTo(xs[k], ys[k]);
                    } else {
                        c.lineTo(xs[k], ys[k]);
                    }
                }
                if (xs.length > 1) {
                    c.stroke();
                }
                c.setLineDashPattern(new float[] {}, 0);
                if (!dashed) {
                    for (int k = 0; k < xs.length; k++) {
                        c.addRect(xs[k] - 2, ys[k] - 2, 4, 4);
                    }
                    c.fill();
                }
            });
        }
        String xCaption = xLabel + (logX ? " (log scale)" : "");
        text(xCaption, regular, 8, left + width / 2 - width(safe(xCaption, regular), regular, 8) / 2, bottom - 24,
                INK);
        String yCaption = yLabel + (logY ? " (log scale)" : "");
        text(yCaption, regular, 8, MARGIN, top + 4, MUTED);
        y = bottom - 38;
        float x = left;
        for (int i = 0; i < series.size(); i++) {
            Color color = SERIES[i % SERIES.length];
            String name = safe(series.get(i).name(), regular);
            float entry = 22 + width(name, regular, 8) + 14;
            if (x + entry > MARGIN + WIDTH && x > left) {
                x = left;
                y -= 12;
            }
            float lx = x;
            float ly = y;
            boolean dashed = series.get(i).dashed();
            content(c -> {
                c.setStrokingColor(color);
                c.setLineWidth(1.5f);
                if (dashed) {
                    c.setLineDashPattern(new float[] {4, 3}, 0);
                }
                c.moveTo(lx, ly + 3);
                c.lineTo(lx + 16, ly + 3);
                c.stroke();
                c.setLineDashPattern(new float[] {}, 0);
            });
            text(name, regular, 8, lx + 20, ly, INK);
            x += entry;
        }
        y -= 16;
    }

    private static double[] range(double min, double max, boolean log) {
        if (log) {
            double low = Math.log10(min);
            double high = Math.log10(max);
            if (high - low < 1e-9) {
                low -= 0.5;
                high += 0.5;
            }
            double pad = (high - low) * 0.06;
            return new double[] {low - pad, high + pad};
        }
        if (max - min < 1e-12) {
            max = min + (min == 0 ? 1 : Math.abs(min));
        }
        double pad = (max - min) * 0.06;
        return new double[] {min < 0 ? min - pad : Math.max(0, min - pad), max + pad};
    }

    private static double position(double value, double[] range, boolean log) {
        double v = log ? Math.log10(value) : value;
        return (v - range[0]) / (range[1] - range[0]);
    }

    /** Tick values: powers of ten (with 2 and 5 when the range is short) on a log axis, round steps otherwise. */
    /**
     * Ticks of a line chart's x axis. A logarithmic axis with at most ten distinct x values (numbers of threads,
     * doubling problem sizes) is ticked at those values, so that every point has its label: round ticks such as
     * 1, 2, 5 would leave a point at 4 unlabelled.
     */
    static List<Double> xTicks(List<List<double[]>> shown, double[] range, boolean log) {
        List<Double> values = shown.stream().flatMap(List::stream).map(p -> p[0]).distinct().sorted().toList();
        return log && values.size() <= 10 ? values : ticks(range, log);
    }

    static List<Double> ticks(double[] range, boolean log) {
        List<Double> ticks = new ArrayList<>();
        if (log) {
            int first = (int) Math.floor(range[0]);
            int last = (int) Math.ceil(range[1]);
            double[] multiples = range[1] - range[0] <= 2 ? new double[] {1, 2, 5} : new double[] {1};
            for (int e = first; e <= last; e++) {
                for (double m : multiples) {
                    double value = m * Math.pow(10, e);
                    double lg = Math.log10(value);
                    if (lg >= range[0] && lg <= range[1]) {
                        ticks.add(value);
                    }
                }
            }
            return ticks;
        }
        double span = range[1] - range[0];
        double raw = span / 5;
        double magnitude = Math.pow(10, Math.floor(Math.log10(raw)));
        double step = raw / magnitude < 1.5 ? magnitude : raw / magnitude < 3.5 ? 2 * magnitude
                : raw / magnitude < 7.5 ? 5 * magnitude : 10 * magnitude;
        for (double v = Math.ceil(range[0] / step) * step; v <= range[1] + step * 1e-9; v += step) {
            ticks.add(Math.abs(v) < step * 1e-9 ? 0 : v);
        }
        return ticks;
    }

    /**
     * Finishes the document: footers with page numbers on every page.
     *
     * @return the PDF
     */
    byte[] finish() {
        try {
            content.close();
            int pages = document.getNumberOfPages();
            for (int i = 0; i < pages; i++) {
                try (PDPageContentStream c = new PDPageContentStream(document, document.getPage(i),
                        PDPageContentStream.AppendMode.APPEND, true)) {
                    String text = safe(footer + "  -  page " + (i + 1) + " of " + pages, regular);
                    c.beginText();
                    c.setFont(regular, 7.5f);
                    c.setNonStrokingColor(MUTED);
                    c.newLineAtOffset(MARGIN, MARGIN - 6);
                    c.showText(text);
                    c.endText();
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            document.close();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void tableHeader(String[] headers, float[] cols, float size) {
        int height = 1;
        List<List<String>> cells = new ArrayList<>();
        for (int i = 0; i < cols.length; i++) {
            List<String> lines = wrap(headers[i], bold, size, cols[i] - 6);
            cells.add(lines);
            height = Math.max(height, lines.size());
        }
        float rowHeight = height * 11 + 5;
        ensure(rowHeight + 16);
        float top = y;
        content(c -> {
            c.setNonStrokingColor(HEADER_FILL);
            c.addRect(MARGIN, top - rowHeight, WIDTH, rowHeight);
            c.fill();
        });
        float x = MARGIN;
        for (int i = 0; i < cols.length; i++) {
            float lineY = y - 3 - size;
            for (String line : cells.get(i)) {
                text(line, bold, size, x + 3, lineY, INK);
                lineY -= 11;
            }
            x += cols[i];
        }
        y -= rowHeight;
    }

    private void lines(String text, PDFont font, float size, Color color, float indent) {
        for (String line : wrap(text, font, size, WIDTH - indent)) {
            ensure(size + 4);
            text(line, font, size, MARGIN + indent, y - size, color);
            y -= size + 3.5f;
        }
    }

    private void rule() {
        line(MARGIN, y, MARGIN + WIDTH, y, RULE, 0.75f);
        y -= 6;
    }

    /** The height left on the current page, in points (for tests of page breaks). */
    float remaining() {
        return y - BOTTOM;
    }

    private void ensure(float height) {
        if (y - height < BOTTOM) {
            newPage();
        }
    }

    private void newPage() {
        try {
            if (content != null) {
                content.close();
            }
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            content = new PDPageContentStream(document, page);
            y = TOP;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void text(String text, PDFont font, float size, float x, float baseline, Color color) {
        String safe = safe(text, font);
        content(c -> {
            c.beginText();
            c.setFont(font, size);
            c.setNonStrokingColor(color);
            c.newLineAtOffset(x, baseline);
            c.showText(safe);
            c.endText();
        });
    }

    private void line(float x1, float y1, float x2, float y2, Color color, float width) {
        content(c -> {
            c.setStrokingColor(color);
            c.setLineWidth(width);
            c.moveTo(x1, y1);
            c.lineTo(x2, y2);
            c.stroke();
        });
    }

    private interface Drawing {
        void draw(PDPageContentStream c) throws IOException;
    }

    private void content(Drawing drawing) {
        try {
            drawing.draw(content);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Lines of at most {@code width} points; long words are cut. */
    List<String> wrap(String text, PDFont font, float size, float width) {
        List<String> out = new ArrayList<>();
        for (String paragraph : safe(text, font).split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (width(candidate, font, size) <= width) {
                    line.setLength(0);
                    line.append(candidate);
                    continue;
                }
                if (!line.isEmpty()) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                String rest = word;
                while (width(rest, font, size) > width && rest.length() > 1) {
                    int cut = rest.length() - 1;
                    while (cut > 1 && width(rest.substring(0, cut), font, size) > width) {
                        cut--;
                    }
                    out.add(rest.substring(0, cut));
                    rest = rest.substring(cut);
                }
                line.append(rest);
            }
            out.add(line.toString());
        }
        return out;
    }

    private static float width(String text, PDFont font, float size) {
        try {
            return font.getStringWidth(text) / 1000 * size;
        } catch (IOException | IllegalArgumentException e) {
            return text.length() * size * 0.6f;
        }
    }

    /** Replaces characters the font cannot encode, and control characters, keeping line breaks. */
    String safe(String text, PDFont font) {
        if (text == null) {
            return "";
        }
        Map<Character, Boolean> known = encodable.computeIfAbsent(font, f -> new HashMap<>());
        StringBuilder out = new StringBuilder(text.length());
        for (char ch : text.toCharArray()) {
            if (ch == '\n') {
                out.append(ch);
            } else if (Character.isISOControl(ch)) {
                out.append(' ');
            } else if (known.computeIfAbsent(ch, c -> canEncode(font, c))) {
                out.append(ch);
            } else {
                out.append('?');
            }
        }
        return out.toString();
    }

    private static boolean canEncode(PDFont font, char ch) {
        try {
            font.encode(String.valueOf(ch));
            return true;
        } catch (IOException | IllegalArgumentException e) {
            return false;
        }
    }
}
