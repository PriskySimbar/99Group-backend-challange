package com.exercise.users;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "users")
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    private String name;
    private long createdAt;
    private long updatedAt;

    protected User() {}

    User(String name) {
        this.name = name.strip();
        this.createdAt = ChronoUnit.MICROS.between(Instant.EPOCH, Instant.now());
        this.updatedAt = createdAt;
    }

    public Integer getId() { return id; }
    public String getName() { return name; }
    public long getCreatedAt() { return createdAt; }
    public long getUpdatedAt() { return updatedAt; }
}
