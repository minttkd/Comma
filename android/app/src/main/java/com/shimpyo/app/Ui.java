package com.shimpyo.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * 쉼표 디자인 시스템: 토큰(색·글자·간격·모서리·크기)과 공통 UI 부품.
 * 값은 Figma "쉼표 Hi-Fi 프로토타입"(쉼표 와이어프레임 › Components)의 변수와 맞추고, 주석에 Figma 이름을 적는다.
 *
 * 화면 코드에서는 숫자 대신 이 파일의 이름만 쓴다.
 * <pre>
 *   색          Ui.TEXT, Ui.MUTED, Ui.BRAND …
 *   상태 색 묶음 Ui.Tone.SUCCESS · WARNING · DANGER …
 *   글자 크기    Ui.Font.TITLE · BODY · CAPTION …
 *   간격(사이)   Ui.Space.BLOCK · ROW · ITEM …
 *   여백(안쪽)   Ui.Pad.CARD · BUTTON_H · CHIP_V …
 *   모서리      Ui.Radius.CARD · BOX · CHIP …
 *   고정 크기    Ui.Size.NAV_HEIGHT · ICON_BUTTON …
 * </pre>
 * 전체 목록과 쓰는 곳은 docs/UI_컴포넌트.md 에 정리했다.
 */
final class Ui {
    private Ui() {}

    // ================================================================== 색 (Figma Color 변수)
    // brand/blue는 이름과 달리 짙은 먹색이다. 서비스 색(쉼표 초록)은 GREEN · BRAND_LIGHT.
    //
    // 밝은 화면 · 어두운 화면 두 벌이 있다 (applyPalette 아래 표). 그래서 final이 아니다.
    // 화면을 만들기 전에 applyTheme(context)를 부르면 저장된 화면 모드(홈 위 해/달 토글)대로 한 벌을 고른다.
    // 이름은 밝은 화면 기준이다: WHITE는 "카드 바탕(surface)", BRAND는 "가장 진한 강조 색"이라
    // 어두운 화면에서는 WHITE가 짙은 회색, BRAND가 밝은 색이 된다.

    static int BRAND;          // brand/blue · brand/navy · Primary 버튼
    static int BRAND_LIGHT;    // brand/blue-light · 서비스 색 연한 바탕
    static int TEXT;           // text/primary
    static int MUTED;          // text/muted
    static int SUBTLE;         // text/subtle
    static int LINE;           // line · chip/stroke
    static int BG;             // bg (화면 바탕)
    static int FILL;           // 카드 안 회색 칸 · 막대 바탕. 밝은 화면은 BG와 같고, 어두운 화면은 카드보다 살짝 밝게
    static int WHITE;          // surface (카드 · 시트 바탕)
    static int RED;            // status/red
    static int RED_BG;         // status/red-bg
    static int AMBER;          // status/amber
    static int AMBER_BG;       // status/amber-bg
    static int GREEN;          // status/green · 서비스 색(쉼표 초록)
    static int GREEN_BG;       // status/green-bg
    static int DIM;            // dim · 개입 시트 뒤 어두운 막
    static int ON_BRAND;       // 먹색(BRAND) 바탕 위 글자
    static int ON_BRAND_SUB;   // 먹색 바탕 위 보조 글자
    // 강조 카드(heroCard · 리포트 결제 vs 후회)는 서비스 색(쉼표 초록) 바탕. 어두운 화면에서는 눈부시지 않게 짙은 초록
    static int HERO_BG;
    static int ON_HERO;        // 강조 카드 위 글자
    static int ON_HERO_SUB;    // 강조 카드 위 보조 글자 (밝은 화면: 초록 바탕 대비 5:1)
    static int ON_HERO_BOX;    // 강조 카드 안 상자 (흰색 14%)
    static int GUARD_FILL;     // status/green 16% · 결제 버튼 가드 표시
    // 홈 요약 타일마다 고유 색 (남아 있을 때 막대 · 아이콘 칸). 다 쓰면 RED. 리포트 카테고리 색과 같은 계열
    static int SAVE_COLOR;     // 남은 여윳돈 (파랑)
    static int FOOD_COLOR;     // 식비 예산 (주황)
    // main에서 온 색: 홈 숨숨이 말풍선 · 오늘 돈 상태 바탕 · 돌아보기 입구
    static int SPEECH_BG;      // 숨숨이 말풍선 · 흰색
    static int TODAY_OK_BG;    // 오늘 쓸 수 있는 돈: 여유
    static int TODAY_WARN_BG;  // 주의
    static int TODAY_OVER_BG;  // 초과
    static int TODAY_WARN_FG;  // 주의일 때 큰 금액 글자 · 게이지 막대 (main v0.57: 노란 바탕에 맞춘 진한 호박색)
    static int TODAY_SUB;      // 그 위 작은 글자 (세 바탕 모두 대비 5:1 이상)
    static int REPORT_BG;      // 소비 돌아보기 입구 · 연하늘
    static int REPORT_FG;      // 그 위 글자 (바탕 대비 6:1)

    /** 숨숨이 무늬(Motif) 가장 진한 조각의 불투명도. 글자를 가리지 않게 낮게 (밝게 18% · 어둡게 24%). */
    static int MOTIF_ALPHA;

    /** 지금 어두운 화면 색을 쓰는 중인지. */
    static boolean dark;

    static {
        applyPalette(false);
    }

    private static final String PREFS = "ui";
    private static final String KEY_THEME = "theme"; // "light" · "dark" · 없으면 휴대폰 설정 따라

    /** 저장된 화면 모드대로 색 한 벌을 고른다. 화면(Activity · 오버레이)을 만들기 전에 부른다. */
    static void applyTheme(Context c) {
        applyPalette(wantsDark(c));
    }

