package com.gmail.bobason01.petmanager.model;

public class CommandDefinition {
    public String action; // 실행할 명령어 라인 (signal: / console: / player:)
    public PetAiMode modeRequired; // 이 스킬을 사용하기 위해 필요한 AI 모드 (예: PASSIVE)
    public long cooldownSeconds; // 재사용 대기 시간 (초)
    public double chance; // 발동 확률 (0.0 ~ 1.0)

    public CommandDefinition() {
        this.cooldownSeconds = 0;
        this.chance = 1.0;
    }
}