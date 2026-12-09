package org.districompute.program.core;

import java.security.SecureRandom;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Programs registered for running, in the coordinator's (the application's) process. Tasks name a program by an
 * unguessable id; the coordinator resolves it when it prepares a task, and ships the compiled program itself to
 * workers inside the work of each partition. Registrations do not survive a restart.
 */
public final class ProgramStore {

    /** Most registrations kept; the oldest are dropped first. */
    static final int CAPACITY = 500;
    private static final long MAX_ID = (1L << 53) - 1;

    private static final Map<Long, ProgramSpec> SPECS = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<Long> ORDER = new ConcurrentLinkedQueue<>();
    private static final SecureRandom RANDOM = new SecureRandom();

    private ProgramStore() {
    }

    /**
     * A fresh, unguessable id (at most 2^53 − 1, so it survives JSON).
     *
     * @return the id
     */
    public static long newId() {
        long id;
        do {
            id = 1 + (RANDOM.nextLong() & MAX_ID) % MAX_ID;
        } while (SPECS.containsKey(id));
        return id;
    }

    /**
     * Registers a program.
     *
     * @param spec the program
     */
    public static void register(ProgramSpec spec) {
        SPECS.put(spec.id(), spec);
        ORDER.add(spec.id());
        while (ORDER.size() > CAPACITY) {
            Long oldest = ORDER.poll();
            if (oldest != null) {
                SPECS.remove(oldest);
            }
        }
    }

    /**
     * Looks a program up.
     *
     * @param id its id
     * @return the program, if registered
     */
    public static Optional<ProgramSpec> find(long id) {
        return Optional.ofNullable(SPECS.get(id));
    }

    /**
     * The program behind an id.
     *
     * @param id its id
     * @return the program
     * @throws IllegalArgumentException if it is not registered (any more)
     */
    public static ProgramSpec require(long id) {
        return find(id).orElseThrow(() -> new IllegalArgumentException("The program of this task is no longer "
                + "loaded (the application restarted); start the comparison again from Your programs"));
    }

    /** Forgets every registration (tests). */
    static void clear() {
        for (Iterator<Long> it = ORDER.iterator(); it.hasNext();) {
            SPECS.remove(it.next());
            it.remove();
        }
    }
}