    /** 저장된 화면 모드가 어두운 화면인지. 고른 적이 없으면 휴대폰 다크 모드 설정을 따른다. */
    static boolean wantsDark(Context c) {
        String t = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_THEME, null);
        if ("dark".equals(t)) return true;
        if ("light".equals(t)) return false;
        int night = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return night == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    /** 화면 모드를 저장한다 (홈 위 해/달 토글). 저장한 뒤 화면을 다시 만들어야 반영된다. */
    static void saveTheme(Context c, boolean d) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, d ? "dark" : "light").apply();
    }

    /** 색 두 벌. 왼쪽 밝은 화면(Figma 값) · 오른쪽 어두운 화면. */
    static void applyPalette(boolean d) {
        dark = d;
        BRAND = c(d, "#292D2B", "#DCE4DE");
        BRAND_LIGHT = c(d, "#EAF1EC", "#2A3C32");
        TEXT = c(d, "#292D2B", "#E6EBE7");
        MUTED = c(d, "#737A75", "#A3ACA6");
        SUBTLE = c(d, "#879A8A", "#8FA396");
        LINE = c(d, "#DFE3DF", "#414A44");
        BG = c(d, "#F3F5F2", "#121513");
        WHITE = c(d, "#FFFFFF", "#262C28");
        FILL = c(d, "#F3F5F2", "#333B36");
        RED = c(d, "#A14D46", "#E8968C");
        RED_BG = c(d, "#F7EAE8", "#4A2D29");
        AMBER = c(d, "#8C6C23", "#DDB96B");
        AMBER_BG = c(d, "#F7F0DE", "#463A20");
        GREEN = c(d, "#37624C", "#88C8A3");
        GREEN_BG = c(d, "#E8EFE9", "#26392D");
        DIM = d ? Color.argb(170, 0, 0, 0) : Color.argb(140, 0x17, 0x20, 0x1A); // 밝은 화면: #17201A 55%
        ON_BRAND = c(d, "#FFFFFF", "#151916");
        ON_BRAND_SUB = c(d, "#DFE3DF", "#55605A");
        HERO_BG = c(d, "#37624C", "#2F4A3A");
        ON_HERO = c(d, "#FFFFFF", "#E6EBE7");
        ON_HERO_SUB = c(d, "#CFE0D5", "#A6B6AB");
        ON_HERO_BOX = Color.argb(36, 255, 255, 255);
        GUARD_FILL = d ? Color.argb(48, 0x88, 0xC8, 0xA3) : Color.argb(40, 0x37, 0x62, 0x4C);
        MOTIF_ALPHA = d ? 60 : 46;
        SAVE_COLOR = c(d, "#2A78D6", "#5A9BEA");
        FOOD_COLOR = c(d, "#EB6834", "#EE8456");
        SPEECH_BG = c(d, "#FFFFFF", "#262C28"); // main v0.52: 흰 말풍선 (어두운 화면은 카드 색)
        TODAY_OK_BG = c(d, "#D3E5D8", "#24382B");
        TODAY_WARN_BG = c(d, "#F5E2B0", "#45391C");
        TODAY_OVER_BG = c(d, "#F2CFC9", "#4A2B27");
        TODAY_WARN_FG = c(d, "#8F5B00", "#F0A040");
        TODAY_SUB = c(d, "#4F5651", "#B4BDB7");
        REPORT_BG = c(d, "#D3E4F6", "#1F2E3D");
        REPORT_FG = c(d, "#2D5E91", "#9CC2EA");
        Tone.refresh();
    }

    private static int c(boolean dark, String light, String darkHex) {
        return Color.parseColor(dark ? darkHex : light);
    }

    /** 상태 색 묶음 (바탕, 글자). 태그·알림에 쓴다. 색 한 벌이 바뀌면 refresh()로 다시 채운다. */
    enum Tone {
        SUCCESS,   // Tag/Green · 멈춤, 여유, 만족              (GREEN_BG, GREEN)
        WARNING,   // Tag/Amber · 주의, 숙고 후 결제            (AMBER_BG, AMBER)
        DANGER,    // Tag/Red · 초과, 재무 위험, 후회           (RED_BG, RED)
        BRAND,     // Tag/Blue · 강도, 회고                     (BRAND_LIGHT, BRAND)
        ACCENT,    // 연초록 바탕 + 초록 글자 · 필수, 이유 선택 결제 (BRAND_LIGHT, GREEN)
        NEUTRAL,   // 회색 · 선택, 기타                         (FILL, MUTED)
        PLAIN,     // 흰 바탕 + 회색 글자 · 색 바탕 위 태그      (WHITE, MUTED)
        INVERSE;   // 먹색 바탕 · 강한 개입                      (BRAND, ON_BRAND)

        int bg, fg;

        static void refresh() {
            SUCCESS.set(GREEN_BG, GREEN);
            WARNING.set(AMBER_BG, AMBER);
            DANGER.set(RED_BG, RED);
            BRAND.set(BRAND_LIGHT, Ui.BRAND);
            ACCENT.set(BRAND_LIGHT, GREEN);
            NEUTRAL.set(FILL, MUTED);
            PLAIN.set(WHITE, MUTED);
            INVERSE.set(Ui.BRAND, ON_BRAND);
        }

        private void set(int bg, int fg) {
            this.bg = bg;
            this.fg = fg;
        }
    }

    // ================================================================== 글자 (Figma Text Style)

    /** 글자 크기 (sp). 줄 높이는 lineHeight()에 있다. */
    static final class Font {
        private Font() {}

        static final int DISPLAY = 30;  // Display 30/38 · 리포트 큰 숫자
        static final int AMOUNT = 28;   // 28/40 · 홈 "오늘 쓸 수 있는 돈"
        static final int TITLE = 22;    // Title 22/30 · 화면 제목
        static final int STAT = 18;     // 18/26 · 홈 요약 타일 값
        static final int HEADING = 17;  // Heading 17/25 · 시트·개입 제목
        static final int BUTTON = 16;   // Button 16/22
        static final int BODY = 15;     // Body 15/22
        static final int LABEL = 14;    // 14/20 · 목록 제목
        static final int SMALL = 13;    // 13/19 · 짧은 안내
        static final int CAPTION = 12;  // Caption 12/17
        static final int MICRO = 11;    // 11/16 · 아주 작은 설명
    }

    static final int REGULAR = 400, MEDIUM = 500, BOLD = 700;

    // ================================================================== 간격 · 모서리 · 크기 (dp)

    /**
     * 요소와 요소 사이 간격 (바깥 여백, margin).
     * 부품 안쪽 여백은 여기 말고 Pad에 있다. 그래서 Space 값을 바꿔도 카드·버튼 크기는 그대로다.
     */
    static final class Space {
        private Space() {}

        static final int TEXT = 2;      // 제목 ↔ 바로 아래 설명
        static final int LINE = 4;      // 가까운 줄 사이
        static final int TIGHT = 6;     // 단계 점·태그 사이, 내 답 줄 사이
        static final int ITEM = 8;      // 나란히 놓인 요소 사이, 칩 간격, 설정 입력 줄 사이
        static final int ROW = 10;      // 카드 안 줄 사이
        static final int BLOCK = 12;    // 카드 ↔ 카드 (홈·리포트·기록·S03)
        static final int STACK = 14;    // 개입 시트·S01의 세로 간격
        static final int WIDE = 16;     // S02의 블록 사이
        static final int SECTION = 18;  // 섹션 제목 위 (설정)
        static final int LARGE = 24;    // 큰 섹션 위 (설정 테스트 도구)
    }

    /**
     * 안쪽 여백 (padding). 부품·자리마다 따로 이름을 두어, 하나를 고쳐도 다른 곳은 바뀌지 않는다.
     * _H는 좌우, _V는 위아래.
     */
    static final class Pad {
        private Pad() {}

        // 화면 틀
        static final int SCREEN_H = 20;         // 화면 좌우
        static final int SCREEN_TOP = 12;       // 스크롤 내용 위
        static final int SCREEN_BOTTOM = 24;    // 스크롤 내용·하단 버튼 영역 아래
        static final int FOOTER_TOP = 8;        // 온보딩 하단 버튼 영역 위
        static final int STEPS_TOP = 14;        // S01 단계 점 위 (뒤로 버튼 없을 때)
        static final int STEPS_BOTTOM = 10;     // S01 단계 점 아래

        // 시트
        static final int SHEET_H = 20;          // Sheet 좌우
        static final int SHEET_TOP = 18;        // 개입 시트 위 (Figma A2~C3)
        static final int REVIEW_SHEET_TOP = 22; // 회고 시트 위 (Figma S09)
        static final int SHEET_BOTTOM = 24;     // Sheet 아래

        // 카드·상자
        static final int CARD = 16;             // Card
        static final int TODAY_CARD = 18;       // 홈 "오늘 쓸 수 있는 돈"
        static final int TILE_H = 16;           // 홈 요약 타일 좌우
        static final int TILE_V = 14;           // 홈 요약 타일 위아래
        static final int REPORT_TILE = 14;      // 리포트 요약 타일
        static final int HERO = 16;             // 먹색 강조 카드 (S03)
        static final int HERO_LARGE = 20;       // 먹색 강조 카드 (S10)
        static final int BOX_H = 16;            // 경고·성과 상자 좌우
        static final int BOX_V = 14;            // 경고·성과 상자 위아래
        static final int ANSWER_BOX = 14;       // 개입 결정 화면 "내 답"
        static final int TOAST_H = 18;          // 토스트 좌우
        static final int TOAST_V = 14;          // 토스트 위아래
        static final int FACT_H = 12;           // 사실 한 줄 상자 좌우
        static final int FACT_V = 8;            // 사실 한 줄 상자 위아래
        static final int PRIVACY_NOTE = 12;     // S01 개인정보 안내
        static final int RETRY_NOTE_H = 12;     // 개입 재시도 안내 좌우
        static final int RETRY_NOTE_V = 10;     // 개입 재시도 안내 위아래
        static final int FOOD_NOTE_H = 14;      // 리포트 식비 안내 좌우
        static final int FOOD_NOTE_V = 10;      // 리포트 식비 안내 위아래

        // 버튼·칩·태그
        static final int BUTTON_H = 20;         // Button 좌우
        static final int BUTTON_V = 16;         // Button 위아래 (Secondary는 테두리만큼 1 작게)
        static final int LINK = 8;              // Button/Text
        static final int ICON = 6;              // ✕ 닫기
        static final int CHIP_H = 16;
        static final int CHIP_V = 10;
        static final int TAG_H = 10;
        static final int TAG_V = 4;
        static final int SMALL_TAG_H = 8;
        static final int SMALL_TAG_V = 3;

        // 대화·입력
        static final int BUBBLE_H = 14;         // 말풍선 좌우
        static final int BUBBLE_AI_V = 12;      // 쉼표 말풍선 위아래
        static final int BUBBLE_USER_V = 10;    // 내 말풍선 위아래
        static final int INPUT_H = 14;          // Input 좌우
        static final int INPUT_V = 12;          // Input 위아래
        static final int SEND_LEFT = 10;        // [보내기] 왼쪽

        // 목록
        static final int LIST_ROW_V = 10;       // 데모 시나리오·테스트 도구 한 줄 위아래
        static final int QA_INDENT = 10;        // 기록 탭 질문·답 들여쓰기
        static final int TINT_ROW_H = 12;       // 기록 줄 "줄 바탕" 방식 좌우
        static final int TINT_ROW_V = 10;       // 기록 줄 "줄 바탕" 방식 위아래

        // 데모 결제 화면 (다른 앱 화면 재현)
        static final int DEMO_SIDE = 16;        // AppBar·섹션·PayBar 좌우
        static final int DEMO_APPBAR_V = 12;
        static final int DEMO_SECTION_V = 14;
        static final int DEMO_PAYBAR_TOP = 10;
        static final int DEMO_PAYBAR_BOTTOM = 18;
        static final int DEMO_PAY_V = 15;       // 결제 버튼 위아래
        static final int DEMO_CONTENT_TOP = 8;
        static final int DEMO_CONTENT_BOTTOM = 16;
    }

    /** 모서리 반지름. */
    static final class Radius {
        private Radius() {}

        static final int BAR = 4;       // 진행 막대, 단계 점, 말풍선 꼬리
        static final int CHECK = 6;     // 체크 상자, 작은 태그
        static final int TAG = 8;       // Tag
        static final int NOTE = 10;     // 사실 한 줄 상자, 짧은 안내
        static final int INPUT = 12;    // Input
        static final int BOX = 14;      // Button, 테두리 카드, 알림, 토스트
        static final int CARD = 16;     // Card, 말풍선
        static final int CHIP = 20;     // Chip
        static final int SHEET = 24;    // Sheet 위 모서리
    }

    /** 고정 크기. */
    static final class Size {
        private Size() {}

        static final int NAV_HEIGHT = 63;    // BottomNav 64 − 위 1dp 선
        static final int NAV_INSET = 28;     // BottomNav 좌우 여백
        static final int NAV_DOT = 6;        // 선택된 탭 점
        static final int ICON_BUTTON = 24;   // ← · ✕ 누르는 영역
        static final int CHECKBOX = 20;
        static final int STEP_DOT = 8;       // 온보딩 단계 점
        static final int STEP_ACTIVE = 24;   // 현재 단계 막대 폭
        static final int BAR = 8;            // 진행 막대 높이
        static final int BAR_THIN = 6;       // 요약 타일 안 진행 막대 높이
        static final int LIST_DOT = 8;       // 기록 줄 왼쪽 결과 색 점
        static final int LIST_BAR = 4;       // 기록 줄 왼쪽 결과 색 막대 폭
        static final int APP_ICON = 40;      // 기록 줄 왼쪽 앱 아이콘 (AppIcons) · 계좌 내역 카테고리 아이콘 칸
        static final int CARD_FACE = 40;     // 숨숨이를 단 입구 · 성과 상자 (main: entryCard · highlightBox)
        static final int CAT_ICON = 32;      // 리포트 카테고리 막대 왼쪽 아이콘 칸
        static final int TILE_ICON = 28;     // 홈 요약 타일 라벨 옆 아이콘 칸
        static final int DEMO_ICON = 28;     // 데모 결제 시나리오 줄 앱 아이콘
        static final int ENTRY_PIE = 40;     // 홈 리포트 입구 작은 원그래프
        static final int AVATAR = 32;        // 개입 채팅 숨숨이 얼굴 (채팅 ②·③)
        static final int FACE_HEADER = 40;   // 개입 시트 머리줄 숨숨이 (숨 고르는 얼굴)
        static final int FACE_TOAST = 36;    // 토스트 숨숨이
        static final int FACE_TODAY = 64;    // 홈 오늘 카드 숨숨이 (오늘 돈 상태 표정)
        static final int FACE_REPORT = 76;   // 리포트 맨 위 숨숨이 (가장 많이 쓴 카테고리 소품)
        static final int FACE_EMPTY = 88;    // 빈 화면 숨숨이 (전신)
        static final int FACE_WELCOME = 150; // 온보딩 첫 화면 숨숨이 (전신)
        static final int FIELD_WIDTH = 130;  // 설정 입력칸 폭
        static final int ROW_LABEL = 48;     // 리포트 강도 이름 칸
        static final float STROKE = 1f;
        static final float STROKE_STRONG = 1.5f; // 선택된 칩, 필수 입력
        static final int GUARD_STROKE = 3;   // 결제 버튼 가드 테두리
        static final int ELEVATION = 6;      // 토스트 그림자
        static final int TOAST_OFFSET = 100; // 토스트 바닥에서 띄우는 높이

        // UI 갤러리 전용
        static final int SWATCH = 32;        // 색 견본
        static final int RADIUS_SAMPLE = 48; // 모서리 견본
        static final int GALLERY_LABEL = 150; // 간격 막대 이름 칸
    }

    /** Figma 글자 스타일의 줄 높이 (Caption 12/17 · Body 15/22 · Button 16/22 · Heading 17/25 · Title 22/30 · Display 30/38). */
    static int lineHeight(float sp) {
        if (sp == Font.MICRO) return 16;
        if (sp == Font.CAPTION) return 17;
        if (sp == Font.SMALL) return 19;
        if (sp == Font.LABEL) return 20;
        if (sp == Font.BODY) return 22;
        if (sp == Font.BUTTON) return 22;
        if (sp == Font.HEADING) return 25;
        if (sp == Font.STAT) return 26;
        if (sp == Font.TITLE) return 30;
        if (sp == Font.AMOUNT) return 40;
        if (sp == Font.DISPLAY) return 38;
        return Math.round(sp * 1.45f);
    }

    // ================================================================== 바탕 그리기

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static GradientDrawable roundStroke(Context c, int color, float radiusDp, int strokeColor) {
        return roundStroke(c, color, radiusDp, strokeColor, Size.STROKE);
    }

    static GradientDrawable roundStroke(Context c, int color, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable g = round(c, color, radiusDp);
        g.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        return g;
    }

    /** 모서리마다 반지름이 다른 둥근 사각형 (왼쪽 위, 오른쪽 위, 오른쪽 아래, 왼쪽 아래). */
    static GradientDrawable corners(Context c, int color, float tl, float tr, float br, float bl) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        float a = dp(c, tl), b = dp(c, tr), d = dp(c, br), e = dp(c, bl);
        g.setCornerRadii(new float[]{a, a, b, b, d, d, e, e});
        return g;
    }

    static GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** color를 옅게 (밝은 화면 15%, 어두운 화면 22%). 아이콘 칸 바탕에 쓴다. */
    static int tint(int color) {
        return Color.argb(dark ? 56 : 38, Color.red(color), Color.green(color), Color.blue(color));
    }

    /**
     * 아이콘 칸: color를 옅게 깐 둥근 사각형 + 가운데 그림 글자(이모지).
     * 계좌 내역 기록 줄 · 리포트 카테고리 막대 · 홈 요약 타일에 쓴다. 색은 카테고리 · 타일마다 고정이라 화면을 넘나들어도 같은 색.
     */
    static TextView iconTile(Context c, String glyph, int color, int sizeDp) {
        TextView t = new TextView(c);
        t.setText(glyph);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setTextColor(Color.BLACK); // 기본 글자색은 반투명이라 이모지가 흐려진다. 불투명으로 그려야 원래 색
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp * 0.5f); // 글자 크기 설정과 상관없이 칸 안에 맞게
        t.setBackground(round(c, tint(color), sizeDp * 0.32f));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return t;
    }

    // ================================================================== 글자

    static TextView text(Context c, String s, float sp, int color, int weight) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setLetterSpacing(-0.01f);
        setWeight(t, weight);
        int lh = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, lineHeight(sp), c.getResources().getDisplayMetrics()));
        if (Build.VERSION.SDK_INT >= 28) {
            t.setLineHeight(lh);
        } else {
            t.setLineSpacing(Math.max(0, lh - t.getPaint().getFontMetricsInt(null)), 1f);
        }
        return t;
    }

    static void setWeight(TextView t, int weight) {
        if (Build.VERSION.SDK_INT >= 28) {
            t.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        } else if (weight >= 600) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
        } else if (weight >= 500) {
            t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        } else {
            t.setTypeface(Typeface.DEFAULT);
        }
    }

    /** 화면 제목 · Title 22 Bold. */
    static TextView title(Context c, String s) {
        return text(c, s, Font.TITLE, TEXT, BOLD);
    }

    /** 시트·개입 제목 · Heading 17 Bold. */
    static TextView heading(Context c, String s) {
        return text(c, s, Font.HEADING, TEXT, BOLD);
    }

    /** 섹션 머리말 · 15 Bold. */
    static TextView sectionTitle(Context c, String s) {
        return text(c, s, Font.BODY, TEXT, BOLD);
    }

    /** 본문 · Body 15 Regular muted. */
    static TextView body(Context c, String s) {
        return text(c, s, Font.BODY, MUTED, REGULAR);
    }

    /** 짧은 안내 · 13 Regular muted. */
    static TextView bodySmall(Context c, String s) {
        return text(c, s, Font.SMALL, MUTED, REGULAR);
    }

    /** 카드 머리말 · Caption 12 Medium muted. */
    static TextView caption(Context c, String s) {
        return text(c, s, Font.CAPTION, MUTED, MEDIUM);
    }

    /** 시각·부가 정보 · Caption 12 Regular muted. */
    static TextView meta(Context c, String s) {
        return text(c, s, Font.CAPTION, MUTED, REGULAR);
    }

    /** 아주 작은 설명 · 11 Regular. */
    static TextView micro(Context c, String s, int color) {
        return text(c, s, Font.MICRO, color, REGULAR);
    }

    // ================================================================== 배치

    static LinearLayout v(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout h(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams fillW() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams weight1() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    /** 정사각형 크기의 LayoutParams. */
    static LinearLayout.LayoutParams square(Context c, int sizeDp) {
        return new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp));
    }

    static void pad(View v, Context c, int l, int t, int r, int b) {
        v.setPadding(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
    }

    /** 좌우 h, 위아래 v 여백. */
    static void pad(View v, Context c, int h, int vert) {
        pad(v, c, h, vert, h, vert);
    }

    static void pad(View v, Context c, int all) {
        pad(v, c, all, all, all, all);
    }

    static void gapTop(View v, Context c, int dpTop) {
        ViewGroup.LayoutParams p = v.getLayoutParams();
        LinearLayout.LayoutParams lp = p instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) p : fillW();
        lp.topMargin = dp(c, dpTop);
        v.setLayoutParams(lp);
    }

    /** 세로 묶음: parent 아래에 child를 가로 꽉 차게 붙이고 위 간격을 gapDp만큼 둔다. */
    static <T extends View> T stack(ViewGroup parent, T child, int gapDp) {
        LinearLayout.LayoutParams p = fillW();
        p.topMargin = dp(parent.getContext(), gapDp);
        parent.addView(child, p);
        return child;
    }

    /** 가로 묶음: row 오른쪽에 child를 내용 크기로 붙이고 왼쪽 간격을 gapDp만큼 둔다. */
    static <T extends View> T inline(LinearLayout row, T child, int gapDp) {
        LinearLayout.LayoutParams p = wrap();
        p.leftMargin = dp(row.getContext(), gapDp);
        row.addView(child, p);
        return child;
    }

    /** 가로 묶음: 정사각형(sizeDp) child를 gapDp 띄워 붙인다 (아이콘 버튼). */
    static <T extends View> T inline(LinearLayout row, T child, int gapDp, int sizeDp) {
        LinearLayout.LayoutParams p = square(row.getContext(), sizeDp);
        p.leftMargin = dp(row.getContext(), gapDp);
        row.addView(child, p);
        return child;
    }

    /** 가로 묶음: 남은 폭을 나눠 갖는 child를 붙인다. */
    static <T extends View> T inlineFill(LinearLayout row, T child, int gapDp) {
        LinearLayout.LayoutParams p = weight1();
        p.leftMargin = dp(row.getContext(), gapDp);
        row.addView(child, p);
        return child;
    }

    static View spacer(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return v;
    }

    /** 가운데 정렬로 한 줄에 놓는다 (링크 버튼 등). */
    static LinearLayout centered(Context c, View child) {
        LinearLayout r = h(c);
        r.setGravity(Gravity.CENTER_HORIZONTAL);
        r.addView(child, wrap());
        return r;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, Size.STROKE))));
        return v;
    }

    // ================================================================== 컨테이너

    /** Card: 흰 바탕 (radius 16, padding 16). */
    static LinearLayout card(Context c) {
        LinearLayout l = v(c);
        l.setBackground(round(c, WHITE, Radius.CARD));
        pad(l, c, Pad.CARD);
        return l;
    }

    /** 색 바탕 카드 (radius 16, padding 16). */
    static LinearLayout tintCard(Context c, int color) {
        LinearLayout l = card(c);
        l.setBackground(round(c, color, Radius.CARD));
        return l;
    }

    /** 테두리 있는 흰 카드 (S04 홈: radius 14, 1dp line). */
    static LinearLayout outlineCard(Context c, int padH, int padV) {
        LinearLayout l = v(c);
        // UI 갤러리 › 앱 UI 설정 › "카드 테두리"를 끄면 테두리 없이 흰 바탕만
        l.setBackground(roundStroke(c, WHITE, Radius.BOX, LINE));
        pad(l, c, padH, padV);
        return l;
    }

    /** 색 바탕 상자 (radius 14). */
    static LinearLayout tintBox(Context c, int color, int padH, int padV) {
        LinearLayout l = v(c);
        l.setBackground(round(c, color, Radius.BOX));
        pad(l, c, padH, padV);
        return l;
    }

    /** Sheet: 아래에서 올라오는 흰 시트 (위 모서리 24). padTop만 화면마다 다르다. */
    static LinearLayout bottomSheet(Context c, int padTop) {
        LinearLayout s = v(c);
        s.setBackground(corners(c, WHITE, Radius.SHEET, Radius.SHEET, 0, 0));
        pad(s, c, Pad.SHEET_H, padTop, Pad.SHEET_H, Pad.SHEET_BOTTOM);
        s.setClickable(true);
        return s;
    }

    /** 내용 높이만큼 늘어나되 maxHeight를 넘으면 스크롤되는 영역. */
    static final class MaxHeightScrollView extends ScrollView {
        private final int maxHeight;

        MaxHeightScrollView(Context c, int maxHeightPx) {
            super(c);
            this.maxHeight = maxHeightPx;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
        }
    }

    // ================================================================== 버튼

    /** Button/Primary · Button/Secondary (radius 14, 16 Bold). */
    static TextView button(Context c, String label, boolean primary, View.OnClickListener click) {
        TextView b = text(c, label, Font.BUTTON, primary ? ON_BRAND : TEXT, BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackground(primary ? round(c, BRAND, Radius.BOX) : roundStroke(c, WHITE, Radius.BOX, LINE));
        // Secondary는 1dp 테두리만큼 위아래를 줄여 Primary와 높이를 맞춘다.
        pad(b, c, Pad.BUTTON_H, primary ? Pad.BUTTON_V : Pad.BUTTON_V - 1);
        b.setOnClickListener(click);
        b.setClickable(true);
        return pressable(b);
    }

    /** 같은 폭 버튼 두 개를 나란히 (gap 8). */
    static LinearLayout buttonPair(Context c, TextView left, TextView right) {
        LinearLayout r = h(c);
        r.addView(left, weight1());
        inlineFill(r, right, Space.ITEM);
        return r;
    }

    /** 비활성 Primary 버튼. */
    static void setEnabled(TextView b, boolean on) {
        b.setEnabled(on);
        b.setAlpha(on ? 1f : 0.35f);
    }

    /** Button/Text (12 Medium muted, padding 8). */
    static TextView linkButton(Context c, String label, View.OnClickListener click) {
        TextView b = text(c, label, Font.CAPTION, MUTED, MEDIUM);
        b.setGravity(Gravity.CENTER);
        pad(b, c, Pad.LINK);
        b.setOnClickListener(click);
        return b;
    }

    /** 글자 링크 (13 Bold): "접근성 설정 열기 ›" 같은 이동 버튼. */
    static TextView textLink(Context c, String label, int color, View.OnClickListener click) {
        TextView t = text(c, label, Font.SMALL, color, BOLD);
        t.setOnClickListener(click);
        return t;
    }

    /** ← 뒤로 (17 Bold, 누르는 영역 24×24). */
    static TextView backButton(Context c, View.OnClickListener click) {
        TextView b = text(c, "←", Font.HEADING, TEXT, BOLD);
        b.setGravity(Gravity.CENTER);
        b.setContentDescription("뒤로");
        b.setOnClickListener(click);
        return b;
    }

    /** 톱니바퀴 설정 버튼 (홈 오른쪽 위). 아이콘 24dp + 누르는 여백 6 → square(c, Size.ICON_BUTTON + 2 * Pad.ICON)로 붙인다. */
    static ImageView settingsButton(Context c, View.OnClickListener click) {
        ImageView b = new ImageView(c);
        b.setImageDrawable(new GearDrawable(MUTED));
        pad(b, c, Pad.ICON);
        b.setContentDescription("설정");
        b.setOnClickListener(click);
        return b;
    }

    /**
     * 화면 모드 토글 (홈 위, 톱니바퀴 옆): 어두운 화면이면 달, 밝은 화면이면 해 모양.
     * 누르면 반대 모드로 바뀐다 (click에서 saveTheme 후 화면을 다시 만든다).
     */
    static ImageView themeToggle(Context c, View.OnClickListener click) {
        ImageView b = new ImageView(c);
        b.setImageDrawable(new SunMoonDrawable(dark, MUTED));
        pad(b, c, Pad.ICON);
        b.setContentDescription(dark ? "어두운 화면 · 눌러서 밝은 화면으로" : "밝은 화면 · 눌러서 어두운 화면으로");
        b.setOnClickListener(click);
        return b;
    }

    /** 해(가운데 원 + 빛줄기 8개) 또는 달(원에서 비껴 놓은 원을 뺀 초승달). 이미지 파일 없이 코드로 그린다. */
    static final class SunMoonDrawable extends Drawable {
        private final boolean moon;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        SunMoonDrawable(boolean moon, int color) {
            this.moon = moon;
            paint.setColor(color);
        }

        @Override
        public void draw(Canvas canvas) {
            RectF b = new RectF(getBounds());
            float cx = b.centerX(), cy = b.centerY();
            float r = Math.min(b.width(), b.height()) / 2f * 0.9f;
            if (moon) {
                Path m = new Path();
                m.addCircle(cx, cy, r * 0.8f, Path.Direction.CW);
                Path cut = new Path();
                cut.addCircle(cx + r * 0.45f, cy - r * 0.35f, r * 0.68f, Path.Direction.CW);
                m.op(cut, Path.Op.DIFFERENCE);
                canvas.drawPath(m, paint);
                return;
            }
            canvas.drawCircle(cx, cy, r * 0.42f, paint);
            paint.setStrokeWidth(r * 0.16f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                float x1 = cx + (float) Math.cos(a) * r * 0.66f, y1 = cy + (float) Math.sin(a) * r * 0.66f;
                float x2 = cx + (float) Math.cos(a) * r * 0.92f, y2 = cy + (float) Math.sin(a) * r * 0.92f;
                canvas.drawLine(x1, y1, x2, y2, paint);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            paint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** 톱니바퀴 모양: 몸통 원 + 이 8개 − 가운데 구멍. 이미지 파일 없이 코드로 그린다. */
    static final class GearDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        GearDrawable(int color) {
            paint.setColor(color);
        }

        @Override
        public void draw(Canvas canvas) {
            RectF b = new RectF(getBounds());
            float cx = b.centerX(), cy = b.centerY();
            float r = Math.min(b.width(), b.height()) / 2f * 0.9f; // 이 끝
            Path gear = new Path();
            gear.addCircle(cx, cy, r * 0.7f, Path.Direction.CW); // 몸통
            float tooth = r * 0.36f;
            for (int i = 0; i < 4; i++) { // 막대 4개를 45°씩 돌리면 이 8개
                Path bar = new Path();
                bar.addRoundRect(new RectF(cx - tooth / 2, cy - r, cx + tooth / 2, cy + r), tooth * 0.25f, tooth * 0.25f, Path.Direction.CW);
                Matrix m = new Matrix();
                m.setRotate(i * 45f, cx, cy);
                bar.transform(m);
                gear.op(bar, Path.Op.UNION);
            }
            Path hole = new Path();
            hole.addCircle(cx, cy, r * 0.3f, Path.Direction.CW);
            gear.op(hole, Path.Op.DIFFERENCE);
            canvas.drawPath(gear, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter cf) {
            paint.setColorFilter(cf);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** 하위 화면 윗줄: ← 뒤로 + 화면 제목 (기록 · 리포트 · 설정). */
    static LinearLayout screenHeader(Context c, String title, View.OnClickListener back) {
        LinearLayout r = h(c);
        r.addView(backButton(c, back), square(c, Size.ICON_BUTTON));
        inline(r, title(c, title), Space.ITEM);
        return r;
    }

    /** 하위 화면 윗줄 + 오른쪽 끝에 붙는 부품 (전체 기록의 보기 필터 등). */
    static LinearLayout screenHeader(Context c, String title, View.OnClickListener back, View right) {
        LinearLayout r = screenHeader(c, title, back);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        r.addView(right);
        return r;
    }

    /** 고르기 버튼 (테두리 알약, 13 Bold): "전체 ▾"처럼 지금 고른 값과 ▾. 누르면 메뉴를 연다. */
    static TextView filterButton(Context c, String label, View.OnClickListener click) {
        TextView t = text(c, label + "  ▾", Font.SMALL, TEXT, BOLD);
        t.setGravity(Gravity.CENTER);
        t.setBackground(roundStroke(c, WHITE, Radius.CHIP, LINE, Size.STROKE_STRONG));
        pad(t, c, Pad.CHIP_H, Space.TIGHT);
        t.setOnClickListener(click);
        return pressable(t);
    }

    /** 섹션 머리말 + 오른쪽 글자 링크 ("최근 기록 · 더보기 ›"). */
    static LinearLayout sectionHeader(Context c, String title, String link, View.OnClickListener click) {
        LinearLayout r = h(c);
        r.addView(sectionTitle(c, title), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(textLink(c, link, MUTED, click));
        return r;
    }

    /**
     * 카드 머리말: 굵은 제목(17 Bold) + 한 줄 설명(12 muted) + 오른쪽 위 이동 링크(초록 13 Bold, 없으면 null).
     * 카드가 무엇을 보여 주는지, 어디로 갈 수 있는지 처음 보는 사람도 알 수 있게 한다 (리포트 · 홈 섹션).
     */
    static LinearLayout cardHeader(Context c, String title, String desc, String link, View.OnClickListener click) {
        LinearLayout r = h(c);
        r.setGravity(Gravity.TOP);
        LinearLayout t = v(c);
        t.addView(text(c, title, Font.HEADING, TEXT, BOLD));
        if (desc != null && !desc.isEmpty()) stack(t, wordBreak(text(c, desc, Font.CAPTION, MUTED, REGULAR)), Space.TEXT);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (link != null) {
            TextView l = textLink(c, link, GREEN, click);
            pad(l, c, Space.ITEM, Space.TEXT, 0, Space.ITEM); // 누르는 영역을 조금 넓힌다
            r.addView(l);
        }
        return r;
    }

    /**
     * 이동 막대 (홈 › 리포트): 얇은 흰 테두리 막대 · 왼쪽 라벨(12 초록) + 한 줄 요약(14 Bold) · 오른쪽 초록 알약 버튼.
     * 바탕은 조용하게 두고 버튼만 진하게 해서, 홈의 주인공("오늘 쓸 수 있는 돈")보다 눈에 덜 띄면서 갈 곳은 보이게 한다.
     * 막대 전체를 눌러도 이동한다.
     */
    static LinearLayout entryBar(Context c, String label, String summary, String action, View.OnClickListener click) {
        return entryBar(c, null, label, summary, action, click);
    }

    /** 이동 막대 + 왼쪽 그림 (홈: 이번 달 카테고리 작은 원그래프, Size.ENTRY_PIE). */
    static LinearLayout entryBar(Context c, View lead, String label, String summary, String action, View.OnClickListener click) {
        LinearLayout r = h(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(roundStroke(c, WHITE, Radius.BOX, LINE));
        pad(r, c, Pad.BOX_H, Space.BLOCK);
        if (lead != null) {
            LinearLayout.LayoutParams lp = square(c, Size.ENTRY_PIE);
            lp.rightMargin = dp(c, Space.BLOCK);
            r.addView(lead, lp);
        }
        LinearLayout t = v(c);
        t.addView(text(c, label, Font.CAPTION, GREEN, MEDIUM));
        TextView sum = text(c, summary, Font.LABEL, TEXT, BOLD);
        sum.setMaxLines(lead == null ? 1 : 2); // 왼쪽 그림이 있으면 폭이 좁아 두 줄까지
        if (Build.VERSION.SDK_INT >= 33) // 두 줄이 되면 낱말 중간("아꼈어/요")이 아니라 띄어쓰기에서 바꾼다
            sum.setLineBreakWordStyle(android.graphics.text.LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE);
        sum.setEllipsize(android.text.TextUtils.TruncateAt.END);
        stack(t, sum, Space.TEXT);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView b = text(c, action, Font.SMALL, WHITE, BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(c, GREEN, Radius.CHIP));
        pad(b, c, Pad.CHIP_H, Space.ITEM);
        inline(r, b, Space.ITEM);
        r.setOnClickListener(click);
        b.setOnClickListener(click);
        pressable(r);
        return r;
    }

    /** 이동 막대의 오른쪽 알약 버튼 (한 번 두근거리게 할 때). */
    static View entryAction(LinearLayout entryBar) {
        return entryBar.getChildAt(entryBar.getChildCount() - 1);
    }

    /** ✕ 닫기 (17 Bold subtle, padding 6). */
    static TextView closeButton(Context c, View.OnClickListener click) {
        TextView x = text(c, "✕", Font.HEADING, SUBTLE, BOLD);
        pad(x, c, Pad.ICON);
        x.setContentDescription("닫기");
        x.setOnClickListener(click);
        return x;
    }

    /** 작은 ✕ 닫기: 머리줄 없이 채팅·제목 옆에 붙인다 (누르는 면적은 패딩으로 확보). */
    static TextView closeButtonSmall(Context c, View.OnClickListener click) {
        TextView x = text(c, "✕", Font.LABEL, SUBTLE, BOLD);
        pad(x, c, Pad.ICON);
        x.setContentDescription("닫기");
        x.setOnClickListener(click);
        return x;
    }

    // ================================================================== 칩 · 태그

    /** Chip · Chip/Selected (radius 20, padding 10/16, 15 Medium). */
    static TextView chip(Context c, String label, boolean selected, View.OnClickListener click) {
        TextView t = text(c, label, Font.BODY, TEXT, MEDIUM);
        t.setGravity(Gravity.CENTER);
        setChipSelected(c, t, selected);
        pad(t, c, Pad.CHIP_H, Pad.CHIP_V);
        if (click != null) t.setOnClickListener(click);
        return pressable(t);
    }

    /** 개입 화면용 작은 칩 (14 Medium, 안쪽 여백 7/13). 공용 칩(chip)보다 한 단계 작다. */
    static TextView chipCompact(Context c, String label, View.OnClickListener click) {
        TextView t = text(c, label, Font.LABEL, TEXT, MEDIUM);
        t.setGravity(Gravity.CENTER);
        setChipSelected(c, t, false);
        pad(t, c, 13, 7);
        if (click != null) t.setOnClickListener(click);
        return t;
    }

    /**
     * 한글을 낱말(어절) 단위로만 줄바꿈하게 한다: 띄어쓰기 없이 붙은 글자(한글·숫자·괄호) 사이에 줄바꿈 금지 문자(U+2060)를 끼워 넣는다.
     * 안 하면 "하셨어 / 요.", "17,000 / 원"처럼 낱말 한가운데서 줄이 바뀔 수 있다. 화면에 그릴 글자에만 쓴다.
     */
    static String keepAll(String s) {
        if (s == null || s.length() < 2) return s;
        StringBuilder b = new StringBuilder(s.length() * 2);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            b.append(ch);
            if (i + 1 < s.length() && !Character.isWhitespace(ch) && !Character.isWhitespace(s.charAt(i + 1))) b.append('\u2060');
        }
        return b.toString();
    }

    /** 말풍선 꼬리: 왼쪽(숨숨이 쪽)을 가리키는 작은 삼각형. */
    static View bubbleTail(Context c, int color) {
        final int w = dp(c, 9), h = dp(c, 16);
        View v = new View(c) {
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path path = new Path();
            @Override protected void onDraw(Canvas cv) {
                p.setColor(color);
                path.reset();
                path.moveTo(0, getHeight() / 2f);
                path.lineTo(getWidth(), getHeight() / 2f - h / 2f);
                path.lineTo(getWidth(), getHeight() / 2f + h / 2f);
                path.close();
                cv.drawPath(path, p);
            }
        };
        v.setLayoutParams(new LinearLayout.LayoutParams(w, h));
        return v;
    }

    /** 칩 선택 모양만 바꾼다 (화면을 다시 그리지 않고 고를 때). */
    static void setChipSelected(Context c, TextView t, boolean selected) {
        t.setBackground(selected ? roundStroke(c, BRAND_LIGHT, Radius.CHIP, BRAND, Size.STROKE_STRONG) : roundStroke(c, WHITE, Radius.CHIP, LINE));
    }

    /** 서비스 색 칩 (리포트 회고 답): 고르면 초록 바탕 + 흰 글자. */
    static TextView accentChip(Context c, String label, boolean selected, View.OnClickListener click) {
        TextView t = chip(c, label, selected, click);
        setAccentChipSelected(c, t, selected);
        return t;
    }

    static void setAccentChipSelected(Context c, TextView t, boolean selected) {
        t.setBackground(selected ? round(c, GREEN, Radius.CHIP) : roundStroke(c, WHITE, Radius.CHIP, LINE));
        t.setTextColor(selected ? WHITE : TEXT);
    }

    /** Tag/Blue · Red · Amber · Green (radius 8, padding 4/10, 12 Medium). */
    static TextView tag(Context c, String label, Tone tone) {
        TextView t = text(c, label, Font.CAPTION, tone.fg, MEDIUM);
        t.setBackground(round(c, tone.bg, Radius.TAG));
        pad(t, c, Pad.TAG_H, Pad.TAG_V);
        return t;
    }

    /** 홈·온보딩 화면의 작은 태그 (radius 6, padding 3/8, 12 Bold). */
    static TextView smallTag(Context c, String label, Tone tone) {
        TextView t = text(c, label, Font.CAPTION, tone.fg, BOLD);
        t.setBackground(round(c, tone.bg, Radius.CHECK));
        pad(t, c, Pad.SMALL_TAG_H, Pad.SMALL_TAG_V);
        return t;
    }

    /** 칩을 줄바꿈하며 왼쪽부터 채운다 (Figma Chips: wrap, gap 8). */
    static FlowLayout chipFlow(Context c, List<TextView> chips) {
        FlowLayout f = new FlowLayout(c, dp(c, Space.ITEM), dp(c, Space.ITEM));
        for (TextView t : chips) f.addView(t, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return f;
    }

    /** 태그를 줄바꿈하며 놓는다 (gap 6). */
    static FlowLayout tagFlow(Context c) {
        return new FlowLayout(c, dp(c, Space.TIGHT), dp(c, Space.TIGHT));
    }

    /** 칩을 한 줄에 perRow개씩 같은 폭으로 배치 (설정 화면 등). */
    static LinearLayout chipGrid(Context c, List<TextView> chips, int perRow) {
        LinearLayout box = v(c);
        LinearLayout row = null;
        for (int i = 0; i < chips.size(); i++) {
            if (i % perRow == 0) {
                row = h(c);
                box.addView(row, fillW());
                if (i > 0) gapTop(row, c, Space.ITEM);
            }
            if (i % perRow == 0) row.addView(chips.get(i), weight1());
            else inlineFill(row, chips.get(i), Space.ITEM);
        }
        if (row != null && chips.size() % perRow != 0) {
            for (int k = chips.size() % perRow; k < perRow; k++) inlineFill(row, new View(c), Space.ITEM);
        }
        return box;
    }

    // ================================================================== 정보 표시

    /** 왼쪽 라벨 · 오른쪽 값 한 줄 (Figma Row: 15 Regular muted / 15 Medium primary, 합계는 15 Medium / 17 Bold). */
    static LinearLayout kv(Context c, String k, String v, boolean total) {
        LinearLayout r = h(c);
        r.addView(text(c, k, Font.BODY, total ? TEXT : MUTED, total ? MEDIUM : REGULAR), weight1());
        r.addView(text(c, v, total ? Font.HEADING : Font.BODY, TEXT, total ? BOLD : MEDIUM));
        return r;
    }

    /** 목록 한 줄 (S04 최근 기록): 왼쪽 제목 14 Medium · 부가 12, 오른쪽 금액 14 Bold · 태그. */
    static LinearLayout listRow(Context c, String title, String sub, String amount, View tag) {
        return listRow(c, 0, title, sub, amount, tag);
    }

    /** 목록 한 줄 + 왼쪽 앱 아이콘 (기록 줄). 아이콘은 줄 가운데에 맞춘다. */
    static LinearLayout listRow(Context c, View icon, String title, String sub, String amount, View tag) {
        LinearLayout row = listRow(c, 0, title, sub, amount, tag);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = square(c, Size.APP_ICON);
        lp.rightMargin = dp(c, Space.ROW);
        row.addView(icon, 0, lp);
        return row;
    }

    /** 목록 한 줄 + 왼쪽 색 점 (dotColor가 0이면 점 없음). 점은 제목 줄 가운데에 맞춘다. */
    static LinearLayout listRow(Context c, int dotColor, String title, String sub, String amount, View tag) {
        LinearLayout row = h(c);
        if (dotColor != 0) {
            row.setGravity(Gravity.TOP);
            View dot = new View(c);
            dot.setBackground(circle(dotColor));
            LinearLayout.LayoutParams dotLp = square(c, Size.LIST_DOT);
            dotLp.topMargin = dp(c, (lineHeight(Font.LABEL) - Size.LIST_DOT) / 2f);
            row.addView(dot, dotLp);
        }
        LinearLayout left = v(c);
        left.addView(text(c, title, Font.LABEL, TEXT, MEDIUM));
        stack(left, meta(c, sub), Space.TEXT);
        if (dotColor != 0) inlineFill(row, left, Space.ROW);
        else row.addView(left, weight1());
        LinearLayout right = v(c);
        right.setGravity(Gravity.END);
        right.addView(text(c, amount, Font.LABEL, TEXT, BOLD), wrap());
        if (tag != null) {
            right.addView(tag, wrap());
            gapTop(tag, c, Space.LINE);
        }
        inline(row, right, Space.BLOCK);
        return row;
    }

    /** 줄 전체에 연한 색 바탕을 깐다 (radius 10). 기록 줄 (결과 색). */
    static void tintRow(Context c, View row, int bg) {
        row.setBackground(round(c, bg, Radius.NOTE));
        pad(row, c, Pad.TINT_ROW_H, Pad.TINT_ROW_V);
    }

    /**
     * 요약 타일: 라벨 · 큰 값 · 한 줄 설명.
     * outlined=true는 홈(S04: 테두리 카드, 값 18, 설명 11 muted),
     * false는 리포트(S10: 흰 카드 16, 값 17, 설명 12 subtle).
     */
    static LinearLayout statTile(Context c, String label, String value, String sub, boolean outlined) {
        return statTile(c, label, value, sub, outlined, -1f, 0, 0);
    }

    /**
     * 요약 타일 + 값 아래 얇은 진행 막대 (ratio 0~1, 음수면 막대 없음).
     * 홈 S04: "남은 여윳돈", "식비 예산"이 얼마나 남았는지 보여 준다.
     * barTrack은 막대 바탕색 (다 썼을 때 연빨강으로 바꿔 빈 막대도 눈에 띄게).
     */
    static LinearLayout statTile(Context c, String label, String value, String sub, boolean outlined, float ratio, int barColor, int barTrack) {
        return statTile(c, null, label, value, sub, outlined, ratio, barColor, barTrack);
    }

    /** 요약 타일 + 라벨 왼쪽 아이콘 칸 (홈: 💰 남은 여윳돈 · 🍚 식비 예산, 칸 색은 막대 색). glyph가 null이면 아이콘 없음. */
    static LinearLayout statTile(Context c, String glyph, String label, String value, String sub, boolean outlined, float ratio, int barColor, int barTrack) {
        LinearLayout t;
        if (outlined) {
            t = outlineCard(c, Pad.TILE_H, Pad.TILE_V);
        } else {
            t = v(c);
            t.setBackground(round(c, WHITE, Radius.CARD));
            pad(t, c, Pad.REPORT_TILE);
        }
        if (glyph == null) {
            t.addView(meta(c, label));
        } else {
            LinearLayout head = h(c);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(iconTile(c, glyph, barColor, Size.TILE_ICON), square(c, Size.TILE_ICON));
            inline(head, meta(c, label), Space.ITEM);
            t.addView(head);
        }
        stack(t, text(c, value, outlined ? Font.STAT : Font.HEADING, TEXT, BOLD), glyph == null ? Space.TEXT : Space.ITEM);
        boolean withBar = ratio >= 0f;
        if (withBar) stack(t, bar(c, ratio, barColor, barTrack, Size.BAR_THIN), Space.TIGHT);
        stack(t, outlined ? micro(c, sub, MUTED) : text(c, sub, Font.CAPTION, SUBTLE, REGULAR), withBar ? Space.TIGHT : Space.TEXT);
        return t;
    }

    /** 타일 두 개를 같은 폭으로 나란히 (위쪽 맞춤). */
    static LinearLayout tilePair(Context c, View left, View right, int gapDp) {
        LinearLayout r = h(c);
        r.setGravity(Gravity.TOP);
        r.addView(left, weight1());
        inlineFill(r, right, gapDp);
        return r;
    }

    /**
     * 먹색 강조 카드: 라벨 12 · 큰 값 · 설명 12.
     * large=false는 온보딩 S03 "월 여윳돈"(값 22, padding 16), true는 리포트 S10 "마음 돌림 비율"(값 30, padding 20).
     */
    static LinearLayout heroCard(Context c, String label, String value, String sub, boolean large) {
        LinearLayout h = v(c);
        h.setBackground(round(c, HERO_BG, Radius.CARD));
        pad(h, c, large ? Pad.HERO_LARGE : Pad.HERO);
        h.addView(text(c, label, Font.CAPTION, ON_HERO_SUB, MEDIUM));
        stack(h, text(c, value, large ? Font.DISPLAY : Font.TITLE, ON_HERO, BOLD), Space.LINE);
        stack(h, text(c, sub, Font.CAPTION, ON_HERO_SUB, REGULAR), Space.LINE);
        return h;
    }

    /** 한국어 줄바꿈을 글자 단위 대신 어절 단위로 (Android 13+). 긴 문장 한 개를 크게 보여 줄 때. */
    static TextView wordBreak(TextView t) {
        if (Build.VERSION.SDK_INT >= 33) {
            t.setLineBreakWordStyle(android.graphics.text.LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE);
        }
        return t;
    }

    /**
     * 강조 카드 + 한 문장 (리포트 "이번 달 내 기준"): 서비스 색(쉼표 초록) 바탕,
     * 라벨 12 · 문장 22 Bold · 아래 줄들(heroRow, 반투명 흰 상자 안) · 부가 12.
     */
    static LinearLayout heroSentence(Context c, String label, String sentence, String sub, View... rows) {
        return heroSentenceFace(c, null, label, sentence, sub, rows);
    }

    /** 강조 카드 + 오른쪽 위 숨숨이 (face가 null이면 heroSentence와 같다). 진초록 바탕 위 하얀 떡이라 눈에 띈다. */
    static LinearLayout heroSentenceFace(Context c, View face, String label, String sentence, String sub, View... rows) {
        LinearLayout h = v(c);
        // 숨숨이가 있으면 흰 숨숨이 무늬를 오른쪽에 (Motif)
        h.setBackground(face == null ? round(c, HERO_BG, Radius.CARD)
                : new Motif(c, HERO_BG, Radius.CARD, ON_HERO, MOTIF_ALPHA, Motif.Side.RIGHT, 11));
        pad(h, c, Pad.HERO_LARGE);
        LinearLayout words = v(c);
        words.addView(text(c, label, Font.CAPTION, ON_HERO_SUB, MEDIUM));
        stack(words, wordBreak(text(c, sentence, Font.TITLE, ON_HERO, BOLD)), Space.ITEM);
        if (face == null) {
            h.addView(words, fillW());
        } else {
            LinearLayout top = h(c);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(words, weight1());
            LinearLayout.LayoutParams lp = square(c, Size.FACE_REPORT);
            lp.leftMargin = dp(c, Space.ITEM);
            top.addView(face, lp);
            h.addView(top, fillW());
        }
        if (rows.length > 0) {
            LinearLayout box = v(c);
            box.setBackground(round(c, ON_HERO_BOX, Radius.INPUT));
            pad(box, c, Pad.BOX_H, Pad.BOX_V);
            for (int i = 0; i < rows.length; i++) {
                if (i == 0) box.addView(rows[i], fillW());
                else stack(box, rows[i], Space.ITEM);
            }
            stack(h, box, Space.BLOCK);
        }
        if (sub != null && !sub.isEmpty()) stack(h, wordBreak(text(c, sub, Font.CAPTION, ON_HERO_SUB, REGULAR)), Space.ITEM);
        return h;
    }

    /** 강조 카드 안 한 줄: 태그(만족 · 후회) · 이름 · 금액. */
    static LinearLayout heroRow(Context c, String tag, Tone tone, String name, String value) {
        LinearLayout r = h(c);
        r.addView(smallTag(c, tag, tone));
        inlineFill(r, text(c, name, Font.BODY, ON_HERO, MEDIUM), Space.ITEM);
        inline(r, text(c, value, Font.BODY, ON_HERO, BOLD), Space.ITEM);
        return r;
    }

    /** 내가 한 말 인용: 왼쪽 초록 선 + "말" + 부가 설명 (리포트 가치 회고). */
    static LinearLayout quote(Context c, String said, String sub) {
        LinearLayout row = h(c);
        row.setGravity(Gravity.TOP);
        View bar = new View(c);
        bar.setBackground(round(c, GREEN, Radius.BAR));
        row.addView(bar, new LinearLayout.LayoutParams(dp(c, Size.LIST_BAR), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout texts = v(c);
        texts.addView(text(c, "“" + said + "”", Font.BODY, TEXT, MEDIUM));
        stack(texts, meta(c, sub), Space.LINE);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.leftMargin = dp(c, Space.BLOCK);
        row.addView(texts, p);
        return row;
    }

    /** 경고 상자 (S04 결제 감지 꺼짐): 빨간 바탕, 제목 14 Bold · 설명 12 · 이동 링크. */
    static LinearLayout alertBox(Context c, String title, String desc, String action, View.OnClickListener click) {
        LinearLayout w = tintBox(c, RED_BG, Pad.BOX_H, Pad.BOX_V);
        w.addView(text(c, title, Font.LABEL, RED, BOLD));
        stack(w, text(c, desc, Font.CAPTION, RED, REGULAR), Space.TEXT);
        TextView open = textLink(c, action, RED, click);
        pad(open, c, 0, Space.ITEM, 0, 0);
        w.addView(open);
        return w;
    }

    /** 성과 상자 (S04 이번 달 쉼표): 연초록 바탕, 라벨 12 · 값 16 Bold. */
    static LinearLayout highlightBox(Context c, String label, String value) {
        LinearLayout b = tintBox(c, BRAND_LIGHT, Pad.BOX_H, Pad.BOX_V);
        b.addView(text(c, label, Font.CAPTION, GREEN, REGULAR));
        stack(b, text(c, value, Font.BUTTON, GREEN, BOLD), Space.LINE);
        return b;
    }

    /** 누르는 성과 상자 (S04 이번 달 쉼표 → 리포트): 왼쪽 라벨·값, 오른쪽 → 화살표. */
    static LinearLayout highlightBox(Context c, String label, String value, View.OnClickListener click) {
        LinearLayout b = tintBox(c, BRAND_LIGHT, Pad.BOX_H, Pad.BOX_V);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = v(c);
        texts.addView(text(c, label, Font.CAPTION, GREEN, REGULAR));
        stack(texts, text(c, value, Font.BUTTON, GREEN, BOLD), Space.LINE);
        b.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inline(b, text(c, "→", Font.HEADING, GREEN, BOLD), Space.ITEM);
        b.setOnClickListener(click);
        return b;
    }

    /** 누르는 입구 카드 (홈 "소비 돌아보기"): 연하늘 상자(아래 연초록 "이번 달 멈춘 결제"와 구분), 왼쪽 숨숨이 · 제목, 오른쪽 →. */
    static LinearLayout entryCard(Context c, View lead, String title, View.OnClickListener click) {
        LinearLayout b = tintBox(c, REPORT_BG, Pad.BOX_H, Pad.BOX_V);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = square(c, Size.CARD_FACE);
        lp.rightMargin = dp(c, Space.ROW);
        b.addView(lead, lp);
        b.addView(text(c, title, Font.BUTTON, REPORT_FG, BOLD), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        inline(b, text(c, "→", Font.HEADING, REPORT_FG, BOLD), Space.ITEM);
        b.setOnClickListener(click);
        return b;
    }

    /** 성과 상자 + 왼쪽 숨숨이 (홈 이번 달 쉼표). */
    static LinearLayout highlightBox(Context c, Sumsumi.Mood mood, String label, String value, View.OnClickListener click) {
        LinearLayout b = highlightBox(c, label, value, click);
        LinearLayout.LayoutParams lp = square(c, Size.CARD_FACE);
        lp.rightMargin = dp(c, Space.ITEM);
        b.addView(new Sumsumi(c, mood, true), 0, lp);
        return b;
    }

    /** 연초록 안내 한 줄 (radius·글자는 자리마다 Figma 값이 달라 인자로 받는다). */
    static TextView tintNote(Context c, String s, float sp, int fg, int radius, int padH, int padV) {
        TextView t = text(c, s, sp, fg, MEDIUM);
        t.setBackground(round(c, BRAND_LIGHT, radius));
        pad(t, c, padH, padV);
        return t;
    }

    /** 사실 한 줄 상자: 연초록 바탕 + 왼쪽 3dp 초록 선 (radius 10, padding 8/12, 12 Medium). */
    static TextView factBox(Context c, String s) {
        TextView t = text(c, s, Font.CAPTION, TEXT, MEDIUM);
        Drawable line = round(c, GREEN, Radius.NOTE);
        Drawable fill = round(c, GREEN_BG, Radius.NOTE);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{line, fill});
        ld.setLayerInset(1, dp(c, 3), 0, 0, 0);
        t.setBackground(ld);
        pad(t, c, Pad.FACT_H, Pad.FACT_V);
        return t;
    }

    /** 진행 막대 (높이 8, radius 4). */
    static LinearLayout bar(Context c, float ratio, int fillColor, int trackColor) {
        return bar(c, ratio, fillColor, trackColor, Size.BAR);
    }

    /** 진행 막대 (높이 heightDp). */
    static LinearLayout bar(Context c, float ratio, int fillColor, int trackColor, int heightDp) {
        LinearLayout track = h(c);
        track.setBackground(round(c, trackColor, Radius.BAR));
        float r = Math.max(0f, Math.min(1f, ratio));
        View fill = new View(c);
        fill.setBackground(round(c, fillColor, Radius.BAR));
        track.addView(fill, new LinearLayout.LayoutParams(0, dp(c, heightDp), Math.max(0.0001f, r)));
        track.addView(new View(c), new LinearLayout.LayoutParams(0, dp(c, heightDp), Math.max(0.0001f, 1f - r)));
        if (r <= 0f) fill.setVisibility(View.INVISIBLE);
        else growX(fill); // 왼쪽부터 차오른다
        return track;
    }

    /** 나눠진 막대: values 비율대로 colors를 이어 붙인다 (리포트 만족·후회). 합이 0이면 빈 막대. */
    static LinearLayout splitBar(Context c, long[] values, int[] colors) {
        LinearLayout track = h(c);
        track.setBackground(round(c, FILL, Radius.BAR));
        track.setClipToOutline(true); // 양 끝만 둥글게
        long total = 0;
        for (long v : values) total += Math.max(0, v);
        for (int i = 0; i < values.length; i++) {
            if (values[i] <= 0) continue;
            View part = new View(c);
            part.setBackgroundColor(colors[i]);
            track.addView(part, new LinearLayout.LayoutParams(0, dp(c, Size.BAR), values[i]));
        }
        if (total == 0) track.addView(new View(c), new LinearLayout.LayoutParams(0, dp(c, Size.BAR), 1f));
        return track;
    }

    /** 범례 한 줄: 색 점 · 이름 · 값 (리포트 만족·후회). */
    static LinearLayout legendRow(Context c, int color, String label, String value) {
        LinearLayout r = h(c);
        View dot = new View(c);
        dot.setBackground(circle(color));
        r.addView(dot, square(c, Size.LIST_DOT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(c, Space.ITEM);
        r.addView(text(c, label, Font.BODY, MUTED, REGULAR), lp);
        r.addView(text(c, value, Font.BODY, TEXT, MEDIUM));
        return r;
    }

    // ================================================================== 대화 (개입 오버레이)

    /** Bubble/AI: "쉼표" 라벨 + 질문 (bg, 모서리 4/16/16/16). */
    static LinearLayout bubbleAi(Context c, String question, boolean faded) {
        LinearLayout b = v(c);
        b.setBackground(corners(c, FILL, Radius.BAR, Radius.CARD, Radius.CARD, Radius.CARD));
        pad(b, c, Pad.BUBBLE_H, Pad.BUBBLE_AI_V);
        b.addView(text(c, "숨숨이", Font.CAPTION, BRAND, MEDIUM));
        stack(b, text(c, question, Font.BODY, TEXT, MEDIUM), Space.LINE);
        if (faded) b.setAlpha(0.6f);
        LinearLayout row = h(c);
        row.setGravity(Gravity.TOP);
        // Figma: 말풍선 276 : 오른쪽 빈칸 44
        row.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 276f));
        row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 44f));
        return row;
    }

    /** 숨숨이 얼굴 (개입 채팅 ②·③): 질문을 건네는 쪽. square(c, Size.AVATAR)로 붙인다. */
    static View avatar(Context c) {
        return new Sumsumi(c, Sumsumi.Mood.CURIOUS, true);
    }

    /** 빈 화면: 숨숨이 전신 + 한 줄 설명 (가운데 정렬). */
    static LinearLayout emptyState(Context c, Sumsumi.Mood mood, String line) {
        LinearLayout b = v(c);
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        pad(b, c, 0, Space.ITEM, 0, Space.ITEM);
        // 숨숨이 무늬: 숨숨이 양옆에만 (가운데 숨숨이 · 아래 글자는 비움)
        android.widget.FrameLayout stage = new android.widget.FrameLayout(c);
        stage.setBackground(new Motif(c, Color.TRANSPARENT, Radius.BOX, GREEN, MOTIF_ALPHA, Motif.Side.AROUND, 9));
        stage.addView(new Sumsumi(c, mood, false), new android.widget.FrameLayout.LayoutParams(dp(c, Size.FACE_EMPTY), dp(c, Size.FACE_EMPTY), Gravity.CENTER));
        b.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, Size.FACE_EMPTY)));
        TextView t = text(c, line, Font.SMALL, MUTED, REGULAR);
        t.setGravity(Gravity.CENTER);
        stack(b, wordBreak(t), Space.ITEM);
        return b;
    }

    /** 쉼표 얼굴 + 말풍선 (개입 채팅 ②·③): 얼굴이 "쉼표" 이름표를 대신한다. bg는 말풍선 바탕. */
    static LinearLayout bubbleAi(Context c, String question, boolean faded, int bg) {
        LinearLayout row = h(c);
        row.setGravity(Gravity.TOP);
        row.addView(avatar(c), square(c, Size.AVATAR));
        TextView b = text(c, keepAll(question), Font.BODY, TEXT, MEDIUM);
        b.setBackground(corners(c, bg, Radius.BAR, Radius.CARD, Radius.CARD, Radius.CARD));
        pad(b, c, Pad.BUBBLE_H, Pad.BUBBLE_AI_V);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 276f);
        p.leftMargin = dp(c, Space.ITEM);
        row.addView(b, p);
        row.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 44f - Size.AVATAR));
        if (faded) row.setAlpha(0.6f);
        return row;
    }

    /** 점 세 개가 차례로 진해지는 "입력 중" 표시. */
    static final class TypingDots extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final float r, gap;

        TypingDots(Context c) {
            super(c);
            r = dp(c, 4);
            gap = dp(c, 6);
            paint.setColor(MUTED);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension((int) (r * 6 + gap * 2), (int) (r * 2 + dp(getContext(), 4)));
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            long t = android.os.SystemClock.uptimeMillis();
            float cy = getHeight() / 2f;
            for (int i = 0; i < 3; i++) {
                // 0.9초 주기, 점마다 0.18초씩 늦게 밝아진다
                float ph = (((t - i * 180L) % 900L) + 900L) % 900L / 900f;
                float a = 0.3f + 0.7f * (float) Math.max(0, Math.sin(ph * Math.PI * 2));
                paint.setAlpha((int) (255 * a));
                cv.drawCircle(r + i * (r * 2 + gap), cy, r, paint);
            }
            postInvalidateOnAnimation();
        }
    }

    /** 쉼표 얼굴 + "입력 중" 말풍선 (답을 기다리는 동안). bg는 말풍선 바탕. */
    static LinearLayout typingBubble(Context c, int bg) {
        LinearLayout row = h(c);
        row.setGravity(Gravity.TOP);
        row.addView(avatar(c), square(c, Size.AVATAR));
        LinearLayout b = h(c);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackground(corners(c, bg, Radius.BAR, Radius.CARD, Radius.CARD, Radius.CARD));
        pad(b, c, Pad.BUBBLE_H, Pad.BUBBLE_AI_V);
        b.addView(new TypingDots(c));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.leftMargin = dp(c, Space.ITEM);
        row.addView(b, p);
        return row;
    }

    /** 내 답 말풍선 (색 지정). */
    static LinearLayout bubbleUser(Context c, String answer, int bg, int fg) {
        LinearLayout row = bubbleUser(c, answer);
        TextView b = (TextView) row.getChildAt(0);
        b.setTextColor(fg);
        b.setBackground(corners(c, bg, Radius.CARD, Radius.BAR, Radius.CARD, Radius.CARD));
        return row;
    }

    /** Bubble/User: 오른쪽 정렬 먹색 말풍선 (모서리 16/4/16/16). */
    static LinearLayout bubbleUser(Context c, String answer) {
        LinearLayout row = h(c);
        row.setGravity(Gravity.END);
        TextView b = text(c, answer, Font.BODY, ON_BRAND, MEDIUM);
        b.setBackground(corners(c, BRAND, Radius.CARD, Radius.BAR, Radius.CARD, Radius.CARD));
        pad(b, c, Pad.BUBBLE_H, Pad.BUBBLE_USER_V);
        row.addView(b, wrap());
        return row;
    }

    // ================================================================== 내비게이션 · 온보딩

    /** BottomNav: 위 1dp 선, 탭마다 6dp 점 + 12 Medium 글자. 선택된 탭만 점이 보인다.
     *  지금 앱에서는 안 쓴다 (하단 탭을 없애고 홈에서 더보기 · 이번 달 쉼표 · 톱니바퀴로 이동). 다시 쓸 때를 위해 남겨 둠. */
    static LinearLayout bottomNav(Context c, String[] labels, int selected, IntConsumer onSelect) {
        LinearLayout nav = v(c);
        nav.setBackgroundColor(WHITE);
        nav.addView(divider(c));
        LinearLayout row = h(c);
        pad(row, c, Size.NAV_INSET, 0);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            LinearLayout item = v(c);
            item.setGravity(Gravity.CENTER);
            View dot = new View(c);
            dot.setBackground(circle(BRAND));
            dot.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            item.addView(dot, square(c, Size.NAV_DOT));
            TextView t = text(c, labels[i], Font.CAPTION, on ? BRAND : SUBTLE, MEDIUM);
            item.addView(t, wrap());
            gapTop(t, c, Space.LINE);
            item.setOnClickListener(v -> onSelect.accept(idx));
            row.addView(item, new LinearLayout.LayoutParams(0, dp(c, Size.NAV_HEIGHT), 1f));
        }
        nav.addView(row, fillW());
        return nav;
    }

    /** 온보딩 단계 표시: 현재 단계는 24×8 막대, 나머지는 8×8 점 (gap 6). */
    static LinearLayout steps(Context c, int current, int total, boolean doneFilled) {
        LinearLayout r = h(c);
        for (int i = 1; i <= total; i++) {
            View d = new View(c);
            boolean on = i == current || (doneFilled && i < current);
            d.setBackground(round(c, on ? BRAND : LINE, Radius.BAR));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(c, i == current ? Size.STEP_ACTIVE : Size.STEP_DOT), dp(c, Size.STEP_DOT));
            if (i > 1) p.leftMargin = dp(c, Space.TIGHT);
            r.addView(d, p);
        }
        return r;
    }

    /** 20dp 체크 상자 + 문구 (Figma S02). */
    static LinearLayout checkRow(Context c, String label, boolean checked, View.OnClickListener click) {
        LinearLayout r = h(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        // 체크 상자: 켜지면 먹색 바탕 + 흰 체크 표시, 꺼지면 테두리만
        TextView box = text(c, checked ? "✓" : "", 14, WHITE, BOLD);
        box.setGravity(Gravity.CENTER);
        box.setIncludeFontPadding(false);
        box.setBackground(checked ? round(c, BRAND, Radius.CHECK) : roundStroke(c, WHITE, Radius.CHECK, LINE, Size.STROKE_STRONG));
        r.addView(box, square(c, Size.CHECKBOX));
        inlineFill(r, text(c, label, Font.BODY, TEXT, REGULAR), Space.ROW);
        r.setOnClickListener(click);
        return r;
    }

    // ================================================================== 입력

    /** 테두리·바탕 없는 입력칸 (글자 15, padding 12/14). 다른 상자 안에 넣어 쓴다. */
    static EditText plainInput(Context c, String hint, String value) {
        EditText e = new EditText(c);
        e.setHint(hint);
        if (value != null) e.setText(value);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, Font.BODY);
        e.setTextColor(TEXT);
        e.setHintTextColor(SUBTLE);
        e.setSingleLine(true);
        e.setLetterSpacing(-0.01f);
        e.setBackground(null);
        pad(e, c, Pad.INPUT_H, Pad.INPUT_V);
        return e;
    }

    /** Input: 흰 바탕 + 1dp 테두리 (radius 12). */
    static EditText input(Context c, String hint, String value, boolean number) {
        EditText e = plainInput(c, hint, value);
        if (number) e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setBackground(roundStroke(c, WHITE, Radius.INPUT, LINE));
        return e;
    }

    /** 왼쪽 라벨(15 muted) + 오른쪽 고정 폭 입력칸 (설정 화면). */
    static LinearLayout labeledField(Context c, String label, EditText in) {
        LinearLayout r = h(c);
        r.addView(text(c, label, Font.BODY, MUTED, REGULAR), weight1());
        r.addView(in, new LinearLayout.LayoutParams(dp(c, Size.FIELD_WIDTH), ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    static long num(EditText e, long def) {
        try {
            String s = e.getText().toString().replace(",", "").trim();
            return s.isEmpty() ? def : Long.parseLong(s);
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    // ================================================================== 움직임
    // 모두 짧고 은은하게. ValueAnimator · ObjectAnimator는 휴대폰 "애니메이션 배율"을 따르므로
    // 개발자 옵션이나 접근성에서 애니메이션을 끄면 바로 끝 상태로 그려진다.

    /** 움직임 시간 (ms). */
    static final class Motion {
        private Motion() {}

        static final int PRESS = 90;     // 누를 때 작아짐
        static final int RELEASE = 160;  // 뗄 때 돌아옴
        static final int ENTER = 240;    // 화면 내용이 올라오며 나타남
        static final int GROW = 650;     // 숫자 올라가기 · 막대 · 그래프 그려지기
        static final int POP = 180;      // 원그래프 조각 튀어나오기
        static final float PRESS_SCALE = 0.97f;
        static final int ENTER_RISE = 10; // dp, 화면 내용이 올라오는 거리
    }

    /** 누르는 동안 97%로 작아졌다 돌아온다 (눌렸다는 느낌). 누를 수 있는 부품에 붙인다. */
    static <T extends View> T pressable(T v) {
        android.animation.StateListAnimator s = new android.animation.StateListAnimator();
        s.addState(new int[]{android.R.attr.state_pressed}, scaleTo(v, Motion.PRESS_SCALE, Motion.PRESS));
        s.addState(new int[]{}, scaleTo(v, 1f, Motion.RELEASE));
        v.setStateListAnimator(s);
        return v;
    }

    private static android.animation.Animator scaleTo(View v, float to, int ms) {
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, to),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, to));
        a.setDuration(ms);
        return a;
    }

    /**
     * 화면에 실제로 보일 때 시작한다. 스크롤 아래에 있는 그래프는 사용자가 내려서 보일 때 그려지기 시작한다.
     * (붙기 전이면 붙을 때부터 그릴 때마다 확인하고, 보이면 한 번 시작한 뒤 확인을 멈춘다.)
     */
    static void startWhenShown(View v, android.animation.Animator a) {
        android.graphics.Rect seen = new android.graphics.Rect();
        android.view.ViewTreeObserver.OnPreDrawListener check = new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (v.getGlobalVisibleRect(seen) && seen.height() > 0) {
                    v.getViewTreeObserver().removeOnPreDrawListener(this);
                    a.start();
                }
                return true;
            }
        };
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
                view.getViewTreeObserver().addOnPreDrawListener(check);
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                view.getViewTreeObserver().removeOnPreDrawListener(check);
                a.cancel();
            }
        });
        if (v.isAttachedToWindow()) v.getViewTreeObserver().addOnPreDrawListener(check);
    }

    /** 0 → 1로 가는 진행값을 화면에 나타날 때 한 번 흘려준다 (그래프가 자라며 그려지게). */
    static void growIn(View v, java.util.function.Consumer<Float> onProgress) {
        onProgress.accept(0f);
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(Motion.GROW);
        a.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
        a.addUpdateListener(x -> onProgress.accept((float) x.getAnimatedValue()));
        startWhenShown(v, a);
    }

    /** 금액이 0부터 실제 값까지 올라간다. format은 숫자 → 글자 (예: v → Money.won(v) + " 남음"). */
    static TextView countUp(TextView t, long to, java.util.function.LongFunction<String> format) {
        t.setText(format.apply(to)); // 끝 글자로 먼저 자리를 잡는다 (화면 읽기 · 크기 계산용)
        if (to == 0) return t;
        growIn(t, p -> t.setText(format.apply(Math.round(to * (double) p))));
        return t;
    }

    /**
     * 막대 채움이 왼쪽부터 차오른다. 채움은 처음에 폭 0으로 줄어 있어 "보이는지"를 잴 수 없으므로
     * 막대 바탕(부모)이 보일 때 시작한다. 부모에 붙인 뒤에 부른다.
     */
    static void growX(View fill) {
        fill.setPivotX(0f);
        View track = fill.getParent() instanceof View ? (View) fill.getParent() : fill;
        fill.setScaleX(0f);
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0f, 1f);
        a.setDuration(Motion.GROW);
        a.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
        a.addUpdateListener(x -> fill.setScaleX((float) x.getAnimatedValue()));
        startWhenShown(track, a);
    }

    /** 한 번만 살짝 커졌다 돌아온다 (눈길을 잠깐 끄는 용도, 반복하지 않는다). delayMs 뒤에 시작. */
    static void nudge(View v, long delayMs) {
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofPropertyValuesHolder(v,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.06f, 1f),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.06f, 1f));
        a.setDuration(520);
        a.setStartDelay(delayMs);
        a.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        startWhenShown(v, a);
    }

    /** 화면 내용이 살짝 아래에서 올라오며 나타난다 (화면을 바꿀 때). */
    static void enter(View v) {
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), Motion.ENTER_RISE));
        v.animate().alpha(1f).translationY(0f).setDuration(Motion.ENTER)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    // ================================================================== 귀여운 글꼴 · 화살표

    private static android.graphics.Typeface cute;

    /** 귀여운 글꼴 (Jua, SIL OFL · assets/fonts). 홈 입구 칸 글자에 쓴다. 못 읽으면 기본 굵은 글꼴. */
    static android.graphics.Typeface cuteFont(Context c) {
        if (cute == null) {
            try {
                cute = android.graphics.Typeface.createFromAsset(c.getAssets(), "fonts/jua.ttf");
            } catch (RuntimeException e) {
                cute = android.graphics.Typeface.DEFAULT_BOLD;
            }
        }
        return cute;
    }

    /** 오른쪽 화살표 (선으로 그려 칸 위아래 가운데에 정확히 놓인다). */
    static View arrow(Context c, int color) {
        return new View(c) {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            {
                p.setColor(color);
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                setContentDescription("이동");
            }

            @Override
            protected void onDraw(android.graphics.Canvas cv) {
                float w = getWidth(), h = getHeight(), cy = h / 2f;
                float sw = Math.max(2f, w * 0.11f);
                p.setStrokeWidth(sw);
                float l = w * 0.14f, r = w * 0.86f, head = w * 0.30f;
                cv.drawLine(l, cy, r, cy, p);
                cv.drawLine(r - head, cy - head, r, cy, p);
                cv.drawLine(r - head, cy + head, r, cy, p);
            }
        };
    }
}
