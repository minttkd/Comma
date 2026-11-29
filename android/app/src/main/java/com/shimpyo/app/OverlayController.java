package com.shimpyo.app;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.shimpyo.app.core.Enums.Decision;
import com.shimpyo.app.core.Enums.Intensity;
import com.shimpyo.app.core.Enums.TargetApp;
import com.shimpyo.app.core.Enums.Trigger;
import com.shimpyo.app.core.BudgetEngine;
import com.shimpyo.app.core.Money;
import com.shimpyo.app.core.Question;
import com.shimpyo.app.core.QuestionTemplates;
import com.shimpyo.app.core.Session;
import com.shimpyo.app.core.TriggerEngine;

import java.util.ArrayList;
import java.util.List;

/**
 * 결제 화면 위 개입 오버레이 (S05 이유 칩 / S06 질문 대화 / S07 결정) 와 S08 토스트.
 * 접근성 서비스 전용 창(TYPE_ACCESSIBILITY_OVERLAY)이라 '다른 앱 위에 표시' 권한 없이 뜬다.
 * 화면 전체를 덮어 아래 결제 버튼이 눌리지 않게 한다.
 */
final class OverlayController {

    interface Callbacks {
        void onStop(Session s);

        void onReason(Session s, String chip);

        void onBuy(Session s);

        void onClose(Session s);

        /** 다음 질문을 준비해 달라 (AI 또는 기본 질문). 준비되면 render()를 다시 불러야 한다. */
        void requestNext(Session s);
    }

    private final Context ctx;
    private final WindowManager wm;
    private final Callbacks cb;
    private final Handler main = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    /** 질문이 쌓여 시트가 커질 때의 최대 높이 = 화면 높이의 이 비율. */
    static final float SHEET_MAX_RATIO = 0.62f;
    /** 대화 영역(스크롤). 시트가 최대 높이를 넘을 때만 남는 자리를 채우며 스크롤된다. */
    private ScrollView convScroll;

