package com.expensetracker.expense.entity;


import com.expensetracker.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;


@Entity
@Setter
@Getter
@Table(
        name = "category",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_user_category",
                        columnNames = {"user_id", "name"}
                )
        }
)
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(
            name = "name",
            nullable = false,
            length = 50
    )
    private String name;

    @Column(name = "description")
    private String description;

    @Column(name = "is_global")
    private Boolean isGlobal = false;

    public boolean isGlobalCategory() {
        return Boolean.TRUE.equals(isGlobal);
    }

    @CreationTimestamp
    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @ManyToOne(
            fetch = FetchType.LAZY,
            optional = false
    )
    @JoinColumn(
            name = "user_id",
            nullable = false
    )
    private User user;
}