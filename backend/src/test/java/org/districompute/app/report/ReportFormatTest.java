package org.districompute.app.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.districompute.app.api.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class ReportFormatTest {

    @Test
    void parsesAnyCase() {
        assertEquals(ReportFormat.PDF, ReportFormat.parse("pdf"));
        assertEquals(ReportFormat.CSV, ReportFormat.parse("Csv"));
        assertEquals(ReportFormat.JSON, ReportFormat.parse("JSON"));
    }

    @Test
    void rejectsUnknownAndMissingFormats() {
        ApiException e = assertThrows(ApiException.class, () -> ReportFormat.parse("xml"));
        assertEquals("INVALID_FORMAT", e.code());
        assertThrows(ApiException.class, () -> ReportFormat.parse(null));
    }

    @Test
    void exposesMediaTypeAndExtension() {
        assertEquals(MediaType.APPLICATION_PDF, ReportFormat.PDF.mediaType());
        assertEquals("csv", ReportFormat.CSV.extension());
        assertEquals("text/csv;charset=UTF-8", ReportFormat.CSV.mediaType().toString());
        assertEquals("json", ReportFormat.JSON.extension());
    }
}
