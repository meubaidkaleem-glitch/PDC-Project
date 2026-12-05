package org.districompute.app.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.districompute.app.persistence.Enums.StudyKind;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A scaling or complexity study, run as a batch of experiments. */
@Entity
@Table(name = "studies")
public class Study {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StudyKind kind;

    @Column(name = "batch_id", length = 36)
    private String batchId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String definition;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Study() {
    }

    /**
     * Creates a study.
     *
     * @param id UUID
     * @param ownerId owner
     * @param name name
     * @param kind kind
     * @param batchId the batch that runs it
     * @param definition its definition (JSON)
     * @param createdAt time
     */
    public Study(String id, Long ownerId, String name, StudyKind kind, String batchId, String definition,
            Instant createdAt) {
        this.id = id;
        this.ownerId = ownerId;
        this.name = name;
        this.kind = kind;
        this.batchId = batchId;
        this.definition = definition;
        this.createdAt = createdAt;
    }

    public String getId() {
        return id;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public StudyKind getKind() {
        return kind;
    }

    public String getBatchId() {
        return batchId;
    }

    public String getDefinition() {
        return definition;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
