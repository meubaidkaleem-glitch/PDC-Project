package org.districompute.app.persistence;

import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Studies. */
public interface StudyRepository extends JpaRepository<Study, String> {

    /**
     * Studies of a user.
     *
     * @param ownerId owner
     * @param pageable page and order
     * @return studies
     */
    List<Study> findByOwnerId(Long ownerId, Pageable pageable);
}
