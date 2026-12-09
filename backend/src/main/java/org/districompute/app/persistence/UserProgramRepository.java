package org.districompute.app.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Users' programs. */
public interface UserProgramRepository extends JpaRepository<UserProgram, Long> {

    /**
     * A user's programs, most recently changed first.
     *
     * @param ownerId owner
     * @return the programs
     */
    List<UserProgram> findByOwnerIdOrderByUpdatedAtDesc(Long ownerId);

    /**
     * How many programs a user has.
     *
     * @param ownerId owner
     * @return the count
     */
    long countByOwnerId(Long ownerId);
}
