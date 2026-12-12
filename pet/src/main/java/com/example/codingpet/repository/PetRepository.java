package com.example.codingpet.repository;

import com.example.codingpet.domain.PetState;

public interface PetRepository {

    PetState load(String username);

    void save(PetState state);
}
