package com.shimpyo.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings.Secure;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.shimpyo.app.core.BudgetEngine;
import com.shimpyo.app.core.Enums.Intensity;
import com.shimpyo.app.core.Enums.Outcome;
import com.shimpyo.app.core.Enums.TargetApp;
import com.shimpyo.app.core.Money;
import com.shimpyo.app.core.Record;
import com.shimpyo.app.core.Settings;
import com.shimpyo.app.core.Stats;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 온보딩(S01~S03) · 홈(S04) · 다음 날 회고(S09) · 기록 · 리포트(S10) · 설정/테스트 도구.
 * 화면은 코드로 그리고, 모양은 Figma "쉼표 Hi-Fi 프로토타입"을 따른다.
 *
 * 화면 하나는 xxxScreen() 메서드 하나이고, 화면 안의 카드는 각자 이름 붙은 메서드로 나눴다.
 * 데이터(Store · BudgetEngine · Stats)는 화면 메서드 맨 위에서 한 번만 읽고 카드 메서드에 값으로 넘긴다.
 */
public class MainActivity extends Activity {

    // 하단 탭 순서
    // 화면: 홈이 기본이고, 나머지는 홈에서 들어가는 하위 화면 (← 뒤로 · 기기 뒤로가기로 홈)
    private static final int PAGE_HOME = 0, PAGE_RECORDS = 1, PAGE_REPORT = 2, PAGE_SETTINGS = 3;
    // 리포트에서 들어가는 하위 화면 (← 뒤로 · 기기 뒤로가기로 리포트)
    private static final int PAGE_HISTORY = 4, PAGE_SPEND = 5;
    // 개발자 모드: 기록 고치기 화면 (← 뒤로 · 기기 뒤로가기로 들어온 화면)
    private static final int PAGE_DEV_RECORD = 6;

    // 온보딩 단계 (0이면 온보딩이 끝난 상태)
    private static final int ONBOARD_DONE = 0, ONBOARD_WELCOME = 1, ONBOARD_PERMISSION = 2, ONBOARD_INCOME = 3, ONBOARD_BUDGET = 4;

    private static final int HOME_RECENT_COUNT = 2;   // 홈 최근 기록 개수 (2칸 고정)
    private static final int DEMO_PREVIEW_COUNT = 3;  // 홈 데모 카드에 처음 보이는 개수
    private static final int LOG_COUNT = 40;          // 설정 감지 로그 개수
    private static final int SCREEN_TEXT_MAX = 2500;  // 설정 화면 텍스트 최대 글자

    private Store store;
    private final ZoneId zone = ZoneId.systemDefault();
    private LinearLayout content;
    private ScrollView scroll;
    private LinearLayout footer;
    private FrameLayout layer;
    private View reviewSheet;
    private int page = PAGE_HOME;
    /** 결제 · 후회 자세히 화면: 후회 쪽인지, 앞세울 카테고리 (없으면 null). */
    private boolean spendRegret = false;
    private ReportViews.Category spendFocus = null;
    /** 전체 기록 화면에서 볼 기록 (오른쪽 위 보기 필터). */
    private RecordFilter recordFilter = RecordFilter.ALL;
    /** 개발자 모드 기록 고치기: 고치는 기록 · 새 기록인지 · 끝나면 돌아갈 화면. */
    private Record devRecord;
    private boolean devNew;
    private int devReturn = PAGE_RECORDS;
    private int onboardStep = ONBOARD_DONE;

    /** 전체 기록 보기 필터. 기록 줄의 결과 태그와 같은 기준으로 나눈다. */
    private enum RecordFilter {
        ALL("전체"),
        STOPPED("안 산 결제"),
        TALKED("고민하고 산 결제"),
        REGRET("후회한 결제"),
        PASSED("바로 한 결제"),
        FOOD("식비 지출"),
        BANK("계좌 내역");

        final String label;

        RecordFilter(String label) {
            this.label = label;
        }

        boolean matches(Record r) {
            switch (this) {
                case STOPPED:
                    return r.outcome == Outcome.PREVENTED || r.outcome == Outcome.EXIT; // 사지 않은 것
                case TALKED:
                    return r.outcome == Outcome.REASON_PAY || r.outcome == Outcome.DELIBERATE_PAY;
                case REGRET:
                    return r.review != null && r.review.contains("후회");
                case PASSED:
                    return r.outcome == Outcome.PASS && !isFoodOnly(r);
                case FOOD:
                    return isFoodOnly(r);
                case BANK:
                    return r.outcome == Outcome.SYNC;
                default:
                    return true;
            }
        }
    }
    private boolean cycleConsent = false; // 급여일 기준 예산 주기: 눌러서 켜는 선택 항목
    private boolean showAllDemos = false;
    private boolean reviewDismissed = false;
    /** 리포트에서 보고 있는 급여 주기 (0 이번 달, -1 지난달 …). 입구에서 열 때 기본값으로 맞춘다. */
    private int reportOffset = -1;
    /** 결제 내역 · 멈춘 결제 목록의 달 (0 = 이번 급여 주기, -1 = 지난달 …). 목록을 열 때마다 이번 달로 시작. */
    private int listOffset = 0;