    private void setConvFlexible(boolean flexible) {
        if (convScroll == null) return;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) convScroll.getLayoutParams();
        lp.height = flexible ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.weight = flexible ? 1f : 0f;
    }
    private LinearLayout sheet;
    private Session session;
    private View toastView;
    private String draft = "";
    private View guardView;
    private WindowManager.LayoutParams guardLp;
    private Runnable guardTap;

    OverlayController(Context ctx, Callbacks cb) {
        this.ctx = ctx;
        this.cb = cb;
        this.wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
    }

    boolean isShowing() {
        return root != null;
    }

    Session current() {
        return session;
    }

    void show(Session s) {
        session = s;
        Ui.applyTheme(ctx); // 다크 모드: 접근성 서비스에서는 MainActivity를 거치지 않을 수 있어 여기서 고른다
        if (root == null) {
            buildRoot();
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.BOTTOM;
            p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
            try {
                wm.addView(root, p);
            } catch (RuntimeException e) {
                Store.get(ctx).log("오버레이 표시 실패: " + e.getMessage());
                root = null;
                return;
            }
        }
        render();
    }

    /** 어두운 바탕(Dim) + 아래 시트(Sheet). 결제 화면 위를 덮는다. */
    FrameLayout buildRoot() {
        root = new FrameLayout(ctx) {
            @Override
            protected void onMeasure(int wSpec, int hSpec) {
                // 시트는 내용만큼 자라고, 질문이 쌓여 커져도 화면 높이의 62%까지만. 그 이상이면 대화 영역만 스크롤된다.
                if (sheet != null && sheet.getLayoutParams() != null) {
                    ViewGroup.LayoutParams sl = sheet.getLayoutParams();
                    sl.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    setConvFlexible(false);
                    super.onMeasure(wSpec, hSpec);
                    int cap = Math.min((int) (ctx.getResources().getDisplayMetrics().heightPixels * SHEET_MAX_RATIO), MeasureSpec.getSize(hSpec));
                    if (convScroll != null && sheet.getMeasuredHeight() > cap) {
                        sl.height = cap;
                        setConvFlexible(true);
                        super.onMeasure(wSpec, hSpec);
                    }
                    return;
                }
                super.onMeasure(wSpec, hSpec);
            }

            @Override
            public boolean dispatchKeyEvent(KeyEvent event) {
                if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                    if (session != null) cb.onClose(session);
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
        };
        root.setBackgroundColor(Ui.DIM);
        root.setClickable(true); // 아래 결제 화면 터치 차단
        sheet = Ui.bottomSheet(ctx, Ui.Pad.SHEET_TOP);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        root.addView(sheet, sp);
        return root;
    }

    /** 미리보기·테스트용: 창에 붙이지 않고 세션을 그린다. */
    FrameLayout preview(Session s) {
        session = s;
        buildRoot();
        render();
        return root;
    }

    void hide() {
        if (root != null) {
            try {
                wm.removeView(root);
            } catch (RuntimeException ignored) {
            }
        }
        root = null;
        sheet = null;
        draft = "";
    }

    // ------------------------------------------------------------------ 결제 버튼 가드

    boolean guardShown() {
        return guardView != null;
    }

    /**
     * 앱의 결제 버튼 위에 투명한 터치 가로채기 창을 올린다. 버튼이 눌리는 대신 onTap이 불린다.
     * 버튼 영역 밖의 터치는 그대로 아래 앱으로 간다.
     */
    void showGuard(android.graphics.Rect r, Runnable onTap) {
        guardTap = onTap;
        boolean visible = Store.get(ctx).settings().showGuard;
        if (guardView == null) {
            guardView = new View(ctx);
            guardView.setClickable(true);
            if (visible) {
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setColor(Ui.GUARD_FILL);
                g.setStroke(Ui.dp(ctx, Ui.Size.GUARD_STROKE), Ui.GREEN);
                g.setCornerRadius(Ui.dp(ctx, Ui.Radius.NOTE));
                guardView.setBackground(g);
            }
            guardView.setOnClickListener(v -> {
                if (guardTap != null) guardTap.run();
            });
            guardLp = new WindowManager.LayoutParams(r.width(), r.height(),
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            guardLp.gravity = Gravity.TOP | Gravity.START;
            guardLp.x = r.left;
            guardLp.y = r.top;
            try {
                wm.addView(guardView, guardLp);
            } catch (RuntimeException e) {
                Store.get(ctx).log("결제 버튼 가드 표시 실패: " + e.getMessage());
                guardView = null;
            }
            return;
        }
        if (guardLp.x != r.left || guardLp.y != r.top || guardLp.width != r.width() || guardLp.height != r.height()) {
            guardLp.x = r.left;
            guardLp.y = r.top;
            guardLp.width = r.width();
            guardLp.height = r.height();
            try {
                wm.updateViewLayout(guardView, guardLp);
            } catch (RuntimeException ignored) {
            }
        }
    }

    void hideGuard() {
        if (guardView != null) {
            try {
                wm.removeView(guardView);
            } catch (RuntimeException ignored) {
            }
            guardView = null;
            guardLp = null;
        }
    }

    /** S08 처리 완료 토스트 (Figma Toast: 먹색 바탕, radius 14, 15 Medium / 12 Regular). */
    /** 토스트 모양 (숨숨이 + 두 줄). 렌더 확인용으로도 쓴다. */
    FrameLayout toastView(String line1, String line2) {
        LinearLayout box = Ui.tintBox(ctx, Ui.BRAND, Ui.Pad.TOAST_H, Ui.Pad.TOAST_V);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setElevation(Ui.dp(ctx, Ui.Size.ELEVATION));
        box.addView(new Sumsumi(ctx, Sumsumi.Mood.PROUD, true), Ui.square(ctx, Ui.Size.FACE_TOAST));
        LinearLayout texts = Ui.v(ctx);
        texts.addView(Ui.text(ctx, line1, Ui.Font.BODY, Ui.ON_BRAND, Ui.MEDIUM));
        if (line2 != null && !line2.isEmpty()) {
            Ui.stack(texts, Ui.text(ctx, line2, Ui.Font.CAPTION, Ui.ON_BRAND_SUB, Ui.REGULAR), Ui.Space.LINE);
        }
        Ui.inlineFill(box, texts, Ui.Space.ROW);
        FrameLayout wrap = new FrameLayout(ctx);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.leftMargin = Ui.dp(ctx, Ui.Pad.SCREEN_H);
        bp.rightMargin = Ui.dp(ctx, Ui.Pad.SCREEN_H);
        bp.bottomMargin = Ui.dp(ctx, Ui.Space.ROW);
        wrap.addView(box, bp);
        return wrap;
    }

    void toast(String line1, String line2) {
        removeToast();
        Ui.applyTheme(ctx);
        FrameLayout wrap = toastView(line1, line2);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM;
        p.y = Ui.dp(ctx, Ui.Size.TOAST_OFFSET);
        try {
            wm.addView(wrap, p);
            toastView = wrap;
            main.postDelayed(this::removeToast, 3000);
        } catch (RuntimeException e) {
            Store.get(ctx).log("토스트 표시 실패: " + e.getMessage());
        }
    }

    private void removeToast() {
        if (toastView != null) {
            try {
                wm.removeView(toastView);
            } catch (RuntimeException ignored) {
            }
            toastView = null;
        }
    }

    // ------------------------------------------------------------------ 그리기 (Figma A2~A4 · B2 · C2~C3)

    private void add(View v, int gapDp) {
        sheet.addView(v, Ui.fillW());
        if (gapDp > 0) Ui.gapTop(v, ctx, gapDp);
    }

    void render() {
        if (sheet == null || session == null) return;
        Session s = session;
        sheet.removeAllViews();
        // 서비스 색: 시트 바탕은 연초록, 말풍선 · 입력칸은 흰색
        sheet.setBackground(Ui.corners(ctx, Ui.BRAND_LIGHT, Ui.Radius.SHEET, Ui.Radius.SHEET, 0, 0));
        // 방금 멈춘 뒤 다시 결제를 누른 경우: 첫 화면에만 맥락 한 줄을 붙인다.
        if (s.retryAfterStop && s.answers.isEmpty()) {
            add(Ui.tintNote(ctx, QuestionTemplates.retryLine(s.attempt.app), Ui.Font.SMALL, Ui.BRAND, Ui.Radius.NOTE, Ui.Pad.RETRY_NOTE_H, Ui.Pad.RETRY_NOTE_V), Ui.Space.STACK);
        }
        convScroll = null;
        if (s.eval.intensity == Intensity.LIGHT) renderLight(s);
        else renderDialogue(s);
    }

    // ------------------------------------------------------------------ 채팅 모양 (서비스 색: 연초록 시트 + 쉼표 얼굴)

    /** 쉼표 말풍선: 얼굴 + 흰색 (연초록 시트 위). */
    private View aiBubble(String text, boolean faded) {
        return Ui.bubbleAi(ctx, text, faded, Ui.WHITE);
    }

    /** 내 답 말풍선: 먹색. */
    private View userBubble(String text) {
        return Ui.bubbleUser(ctx, text);
    }

    /** 입력칸 · 내 답 상자 바탕: 연초록 시트 위라 흰색. */
    private int fieldBg() {
        return Ui.WHITE;
    }

    /** B2 가벼움: 고정 질문 1개 + 이유 칩. */
    private void renderLight(Session s) {
        boolean baemin = s.attempt.app == TargetApp.BAEMIN;
        String head = QuestionTemplates.lightHeadline(s.eval, s.attempt).replace("결제하면 ", "").trim();
        if (head.endsWith(".")) head = head.substring(0, head.length() - 1);
        addTopRow(Ui.heading(ctx, Ui.keepAll(head)), s);
        add(Ui.body(ctx, baemin ? "지금 시키려는 이유가 뭐예요?" : "지금 사려는 이유가 뭐예요?"), Ui.Space.STACK);
        List<TextView> chips = new ArrayList<>();
        List<String> reasons = s.lightChips != null ? s.lightChips : QuestionTemplates.lightChips(s.eval, s.attempt);
        for (String c : reasons) {
            chips.add(Ui.chipCompact(ctx, c, v -> cb.onReason(s, c)));
        }
        add(Ui.chipFlow(ctx, chips), Ui.Space.STACK);
        add(stopButton(s), Ui.Space.STACK);
    }

    /** 질문 화면 맨 위 줄: 왼쪽에 "오늘 남은 돈 · 결제 금액" 한 줄, 오른쪽에 작은 ✕. 숫자는 계산값. */
    private void addContextRow(Session s) {
        LinearLayout row = Ui.h(ctx);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Ui.text(ctx, "", Ui.Font.SMALL, Ui.MUTED, Ui.REGULAR);
        t.setText(contextLine(s));
        Ui.inlineFill(row, t, 2);
        Ui.inline(row, Ui.closeButtonSmall(ctx, v -> cb.onClose(s)), Ui.Space.TIGHT);
        add(row, 4);
    }

    private CharSequence contextLine(Session s) {
        BudgetEngine.State b = s.eval.budget;
        String pay = Money.won(s.attempt.amount);
        String head = b == null ? "결제 금액 " : b.available >= 0 ? "오늘 남은 돈 " + Money.won(b.available) + " · 결제 금액 " : "오늘 한도 초과 · 결제 금액 ";
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(head);
        int st = sb.length();
        sb.append(pay);
        sb.setSpan(new android.text.style.ForegroundColorSpan(Ui.TEXT), st, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), st, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    /** 맨 위 줄: 왼쪽 내용(제목·채팅) + 오른쪽 위 작은 ✕. 위쪽 머리줄은 두지 않는다. */
    private void addTopRow(View left, Session s) {
        LinearLayout row = Ui.h(ctx);
        row.setGravity(Gravity.TOP);
        Ui.inlineFill(row, left, 0);
        Ui.inline(row, Ui.closeButtonSmall(ctx, v -> cb.onClose(s)), Ui.Space.TIGHT);
        add(row, sheet.getChildCount() == 0 ? 0 : Ui.Space.STACK);
    }

    /** [그만둘게요]: 개입 화면에서 항상 가장 큰 Primary 버튼. */
    private TextView stopButton(Session s) {
        return Ui.button(ctx, "그만둘게요", true, v -> cb.onStop(s));
    }

    /** A2·A3·C2 질문 대화, A4·C3 결정 화면. */
    private void renderDialogue(Session s) {
        if (s.inDecisionStep()) {
            renderDecision(s);
            return;
        }

        // 대화 영역: 고정 높이 시트에서 남는 자리를 채우고, 길어지면 스크롤 (컨트롤은 항상 아래에 붙어 있다)
        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout conv = Ui.v(ctx);
        scroll.addView(conv);
        int n = Math.min(s.answers.size(), s.questions.size());
        for (int i = 0; i < n; i++) {
            Ui.stack(conv, aiBubble(s.questions.get(i).text, true), i > 0 ? Ui.Space.STACK : 0);
            Ui.stack(conv, userBubble(s.answers.get(i)), Ui.Space.STACK);
        }
        Question q = s.current();
        if (q == null || s.loading) {
            Ui.stack(conv, Ui.typingBubble(ctx, Ui.WHITE), n > 0 ? Ui.Space.STACK : 0); // 바로 보이지 않고 "입력 중…" 먼저
        } else {
            Ui.stack(conv, aiBubble(q.text, false), n > 0 ? Ui.Space.STACK : 0);
        }
        addContextRow(s);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(ctx, 8);
        sheet.addView(scroll, slp);
        convScroll = scroll;
        // 늘 가장 아래(= 방금 온 질문)가 보이게: 배치가 바뀔 때마다 맨 아래로
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> scroll.scrollTo(0, Math.max(0, conv.getMeasuredHeight() - (b - t))));

        if (q != null && !s.loading) {
            if (q.requireInput) {
                renderRequiredInput(s);
                return;
            }
            if (!q.chips.isEmpty()) {
                List<TextView> chips = new ArrayList<>();
                for (Question.Chip c : q.chips) chips.add(Ui.chipCompact(ctx, c.label, v -> answer(s, c.label, c.decision)));
                add(Ui.chipFlow(ctx, chips), Ui.Space.STACK);
            }
            add(chatInput(s, false), Ui.Space.STACK);
        }
        add(stopButton(s), Ui.Space.STACK);
    }

    /**
     * 채팅 입력칸 (선택 · 필수 공통): 글을 쓰고 키보드의 보내기(또는 입력칸 오른쪽 [보내기])를 누르면 그 답으로 바로 다음 단계로 넘어간다.
     * 필수 질문은 먹색 테두리 + 안내 문구가 붙고, 따로 [다음] 버튼은 없다.
     */
    private View chatInput(Session s, boolean required) {
        LinearLayout box = Ui.h(ctx);
        box.setBackground(required
                ? Ui.roundStroke(ctx, Ui.WHITE, Ui.Radius.INPUT, Ui.BRAND, Ui.Size.STROKE_STRONG)
                : Ui.round(ctx, fieldBg(), Ui.Radius.INPUT));
        EditText in = bareInput(required ? "직접 입력해 주세요" : "직접 입력 (선택)");
        box.addView(in, Ui.weight1());
        TextView send = Ui.text(ctx, "보내기", Ui.Font.BODY, Ui.BRAND, Ui.BOLD);
        Ui.pad(send, ctx, Ui.Pad.SEND_LEFT, Ui.Pad.INPUT_V, Ui.Pad.INPUT_H, Ui.Pad.INPUT_V);
        send.setVisibility(draft.trim().isEmpty() ? View.GONE : View.VISIBLE);
        box.addView(send);
        Runnable submit = () -> {
            String t = in.getText().toString().trim();
            if (t.length() < 2) {
                in.setError("두 글자 이상 적어 주세요");
                return;
            }
            draft = "";
            answer(s, t, Decision.NONE);
        };
        send.setOnClickListener(v -> submit.run());
        in.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) {}
            public void onTextChanged(CharSequence a, int b, int c, int d) {}
            public void afterTextChanged(android.text.Editable e) {
                draft = e.toString();
                send.setVisibility(draft.trim().isEmpty() ? View.GONE : View.VISIBLE);
            }
        });
        in.setOnEditorActionListener((v, actionId, ev) -> {
            submit.run();
            return true;
        });
        if (!required) return box;
        LinearLayout col = Ui.v(ctx);
        col.addView(box, Ui.fillW());
        TextView help = Ui.text(ctx, "이 질문은 직접 입력해야 해요. 보내면 바로 다음으로 넘어가요", Ui.Font.CAPTION, Ui.BRAND, Ui.REGULAR);
        Ui.stack(col, help, Ui.Space.TIGHT);
        return col;
    }

    /** C2 필수 입력 질문: 채팅 입력칸 + [그만둘게요]. 다음 버튼 없이 보내면 자동으로 진행. */
    private void renderRequiredInput(Session s) {
        add(chatInput(s, true), Ui.Space.STACK);
        add(stopButton(s), Ui.Space.STACK);
    }

    /** 답 입력칸: 쓰던 글(draft)을 이어서 보여 주고, 키보드 버튼은 [보내기]. */
    private EditText bareInput(String hint) {
        EditText in = Ui.plainInput(ctx, hint, draft);
        in.setSelection(draft.length());
        in.setInputType(InputType.TYPE_CLASS_TEXT);
        in.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        return in;
    }

    /** A4·C3 결정 화면: 마지막 답에 결정이 없을 때만. */
    private void renderDecision(Session s) {
        if (s.summaryText == null && !s.summaryLoading) { // 답 정리 문장을 아직 안 만들었다 → 준비 요청
            s.summaryLoading = true;
            cb.requestNext(s);
        }
        LinearLayout titleRow = Ui.h(ctx);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(new Sumsumi(ctx, Sumsumi.Mood.BREATHE, true), Ui.square(ctx, Ui.Size.FACE_HEADER));
        Ui.inlineFill(titleRow, Ui.text(ctx, "어떻게 할까요?", 15, Ui.TEXT, Ui.BOLD), Ui.Space.ITEM); // 제목은 작게(15sp)
        Ui.inline(titleRow, Ui.closeButtonSmall(ctx, v -> cb.onClose(s)), Ui.Space.TIGHT);
        add(titleRow, sheet.getChildCount() == 0 ? 0 : Ui.Space.STACK);
        // 내 답을 한 줄로 묶고 추천 방향을 이어서 말한다 (결정은 아래 버튼으로 사용자가). 줄은 글자 수에 맞춰 자연스럽게 넘어간다.
        if (s.summaryLoading || s.summaryText == null) {
            LinearLayout wait = Ui.tintBox(ctx, fieldBg(), 18, 18); // 답을 정리하는 동안: 점 + 한 줄
            wait.addView(new Ui.TypingDots(ctx));
            Ui.stack(wait, Ui.text(ctx, "숨숨이가 지금까지의 답을 살펴보고 있어요", Ui.Font.SMALL, Ui.SUBTLE, Ui.REGULAR), Ui.Space.TIGHT);
            add(wait, Ui.Space.STACK);
        } else {
            LinearLayout sum = Ui.tintBox(ctx, fieldBg(), 18, 18);
            TextView t = Ui.text(ctx, "", Ui.Font.BODY, Ui.TEXT, Ui.MEDIUM); // 질문 화면 말풍선과 같은 글자(15sp · Medium)
            // 읽기 편하게: 줄 사이 넉넉히, 낱말 가운데서 줄이 안 바뀌게
            t.setLineSpacing(Ui.dp(ctx, 7), 1.0f);
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(Ui.keepAll(s.summaryText));
            if (s.adviceText != null && !s.adviceText.isEmpty()) {
                sb.append(' ');
                int from = sb.length();
                sb.append(Ui.keepAll(s.adviceText));
                sb.setSpan(new android.text.style.ForegroundColorSpan(Ui.GREEN), from, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), from, sb.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            t.setText(sb);
            sum.addView(t);
            add(sum, 16);
        }
        add(stopButton(s), 18);
        // [그만둘게요]보다 작게 둔다 (CLAUDE.md UI 규칙: 결제로 바로 넘어가는 큰 버튼은 만들지 않는다).
        TextView buy = Ui.linkButton(ctx, s.attempt.app == TargetApp.BAEMIN ? "그래도 시킬게요" : "그래도 살게요", v -> cb.onBuy(s));
        add(Ui.centered(ctx, buy), Ui.Space.STACK);
    }

    private void answer(Session s, String text, Decision chipDecision) {
        Decision d = s.answer(text, chipDecision);
        if (s.index < s.total()) {
            s.loading = true;
            render();
            cb.requestNext(s);
            return;
        }
        if (d == Decision.STOP) cb.onStop(s);
        else if (d == Decision.BUY) cb.onBuy(s);
        else render(); // 결정이 없는 마지막 답 → 결정 화면 (정리 문장은 renderDecision이 준비를 요청)
    }
}
