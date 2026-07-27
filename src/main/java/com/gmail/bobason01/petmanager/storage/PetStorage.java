package com.gmail.bobason01.petmanager.storage;

import com.gmail.bobason01.petmanager.model.PetData;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface PetStorage {
    void initialize();

    void shutdown();

    List<PetData> loadPets(UUID ownerId);

    /** Persist only one owner's pets without touching other owners. */
    void savePlayer(UUID ownerId, List<PetData> pets);

    /** Persist every currently cached owner (safe merge — never wipe unloaded players). */
    void saveAll(Map<UUID, List<PetData>> cache);

    void savePet(PetData petData);

    void deletePet(PetData petData);
}
