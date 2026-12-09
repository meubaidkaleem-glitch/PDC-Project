package org.districompute.app.settings;

import jakarta.validation.Valid;
import java.util.Map;
import org.districompute.app.security.CurrentUser;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Run-time settings and the server's configuration ({@code docs/configuration.md}). */
@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {

    private final SettingsService settings;
    private final CurrentUser currentUser;

    SettingsController(SettingsService settings, CurrentUser currentUser) {
        this.settings = settings;
        this.currentUser = currentUser;
    }

    /** @return settings and limits; the server's configuration for administrators */
    @GetMapping
    public Map<String, Object> get() {
        return settings.view(currentUser.isAdmin());
    }

    /**
     * A settings change.
     *
     * @param schedulingPolicy the coordinator's default scheduling policy, or {@code null} to keep it
     * @param userProgramsEnabled whether users may run their own programs (Program Lab), or {@code null}
     */
    public record SettingsChange(String schedulingPolicy, Boolean userProgramsEnabled) {
    }

    /**
     * Changes settings (administrators).
     *
     * @param change the change
     * @return the new settings
     */
    @PatchMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Map<String, Object> update(@Valid @RequestBody SettingsChange change) {
        String user = currentUser.require().getUsername();
        Map<String, Object> view = settings.view(true);
        if (change.userProgramsEnabled() != null) {
            view = settings.setProgramsEnabled(change.userProgramsEnabled(), user, true);
        }
        if (change.schedulingPolicy() != null && !change.schedulingPolicy().isBlank()) {
            view = settings.setSchedulingPolicy(change.schedulingPolicy(), user, true);
        }
        return view;
    }
}