    /**
     * 상태바·내비게이션바·창 바탕을 앱 바탕색에 맞춘다 (Figma StatusBar: 밝은 바탕 + 어두운 글자).
     * 어두운 화면(Ui.dark)이면 시스템 아이콘도 밝게. Ui.applyTheme() 다음에 부른다.
     */
    static void styleWindow(Activity a) {
        Window w = a.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Ui.BG)); // 화면이 그려지기 전 흰 번쩍임 방지
        w.setStatusBarColor(Ui.BG);
        int flags = Ui.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) {
            w.setNavigationBarColor(Ui.WHITE);
            if (!Ui.dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        w.getDecorView().setSystemUiVisibility(flags);
    }

    /** 이 화면을 만들 때 쓴 색 한 벌 (어두운 화면이었는지). 돌아왔을 때 바뀌었으면 다시 만든다. */
    private boolean builtDark;
    /** 화면 뼈대 (바탕색을 화면 모드에 맞춰 바꾸려고 둔다). */
    private LinearLayout rootView;
    /** 마지막으로 그린 화면 (바뀌었을 때만 내용이 올라오며 나타나게). */
    private int shownScreen = -1;
    /** "리포트 보기" 버튼을 이번에 앱을 연 뒤 한 번 두근거렸는지 (반복하지 않는다). */
    private static boolean entryNudged = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.applyTheme(this); // 다크 모드: 화면을 만들기 전에 색 한 벌을 고른다
        builtDark = Ui.dark;
        if (b != null) { // 화면을 다시 만들어도(회전 등) 보던 화면 그대로
            page = b.getInt("page", PAGE_HOME);
            if (page == PAGE_DEV_RECORD) page = PAGE_RECORDS; // 고치던 기록은 저장하지 않으므로 기록 화면으로
            spendRegret = b.getBoolean("spendRegret", false);
            String f = b.getString("spendFocus");
            spendFocus = f == null ? null : ReportViews.Category.valueOf(f);
            recordFilter = RecordFilter.valueOf(b.getString("recordFilter", RecordFilter.ALL.name()));
        }
        styleWindow(this);
        setContentView(buildLayout());
        BackendSlots.load(this);
        restoreAccount();
        getWindow().setNavigationBarColor(Ui.BG); // 하단 탭이 없어 시스템 내비게이션 바도 바탕색으로
        if (!store.settings().onboarded) onboardStep = ONBOARD_WELCOME;
    }

    /** 화면 뼈대: 스크롤 내용(content) · 하단 버튼 영역(footer, 온보딩). */
    View buildLayout() {
        store = Store.get(this);
        layer = new FrameLayout(this);
        LinearLayout root = Ui.v(this);
        rootView = root;
        root.setBackgroundColor(Ui.BG);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        content = Ui.v(this);
        Ui.pad(content, this, Ui.Pad.SCREEN_H, Ui.Pad.SCREEN_TOP, Ui.Pad.SCREEN_H, Ui.Pad.SCREEN_BOTTOM);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        footer = Ui.v(this);
        Ui.pad(footer, this, Ui.Pad.SCREEN_H, Ui.Pad.FOOTER_TOP, Ui.Pad.SCREEN_H, Ui.Pad.SCREEN_BOTTOM);
        root.addView(footer, Ui.fillW());
        layer.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return layer;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("page", page);
        out.putBoolean("spendRegret", spendRegret);
        if (spendFocus != null) out.putString("spendFocus", spendFocus.name());
        out.putString("recordFilter", recordFilter.name());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 데모 결제 화면(항상 밝게)에서 돌아오거나 휴대폰 다크 모드가 바뀌었으면 색을 다시 고른다
        Ui.applyTheme(this);
        if (Ui.dark != builtDark) {
            recreate();
            return;
        }
        refresh();
    }

    @Override
    public void onBackPressed() {
        if (bankLink != null) {
            hideBankLink();
            return;
        }
        if (reviewSheet != null) {
            reviewDismissed = true;
            hideReview();
            return;
        }
        if (relink && onboardStep == ONBOARD_INCOME) { // 설정에서 은행을 바꾸다 뒤로: 원래 계좌로 설정에 돌아간다
            cancelRelink();
            return;
        }
        if (onboardStep > ONBOARD_PERMISSION) { // 권한 안내에서 뒤로 가면 첫 화면이 아니라 앱을 닫는다
            onboardStep--;
            refresh();
            return;
        }
        if (onboardStep == ONBOARD_DONE && page != PAGE_HOME) {
            open(page == PAGE_DEV_RECORD ? devReturn : page == PAGE_HISTORY || page == PAGE_SPEND ? PAGE_REPORT : PAGE_HOME);
            return;
        }
        super.onBackPressed();
    }

    /** 화면 하나로 이동 (홈 · 기록 · 리포트 · 설정). */
    private void open(int p) {
        if (p == PAGE_RECORDS && p != page) listOffset = 0; // 결제 내역은 열 때마다 이번 달부터
        page = p;
        refresh();
    }

    /** 지금 상태(온보딩 단계·화면)에 맞는 화면을 처음부터 다시 그린다. */
    void refresh() {
        content.removeAllViews();
        footer.removeAllViews();
        Ui.pad(content, this, Ui.Pad.SCREEN_H, Ui.Pad.SCREEN_TOP, Ui.Pad.SCREEN_H, Ui.Pad.SCREEN_BOTTOM);
        hideReview();
        scroll.scrollTo(0, 0);
        int screen = onboardStep != ONBOARD_DONE ? 100 + onboardStep : page;
        if (onboardStep != ONBOARD_DONE) {
            footer.setVisibility(View.VISIBLE);
            if (onboardStep == ONBOARD_WELCOME) onboardingWelcomeScreen();
            else if (onboardStep == ONBOARD_PERMISSION) onboardingPermissionScreen();
            else if (onboardStep == ONBOARD_INCOME) onboardingIncomeScreen();
            else onboardingBudgetScreen();
        } else {
            footer.setVisibility(View.GONE);
            if (page == PAGE_HOME) homeScreen();
            else if (page == PAGE_RECORDS) recordsScreen();
            else if (page == PAGE_REPORT) reportScreen();
            else if (page == PAGE_HISTORY) historyScreen();
            else if (page == PAGE_SPEND) spendScreen();
            else if (page == PAGE_DEV_RECORD) devRecordScreen();
            else settingsScreen();
        }
        // 다른 화면으로 바뀌었을 때만 내용이 살짝 올라오며 나타난다 (같은 화면을 다시 그릴 때는 그대로)
        if (screen != shownScreen) Ui.enter(content);
        shownScreen = screen;
    }

    /** 화면 모드를 바꾼다: 화면을 통째로 다시 만들지 않고 그 자리에서 색만 바꿔 다시 그린다 (깜빡임 없이). */
    private void switchTheme() {
        Ui.saveTheme(this, !Ui.dark);
        Ui.applyTheme(this);
        builtDark = Ui.dark;
        styleWindow(this);
        getWindow().setNavigationBarColor(Ui.BG);
        rootView.setBackgroundColor(Ui.BG);
        refresh();
        Ui.enter(content);
    }

    // ================================================================== 공통

    /** 화면 내용에 블록 하나를 붙인다 (위 간격 gapDp). */
    private void add(View v, int gapDp) {
        content.addView(v, Ui.fillW());
        if (gapDp > 0) Ui.gapTop(v, this, gapDp);
    }

    private void footerButton(TextView b) {
        footer.addView(b, Ui.fillW());
    }

    private void goOnboarding(int step) {
        onboardStep = step;
        refresh();
    }

    boolean serviceEnabled() {
        if (GuardService.instance != null) return true;
        String enabled = Secure.getString(getContentResolver(), Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName me = new ComponentName(this, GuardService.class);
        return enabled != null && (enabled.contains(me.flattenToString()) || enabled.contains(me.flattenToShortString()));
    }

    void openA11ySettings() {
        startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    /** build.gradle.kts의 versionName (예: "0.5"). */
    private String appVersion() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    // ------------------------------------------------------------------ 화면 문구 만들기 (값 → 글자)

    /** "오늘 12:30" · "어제 19:20" · "11/10 23:10" */
    private String time(long ts) {
        LocalDate d = Instant.ofEpochMilli(ts).atZone(zone).toLocalDate();
        LocalDate today = LocalDate.now(zone);
        String hm = new SimpleDateFormat("HH:mm", Locale.KOREA).format(new Date(ts));
        if (d.equals(today)) return "오늘 " + hm;
        if (d.equals(today.minusDays(1))) return "어제 " + hm;
        return new SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(new Date(ts));
    }

    private static String appShort(TargetApp app) {
        if (app == null) return "계좌";
        return app == TargetApp.BAEMIN ? "배민" : app.label;
    }

    /** 기록 한 줄 아래 설명: 시각 · 야식 · 고른 이유 (강도 "보통" 같은 글자는 뺀다). */
    private String recordSub(Record r) {
        String sub = time(r.ts);
        if (r.lateNight) sub += " · 야식";
        if (r.chip != null) sub += " · \"" + r.chip + "\"";
        return sub;
    }

    /** 1,000,000 → "100만" */
    private static String man(long v) {
        if (v % 10_000 == 0) return (v / 10_000) + "만";
        if (v % 1_000 == 0) return (v / 10_000) + "." + (v % 10_000) / 1_000 + "만"; // 625,000 → 62.5만
        return Money.num(v);
    }

    // ------------------------------------------------------------------ 공통 부품 (이 화면들에서만)

    /** 식비 예산에서 나간 기록인지 (계좌 동기화 식비, 또는 여윳돈 없이 식비만 쓴 결제). */
    private static boolean isFoodOnly(Record r) {
        return r.outcome == Outcome.SYNC ? r.food > 0 : r.food > 0 && r.discretionary == 0;
    }

    /** 기록 결과 이름 (태그 글자). */
    private static String outcomeLabel(Record r) {
        if (r.outcome == Outcome.PREVENTED || r.outcome == Outcome.REASON_PAY || r.outcome == Outcome.DELIBERATE_PAY) return r.outcome.label;
        if (r.outcome == Outcome.EXIT) return r.outcome.label;
        return isFoodOnly(r) ? "식비 지출" : "여윳돈 지출";
    }

    /** 기록 결과 색. 태그와 왼쪽 점이 같은 규칙을 쓴다. */
    private static Ui.Tone outcomeTone(Record r) {
        switch (r.outcome) {
            case PREVENTED:
                return Ui.Tone.SUCCESS;      // 안 샀어요: 초록
            case DELIBERATE_PAY:
                return Ui.Tone.WARNING;      // 고민하고 샀어요 (대화 끝에 [그래도 살게요]): 노랑
            default:
                return Ui.Tone.NEUTRAL;      // 이유 있어 샀어요 · 식비 · 여윳돈 · 나감: 회색
        }
    }

    private TextView outcomeTag(Record r) {
        return Ui.smallTag(this, outcomeLabel(r), outcomeTone(r));
    }

    /**
     * 기록 한 줄의 모양: 결과 색 연한 바탕 + 아이콘 · 제목 · 금액 · 태그. 앱 이름은 아이콘이 보여 주니 제목은 상품명만.
     * 계좌 기록은 앱이 없으니 카테고리 아이콘 칸 (🥕 식료품 · ☕ 카페 …, 리포트 원그래프와 같은 색).
     */
    private LinearLayout recordRowView(Record r) {
        View icon = r.app != null ? AppIcons.icon(this, r.app, Ui.Size.APP_ICON)
                : ReportViews.Category.of(r).icon(this, Ui.Size.APP_ICON);
        LinearLayout row = Ui.listRow(this, icon, r.title, recordSub(r), Money.won(r.amount), outcomeTag(r));
        Ui.tintRow(this, row, outcomeTone(r).bg);
        return row;
    }

    /** 기록 한 줄 (홈 최근 기록 · 기록 탭): 결과 색 · 제목 · 금액 · 태그. deletable이면 길게 눌러 지운다. */
    private View recordRow(Record r, boolean deletable) {
        LinearLayout row = recordRowView(r);
        if (DevTools.on(this)) { // 개발자 모드: 눌러서 고치기
            row.setOnClickListener(v -> editRecord(r, false));
            Ui.pressable(row);
        }
        if (deletable) {
            row.setOnLongClickListener(v -> {
                store.deleteRecord(r.id);
                toast("기록을 지웠어요");
                refresh();
                return true;
            });
        }
        return row;
    }

    // ================================================================== 온보딩 (S01~S03)

    /** 온보딩 윗줄: ← 뒤로 + 단계 점. 첫 단계는 뒤로 없이 점만. */
    private View onboardingTopBar(int step) {
        LinearLayout r = Ui.h(this);
        if (step > ONBOARD_PERMISSION) {
            r.addView(Ui.backButton(this, v -> {
                if (relink && step == ONBOARD_INCOME) cancelRelink();
                else goOnboarding(step - 1);
            }), Ui.square(this, Ui.Size.ICON_BUTTON));
            Ui.inline(r, Ui.steps(this, step - ONBOARD_WELCOME, ONBOARD_BUDGET - ONBOARD_WELCOME, true), Ui.Space.BLOCK);
        } else {
            Ui.pad(r, this, 0, Ui.Pad.STEPS_TOP, 0, Ui.Pad.STEPS_BOTTOM);
            r.addView(Ui.steps(this, step - ONBOARD_WELCOME, ONBOARD_BUDGET - ONBOARD_WELCOME, true));
        }
        return r;
    }

    /** S00 첫 화면: 보여 주기용. 숨숨이 · "쉼표" · 한 줄 소개를 잠깐 보여 주고 권한 안내로 저절로 넘어간다. */
    private final Runnable welcomeNext = () -> {
        if (onboardStep == ONBOARD_WELCOME) goOnboarding(ONBOARD_PERMISSION);
    };

    private void onboardingWelcomeScreen() {
        footer.setVisibility(View.GONE);
        View top = Ui.spacer(this);
        content.addView(top);
        LinearLayout box = Ui.v(this);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.addView(new Sumsumi(this, Sumsumi.Mood.NORMAL, false), Ui.square(this, 132));
        TextView name = Ui.text(this, "쉼표", 44, Ui.TEXT, Ui.REGULAR);
        name.setTypeface(Ui.cuteFont(this)); // 서비스 글꼴 (주아체)
        name.setGravity(Gravity.CENTER);
        Ui.stack(box, name, Ui.Space.LARGE);
        TextView line = Ui.text(this, "결제 버튼 앞에서,\n한 번 더 생각하게", Ui.Font.HEADING, Ui.TEXT, Ui.MEDIUM);
        line.setGravity(Gravity.CENTER);
        Ui.stack(box, line, Ui.Space.ITEM);
        add(box, 0);
        View bottom = Ui.spacer(this);
        content.addView(bottom);
        ((LinearLayout.LayoutParams) bottom.getLayoutParams()).weight = 1.2f;
        content.removeCallbacks(welcomeNext);
        content.postDelayed(welcomeNext, 1600);
    }

    /** S01 권한 안내. */
    private void onboardingPermissionScreen() {
        boolean on = serviceEnabled();
        add(onboardingTopBar(ONBOARD_PERMISSION), 0);
        // 첫 화면에서 숨숨이를 소개해 두면 이후 홈 · 리포트 · 개입 시트에 나와도 낯설지 않다
        LinearLayout hello = Ui.h(this);
        hello.setGravity(Gravity.CENTER_VERTICAL);
        hello.setBackground(new Motif(this, Ui.BRAND_LIGHT, Ui.Radius.BOX, Ui.GREEN, Ui.MOTIF_ALPHA, Motif.Side.LEFT, 3));
        Ui.pad(hello, this, Ui.Pad.BOX_H, Ui.Pad.BOX_V);
        hello.addView(new Sumsumi(this, Sumsumi.Mood.OKAY, false).breathing(), Ui.square(this, Ui.Size.FACE_EMPTY));
        LinearLayout say = Ui.v(this);
        say.addView(Ui.text(this, "안녕하세요, 숨숨이예요", Ui.Font.LABEL, Ui.GREEN, Ui.BOLD));
        Ui.stack(say, Ui.text(this, "급하게 결제하려 할 때 옆에서 숨 한 번 고르게 도와드릴게요", Ui.Font.SMALL, Ui.MUTED, Ui.REGULAR), Ui.Space.LINE);
        Ui.inlineFill(hello, say, Ui.Space.BLOCK);
        add(hello, Ui.Space.ITEM);
        add(Ui.title(this, "결제 직전에\n쉼표 하나 찍어드릴게요"), Ui.Space.BLOCK);
        add(Ui.bodySmall(this, "이번 달 돈 흐름에 무리가 될 때만 결제 화면 위에서 질문을 건네요. 결정은 언제나 내가 해요."), Ui.Space.STACK);
        add(permissionCard(on), Ui.Space.STACK);
        add(Ui.tintNote(this, "비밀번호·카드번호·메시지는 읽지 않아요. 상품명과 금액만 판단에 써요.",
                Ui.Font.CAPTION, Ui.GREEN, Ui.Radius.BOX, Ui.Pad.PRIVACY_NOTE, Ui.Pad.PRIVACY_NOTE), Ui.Space.STACK);

        if (on) {
            footerButton(Ui.button(this, "다음", true, v -> goOnboarding(ONBOARD_INCOME)));
        } else {
            // 접근성 권한을 켜야만 다음 단계로 넘어간다 (설정에서 돌아오면 onResume → refresh 로 "다음"이 된다).
            footerButton(Ui.button(this, "접근성 권한 켜러 가기", true, v -> openA11ySettings()));
            TextView why = Ui.text(this, "권한을 켜야 다음 단계로 넘어갈 수 있어요", Ui.Font.CAPTION, Ui.MUTED, Ui.MEDIUM);
            why.setGravity(Gravity.CENTER);
            Ui.stack(footer, why, Ui.Space.ITEM);
        }
    }

    private View permissionCard(boolean on) {
        LinearLayout c = Ui.card(this);
        c.setBackground(Ui.round(this, Ui.WHITE, Ui.Radius.BOX));
        c.addView(permissionRow(true, "접근성 서비스", "결제 화면의 상품명과 금액을 읽고, 그 위에 질문을 띄워요", on), Ui.fillW());
        Ui.stack(c, permissionRow(false, "알림", "다음 날 어제 결제를 돌아보자고 물어봐요", BackendSlots.get().notificationAllowed), Ui.Space.STACK);
        return c;
    }

    /** 권한 한 줄: [필수/선택] 태그 · 이름(허용되면 ✓) · 설명. */
    private View permissionRow(boolean required, String title, String desc, boolean granted) {
        LinearLayout r = Ui.h(this);
        r.setGravity(Gravity.TOP);
        r.addView(required ? Ui.smallTag(this, "필수", Ui.Tone.ACCENT) : Ui.smallTag(this, "선택", Ui.Tone.NEUTRAL), Ui.wrap());
        LinearLayout t = Ui.v(this);
        t.addView(Ui.text(this, title + (granted ? "  ✓" : ""), Ui.Font.LABEL, Ui.TEXT, Ui.BOLD));
        Ui.stack(t, Ui.meta(this, desc), Ui.Space.TEXT);
        Ui.inlineFill(r, t, Ui.Space.ROW);
        return r;
    }

    /** S02 계좌 연결 → 정기 수입 확인. 연결 전에는 은행 고르기 격자, 연결 뒤에는 찾은 정기 수입. */
    private void onboardingIncomeScreen() {
        Settings s = store.settings();
        BackendSlots data = BackendSlots.get();
        add(onboardingTopBar(ONBOARD_INCOME), 0);
        if (data.account == null) {
            add(Ui.title(this, "수입이 들어오는 계좌를\n연결해 주세요"), Ui.Space.WIDE);
            add(Ui.bodySmall(this, "은행을 고르고 다음을 누르면 은행 앱에서 계좌를 연결해요. 최근 " + data.incomeStreakMonths
                    + "개월 입출금 내역으로 매달 들어오는 돈을 찾아요."), Ui.Space.ITEM);
            TextView next = Ui.button(this, "다음", true, v -> {
                if (pickedBank != null) showBankLink(pickedBank);
            });
            Ui.setEnabled(next, pickedBank != null);
            add(Banks.grid(this, pickedBank, b -> {
                pickedBank = b;
                Ui.setEnabled(next, true);
            }), Ui.Space.WIDE);
            footerButton(next);
            return;
        }
        add(Ui.title(this, "정기 수입을\n확인했어요"), Ui.Space.WIDE);
        add(Ui.body(this, "최근 " + data.incomeStreakMonths + "개월 입출금 내역으로 매달 들어오는 돈을 찾았어요."), Ui.Space.WIDE);
        add(linkedAccountCard(data.account), Ui.Space.WIDE);
        add(incomeCard(s, data), Ui.Space.WIDE);
        add(consentCard(), Ui.Space.WIDE);
        footerButton(Ui.button(this, "다음", true, v -> goOnboarding(ONBOARD_BUDGET)));
    }

    private View linkedAccountCard(BackendSlots.Account a) {
        return linkedAccountCard(a, v -> {
            BackendSlots.get().account = null;
            pickedBank = null;
            refresh();
        }, true);
    }

    /** 연결된 계좌 카드. caption=false면 "연결된 계좌" 머리말 없이 (설정은 섹션 제목이 따로 있다). */
    private View linkedAccountCard(BackendSlots.Account a, View.OnClickListener change, boolean caption) {
        LinearLayout c = Ui.card(this);
        Banks.Bank b = Banks.byName(a.bank);
        View row = b != null ? Banks.accountRow(this, b, b.name + " " + a.kind, a.maskedNumber)
                : Ui.text(this, a.displayName(), Ui.Font.BODY, Ui.TEXT, Ui.MEDIUM);
        TextView change2 = Ui.textLink(this, "다른 은행으로 바꾸기", Ui.MUTED, change);
        if (caption) {
            LinearLayout head = Ui.h(this);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(Ui.caption(this, "연결된 계좌"), Ui.weight1());
            head.addView(change2, Ui.wrap());
            c.addView(head, Ui.fillW());
            Ui.stack(c, row, Ui.Space.ROW);
        } else {
            // 설정: 섹션 제목이 따로 있어 머리말 없이, 계좌 줄 오른쪽에 바꾸기
            LinearLayout r = Ui.h(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(row, Ui.weight1());
            r.addView(change2, Ui.wrap());
            c.addView(r, Ui.fillW());
        }
        return c;
    }

    // ------------------------------------------------------------------ S02 은행 앱 연결 (오픈뱅킹 연동 전 시연 흐름)

    private View bankLink;
    /** S02에서 고른 은행 (다음을 누르면 그 은행 앱 연결 화면으로). */
    private Banks.Bank pickedBank;
    private int bankAccountPick = 0;
    private boolean bankLinkConsent = false; // 필수 동의: 눌러야 [연결하기]가 켜진다

    /** 은행을 고르면: "은행 앱으로 이동" → 계좌 고르기 · 내역 조회 동의 → 연결 → S02로 돌아와 정기 수입 표시. */
    private void showBankLink(Banks.Bank b) {
        bankAccountPick = 0;
        bankLinkConsent = false;
        showBankLayer(bankMoving(b, Banks.fullName(b) + " 앱으로 이동하고 있어요"));
        content.postDelayed(() -> {
            if (bankLink != null) showBankLayer(bankLinkScreen(b));
        }, 900);
    }

    private void showBankLayer(View v) {
        hideBankLink();
        v.setClickable(true); // 아래 화면으로 터치가 새지 않게
        layer.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bankLink = v;
    }

    private void hideBankLink() {
        if (bankLink != null) {
            layer.removeView(bankLink);
            bankLink = null;
        }
    }

    /** 이동 중 화면: 은행 원 + 한 줄. */
    private View bankMoving(Banks.Bank b, String line) {
        LinearLayout box = Ui.v(this);
        box.setBackgroundColor(Ui.WHITE);
        box.setGravity(Gravity.CENTER);
        box.addView(Banks.badge(this, b, 64), Ui.square(this, 64));
        TextView t = Ui.text(this, line, Ui.Font.BODY, Ui.TEXT, Ui.MEDIUM);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.topMargin = Ui.dp(this, Ui.Space.WIDE);
        box.addView(t, lp);
        return box;
    }

    /** 은행 앱 연결 화면 (흰 바탕, 은행 색 버튼). */
    private View bankLinkScreen(Banks.Bank b) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.WHITE);
        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(true);
        LinearLayout col = Ui.v(this);
        Ui.pad(col, this, Ui.Pad.SCREEN_H, 18, Ui.Pad.SCREEN_H, 120);

        LinearLayout top = Ui.h(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Banks.badge(this, b, 28), Ui.square(this, 28));
        Ui.inlineFill(top, Ui.text(this, Banks.fullName(b), Ui.Font.LABEL, Ui.TEXT, Ui.BOLD), Ui.Space.ITEM);
        top.addView(Ui.textLink(this, "취소", Ui.MUTED, v -> hideBankLink()), Ui.wrap());
        col.addView(top, Ui.fillW());

        Ui.stack(col, Ui.title(this, "쉼표에 계좌를\n연결할까요?"), Ui.Space.LARGE);
        Ui.stack(col, Ui.bodySmall(this, "쉼표는 고른 계좌의 입출금 내역만 볼 수 있어요. 돈을 보내거나 결제할 수는 없어요."), Ui.Space.ITEM);

        Ui.stack(col, Ui.caption(this, "연결할 계좌"), Ui.Space.LARGE);
        String[][] accounts = Personas.accounts(Personas.forBank(b));
        for (int i = 0; i < accounts.length; i++) {
            final int k = i;
            boolean on = bankAccountPick == i;
            LinearLayout r = Ui.h(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setBackground(on ? Ui.roundStroke(this, Ui.WHITE, Ui.Radius.BOX, b.bg, 2) : Ui.roundStroke(this, Ui.WHITE, Ui.Radius.BOX, Ui.LINE));
            Ui.pad(r, this, 16, 14);
            LinearLayout t = Ui.v(this);
            t.addView(Ui.text(this, accounts[i][0] + "  " + accounts[i][1], Ui.Font.LABEL, Ui.TEXT, Ui.BOLD));
            Ui.stack(t, Ui.meta(this, accounts[i][2]), Ui.Space.TEXT);
            r.addView(t, Ui.weight1());
            View dot = new View(this);
            dot.setBackground(on ? Ui.circle(b.bg) : Ui.roundStroke(this, Ui.WHITE, 10, Ui.LINE, 2));
            r.addView(dot, Ui.square(this, 20));
            r.setOnClickListener(v -> {
                bankAccountPick = k;
                showBankLayer(bankLinkScreen(b));
            });
            Ui.stack(col, r, Ui.Space.ITEM);
        }

        Ui.stack(col, Ui.caption(this, "동의"), Ui.Space.LARGE);
        Ui.stack(col, Ui.checkRow(this, "입출금 내역 조회 · 최근 3개월 (필수)", bankLinkConsent, v -> {
            bankLinkConsent = !bankLinkConsent;
            showBankLayer(bankLinkScreen(b));
        }), Ui.Space.ITEM);
        sc.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sc, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView go = Ui.button(this, "연결하기", true, v -> {
            if (!bankLinkConsent) return;
            String[] acc = accounts[bankAccountPick];
            // 계좌를 연결하면 그 사람의 정기 수입 · 예산으로 (IBK기업 = 지수, 그 밖 = 수민)
            Settings st = store.settings();
            Personas.apply(Personas.forBank(b), BackendSlots.get(), st);
            st.linkedBank = b.name;
            st.linkedKind = acc[0];
            st.linkedNumber = acc[1];
            store.saveSettings(st);
            showBankLayer(bankMoving(b, "연결했어요. 쉼표로 돌아갈게요"));
            content.postDelayed(() -> {
                BackendSlots.get().account = new BackendSlots.Account(b.name, acc[0], acc[1]);
                hideBankLink();
                refresh();
            }, 900);
        });
        go.setBackground(Ui.round(this, b.bg, Ui.Radius.BOX));
        go.setTextColor(b.fg);
        Ui.setEnabled(go, bankLinkConsent);
        LinearLayout bottom = Ui.v(this);
        bottom.setBackgroundColor(Ui.WHITE);
        Ui.pad(bottom, this, Ui.Pad.SCREEN_H, Ui.Pad.FOOTER_TOP, Ui.Pad.SCREEN_H, Ui.Pad.SCREEN_BOTTOM);
        bottom.addView(go, Ui.fillW());
        root.addView(bottom, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        return root;
    }

    /** 정기 수입 카드. 내역(BackendSlots)의 합계가 월 수입과 같을 때만 "용돈 … + 알바비 …"를 보여 준다. */
    private View incomeCard(Settings s, BackendSlots data) {
        return incomeCard(s, data, true);
    }

    private View incomeCard(Settings s, BackendSlots data, boolean caption) {
        LinearLayout c = Ui.tintCard(this, Ui.BRAND_LIGHT);
        if (caption) c.addView(Ui.text(this, "정기 수입", Ui.Font.CAPTION, Ui.BRAND, Ui.MEDIUM));
        TextView head = Ui.heading(this, "매달 " + s.payday + "일 · 약 " + Money.won(s.income));
        if (caption) Ui.stack(c, head, Ui.Space.ITEM);
        else c.addView(head);
        String detail;
        if (!data.incomeSources.isEmpty() && data.incomeTotal() == s.income) {
            StringBuilder b = new StringBuilder();
            for (BackendSlots.IncomeSource src : data.incomeSources) {
                if (b.length() > 0) b.append(" + ");
                b.append(src.label).append(' ').append(Money.won(src.amount));
            }
            detail = b.toString();
        } else {
            detail = "최근 " + data.incomeStreakMonths + "개월 같은 날 들어왔어요";
        }
        Ui.stack(c, Ui.meta(this, detail), Ui.Space.ITEM);
        return c;
    }

    private View consentCard() {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.checkRow(this, "급여일 기준으로 예산 주기 설정", cycleConsent, v -> {
            cycleConsent = !cycleConsent;
            refresh();
        }), Ui.fillW());
        return c;
    }

    /** S03 고정지출·식비 떼어 두기 → 월 여윳돈. */
    private void onboardingBudgetScreen() {
        Settings s = store.settings();
        add(onboardingTopBar(ONBOARD_BUDGET), 0);
        add(Ui.title(this, "이미 정해진 돈부터\n떼어 둘게요"), Ui.Space.BLOCK);
        add(amountListCard("고정지출 5항목 (계좌 내역으로 추정)",
                new String[]{"월세·관리비", "공과금", "통신비", "교통비", "구독"},
                new long[]{s.rent, s.utilities, s.phone, s.transport, s.subscriptions},
                s.fixedTotal()), Ui.Space.BLOCK);
        add(amountListCard("식비 예산 (해 먹는 재료)",
                new String[]{"마트 장보기", "쿠팡 식료품 (첫 달 임시값)"},
                new long[]{s.martBudget, s.coupangFoodBudget},
                s.foodBudget()), Ui.Space.BLOCK);

        long daily = Math.round(s.monthlyDiscretionary() / 30.0 / 100.0) * 100;
        add(Ui.heroCard(this, "월 여윳돈", Money.won(s.monthlyDiscretionary()),
                "수입 " + man(s.income) + " − 고정 " + man(s.fixedTotal()) + " − 식비 " + man(s.foodBudget()) + "\n하루 기준 약 " + Money.won(daily),
                false), Ui.Space.BLOCK);

        footerButton(Ui.button(this, "시작하기", true, v -> {
            seedPersona(Personas.forAccount(BackendSlots.get().account));
            relink = false;
            relinkPrev = null;
            Settings st = store.settings();
            st.onboarded = true;
            store.saveSettings(st);
            onboardStep = ONBOARD_DONE;
            open(PAGE_HOME);
        }));
    }

    // ------------------------------------------------------------------ 연결된 계좌 저장 · 설정에서 은행 바꾸기

    /** 설정에서 "다른 은행으로 바꾸기"로 S02(은행 고르기)에 들어왔는지. 뒤로 가면 원래 계좌로 설정에 돌아간다. */
    private boolean relink = false;
    private BackendSlots.Account relinkPrev;

    /** 앱을 다시 켜도 연결된 계좌 · 정기 수입이 보이게 Settings에 저장해 둔 계좌를 되살린다. */
    private void restoreAccount() {
        Settings st = store.settings();
        BackendSlots d = BackendSlots.get();
        if (d.account == null && st.linkedBank != null && !st.linkedBank.isEmpty()) {
            d.account = new BackendSlots.Account(st.linkedBank, st.linkedKind, st.linkedNumber);
            Personas.applyIncome(Personas.forAccount(d.account), d);
        }
    }

    /** 설정 › 다른 은행으로 바꾸기: 은행 고르기 단계로. 새 은행을 연결하고 시작하기를 누르면 그 사람의 데이터로 다시 시작한다. */
    private void startRelink() {
        relinkPrev = BackendSlots.get().account;
        relink = true;
        BackendSlots.get().account = null;
        pickedBank = null;
        goOnboarding(ONBOARD_INCOME);
    }

    private void cancelRelink() {
        hideBankLink();
        if (BackendSlots.get().account == null) BackendSlots.get().account = relinkPrev;
        // 은행 앱에서 연결까지 했다면 예산·수입이 바뀌었을 수 있어 원래 계좌 사람 것으로 되돌린다
        Settings st = store.settings();
        BackendSlots.Account a = relinkPrev;
        if (a != null) {
            Personas.apply(Personas.forAccount(a), BackendSlots.get(), st);
            st.linkedBank = a.bank;
            st.linkedKind = a.kind;
            st.linkedNumber = a.maskedNumber;
            store.saveSettings(st);
            BackendSlots.get().account = a;
        }
        relink = false;
        relinkPrev = null;
        onboardStep = ONBOARD_DONE;
        open(PAGE_SETTINGS);
    }

    /**
     * 온보딩을 마칠 때 연결한 계좌의 이번 주기 내역을 넣는다 (오픈뱅킹 연동 전 데모 데이터).
     * 수민: 10일째 · 급여일 뒤 지출 95,000원 · 오늘 점심 8,000원 → 오늘 한도 14,000원 중 6,000원 남음, 지난달 결제 12건(리포트)
     * 지수: 10일째 · 급여일 뒤 지출 420,000원 · 오늘 점심 10,000원 → 오늘 한도 24,000원, 지난달 무신사 후드 집업 '후회돼요'
     */
    private void seedPersona(Personas.P p) {
        Settings st = store.settings();
        LocalDate today = LocalDate.now(zone);
        st.cycleStartOverride = today.minusDays(10).toEpochDay();
        st.lateResetTs = 0;
        store.saveSettings(st);
        store.clearRecords();
        if (p == Personas.P.JISU) {
            addSync("급여일 뒤 계좌 지출", 420_000, today.minusDays(1), 12, 0, false);
            addSync("외식 · 회사 근처 점심", 10_000, today, 12, 20, false);
            Record r = new Record();
            r.ts = today.minusDays(24).atTime(23, 10).atZone(zone).toInstant().toEpochMilli();
            r.app = TargetApp.MUSINSA;
            r.title = "후드 집업";
            r.amount = 79_000;
            r.discretionary = 79_000;
            r.outcome = Outcome.DELIBERATE_PAY;
            r.intensity = Intensity.MEDIUM;
            r.review = "후회돼요";
            store.addRecord(r);
        } else {
            addSync("급여일 뒤 계좌 지출", 95_000, today.minusDays(1), 12, 0, false);
            addSync("외식 · 학교 앞 식당", 8_000, today, 12, 30, false);
            addSampleMonth();
        }
    }

    /** 머리말 + 항목별 금액 + 합계 카드. */
    private View amountListCard(String caption, String[] labels, long[] values, long total) {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.caption(this, caption));
        for (int i = 0; i < labels.length; i++) Ui.stack(c, Ui.kv(this, labels[i], Money.won(values[i]), false), Ui.Space.ROW);
        Ui.stack(c, Ui.kv(this, "합계", Money.won(total), true), Ui.Space.ROW);
        return c;
    }

    // ================================================================== 홈 (S04 + S09 회고 시트)

    private void homeScreen() {
        Settings s = store.settings();
        long now = System.currentTimeMillis();
        List<Record> recs = store.records();
        BudgetEngine.State b = BudgetEngine.compute(s, recs, now, zone);

        add(homeHeader(s.lastSyncTs, now), 0);
        if (!serviceEnabled()) {
            add(Ui.alertBox(this, "결제 감지가 꺼져 있어요",
                    "설정 › 접근성에서 '쉼표'를 켜야 배민·쿠팡·무신사 결제 화면에서 질문이 떠요.",
                    "접근성 설정 열기 ›", v -> openA11ySettings()), Ui.Space.BLOCK);
        }
        add(todayBudgetCard(b), Ui.Space.BLOCK);
        add(Ui.tilePair(this,
                Ui.statTile(this, "💰", "남은 여윳돈", Money.won(b.remainingNow), "급여일까지 " + b.daysLeft + "일", true,
                        tileBar(b.remainingNow, b.monthly), remainColor(b.remainingNow, Ui.SAVE_COLOR), remainTrack(b.remainingNow)),
                Ui.statTile(this, "🍚", "식비 예산", Money.won(b.foodRemaining), man(b.foodBudget) + " 원 중 남음", true,
                        tileBar(b.foodRemaining, b.foodBudget), remainColor(b.foodRemaining, Ui.FOOD_COLOR), remainTrack(b.foodRemaining)),
                Ui.Space.BLOCK), Ui.Space.BLOCK);
        // 리포트 입구: 얇은 막대로 조용히, 버튼만 진하게 (주인공은 "오늘 쓸 수 있는 돈")
        // 이번 달에 아직 쉼표가 말을 건 결제가 없으면 지난달을 돌아본다 (리포트도 그 달로 열린다).
        // 왼쪽 작은 원그래프: 그 달 어디에 썼는지 카테고리 색으로 미리 (누르면 리포트에서 크게)
        LocalDate today = LocalDate.now(zone);
        int reportDefault = ReportViews.defaultOffset(s, recs, today, zone);
        LocalDate[] reportCycle = ReportViews.cycleAt(s, today, reportDefault);
        ReportViews.Data rd = ReportViews.Data.of(s, recs, reportCycle, today, zone);
        int stopped = rd.stoppedList.size();
        long stoppedSum = 0;
        for (Record r : rd.stoppedList) stoppedSum += r.amount;
        LinearLayout entry = Ui.entryBar(this, ReportViews.miniPie(this, rd), reportCycle[0].getMonthValue() + "월 소비 돌아보기",
                stopped == 0 ? "어디에 쓰고 무엇을 후회했는지" : stopped + "번 멈춰서 " + Money.won(stoppedSum) + " 아꼈어요",
                "보기 →", v -> { reportOffset = reportDefault; open(PAGE_REPORT); }); // 라벨이 길어 버튼은 짧게 (왼쪽 원그래프 자리)
        add(entry, Ui.Space.BLOCK);
        if (!entryNudged) { // 앱을 연 뒤 홈이 처음 뜰 때 한 번만 "리포트 보기"가 살짝 두근 (눈길만 잠깐)
            entryNudged = true;
            Ui.nudge(Ui.entryAction(entry), 700);
        }
        add(Ui.cardHeader(this, "최근 기록", "쉼표가 본 결제와 계좌 내역, 최근 " + HOME_RECENT_COUNT + "건이에요",
                "전체 기록 ›", v -> { recordFilter = RecordFilter.ALL; open(PAGE_RECORDS); }), Ui.Space.SECTION);
        add(recentRecordsCard(recs), Ui.Space.ITEM);
        add(demoCard(), Ui.Space.BLOCK);

        maybeShowReview(recs, now);
    }

    /** 홈 윗줄: 오른쪽에 마지막 동기화 시각 + 작은 톱니바퀴(설정). (서비스명 글자는 없다) */
    private View homeHeader(long lastSyncTs, long now) {
        LinearLayout top = Ui.h(this);
        top.setGravity(Gravity.END | Gravity.CENTER_VERTICAL); // 오른쪽 정렬(빈 가중치 칸을 두지 않는다)
        long mins = lastSyncTs == 0 ? -1 : (now - lastSyncTs) / 60_000;
        String sync = mins < 0 ? "동기화 전" : mins < 1 ? "마지막 동기화 방금 전" : "마지막 동기화 " + (mins < 60 ? mins + "분 전" : (mins / 60) + "시간 전");
        if (DevTools.on(this)) { // 개발자 모드가 켜져 있으면 작게 표시 (누르면 설정)
            TextView dev = Ui.smallTag(this, "개발자", Ui.Tone.WARNING);
            dev.setOnClickListener(v -> open(PAGE_SETTINGS));
            LinearLayout.LayoutParams lp = Ui.wrap();
            lp.rightMargin = Ui.dp(this, Ui.Space.ITEM);
            top.addView(dev, lp);
        }
        top.addView(Ui.meta(this, sync));
        // 화면 모드 토글: 어두운 화면이면 달, 밝은 화면이면 해. 누르면 반대로 바꿔 그 자리에서 다시 그린다
        Ui.inline(top, Ui.themeToggle(this, v -> switchTheme()), Ui.Space.LINE, Ui.Size.ICON_BUTTON + 2 * Ui.Pad.ICON);
        Ui.inline(top, Ui.settingsButton(this, v -> open(PAGE_SETTINGS)), 0, Ui.Size.ICON_BUTTON + 2 * Ui.Pad.ICON);
        return top;
    }

    /**
     * "오늘 쓸 수 있는 돈" 카드: 신호 태그 · 큰 금액 · 오른쪽 숨숨이 · 진행 막대 · 한도 설명.
     * 바탕은 신호에 따라 연초록 / 연노랑 / 연빨강, 숨숨이 표정도 신호를 따른다 (여유 웃음 · 주의 갸웃 · 초과 걱정).
     */
    private View todayBudgetCard(BudgetEngine.State b) {
        boolean over = b.todaySpent > b.limit || b.remainingNow < 0; // 여윳돈을 넘으면 오늘 한도가 0이어도 막대를 빨갛게
        int signal = b.signal();

        LinearLayout c = Ui.tintBox(this, signalTone(signal).bg, Ui.Pad.TODAY_CARD, Ui.Pad.TODAY_CARD);
        // 숨숨이 무늬: 신호 색 잎 · 별 · 점을 숨숨이 쪽(오른쪽)에만, 금액 쪽은 비운다
        c.setBackground(new Motif(this, signalTone(signal).bg, Ui.Radius.BOX, signalTone(signal).fg, Ui.MOTIF_ALPHA, Motif.Side.RIGHT, 7));
        LinearLayout top = Ui.h(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout words = Ui.v(this);
        LinearLayout head = Ui.h(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "오늘 쓸 수 있는 돈", Ui.Font.SMALL, Ui.MUTED, Ui.REGULAR));
        Ui.inline(head, signalTag(signal), Ui.Space.ITEM);
        words.addView(head);
        String suffix = b.available >= 0 ? " 남음" : " 넘었어요";
        Ui.stack(words, Ui.countUp(Ui.text(this, "", Ui.Font.AMOUNT, b.available < 0 ? Ui.RED : signal == 1 ? Ui.TODAY_WARN_FG : Ui.TEXT, Ui.BOLD), Math.abs(b.available), v -> Money.won(v) + suffix), Ui.Space.ITEM);
        Ui.stack(words, Ui.text(this, todayLine(b), Ui.Font.SMALL, signalTone(signal).fg, Ui.MEDIUM), Ui.Space.LINE);
        top.addView(words, Ui.weight1());
        Sumsumi face = new Sumsumi(this, signal == 0 ? Sumsumi.Mood.OKAY : signal == 1 ? Sumsumi.Mood.CURIOUS : Sumsumi.Mood.WORRIED, true).breathing();
        LinearLayout.LayoutParams flp = Ui.square(this, Ui.Size.FACE_TODAY);
        flp.leftMargin = Ui.dp(this, Ui.Space.ITEM);
        top.addView(face, flp);
        c.addView(top, Ui.fillW());
        float ratio = b.limit == 0 ? 1f : Math.min(1f, (float) b.todaySpent / b.limit);
        // 게이지 색: 초과 → 빨강, 거의 다 씀(주의) → 노랑, 여유 → 먹색
        int barColor = over ? Ui.RED : signal == 1 ? Ui.TODAY_WARN_FG : Ui.BRAND;
        Ui.stack(c, Ui.bar(this, ratio, barColor, Ui.WHITE), Ui.Space.ITEM);
        Ui.stack(c, Ui.text(this, "오늘 한도 " + Money.won(b.limit) + " 중 " + Money.won(b.todaySpent) + " 사용",
                Ui.Font.CAPTION, Ui.TODAY_SUB, Ui.REGULAR), Ui.Space.ITEM);
        return c;
    }

    /** 숨숨이 한마디: 오늘 돈 상태를 사람 말로 (숫자 판단은 BudgetEngine 그대로, 말투만). */
    private static String todayLine(BudgetEngine.State b) {
        if (b.remainingNow < 0) return "이번 달 여윳돈을 넘었어요. 오늘은 쉬어 가요";
        if (b.todaySpent > b.limit) return "오늘은 여기까지 쉬어 가요";
        if (b.signal() == 1) return "조금만 천천히 써 볼까요?";
        return b.todaySpent == 0 ? "오늘은 아직 여유로워요" : "오늘 흐름 좋아요";
    }

    /** 0 여유 · 1 주의 · 2 초과 */
    private static Ui.Tone signalTone(int signal) {
        return signal == 0 ? Ui.Tone.SUCCESS : signal == 1 ? Ui.Tone.WARNING : Ui.Tone.DANGER;
    }

    /** 0 여유 · 1 주의 · 2 초과 */
    private TextView signalTag(int signal) {
        return Ui.smallTag(this, signal == 0 ? "여유" : signal == 1 ? "주의" : "초과", signalTone(signal));
    }

    /** 남은 비율 (0~1). 전체가 0이면 0. */
    private static float remainRatio(long remaining, long total) {
        return total <= 0 ? 0f : Math.max(0f, Math.min(1f, (float) remaining / total));
    }

    /** 요약 타일 막대 비율 (남은 비율). */
    private static float tileBar(long remaining, long total) {
        return remainRatio(remaining, total);
    }

    /** 요약 타일 막대 · 아이콘 칸 색: 남아 있으면 타일 고유 색 (여윳돈 파랑 · 식비 주황), 다 쓰면 빨강. */
    private static int remainColor(long remaining, int color) {
        return remaining > 0 ? color : Ui.RED;
    }

    /** 요약 타일 막대 바탕: 평소 회색, 다 쓰면 연빨강 (빈 막대여도 다 쓴 게 보이게). */
    private static int remainTrack(long remaining) {
        return remaining > 0 ? Ui.FILL : Ui.RED_BG;
    }


    private View recentRecordsCard(List<Record> recs) {
        LinearLayout list = Ui.outlineCard(this, Ui.Pad.CARD, Ui.Pad.CARD);
        List<Record> sorted = new ArrayList<>(recs);
        Collections.sort(sorted, (x, y) -> Long.compare(y.ts, x.ts));
        for (int i = 0; i < sorted.size() && i < HOME_RECENT_COUNT; i++) {
            Ui.stack(list, recordRow(sorted.get(i), false), i == 0 ? 0 : Ui.Space.BLOCK);
        }
        if (sorted.isEmpty()) list.addView(Ui.emptyState(this, Sumsumi.Mood.NORMAL, "아직 기록이 없어요.\n아래 데모 결제로 체험해 보세요."), Ui.fillW());
        return list;
    }

    /** D1 "데모 결제로 체험하기" 카드. 처음엔 3개, 더 보기로 전부. */
    private View demoCard() {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.cardHeader(this, "데모 결제로 체험하기", "실제 쇼핑 앱 없이, 결제 직전에 쉼표가 어떻게 말을 거는지 눌러서 볼 수 있어요", null, null), Ui.fillW());
        int all = DemoCheckoutActivity.PRESETS.length;
        int count = showAllDemos ? all : DEMO_PREVIEW_COUNT;
        for (int i = 0; i < count; i++) {
            final int idx = i;
            DemoCheckoutActivity.Preset p = DemoCheckoutActivity.PRESETS[i];
            LinearLayout r = Ui.h(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            Ui.pad(r, this, 0, Ui.Pad.LIST_ROW_V);
            LinearLayout.LayoutParams ilp = Ui.square(this, Ui.Size.DEMO_ICON);
            ilp.rightMargin = Ui.dp(this, Ui.Space.ROW);
            r.addView(AppIcons.icon(this, p.app, Ui.Size.DEMO_ICON), ilp);
            String name = p.label.contains(" · ") ? p.label.substring(p.label.indexOf(" · ") + 3) : p.label; // 앱 이름은 아이콘이 보여 준다
            r.addView(Ui.text(this, name, Ui.Font.BODY, Ui.TEXT, Ui.MEDIUM), Ui.weight1());
            r.addView(Ui.text(this, Money.won(p.amount) + " › " + p.expect, Ui.Font.CAPTION, Ui.BRAND, Ui.MEDIUM));
            r.setOnClickListener(v -> startActivity(new Intent(this, DemoCheckoutActivity.class).putExtra(DemoCheckoutActivity.EXTRA_PRESET, idx)));
            Ui.pressable(r);
            Ui.stack(c, r, i == 0 ? Ui.Space.TEXT : 0);
        }
        TextView more = Ui.linkButton(this, showAllDemos ? "접기" : "다른 시나리오 " + (all - DEMO_PREVIEW_COUNT) + "개 더 보기", v -> {
            showAllDemos = !showAllDemos;
            refresh();
        });
        more.setGravity(Gravity.START);
        Ui.pad(more, this, 0, Ui.Space.TIGHT, 0, 0);
        c.addView(more, Ui.fillW());
        return c;
    }

    /** S09: 이전 날 이유 선택 결제·숙고 후 결제 중 아직 답하지 않은 건을 홈 위 시트로 묻는다. 숙고 후 결제를 먼저. */
    private void maybeShowReview(List<Record> recs, long now) {
        if (reviewDismissed) return;
        long startToday = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli();
        List<Record> due = new ArrayList<>();
        for (Record r : recs) {
            if (r.review != null || r.ts >= startToday || now - r.ts > 7 * 86_400_000L) continue;
            if (r.outcome == Outcome.REASON_PAY || r.outcome == Outcome.DELIBERATE_PAY) due.add(r);
        }
        if (due.isEmpty()) return;
        Collections.sort(due, (x, y) -> {
            int px = x.outcome == Outcome.DELIBERATE_PAY || "그냥 사고 싶어요".equals(x.chip) ? 0 : 1;
            int py = y.outcome == Outcome.DELIBERATE_PAY || "그냥 사고 싶어요".equals(y.chip) ? 0 : 1;
            return px != py ? Integer.compare(px, py) : Long.compare(y.ts, x.ts);
        });
        showReview(due.get(0), due.size());
    }

    /** 회고 시트: 어두운 바탕 + 아래 시트. 바탕을 누르면 오늘은 다시 묻지 않는다. */
    private void showReview(Record r, int total) {
        FrameLayout box = new FrameLayout(this);
        View dim = new View(this);
        dim.setBackgroundColor(Ui.DIM);
        dim.setOnClickListener(v -> {
            reviewDismissed = true;
            hideReview();
        });
        box.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        dl.leftMargin = dl.rightMargin = Ui.dp(this, 24);
        box.addView(reviewSheetContent(r, total), dl);
        layer.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        reviewSheet = box;
    }

    /** 다음 날 돌아보기: 가운데 흰 대화상자 — 오른쪽 위 ✕ · 숨숨이 · 질문 · 작은 설명 · 만족해요(진한) / 후회돼요(테두리). */
    private View reviewSheetContent(Record r, int total) {
        FrameLayout card = new FrameLayout(this);
        card.setBackground(Ui.round(this, Ui.WHITE, Ui.Radius.CARD));
        card.setElevation(Ui.dp(this, 12));
        card.setClickable(true);
        LinearLayout col = Ui.v(this);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.pad(col, this, 22, 26, 22, 22);
        col.addView(new Sumsumi(this, Sumsumi.Mood.CURIOUS, true), Ui.square(this, 52));
        TextView q = Ui.text(this, "구매한 " + appShort(r.app) + " " + r.title + " " + Money.won(r.amount) + ",\n만족하시나요?",
                Ui.Font.HEADING, Ui.TEXT, Ui.BOLD);
        q.setGravity(Gravity.CENTER);
        Ui.stack(col, q, Ui.Space.BLOCK);
        TextView sub = Ui.text(this, "어제 결제 돌아보기" + (total > 1 ? " · " + total + "건 중 1번째" : ""), Ui.Font.CAPTION, Ui.SUBTLE, Ui.REGULAR);
        sub.setGravity(Gravity.CENTER);
        Ui.stack(col, sub, Ui.Space.TIGHT);
        Ui.stack(col, Ui.button(this, "만족해요", true, v -> answerReview(r, "만족해요")), 20);
        Ui.stack(col, Ui.button(this, "후회돼요", false, v -> answerReview(r, "후회돼요")), Ui.Space.ITEM);
        card.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView x = Ui.closeButton(this, v -> {
            reviewDismissed = true;
            hideReview();
        });
        FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        xl.topMargin = xl.rightMargin = Ui.dp(this, 6);
        card.addView(x, xl);
        return card;
    }

    private void answerReview(Record r, String a) {
        r.review = a;
        store.updateRecord(r);
        toast(a.equals("후회돼요") ? "다음 대화의 '과거 연결' 질문에 쓸게요" : "기록했어요");
        refresh();
    }

    private void hideReview() {
        if (reviewSheet != null) {
            layer.removeView(reviewSheet);
            reviewSheet = null;
        }
    }

    // ================================================================== 기록 (홈 › 최근 기록 더보기)

    private void recordsScreen() {
        Settings st = store.settings();
        LocalDate[] cycle = listCycle(st); // main v0.55: 달 별로 보기
        List<Record> all = store.records();
        Collections.sort(all, (x, y) -> Long.compare(y.ts, x.ts));
        List<Record> month = new ArrayList<>();
        for (Record r : all) if (inCycle(r, cycle)) month.add(r);
        List<Record> sorted = new ArrayList<>();
        for (Record r : month) if (recordFilter.matches(r)) sorted.add(r);

        // 오른쪽 위 보기 필터: 누르면 고를 수 있는 기록 종류와 (고른 달의) 건수가 메뉴로 열린다
        TextView filter = Ui.filterButton(this, recordFilter.label, null);
        filter.setContentDescription("볼 기록 고르기, 지금 " + recordFilter.label);
        filter.setOnClickListener(v -> showRecordFilterMenu(v, month));
        add(Ui.screenHeader(this, "전체 기록", v -> open(PAGE_HOME), filter), 0);
        addMonthNav(cycle, anyBefore(all, cycle[0]));

        String when = listOffset == 0 ? "이번 달" : cycle[0].getMonthValue() + "월";
        String desc = recordFilter == RecordFilter.ALL
                ? "쉼표가 본 결제와 계좌 내역이 최근 순으로 있어요. 결제하지 않았는데 기록된 건은 길게 눌러 지울 수 있어요."
                : when + " " + recordFilter.label + " " + sorted.size() + "건 · 전체 " + month.size() + "건 중이에요. 오른쪽 위에서 다른 기록을 고를 수 있어요.";
        add(Ui.bodySmall(this, desc), Ui.Space.BLOCK);
        if (DevTools.on(this)) {
            add(Ui.button(this, "+ 기록 추가 (개발자 모드 · 기록을 누르면 고쳐요)", false, v -> editRecord(DevTools.newRecord(), true)), Ui.Space.BLOCK);
        }
        // main v0.55 · v0.56: 흰 바깥 박스 없이 기록 줄만 쌓고, 채팅 답 줄은 보여 주지 않는다
        LinearLayout list = Ui.v(this);
        for (int i = 0; i < sorted.size(); i++) {
            Record r = sorted.get(i);
            View rv = recordRow(r, true);
            if (outcomeTone(r) == Ui.Tone.NEUTRAL) rv.setBackground(Ui.round(this, Ui.WHITE, Ui.Radius.NOTE)); // 바탕과 구분되게 흰 줄
            Ui.stack(list, rv, i == 0 ? 0 : Ui.Space.ITEM);
        }
        if (sorted.isEmpty()) {
            String empty = recordFilter == RecordFilter.ALL
                    ? (listOffset == 0 ? "이번 달엔 아직 기록이 없어요." : when + "엔 기록이 없어요.")
                    : when + "엔 " + recordFilter.label + " 기록이 없어요.";
            list.addView(Ui.emptyState(this, Sumsumi.Mood.NORMAL, empty), Ui.fillW());
        }
        add(list, Ui.Space.ITEM);
    }

    /** 목록 화면이 보여 줄 급여 주기 [시작, 끝). 이번 주기보다 미래로는 못 가고, 기록이 없는 먼 과거로는 화살표가 꺼진다. */
    private LocalDate[] listCycle(Settings st) {
        if (listOffset > 0) listOffset = 0;
        return ReportViews.cycleAt(st, LocalDate.now(zone), listOffset);
    }

    private boolean inCycle(Record r, LocalDate[] cycle) {
        LocalDate d = java.time.Instant.ofEpochMilli(r.ts).atZone(zone).toLocalDate();
        return !d.isBefore(cycle[0]) && d.isBefore(cycle[1]);
    }

    private boolean anyBefore(List<Record> recs, LocalDate day) {
        for (Record r : recs) if (java.time.Instant.ofEpochMilli(r.ts).atZone(zone).toLocalDate().isBefore(day)) return true;
        return false;
    }

    /** 달 넘기기 한 줄: ‹ 10월 ›  + 기간. 소비 돌아보기와 같은 모양. */
    private void addMonthNav(LocalDate[] cycle, boolean canPrev) {
        LinearLayout nav = Ui.h(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.addView(monthArrow("‹", canPrev, v -> { listOffset--; refresh(); }), Ui.square(this, Ui.Size.ICON_BUTTON));
        nav.addView(Ui.text(this, cycle[0].getMonthValue() + "월", Ui.Font.HEADING, Ui.TEXT, Ui.BOLD));
        nav.addView(monthArrow("›", listOffset < 0, v -> { listOffset++; refresh(); }), Ui.square(this, Ui.Size.ICON_BUTTON));
        add(nav, Ui.Space.ITEM);
        java.time.format.DateTimeFormatter md = java.time.format.DateTimeFormatter.ofPattern("M/d");
        add(Ui.text(this, cycle[0].format(md) + " ~ " + cycle[1].minusDays(1).format(md) + " · 급여일 기준",
                Ui.Font.CAPTION, Ui.SUBTLE, Ui.REGULAR), Ui.Space.LINE);
    }

    /** 보기 필터 메뉴: "멈춘 결제 3건"처럼 종류마다 건수를 붙인다. 고르면 화면을 다시 그린다. */
    private void showRecordFilterMenu(View anchor, List<Record> all) {
        android.widget.PopupMenu menu = new android.widget.PopupMenu(this, anchor, Gravity.END);
        RecordFilter[] fs = RecordFilter.values();
        for (int i = 0; i < fs.length; i++) {
            int n = 0;
            for (Record r : all) if (fs[i].matches(r)) n++;
            menu.getMenu().add(0, i, i, (fs[i] == recordFilter ? "✓ " : "") + fs[i].label + "  " + n + "건");
        }
        menu.setOnMenuItemClickListener(item -> {
            recordFilter = fs[item.getItemId()];
            refresh();
            return true;
        });
        menu.show();
    }

    // ================================================================== 리포트 (S10, 홈 › 이번 달 쉼표)

    private void reportScreen() {
        Settings s = store.settings();
        long now = System.currentTimeMillis();
        List<Record> recs = store.records();
        LocalDate today = LocalDate.now(zone);
        if (reportOffset > 0) reportOffset = 0;
        LocalDate[] cycle = ReportViews.cycleAt(s, today, reportOffset);
        ReportViews.Data d = ReportViews.Data.of(s, recs, cycle, today, zone);
        boolean canPrev = ReportViews.hasEarlier(recs, cycle, zone);
        boolean canNext = reportOffset < 0;

        add(Ui.screenHeader(this, "소비 돌아보기", v -> open(PAGE_HOME)), 0);
        // 달 넘기기: ‹ 10월 ›  (이번 달이면 "진행 중")
        LinearLayout nav = Ui.h(this);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.addView(monthArrow("‹", canPrev, v -> { reportOffset--; refresh(); }), Ui.square(this, Ui.Size.ICON_BUTTON));
        nav.addView(Ui.text(this, cycle[0].getMonthValue() + "월", Ui.Font.HEADING, Ui.TEXT, Ui.BOLD));
        nav.addView(monthArrow("›", canNext, v -> { reportOffset++; refresh(); }), Ui.square(this, Ui.Size.ICON_BUTTON));
        if (reportOffset == 0) Ui.inline(nav, Ui.smallTag(this, "진행 중", Ui.Tone.NEUTRAL), Ui.Space.ITEM);
        add(nav, Ui.Space.ITEM);
        java.time.format.DateTimeFormatter md = java.time.format.DateTimeFormatter.ofPattern("M/d");
        add(Ui.text(this, cycle[0].format(md) + " ~ " + cycle[1].minusDays(1).format(md) + " · 급여일 기준",
                Ui.Font.CAPTION, Ui.SUBTLE, Ui.REGULAR), Ui.Space.LINE);

        // 결제 vs 후회 → 원그래프 → 후회한 결제(+ 돌아본 기록) → 아낀 돈 → 미리 떼어 둔 돈 → 줄이고 싶은 결제. 그리는 코드는 ReportViews.
        ReportViews.render(this, content, store, d, zone, new ReportViews.Nav() {
            @Override
            public void openSpend(boolean regret, ReportViews.Category focus) {
                spendRegret = regret;
                spendFocus = focus;
                open(PAGE_SPEND);
            }

            @Override
            public void openHistory() {
                open(PAGE_HISTORY);
            }
        });
    }

    /** 리포트에서 고른 달(reportOffset)의 기록. 하위 화면(돌아본 기록 · 결제 자세히)도 같은 달을 본다. */
    private ReportViews.Data reportData() {
        Settings s = store.settings();
        LocalDate today = LocalDate.now(zone);
        return ReportViews.Data.of(s, store.records(), ReportViews.cycleAt(s, today, Math.min(0, reportOffset)), today, zone);
    }

    /** 리포트 달 넘기기 화살표. 갈 수 없는 쪽은 흐리게, 눌러도 아무 일 없음. */
    private TextView monthArrow(String glyph, boolean enabled, View.OnClickListener click) {
        TextView t = Ui.text(this, glyph, Ui.Font.TITLE, enabled ? Ui.TEXT : Ui.LINE, Ui.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(glyph.equals("‹") ? "이전 달" : "다음 달");
        if (enabled) t.setOnClickListener(click);
        return t;
    }

    /** 리포트 › 돌아본 기록 [더보기 ›]. */
    private void historyScreen() {
        add(Ui.screenHeader(this, "돌아본 기록", v -> open(PAGE_REPORT)), 0);
        ReportViews.historyPage(this, content, reportData(), zone);
    }

    /** 리포트 › 결제 · 후회 원그래프를 누르면. 막대를 누르면 그 카테고리만 본다. */
    private void spendScreen() {
        add(Ui.screenHeader(this, spendRegret ? "후회한 결제" : reportData().period + " 결제", v -> open(PAGE_REPORT)), 0);
        ReportViews.spendPage(this, content, reportData(), spendRegret, spendFocus, r -> recordRow(r, false), cat -> {
            spendFocus = cat;
            refresh();
        });
    }

    // ================================================================== 설정 · 테스트 도구 (홈 › 톱니바퀴)

    /** 기록 고치기 화면을 연다 (개발자 모드). 끝나면 지금 화면으로 돌아온다. */
    private void editRecord(Record r, boolean isNew) {
        devRecord = r;
        devNew = isNew;
        devReturn = page == PAGE_DEV_RECORD ? devReturn : page;
        open(PAGE_DEV_RECORD);
    }

    private void devRecordScreen() {
        add(Ui.screenHeader(this, devNew ? "새 기록" : "기록 고치기", v -> open(devReturn)), 0);
        if (devRecord == null) devRecord = DevTools.newRecord();
        DevTools.recordEditor(this, content, store, devRecord, devNew, zone, () -> open(devReturn));
    }

    /** 설정 › 개발자 모드: 켜고 끄기. 켜져 있으면 개발자 값 · 기록 JSON 카드도. */
    private void devModeCard() {
        boolean on = DevTools.on(this);
        LinearLayout c = Ui.card(this);
        c.addView(Ui.cardHeader(this, "개발자 모드", on
                ? "켜짐 · 기록 줄을 누르면 고칠 수 있고, 전체 기록에 [+ 기록 추가]가 생겨요. 아래에서 값과 기록 JSON도 바꿀 수 있어요."
                : "UI를 실험할 때 켜요. 기록을 눌러 고치고, 트리거 수치 · 주기 며칠째 · 지금 몇 시를 바로 바꿀 수 있어요.", null, null), Ui.fillW());
        Ui.stack(c, DevTools.choice(this, new String[]{"꺼짐", "켜짐"}, on ? 1 : 0, i -> {
            DevTools.set(this, i == 1);
            refresh();
        }), Ui.Space.ITEM);
        add(c, Ui.Space.BLOCK);
        if (on) {
            add(DevTools.valuesCard(this, store, zone, this::refresh), Ui.Space.ITEM);
            add(DevTools.jsonCard(this, store, this::refresh), Ui.Space.ITEM);
        }
    }

    private void settingsScreen() {
        Settings s = store.settings();
        add(Ui.screenHeader(this, "설정", v -> open(PAGE_HOME)), 0);
        add(statusCard(), Ui.Space.BLOCK);
        devModeCard();
        if (DevTools.on(this)) testTools(s); // 시연 준비용 (개발자 모드에서만)

        BackendSlots data = BackendSlots.get();

        // 연결된 계좌
        add(Ui.sectionTitle(this, "연결된 계좌"), Ui.Space.SECTION);
        if (data.account != null) {
            add(linkedAccountCard(data.account, v -> startRelink(), false), Ui.Space.ITEM);
        } else {
            LinearLayout ac = Ui.card(this);
            ac.addView(Ui.body(this, "연결된 계좌가 없어요"));
            TextView link = Ui.textLink(this, "은행 고르기 ›", Ui.BRAND, v -> startRelink());
            Ui.stack(ac, link, Ui.Space.ITEM);
            add(ac, Ui.Space.ITEM);
        }

        // 정기 수입 (연결된 계좌에서 찾은 값)
        add(Ui.sectionTitle(this, "정기 수입"), Ui.Space.SECTION);
        add(incomeCard(s, data, false), Ui.Space.ITEM);

        // 정기 지출 (고정지출 · 고칠 수 있음)
        add(Ui.sectionTitle(this, "정기 지출"), Ui.Space.SECTION);
        LinearLayout bc = Ui.card(this);
        bc.addView(Ui.caption(this, "합계 " + Money.won(s.fixedTotal())));
        EditText rent = numberField(bc, "월세·관리비", s.rent);
        EditText util = numberField(bc, "공과금", s.utilities);
        EditText phone = numberField(bc, "통신비", s.phone);
        EditText trans = numberField(bc, "교통비", s.transport);
        EditText subs = numberField(bc, "구독료", s.subscriptions);
        add(bc, Ui.Space.ITEM);

        // 식비 예산
        add(Ui.sectionTitle(this, "식비 예산"), Ui.Space.SECTION);
        LinearLayout fc = Ui.card(this);
        fc.addView(Ui.caption(this, "합계 " + Money.won(s.foodBudget())));
        EditText mart = numberField(fc, "마트 장보기", s.martBudget);
        EditText cpg = numberField(fc, "쿠팡 식료품", s.coupangFoodBudget);
        add(fc, Ui.Space.ITEM);

        add(Ui.button(this, "설정 저장", true, v -> {
            Settings st = store.settings();
            st.rent = Ui.num(rent, st.rent);
            st.utilities = Ui.num(util, st.utilities);
            st.phone = Ui.num(phone, st.phone);
            st.transport = Ui.num(trans, st.transport);
            st.subscriptions = Ui.num(subs, st.subscriptions);
            st.martBudget = Ui.num(mart, st.martBudget);
            st.coupangFoodBudget = Ui.num(cpg, st.coupangFoodBudget);
            store.saveSettings(st);
            toast("저장했어요");
            refresh();
        }), Ui.Space.STACK);
    }

    /** 설정 상태 카드: 결제 감지 · 접근성 설정 링크. */
    private View statusCard() {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.kv(this, "결제 감지(접근성 서비스)", serviceEnabled() ? "켜짐" : "꺼짐", true));
        TextView open = Ui.textLink(this, "접근성 설정 열기 ›", Ui.BRAND, v -> openA11ySettings());
        Ui.pad(open, this, 0, Ui.Space.ITEM, 0, 0);
        c.addView(open);
        return c;
    }

    /** 카드에 "라벨 · 숫자 입력칸" 한 줄을 붙이고 입력칸을 돌려준다. */
    private EditText numberField(LinearLayout card, String label, long value) {
        EditText in = Ui.input(this, "", String.valueOf(value), true);
        Ui.stack(card, Ui.labeledField(this, label, in), Ui.Space.ITEM);
        return in;
    }

    private void testTools(Settings s) {
        add(Ui.sectionTitle(this, "테스트 도구 (시연용)"), Ui.Space.LARGE);
        LinearLayout tc = Ui.card(this);
        tc.addView(Ui.body(this, "시나리오 기준: 수입 100만 · 고정 50만 · 식비 10만 → 여윳돈 40만, 10일째 적용 한도 14,000원."));
        tc.addView(testButton("① 시나리오 10일째로 맞추기 (이전 지출 120,000원)", () -> {
            Settings st = store.settings();
            st.cycleStartOverride = LocalDate.now(zone).minusDays(10).toEpochDay();
            store.saveSettings(st);
            store.deleteWhere(Outcome.SYNC);
            addSync("이번 주기 이전 지출(Mock)", 120_000, LocalDate.now(zone).minusDays(1), 12, 0, false);
            toast("10일째 · 남은 여윳돈 280,000원으로 맞췄어요");
        }));
        tc.addView(testButton("② 점심 외식 8,000원 추가 (계좌 동기화 Mock)", () -> {
            addSync("외식 · 학교 앞 식당", 8_000, LocalDate.now(zone), 12, 30, false);
            toast("오늘 누적에 8,000원 더했어요");
        }));
        tc.addView(testButton("결과별 예시 기록 4건 추가 (멈춤·이유 선택·숙고 후·식비, 기록 색 확인용)", () -> {
            addSampleOutcomes();
            toast("예시 기록 4건을 넣었어요");
        }));
        tc.addView(testButton("리포트 예시 기록 16건 추가 (고른 이유·다음 날 만족/후회·계좌 내역 포함, 리포트 확인용)", () -> {
            addSampleMonth();
            toast("이번 주기에 예시 기록 12건을 넣었어요");
        }));
        tc.addView(testButton("③ 지난 며칠 야식 3건 추가 (다음 배민 야식이 4번째)", () -> {
            long now = System.currentTimeMillis();
            int[] days = {5, 3, 1};
            long[] amts = {13_000, 14_000, 12_000};
            for (int i = 0; i < 3; i++) {
                Record r = new Record();
                r.app = TargetApp.BAEMIN;
                r.ts = LocalDateTime.of(LocalDate.now(zone).minusDays(days[i]), LocalTime.of(23, 10)).atZone(zone).toInstant().toEpochMilli();
                if (r.ts > now) r.ts = now - 60_000;
                r.title = "야식 (Mock)";
                r.amount = r.discretionary = amts[i];
                r.outcome = Outcome.PASS;
                r.lateNight = true;
                store.addRecord(r);
            }
            Settings st = store.settings();
            st.lateResetTs = 0;
            store.saveSettings(st);
            toast("야식 3건을 넣었어요");
        }));
        String hourLabel = s.simulatedHour < 0 ? "실제 시각 사용 중" : "지금을 " + s.simulatedHour + "시로 간주 중";
        tc.addView(testButton("④ 시각 강제: " + hourLabel + " (눌러서 23시 ↔ 실제)", () -> {
            Settings st = store.settings();
            st.simulatedHour = st.simulatedHour < 0 ? 23 : -1;
            store.saveSettings(st);
        }));
        tc.addView(testButton("결제 버튼 가드 표시: " + (s.showGuard ? "켜짐 (파란 테두리)" : "꺼짐") + " — 눌러서 전환", () -> {
            Settings st = store.settings();
            st.showGuard = !st.showGuard;
            store.saveSettings(st);
        }));
        tc.addView(testButton("야식 카운트 초기화", () -> {
            Settings st = store.settings();
            st.lateResetTs = System.currentTimeMillis();
            store.saveSettings(st);
        }));
        tc.addView(testButton("데모 결제 화면 열기", () -> startActivity(new Intent(this, DemoCheckoutActivity.class))));
        tc.addView(testButton("UI 갤러리 열기 (토큰·컴포넌트 모음)", () -> startActivity(new Intent(this, UiGalleryActivity.class))));
        tc.addView(testButton("기록 전체 삭제", () -> {
            store.clearRecords();
            toast("기록을 모두 지웠어요");
        }));
        tc.addView(testButton("온보딩 다시 보기", () -> onboardStep = ONBOARD_PERMISSION));
        add(tc, Ui.Space.ITEM);

        add(Ui.sectionTitle(this, "감지 로그"), Ui.Space.SECTION);
        add(logCard(), Ui.Space.ITEM);

        add(Ui.sectionTitle(this, "마지막으로 읽은 화면 텍스트"), Ui.Space.SECTION);
        add(Ui.body(this, "대상 앱 결제 화면이 감지되지 않으면 여기 텍스트를 확인해 주세요. 결제 버튼·결제 섹션 라벨이 읽히는지, 금액이 맞는지 볼 수 있어요."), Ui.Space.LINE);
        for (TargetApp app : TargetApp.values()) add(screenTextCard(app), Ui.Space.ITEM);
    }

    private View logCard() {
        LinearLayout c = Ui.card(this);
        List<String> logs = store.logs();
        Collections.reverse(logs);
        for (int i = 0; i < logs.size() && i < LOG_COUNT; i++) {
            TextView t = Ui.micro(this, logs.get(i), Ui.TEXT);
            t.setTextIsSelectable(true);
            c.addView(t);
        }
        if (logs.isEmpty()) c.addView(Ui.body(this, "아직 로그가 없어요."));
        return c;
    }

    private View screenTextCard(TargetApp app) {
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, app.label + " (" + app.pkg + ")", Ui.Font.SMALL, Ui.TEXT, Ui.BOLD));
        String t = store.lastScreen(app);
        TextView tv = Ui.micro(this, t.isEmpty() ? "아직 읽은 화면이 없어요." : (t.length() > SCREEN_TEXT_MAX ? t.substring(0, SCREEN_TEXT_MAX) + "\n…" : t), Ui.MUTED);
        tv.setTextIsSelectable(true);
        c.addView(tv);
        return c;
    }

    /** 테스트 도구 한 줄 버튼: 누르면 동작 후 화면을 다시 그린다. */
    private View testButton(String label, Runnable r) {
        TextView t = Ui.textLink(this, label, Ui.BRAND, v -> {
            r.run();
            refresh();
        });
        Ui.pad(t, this, 0, Ui.Pad.LIST_ROW_V);
        return t;
    }

    /**
     * 기록 색 확인용 예시: 결과마다 1건씩 오늘 기록으로 넣는다 (Mock).
     * 실제 개입 기록처럼 결제한 건만 여윳돈·식비에 반영한다. 오늘 시각이라 다음 날 회고 시트는 뜨지 않는다.
     */
    private void addSampleOutcomes() {
        long now = System.currentTimeMillis();
        Object[][] samples = {
                // 앱, 제목, 금액, 결과, 강도, 고른 이유, 식비
                {TargetApp.MUSINSA, "울 코트", 129_000L, Outcome.PREVENTED, Intensity.STRONG, null, false},
                {TargetApp.BAEMIN, "치킨 세트", 23_000L, Outcome.REASON_PAY, Intensity.MEDIUM, "배고파서", false},
                {TargetApp.MUSINSA, "셔츠", 39_000L, Outcome.DELIBERATE_PAY, Intensity.MEDIUM, null, false},
                {TargetApp.COUPANG, "식료품", 18_000L, Outcome.PASS, null, null, true},
        };
        for (int i = 0; i < samples.length; i++) {
            Object[] s = samples[i];
            Record r = new Record();
            r.ts = now - (samples.length - i) * 60_000L;
            r.app = (TargetApp) s[0];
            r.title = (String) s[1];
            r.amount = (Long) s[2];
            r.outcome = (Outcome) s[3];
            r.intensity = (Intensity) s[4];
            r.chip = (String) s[5];
            boolean food = (Boolean) s[6];
            if (r.outcome.spend) {
                if (food) r.food = r.amount;
                else r.discretionary = r.amount;
            }
            store.addRecord(r);
        }
    }

    /** 리포트 확인용: 이번 급여일 주기에 고루 퍼진 16건 (고른 이유 · 다음 날 회고 · 멈춘 질문 포함). */
    private void addSampleMonth() {
        // 리포트는 지난달(끝난 급여 주기)을 기본으로 보여 주니, 예시 기록도 지난달 주기에 고르게 넣는다.
        LocalDate[] prev = ReportViews.cycleAt(store.settings(), LocalDate.now(zone), -1);
        long start = prev[0].atStartOfDay(zone).toInstant().toEpochMilli();
        long now = prev[1].atStartOfDay(zone).toInstant().toEpochMilli();
        Object[][] samples = {
                // 앱, 제목, 금액, 결과, 강도, 고른 이유, 다음 날 회고, 멈춘 질문, 야식, 식비
                {TargetApp.MUSINSA, "울 코트", 129_000L, Outcome.PREVENTED, Intensity.STRONG, null, null, 3, false, false},
                {TargetApp.BAEMIN, "교촌 허니콤보", 23_000L, Outcome.REASON_PAY, Intensity.LIGHT, "그냥 먹고 싶어요", "후회돼요", 0, true, false},
                {TargetApp.BAEMIN, "떡볶이", 16_000L, Outcome.REASON_PAY, Intensity.LIGHT, "끼니 대신이에요", "만족해요", 0, false, false},
                {TargetApp.COUPANG, "무선 이어폰", 89_000L, Outcome.PREVENTED, Intensity.MEDIUM, null, null, 1, false, false},
                {TargetApp.COUPANG, "휴지·세제", 26_000L, Outcome.REASON_PAY, Intensity.LIGHT, "다 떨어졌어요", "만족해요", 0, false, false},
                {TargetApp.MUSINSA, "스탠다드 옥스포드 셔츠", 39_000L, Outcome.DELIBERATE_PAY, Intensity.MEDIUM, null, "후회돼요", 0, false, false},
                {TargetApp.BAEMIN, "도미노 포테이토 피자", 28_000L, Outcome.REASON_PAY, Intensity.LIGHT, "그냥 먹고 싶어요", "후회돼요", 0, true, false},
                {TargetApp.MUSINSA, "머리끈 세트", 4_500L, Outcome.REASON_PAY, Intensity.LIGHT, "선물이에요", "만족해요", 0, false, false},
                {TargetApp.BAEMIN, "회·초밥 세트", 45_000L, Outcome.PREVENTED, Intensity.STRONG, null, null, 2, true, false},
                {TargetApp.COUPANG, "운동화", 69_000L, Outcome.DELIBERATE_PAY, Intensity.STRONG, null, "만족해요", 0, false, false},
                {TargetApp.BAEMIN, "버거 세트", 12_000L, Outcome.REASON_PAY, Intensity.LIGHT, "약속이 있어요", null, 0, false, false},
                {TargetApp.COUPANG, "식료품", 18_000L, Outcome.PASS, null, null, null, 0, false, true},
                // 계좌 내역 (앱 없음): 리포트 카테고리 외식 · 카페 · 편의점, 마트는 식비
                {null, "카페 · 학교 앞 커피", 4_500L, Outcome.SYNC, null, null, null, 0, false, false},
                {null, "편의점 · GS25", 6_800L, Outcome.SYNC, null, null, null, 0, false, false},
                {null, "외식 · 학교 앞 식당", 9_000L, Outcome.SYNC, null, null, null, 0, false, false},
                {null, "마트 · 동네 마트", 22_000L, Outcome.SYNC, null, null, null, 0, false, true},
        };
        for (int i = 0; i < samples.length; i++) {
            Object[] s = samples[i];
            Record r = new Record();
            r.ts = start + (now - start) * (i + 1) / (samples.length + 1);
            r.app = (TargetApp) s[0];
            r.title = (String) s[1];
            r.amount = (Long) s[2];
            r.outcome = (Outcome) s[3];
            r.intensity = (Intensity) s[4];
            r.chip = (String) s[5];
            r.review = (String) s[6];
            r.stoppedAt = (Integer) s[7];
            r.lateNight = (Boolean) s[8];
            boolean food = (Boolean) s[9];
            if (r.outcome.spend) {
                if (food) r.food = r.amount;
                else r.discretionary = r.amount;
            }
            String[] qa = SAMPLE_QA.get(r.title);
            if (qa != null) for (String line : qa) r.qa.add(line);
            store.addRecord(r);
        }
    }

    /** 리포트 예시 기록의 대화 (가치 회고 "그때 내가 한 말" 확인용). 형식은 Session.transcript()와 같다. */
    private static final java.util.Map<String, String[]> SAMPLE_QA = new java.util.HashMap<>();

    static {
        SAMPLE_QA.put("울 코트", new String[]{
                "Q1. 가진 게 없어서예요, 마음에 들어서예요? / A. 마음에 들어서요",
                "Q2. 지난달 외투를 두 번 샀어요. 이번엔 뭐가 다를까요? / A. 사실 입던 코트로도 이번 겨울은 괜찮을 것 같아요",
                "Q3. 결제하면 급여일까지 하루 약 7,500원으로 지내야 해요. 그래도 지금 살래요? / A. 다음으로 미룰게요"});
        SAMPLE_QA.put("스탠다드 옥스포드 셔츠", new String[]{
                "Q1. 가진 게 없어서예요, 마음에 들어서예요? / A. 마음에 들어서요",
                "Q2. 다음에 사도 괜찮을까요? / A. 세일이 오늘까지라 놓치기 싫어요"});
        SAMPLE_QA.put("운동화", new String[]{
                "Q1. 지금 쓰던 건 어떤 상태예요? / A. 다 떨어졌어요",
                "Q2. 이번 달 쿠팡에서 벌써 3번 결제했어요. 이번엔 뭐가 다를까요? / A. 신던 운동화 밑창이 다 닳아서 매일 신을 거예요",
                "Q3. 결제하면 급여일까지 하루 약 9,000원으로 지내야 해요. 그래도 지금 살래요? / A. 그래도 살래요"});
        SAMPLE_QA.put("회·초밥 세트", new String[]{
                "Q1. 4만 원이 넘는 야식이에요. 오늘 특별한 날이에요? / A. 그냥 먹고 싶어요",
                "Q2. 지난주 야식 뒤에 '후회돼요'라고 답했어요. 오늘은 뭐가 달라요? / A. 다를 게 없네요, 내일 아침에 후회할 것 같아요"});
    }

    /** 테스트 페르소나 예산: 수입 · 고정지출 5종 · 식비(마트 · 쿠팡 식료품). */
    private static void setBudget(Settings st, long income, long rent, long utilities, long phone, long transport,
                                  long subscriptions, long mart, long coupangFood) {
        st.income = income;
        st.rent = rent;
        st.utilities = utilities;
        st.phone = phone;
        st.transport = transport;
        st.subscriptions = subscriptions;
        st.martBudget = mart;
        st.coupangFoodBudget = coupangFood;
    }

    private void addSync(String title, long amount, LocalDate day, int hour, int min, boolean food) {
        Record r = new Record();
        r.ts = LocalDateTime.of(day, LocalTime.of(hour, min)).atZone(zone).toInstant().toEpochMilli();
        long now = System.currentTimeMillis();
        if (r.ts > now) r.ts = now - 60_000;
        r.title = title;
        r.amount = amount;
        if (food) r.food = amount;
        else r.discretionary = amount;
        r.outcome = Outcome.SYNC;
        store.addRecord(r);
    }
}
