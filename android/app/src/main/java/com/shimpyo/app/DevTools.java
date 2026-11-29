package com.shimpyo.app;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.shimpyo.app.core.Enums.Intensity;
import com.shimpyo.app.core.Enums.Judgment;
import com.shimpyo.app.core.Enums.Outcome;
import com.shimpyo.app.core.Enums.TargetApp;
import com.shimpyo.app.core.Record;
import com.shimpyo.app.core.Settings;

import org.json.JSONArray;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * 개발자 모드 (설정 › 개발자 모드). UI를 실험할 때 값과 기록을 마음대로 바꾸는 도구.
 *
 * - 켜면 기록 줄을 눌러 고칠 수 있다 (편집 화면: MainActivity PAGE_DEV_RECORD → recordEditor)
 * - 전체 기록 화면에 [+ 기록 추가]
 * - 설정에 개발자 값 카드 (트리거 수치 · 주기 며칠째 · 지금 몇 시) 와 기록 JSON 한 번에 고치기
 *
 * 켜짐 여부는 SharedPreferences("ui")의 devMode에 둔다 (Settings JSON 구조는 건드리지 않는다).
 */
final class DevTools {
    private DevTools() {}

    private static final String PREFS = "ui";
    private static final String KEY = "devMode";

    static boolean on(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false);
    }

    static void set(Context c, boolean on) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply();
    }

    // ================================================================== 공통 부품

    /** 하나만 고르는 칩 줄. 고르면 모양만 바꾸고 onPick(번호). */
    static View choice(Context c, String[] labels, int selected, IntConsumer onPick) {
        List<TextView> chips = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) chips.add(Ui.chip(c, labels[i], i == selected, null));
        for (int i = 0; i < chips.size(); i++) {
            final int idx = i;
            chips.get(i).setOnClickListener(v -> {
                for (int k = 0; k < chips.size(); k++) Ui.setChipSelected(c, chips.get(k), k == idx);
                onPick.accept(idx);
            });
        }
        return Ui.chipFlow(c, chips);
    }

    private static TextView label(Context c, String s) {
        return Ui.text(c, s, Ui.Font.CAPTION, Ui.MUTED, Ui.MEDIUM);
    }

    private static void field(LinearLayout card, String name, View v) {
        Context c = card.getContext();
        Ui.stack(card, label(c, name), Ui.Space.BLOCK);
        Ui.stack(card, v, Ui.Space.LINE);
    }

    private static long num(EditText e, long def) {
        try {
            return Long.parseLong(e.getText().toString().trim().replace(",", ""));
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    // ================================================================== 기록 고치기

    private static final TargetApp[] APPS = {TargetApp.BAEMIN, TargetApp.COUPANG, TargetApp.MUSINSA, null};
    private static final String[] APP_LABELS = {"배민", "쿠팡", "무신사", "계좌 내역"};
    private static final Judgment[] JUDGES = {null, Judgment.NEED, Judgment.AMBIGUOUS, Judgment.IMPULSE};
    private static final String[] JUDGE_LABELS = {"없음", "필요", "애매", "충동"};
    private static final Intensity[] INTENSITIES = {null, Intensity.LIGHT, Intensity.MEDIUM, Intensity.STRONG};
    private static final String[] INTENSITY_LABELS = {"개입 없음", "가벼움", "보통", "강함"};
    private static final String[] REVIEWS = {null, "만족해요", "후회돼요"};
    private static final String[] REVIEW_LABELS = {"아직 안 돌아봄", "만족해요", "후회돼요"};

    private static int indexOf(Object[] arr, Object v) {
        for (int i = 0; i < arr.length; i++) if (arr[i] == null ? v == null : arr[i].equals(v)) return i;
        return 0;
    }

    /** 새 기록 기본값: 지금 · 쿠팡 · 10,000원 · 개입 없이 결제. */
    static Record newRecord() {
        Record r = new Record();
        r.ts = System.currentTimeMillis();
        r.app = TargetApp.COUPANG;
        r.title = "새 기록 (개발자)";
        r.amount = 10_000;
        r.outcome = Outcome.PASS;
        return r;
    }

    /**
     * 기록 편집 화면. 고친 값은 [저장]을 눌러야 반영된다.
     * 식비 · 여윳돈 나눔은 단순하게 다시 계산한다: 돈이 나간 결과면 식료품이면 전부 식비, 아니면 전부 여윳돈.
     */
    static void recordEditor(Context c, LinearLayout out, Store store, Record src, boolean isNew, ZoneId zone, Runnable done) {
        Record r = Store.recordFromJson(Store.recordToJson(src)); // 고치는 동안은 복사본에

        LinearLayout card = Ui.card(c);
        card.addView(Ui.cardHeader(c, isNew ? "새 기록" : "기록 고치기",
                "저장하면 홈 · 리포트 · 기록 화면에 바로 반영돼요. 식비 · 여윳돈 나눔은 결과와 식료품 여부로 다시 계산해요.", null, null), Ui.fillW());

        EditText title = Ui.input(c, "제목", r.title, false);
        field(card, "제목", title);
        EditText amount = Ui.input(c, "금액", String.valueOf(r.amount), true);
        field(card, "금액 (원)", amount);

        field(card, "앱", choice(c, APP_LABELS, indexOf(APPS, r.app), i -> r.app = APPS[i]));

        Outcome[] outcomes = Outcome.values();
        String[] outcomeLabels = new String[outcomes.length];
        for (int i = 0; i < outcomes.length; i++) outcomeLabels[i] = outcomes[i].label;
        field(card, "결과", choice(c, outcomeLabels, r.outcome.ordinal(), i -> r.outcome = outcomes[i]));

        field(card, "강도 (개입했으면)", choice(c, INTENSITY_LABELS, indexOf(INTENSITIES, r.intensity), i -> r.intensity = INTENSITIES[i]));
        field(card, "품목 판정", choice(c, JUDGE_LABELS, indexOf(JUDGES, r.judgment), i -> r.judgment = JUDGES[i]));
        boolean foodNow = r.isFood || r.food > 0;
        r.isFood = foodNow;
        field(card, "식료품 (식비 예산에서 나감)", choice(c, new String[]{"아니요", "예"}, foodNow ? 1 : 0, i -> r.isFood = i == 1));

        EditText chip = Ui.input(c, "비우면 없음 (예: 그냥 사고 싶어요)", r.chip == null ? "" : r.chip, false);
        field(card, "고른 이유 칩", chip);
        field(card, "다음 날 답", choice(c, REVIEW_LABELS, r.review == null ? 0 : r.review.contains("후회") ? 2 : 1, i -> r.review = REVIEWS[i]));
        field(card, "야식 (배민 야식 시간대)", choice(c, new String[]{"아니요", "예"}, r.lateNight ? 1 : 0, i -> r.lateNight = i == 1));

        ZonedDateTime when = Instant.ofEpochMilli(r.ts).atZone(zone);
        long daysAgo = Math.max(0, ChronoUnit.DAYS.between(when.toLocalDate(), LocalDate.now(zone)));
        EditText days = Ui.input(c, "0이면 오늘", String.valueOf(daysAgo), true);
        EditText hour = Ui.input(c, "0~23", String.valueOf(when.getHour()), true);
        LinearLayout dt = Ui.h(c);
        dt.addView(days, Ui.weight1());
        Ui.inlineFill(dt, hour, Ui.Space.ITEM);
        field(card, "며칠 전 · 몇 시", dt);
        Ui.stack(out, card, Ui.Space.BLOCK);

        Runnable apply = () -> {
            r.title = title.getText().toString().trim();
            r.amount = Math.max(0, num(amount, r.amount));
            String ch = chip.getText().toString().trim();
            r.chip = ch.isEmpty() ? null : ch;
            int d = (int) Math.max(0, num(days, daysAgo));
            int h = (int) Math.max(0, Math.min(23, num(hour, when.getHour())));
            r.ts = LocalDateTime.of(LocalDate.now(zone).minusDays(d), LocalTime.of(h, when.getMinute()))
                    .atZone(zone).toInstant().toEpochMilli();
            if (r.ts > System.currentTimeMillis()) r.ts = System.currentTimeMillis() - 60_000; // 미래 시각은 지금 직전으로
            r.food = 0;
            r.discretionary = 0;
            if (r.outcome.spend) {
                if (r.isFood) r.food = r.amount;
                else r.discretionary = r.amount;
            }
        };

        Ui.stack(out, Ui.button(c, isNew ? "추가" : "저장", true, v -> {
            apply.run();
            if (isNew) store.addRecord(r);
            else store.updateRecord(r);
            Toast.makeText(c, isNew ? "기록을 추가했어요" : "저장했어요", Toast.LENGTH_SHORT).show();
            done.run();
        }), Ui.Space.BLOCK);
        if (!isNew) {
            Ui.stack(out, Ui.buttonPair(c,
                    Ui.button(c, "복제해서 추가", false, v -> {
                        apply.run();
                        Record copy = Store.recordFromJson(Store.recordToJson(r));
                        copy.id = java.util.UUID.randomUUID().toString();
                        copy.title = r.title + " (복제)";
                        store.addRecord(copy);
                        Toast.makeText(c, "복제했어요", Toast.LENGTH_SHORT).show();
                        done.run();
                    }),
                    Ui.button(c, "삭제", false, v -> {
                        store.deleteRecord(r.id);
                        Toast.makeText(c, "지웠어요", Toast.LENGTH_SHORT).show();
                        done.run();
                    })), Ui.Space.ITEM);
        }
    }

    // ================================================================== 설정 › 개발자 값

    /** 트리거 수치 · 주기 며칠째 · 지금 몇 시. [적용]을 누르면 저장하고 onSaved. */
    static View valuesCard(Context c, Store store, ZoneId zone, Runnable onSaved) {
        Settings s = store.settings();
        LinearLayout card = Ui.card(c);
        card.addView(Ui.cardHeader(c, "개발자 값", "적용하면 바로 홈 · 리포트 · 개입 판단에 쓰여요", null, null), Ui.fillW());

        EditText k = Ui.input(c, "", String.valueOf(s.k), false);
        k.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Ui.stack(card, Ui.labeledField(c, "한도 배수 k (적용 한도 = min(Q, k·B))", k), Ui.Space.ITEM);
        EditText highAbs = Ui.input(c, "", String.valueOf(s.highAbs), true);
        Ui.stack(card, Ui.labeledField(c, "고액 단건 기준 (원)", highAbs), Ui.Space.ITEM);
        EditText highMul = Ui.input(c, "", String.valueOf(s.highMultipleOfB), false);
        highMul.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Ui.stack(card, Ui.labeledField(c, "고액 = 기본 일일액의 몇 배", highMul), Ui.Space.ITEM);
        EditText bingeMin = Ui.input(c, "", String.valueOf(s.bingeWindowMin), true);
        Ui.stack(card, Ui.labeledField(c, "몰아치기: 몇 분 안에", bingeMin), Ui.Space.ITEM);
        EditText bingeCount = Ui.input(c, "", String.valueOf(s.bingeCount), true);
        Ui.stack(card, Ui.labeledField(c, "몰아치기: 몇 건부터", bingeCount), Ui.Space.ITEM);

        long dayIdx = s.cycleStartOverride >= 0 ? LocalDate.now(zone).toEpochDay() - s.cycleStartOverride + 1 : 0;
        EditText day = Ui.input(c, "0이면 급여일대로", String.valueOf(dayIdx), true);
        Ui.stack(card, Ui.labeledField(c, "오늘을 주기 며칠째로 (0이면 급여일대로)", day), Ui.Space.ITEM);
        EditText hour = Ui.input(c, "-1이면 실제 시각", String.valueOf(s.simulatedHour), false);
        hour.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        Ui.stack(card, Ui.labeledField(c, "지금을 몇 시로 (-1이면 실제 시각)", hour), Ui.Space.ITEM);

        Ui.stack(card, Ui.button(c, "개발자 값 적용", true, v -> {
            Settings st = store.settings();
            try {
                st.k = Double.parseDouble(k.getText().toString().trim());
            } catch (NumberFormatException ignored) {
            }
            st.highAbs = Math.max(0, num(highAbs, st.highAbs));
            try {
                st.highMultipleOfB = Double.parseDouble(highMul.getText().toString().trim());
            } catch (NumberFormatException ignored) {
            }
            st.bingeWindowMin = (int) Math.max(1, num(bingeMin, st.bingeWindowMin));
            st.bingeCount = (int) Math.max(1, num(bingeCount, st.bingeCount));
            long d = num(day, dayIdx);
            st.cycleStartOverride = d <= 0 ? -1 : LocalDate.now(zone).minusDays(d - 1).toEpochDay();
            long h = num(hour, st.simulatedHour);
            st.simulatedHour = h < 0 || h > 23 ? -1 : (int) h;
            store.saveSettings(st);
            Toast.makeText(c, "개발자 값을 적용했어요", Toast.LENGTH_SHORT).show();
            onSaved.run();
        }), Ui.Space.BLOCK);
        return card;
    }

    // ================================================================== 설정 › 기록 JSON

    /** 모든 기록을 JSON 글자로 보여 주고, 고쳐서 [적용]하면 통째로 바꾼다 (글자가 틀리면 아무것도 안 바꾼다). */
    static View jsonCard(Context c, Store store, Runnable onSaved) {
        LinearLayout card = Ui.card(c);
        card.addView(Ui.cardHeader(c, "기록 JSON 한 번에 고치기",
                "여러 기록을 한꺼번에 바꿀 때. 길게 눌러 전체 선택 · 복사해 PC에서 고친 뒤 붙여 넣어도 돼요. "
                        + "ts는 밀리초 시각, outcome은 PREVENTED · REASON_PAY · DELIBERATE_PAY · EXIT · PASS · SYNC.", null, null), Ui.fillW());
        JSONArray a = new JSONArray();
        for (Record r : store.records()) a.put(Store.recordToJson(r));
        String text;
        try {
            text = a.toString(2);
        } catch (org.json.JSONException e) {
            text = a.toString();
        }
        EditText json = Ui.input(c, "[]", text, false);
        json.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        json.setSingleLine(false);
        json.setMinLines(6);
        json.setMaxLines(16);
        json.setVerticalScrollBarEnabled(true);
        json.setGravity(Gravity.TOP | Gravity.START);
        json.setTextSize(Ui.Font.MICRO);
        json.setTypeface(android.graphics.Typeface.MONOSPACE);
        Ui.stack(card, json, Ui.Space.ITEM);
        android.content.ClipboardManager clip = (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        Ui.stack(card, Ui.buttonPair(c,
                Ui.button(c, "전체 복사", false, v -> {
                    clip.setPrimaryClip(android.content.ClipData.newPlainText("쉼표 기록", json.getText()));
                    Toast.makeText(c, "기록 JSON을 복사했어요", Toast.LENGTH_SHORT).show();
                }),
                Ui.button(c, "붙여넣기", false, v -> {
                    if (clip.hasPrimaryClip() && clip.getPrimaryClip().getItemCount() > 0) {
                        json.setText(clip.getPrimaryClip().getItemAt(0).coerceToText(c));
                        Toast.makeText(c, "붙여 넣었어요. [JSON 적용]을 눌러야 바뀌어요", Toast.LENGTH_SHORT).show();
                    }
                })), Ui.Space.ITEM);
        Ui.stack(card, Ui.button(c, "JSON 적용 (기록 전체 바꾸기)", false, v -> {
            try {
                JSONArray in = new JSONArray(json.getText().toString());
                List<Record> list = new ArrayList<>();
                for (int i = 0; i < in.length(); i++) list.add(Store.recordFromJson(in.getJSONObject(i)));
                store.replaceRecords(list);
                Toast.makeText(c, "기록 " + list.size() + "건으로 바꿨어요", Toast.LENGTH_SHORT).show();
                onSaved.run();
            } catch (Exception e) {
                Toast.makeText(c, "JSON이 올바르지 않아요: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }), Ui.Space.ITEM);
        return card;
    }
}
