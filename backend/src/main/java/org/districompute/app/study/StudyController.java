package org.districompute.app.study;

import jakarta.validation.Valid;
import java.util.List;
import org.districompute.app.study.StudyViews.CreateStudy;
import org.districompute.app.study.StudyViews.StudySummary;
import org.districompute.app.study.StudyViews.StudyView;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Scaling and complexity studies ({@code docs/studies.md}). */
@RestController
@RequestMapping("/api/v1/studies")
public class StudyController {

    private final StudyService studies;

    StudyController(StudyService studies) {
        this.studies = studies;
    }

    /**
     * Plans, validates and submits a study (202: its experiments run in the background).
     *
     * @param request the study
     * @return the study
     */
    @PostMapping
    public ResponseEntity<StudyView> create(@Valid @RequestBody CreateStudy request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(studies.create(request));
    }

    /**
     * Studies of the current user (all for administrators), newest first.
     *
     * @param limit how many
     * @return the studies
     */
    @GetMapping
    public List<StudySummary> list(@RequestParam(defaultValue = "20") int limit) {
        return studies.list(limit);
    }

    /**
     * A study with its analysis and findings.
     *
     * @param id study
     * @return the study
     */
    @GetMapping("/{id}")
    public StudyView get(@PathVariable String id) {
        return studies.get(id);
    }

    /**
     * Cancels the study's unfinished experiments.
     *
     * @param id study
     * @return the study
     */
    @PostMapping("/{id}/cancel")
    public StudyView cancel(@PathVariable String id) {
        return studies.cancel(id);
    }
}
