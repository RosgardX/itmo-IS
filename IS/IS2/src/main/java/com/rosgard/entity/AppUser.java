package com.rosgard.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**Пользователь системы. Пароля нет: пользователь входит по имени и выбирает роль.*/
@Entity
@Table(name = "app_user")
@Getter
@Setter
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;
}
