package com.shimpyo.app.core;

/** 사용자 설정과 예산 입력값. 기본값은 PRD 시나리오(이수민) 기준. */
public class Settings {
    public boolean onboarded = false;

    // ---- 소득 · 고정지출 · 식비 예산 (REQ-1~3)
    public long income = 1_100_000;
    /** 급여일 (1~28). */
    public int payday = 25;
    /** 테스트용: 이번 주기 시작일을 직접 지정 (epochDay, -1이면 급여일로 계산). 지정 시 주기는 30일. */
    public long cycleStartOverride = -1;
    public long rent = 500_000;       // 월세·관리비
    public long utilities = 50_000;   // 공과금
    public long phone = 30_000;       // 통신비
    public long transport = 30_000;   // 교통비
    public long subscriptions = 15_000; // 구독료
    public long martBudget = 40_000;
    public long coupangFoodBudget = 60_000;

    // ---- 연결된 계좌 (S02에서 은행 앱으로 연결, 빈 값이면 연결 전)
    public String linkedBank = "";
    public String linkedKind = "";
    public String linkedNumber = "";

    // ---- 트리거 수치 (PRD 결정 필요 수치)
    public double k = 2.0;
    public long highAbs = 100_000;
    public double highMultipleOfB = 3.0;
    public int bingeWindowMin = 60;
    public int bingeCount = 3;

    // ---- 야식 반복
    public boolean lateEnabled = true;
    public int lateStartHour = 22;
    public int lateEndHour = 4;
    public int lateWindowDays = 7;
    public int lateCount = 4;
    /** 야식 카운트 초기화 시각 (개입이 일어난 시각). */
    public long lateResetTs = 0;

    // ---- AI
    /** 리포트 "앞으로 줄이고 싶은 결제"에서 고른 것들 (카테고리 이름 · 야식), '|'로 이어 저장. */
    public String reduceTargets = "";
    /** 줄이기 결심의 기준 달(급여 주기) 시작일 epochDay. 제출 전이면 -1. 한 달에 한 번 제출한다. */
    public long reduceBasisStart = -1;
    /** 결심마다 기준 달에 쓴 돈 "이름:금액:횟수|…". */
    public String reduceBasis = "";
    /** 기준 달 이름 ("10월"). */
    public String reduceMonth = "";
    /** 새 급여 주기 팝업(줄일 결제 고르기)을 ✕로 닫은 주기 시작일 epochDay — 그 주기엔 다시 묻지 않는다. */
    public long reduceAskedStart = -1;

    public java.util.List<String> reduceTargetList() {
        java.util.List<String> l = new java.util.ArrayList<>();
        if (reduceTargets == null) return l;
        for (String t : reduceTargets.split("\\|")) if (!t.trim().isEmpty()) l.add(t.trim());
        return l;
    }

    public void setReduceTargets(java.util.List<String> l) {
        reduceTargets = String.join("|", l);
    }

    public String apiKey = "";
    public String model = "claude-haiku-5-5";
    /** AI 응답을 기다리는 시간. 넘으면 기본 질문·키워드 판정으로 대체 (모바일 망에서 2초는 빠듯해 3.5초). */
    public int aiTimeoutMs = 3500;

    // ---- 테스트
    /** 0~23이면 현재 시각의 '시'를 이 값으로 간주 (야식 테스트용). -1이면 실제 시각. */
    public int simulatedHour = -1;
    /** 테스트용: 결제 버튼 가드 영역을 파란 테두리로 보여 준다. */
    public boolean showGuard = true;
    public long lastSyncTs = 0;

    public long fixedTotal() {
        return rent + utilities + phone + transport + subscriptions;
    }

    public long foodBudget() {
        return martBudget + coupangFoodBudget;
    }

    /** 월 여윳돈 = 수입 − 고정지출 − 식비 예산 */
    public long monthlyDiscretionary() {
        return income - fixedTotal() - foodBudget();
    }

    public boolean hasApiKey() {
        return apiKey != null && apiKey.trim().length() > 10;
    }
}
