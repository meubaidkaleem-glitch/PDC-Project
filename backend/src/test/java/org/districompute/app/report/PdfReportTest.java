package org.districompute.app.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.GregorianCalendar;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class PdfReportTest {

    @Test
    void writesAReadableDocumentWithTablesChartsAndPageNumbers() throws Exception {
        PdfReport pdf = new PdfReport("Experiment report", "Matrix 768 × 768 – sequential", "DistriCompute test",
                new GregorianCalendar());
        pdf.heading("Runs");
        List<String[]> rows = new ArrayList<>();
        for (int i = 1; i <= 120; i++) {
            rows.add(new String[] {String.valueOf(i), "completed", i + ".00 ms",
                "sha256:56c4d06247e059d1da610b900b78bc27c6586bf07b54a3f9215f95ea7fa85ee0"});
        }
        pdf.table(new String[] {"#", "Status", "Wall time", "Digest"}, new float[] {3, 8, 8, 30}, rows,
                false, false, false, true);
        pdf.barChart("Wall time", List.of("Run 1", "Run 2"), List.of(10.0, 20.0), v -> v + " ms", 15.0);
        pdf.bullet("A finding that is long enough to wrap onto a second line of the page, because reports explain "
                + "their figures in sentences.");
        byte[] bytes = pdf.finish();

        assertEquals("%PDF", new String(bytes, 0, 4, java.nio.charset.StandardCharsets.US_ASCII));
        try (PDDocument document = Loader.loadPDF(bytes)) {
            assertTrue(document.getNumberOfPages() > 1, "120 rows need more than one page");
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Matrix 768 × 768 – sequential"), "Windows-1252 characters are kept");
            assertTrue(text.contains("page 1 of " + document.getNumberOfPages()));
            assertTrue(text.contains("Run 2"));
            assertEquals("Experiment report", document.getDocumentInformation().getTitle());
        }
    }

    @Test
    void charactersTheStandardFontsCannotShowAreReplaced() throws Exception {
        PdfReport pdf = new PdfReport("Report", "Experiment 实验 → done", "footer", new GregorianCalendar());
        byte[] bytes = pdf.finish();
        try (PDDocument document = Loader.loadPDF(bytes)) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("Experiment ?? ? done"), text);
        }
    }

    @Test
    void drawsLineChartsOnLogarithmicAndLinearAxes() throws Exception {
        assertEquals(List.of(1.0, 10.0, 100.0, 1000.0, 10000.0), PdfReport.ticks(new double[] {-0.1, 4.2}, true));
        assertEquals(List.of(1.0, 2.0, 5.0, 10.0, 20.0), PdfReport.ticks(new double[] {-0.05, 1.4}, true));
        assertEquals(List.of(0.0, 2.0, 4.0, 6.0, 8.0), PdfReport.ticks(new double[] {0, 8.5}, false));
        // A few levels on a log axis are ticked where they are, so 4 threads gets its label (1, 2, 5 would skip it).
        List<List<double[]>> levels = List.of(List.of(new double[] {1, 0.8}, new double[] {2, 1.6}, new double[] {4, 3.4}),
                List.of(new double[] {1, 1}, new double[] {4, 4}));
        assertEquals(List.of(1.0, 2.0, 4.0), PdfReport.xTicks(levels, new double[] {-0.05, 0.65}, true));
        assertEquals(PdfReport.ticks(new double[] {-0.05, 0.65}, false),
                PdfReport.xTicks(levels, new double[] {-0.05, 0.65}, false));

        PdfReport pdf = new PdfReport("Study report", "Complexity", "footer", new GregorianCalendar());
        pdf.lineChart("Median time", List.of(
                new PdfReport.Series("Merge sort", List.of(new double[] {4000, 0.4}, new double[] {32000, 5}), false),
                new PdfReport.Series("Insertion sort", List.of(new double[] {4000, 2}, new double[] {32000, 270},
                        new double[] {64000, 0}), false),
                new PdfReport.Series("Model", List.of(new double[] {4000, 1}, new double[] {32000, 64}), true)),
                true, true, "Number of elements", "Milliseconds", v -> String.valueOf((long) v), v -> v + " ms");
        pdf.lineChart("Empty", List.of(new PdfReport.Series("none", List.of(), false)), true, true, "x", "y",
                String::valueOf, String::valueOf);
        try (PDDocument document = Loader.loadPDF(pdf.finish())) {
            String text = new PDFTextStripper().getText(document);
            for (String expected : List.of("Median time", "Merge sort", "Insertion sort", "Model",
                    "Number of elements (log scale)", "32000")) {
                assertTrue(text.contains(expected), expected + " missing: " + text);
            }
            assertTrue(!text.contains("Empty"), "a chart without points is left out");
        }
    }

    @Test
    void aHeadingKeptWithItsChartMovesToTheChartsPage() throws Exception {
        List<PdfReport.Series> series = List.of(
                new PdfReport.Series("Merge sort", List.of(new double[] {4000, 0.4}, new double[] {32000, 5}), false));
        for (boolean keep : List.of(false, true)) {
            PdfReport pdf = new PdfReport("Study report", "Complexity", "footer", new GregorianCalendar());
            // Fill the first page until a heading still fits below the text but a chart does not.
            int filler = 0;
            while (pdf.remaining() > PdfReport.lineChartHeight(series.size()) - 20) {
                pdf.paragraph("Filler paragraph " + ++filler + " that takes the room findings take in a real report.");
            }
            if (keep) {
                pdf.heading("Growth", PdfReport.lineChartHeight(series.size()));
            } else {
                pdf.heading("Growth");
            }
            pdf.lineChart("Time against the problem size", series, true, true, "n", "ms", String::valueOf,
                    String::valueOf);
            try (PDDocument document = Loader.loadPDF(pdf.finish())) {
                PDFTextStripper first = new PDFTextStripper();
                first.setEndPage(1);
                boolean headingOnFirstPage = first.getText(document).contains("Growth");
                assertEquals(!keep, headingOnFirstPage, keep ? "the heading moves with its chart"
                        : "without keepWithNext the heading stays behind, which is what the overload prevents");
            }
        }
    }
}
