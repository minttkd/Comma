package com.shimpyo.app;

/** 테스트용: 패키지 안 함수에 접근. */
public final class ClaudeClientAccess {
    private ClaudeClientAccess() {}

    public static boolean similar(String a, String b) {
        return ClaudeClient.similar(a, b);
    }
}
