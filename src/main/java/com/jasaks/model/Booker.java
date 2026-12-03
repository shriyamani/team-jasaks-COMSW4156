package com.jasaks.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

/**
 * Booker: a client who books spaces.
 */
@Entity
@Table(name = "bookers")
public class Booker implements Persistable<String> {
    /** Unique identifier of the booker. */
    @Id
    @Column(nullable = false)
    private String bookerId;

    /** Display name of the booker. */
    private String name;

    /** Tracks whether this entity is new so JPA inserts instead of merges. */
    @Transient
    private boolean newRecord;

    /** No-arg constructor required by JPA. */
    protected Booker() { }

    /**
     * Creates a booker.
     *
     * @param bookerId unique identifier of the booker
     * @param name display name of the booker
     */
    public Booker(final String bookerId, final String name) {
        this.bookerId = bookerId;
        this.name = name;
        this.newRecord = true;
    }

    /**
     * Marks the entity as persisted after load or insert.
     */
    @PostPersist
    @PostLoad
    void markNotNew() {
        this.newRecord = false;
    }

    /**
     * Returns the primary key for Spring Data Persistable.
     *
     * @return the booker id
     */
    @Override
    public String getId() {
        return bookerId;
    }

    /**
     * Returns whether this booker has not yet been persisted.
     *
     * @return true if created in memory and not yet saved
     */
    @Override
    public boolean isNew() {
        return newRecord;
    }

    /**
     * Returns the booker id.
     *
     * @return the booker id
     */
    public String getBookerId() {
        return bookerId;
    }

    /**
     * Returns the booker name.
     *
     * @return the booker name
     */
    public String getName() {
        return name;
    }

    /**
     * Sets the booker name.
     *
     * @param name the new name
     */
    public void setName(final String name) {
        this.name = name;
    }
}
