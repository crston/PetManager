package com.gmail.bobason01.petmanager.storage;

import com.gmail.bobason01.petmanager.model.PetData;

import java.util.List;
import java.util.UUID;

public interface PetStorage {
    // 플러그인 시작 시 초기화
    void initialize();

    // 플러그인 종료 시 정리 (DB 연결 해제 등)
    void shutdown();

    // 특정 플레이어의 모든 펫 데이터 로드
    List<PetData> loadPets(UUID ownerId);

    // 모든 플레이어의 데이터 저장 (비동기 권장)
    void saveAll(java.util.Map<UUID, List<PetData>> cache);

    // 단일 펫 데이터 저장 (변경사항 발생 시)
    void savePet(PetData petData);

    // 펫 삭제 (필요 시)
    void deletePet(PetData petData);
}