package org.districompute.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Entry point of the DistriCompute application backend. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class DistriComputeApplication {

    /**
     * Starts the backend.
     *
     * @param args command-line arguments
     */
    public static void main(String[] args) {
        // The application is the coordinator of user programs (Program Lab): Core must register the program
        // algorithms before any registry is built. Whether users may run programs is an administrator's setting.
        System.setProperty("districompute.programs.enabled", "true");
        SpringApplication.run(DistriComputeApplication.class, args);
    }
}
