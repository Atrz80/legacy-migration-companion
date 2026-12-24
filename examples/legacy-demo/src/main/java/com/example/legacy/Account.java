package com.example.legacy;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.validation.constraints.NotBlank;

@Entity
public class Account {
    @Id
    private Long id;
    @NotBlank
    private String iban;
}
