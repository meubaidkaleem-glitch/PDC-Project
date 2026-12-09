package org.districompute.app.program;

import jakarta.validation.Valid;
import java.util.List;
import org.districompute.app.program.ProgramViews.CheckView;
import org.districompute.app.program.ProgramViews.CompareRequest;
import org.districompute.app.program.ProgramViews.Example;
import org.districompute.app.program.ProgramViews.ProgramDraft;
import org.districompute.app.program.ProgramViews.ProgramSummary;
import org.districompute.app.program.ProgramViews.ProgramView;
import org.districompute.app.program.ProgramViews.RunView;
import org.districompute.app.program.ProgramViews.SourceRequest;
import org.districompute.app.program.ProgramViews.StatusView;
import org.districompute.app.study.StudyViews.StudyView;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The Program Lab's API ({@code docs/program-lab.md}). */
@RestController
@RequestMapping("/api/v1/programs")
public class ProgramController {

    private final ProgramService programs;

    ProgramController(ProgramService programs) {
        this.programs = programs;
    }

    /**
     * Whether the Program Lab is enabled, and what it can do here.
     *
     * @return the status
     */
    @GetMapping("/status")
    public StatusView status() {
        return programs.status();
    }

    /**
     * Example programs.
     *
     * @return the examples
     */
    @GetMapping("/examples")
    public List<Example> examples() {
        return programs.examples();
    }

    /**
     * The current user's programs.
     *
     * @return the programs
     */
    @GetMapping
    public List<ProgramSummary> list() {
        return programs.list();
    }

    /**
     * Saves a program.
     *
     * @param draft the program
     * @return the saved program
     */
    @PostMapping
    public ResponseEntity<ProgramView> create(@Valid @RequestBody ProgramDraft draft) {
        return ResponseEntity.status(HttpStatus.CREATED).body(programs.create(draft));
    }

    /**
     * A saved program.
     *
     * @param id id
     * @return the program
     */
    @GetMapping("/{id}")
    public ProgramView get(@PathVariable long id) {
        return programs.get(id);
    }

    /**
     * Changes a saved program.
     *
     * @param id id
     * @param draft the new version
     * @return the program
     */
    @PutMapping("/{id}")
    public ProgramView update(@PathVariable long id, @Valid @RequestBody ProgramDraft draft) {
        return programs.update(id, draft);
    }

    /**
     * Deletes a saved program.
     *
     * @param id id
     * @return 204
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        programs.delete(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Compiles and checks a source; for a benchmark, tries every variant once.
     *
     * @param request the source
     * @return the outcome
     */
    @PostMapping("/check")
    public CheckView check(@Valid @RequestBody SourceRequest request) {
        return programs.check(request);
    }

    /**
     * Compiles and runs a {@code main} program once and returns its output.
     *
     * @param request the source, input and arguments
     * @return the outcome
     */
    @PostMapping("/run")
    public RunView run(@Valid @RequestBody SourceRequest request) {
        return programs.run(request);
    }

    /**
     * Compares a saved program serially, in parallel, on workers and with JVM settings (a {@code PROGRAM} study).
     *
     * @param id the program
     * @param request what to compare
     * @return the study (202)
     */
    @PostMapping("/{id}/compare")
    public ResponseEntity<StudyView> compare(@PathVariable long id, @Valid @RequestBody CompareRequest request) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(programs.compare(id, request));
    }
}
