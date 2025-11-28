package com.gmail.bobason01.petmanager.utils;

import com.gmail.bobason01.petmanager.manager.PetDefinitionManager.PetDefinition;
import com.gmail.bobason01.petmanager.model.PetData;

public class StatCalculator {

    /**
     * 레벨업에 필요한 경험치를 계산합니다.
     * 공식: Base + (CurrentLevel * Multiplier)
     * @param def 펫 설정 정의 (PetDefinition)
     * @param currentLevel 현재 레벨
     * @return 필요 경험치
     */
    public static double getRequiredExp(PetDefinition def, int currentLevel) {
        if (def == null) return 999999;
        return def.baseExp + (currentLevel * def.expMultiplier);
    }

    /**
     * 현재 최종 최대 체력을 계산합니다.
     * 공식: Base + (투자 포인트 * Per-Point Growth)
     * @param def 펫 설정 정의
     * @param data 펫 인스턴스 데이터 (투자 포인트 포함)
     * @return 최종 최대 체력
     */
    public static double getMaxHealth(PetDefinition def, PetData data) {
        if (def == null || data == null) return 20.0;
        // baseHealth (기본값) + (statHealth (투자 포인트) * perPointHealth (포인트당 증가량))
        return def.baseHealth + (data.getStatHealth() * def.perPointHealth);
    }

    /**
     * 현재 최종 공격력을 계산합니다.
     * 공식: Base + (투자 포인트 * Per-Point Growth)
     * @param def 펫 설정 정의
     * @param data 펫 인스턴스 데이터
     * @return 최종 공격력
     */
    public static double getDamage(PetDefinition def, PetData data) {
        if (def == null || data == null) return 1.0;
        return def.baseDamage + (data.getStatDamage() * def.perPointDamage);
    }

    /**
     * 현재 최종 이동 속도를 계산합니다.
     * 공식: Base + (투자 포인트 * Per-Point Growth)
     * @param def 펫 설정 정의
     * @param data 펫 인스턴스 데이터
     * @return 최종 이동 속도
     */
    public static double getSpeed(PetDefinition def, PetData data) {
        if (def == null || data == null) return 0.2;
        return def.baseSpeed + (data.getStatSpeed() * def.perPointSpeed);
    }
}