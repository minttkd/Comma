package com.shimpyo.app;

import android.content.Context;
import android.graphics.Color;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.shimpyo.app.core.BudgetEngine;
import com.shimpyo.app.core.Enums.TargetApp;
import com.shimpyo.app.core.Money;
import com.shimpyo.app.core.Record;
import com.shimpyo.app.core.Settings;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 리포트(S10): 이번 급여일 주기에
 * 1) 어느 카테고리에 많이 썼는지 (원형표 + 목록)
 * 2) 다음 날 "후회돼요"를 누른 결제와 그 카테고리
 * 3) 앞으로 줄이고 싶은 결제 (사용자가 고르고, 고른 것은 저장)
 */
final class ReportViews {
    private ReportViews() {}

    /**
     * 지출 카테고리. 색은 카테고리에 붙는다 (순위가 바뀌어도 같은 색).
     * 색 묶음은 색각 이상 대비 · 서로 구분 검사를 통과한 값 (노랑은 대비가 낮아 목록에 이름 · 금액을 함께 쓴다).
     */
    enum Category {
        DELIVERY("배달 음식", "#1F8A5E"),
        FASHION("패션", "#3D8BD9"),
        LIVING("생활용품", "#E3A12F"),
        GROCERY("식료품", "#D9577A"),
        DINING("외식", "#8C7BD6"),
        OTHER("기타", "#B5BCB7");

        final String label;
        final int color;

        Category(String label, String hex) {
            this.label = label;
            this.color = Color.parseColor(hex);
        }

        static Category of(Record r) {
            if (r.app == TargetApp.BAEMIN) return DELIVERY;
            if (r.app == TargetApp.MUSINSA) return FASHION;
            if (r.app == TargetApp.COUPANG) return r.isFood || r.food > 0 ? GROCERY : LIVING;
            if (r.title != null && r.title.contains("외식")) return DINING;
            return OTHER;
        }

        static Category byLabel(String l) {
            for (Category c : values()) if (c.label.equals(l)) return c;
            if ("옷 · 패션".equals(l)) return FASHION; // 예전 이름으로 저장된 결심
            return null;
        }
    }

    static final String LATE_NIGHT = "야식";

    // ================================================================== 데이터

    static final class Data {
        final Map<Category, Long> sums = new EnumMap<>(Category.class);
        long total;
        /** 다음 날 후회돼요를 누른 결제, 최근 순. */
        final List<Record> regretted = new ArrayList<>();
        final Map<Category, Integer> regretCount = new EnumMap<>(Category.class);
        final Map<Category, Long> regretSum = new EnumMap<>(Category.class);
        long lateSum;
        int lateCount;

        /** 이 데이터의 급여 주기 [시작, 끝) 와 이름("10월" = 시작한 달). */
        LocalDate[] cycle;
        String monthLabel;

        /** 이번 주기(진행 중). */
        static Data of(Settings s, List<Record> records, long now, ZoneId zone) {
            return of(s, records, cycleAt(s, Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), 0), zone);
        }

        static Data of(Settings s, List<Record> records, LocalDate[] cycle, ZoneId zone) {
            Data d = new Data();
            d.cycle = cycle;
            d.monthLabel = cycle[0].getMonthValue() + "월";
            for (Record r : records) {
                LocalDate day = Instant.ofEpochMilli(r.ts).atZone(zone).toLocalDate();
                if (day.isBefore(cycle[0]) || !day.isBefore(cycle[1])) continue;
                if (!r.outcome.spend) continue;
                Category c = Category.of(r);
                d.sums.put(c, d.sums.getOrDefault(c, 0L) + r.amount);
                d.total += r.amount;
                if (r.lateNight && r.app == TargetApp.BAEMIN) { d.lateCount++; d.lateSum += r.amount; }
                if (r.review != null && r.review.contains("후회")) {
                    d.regretted.add(r);
                    d.regretCount.put(c, d.regretCount.getOrDefault(c, 0) + 1);
                    d.regretSum.put(c, d.regretSum.getOrDefault(c, 0L) + r.amount);
                }
            }
            Collections.sort(d.regretted, (a, b) -> Long.compare(b.ts, a.ts));
            return d;
        }

        /** 많이 쓴 순서 (0원 카테고리는 뺀다). 기타는 금액과 상관없이 맨 뒤. */
        List<Category> ranked() {
            List<Category> l = new ArrayList<>(sums.keySet());
            Collections.sort(l, (a, b) -> {
                if ((a == Category.OTHER) != (b == Category.OTHER)) return a == Category.OTHER ? 1 : -1;
                return Long.compare(sums.get(b), sums.get(a));
            });
            return l;
        }

        int percent(Category c) {
            return total == 0 ? 0 : (int) Math.round(100.0 * sums.getOrDefault(c, 0L) / total);
        }
    }

    /**
     * offset번째 급여 주기: 0 = 이번(진행 중), -1 = 지난달, -2 = 지지난달 …
     * 급여일 주기는 한 달씩, 테스트용 시작일 지정 주기는 30일씩 거슬러 간다 (BudgetEngine.cycle과 같은 규칙).
     */
    static LocalDate[] cycleAt(Settings s, LocalDate today, int offset) {
        LocalDate[] c = BudgetEngine.cycle(s, today);
        for (int i = 0; i < -offset; i++) {
            LocalDate start = s.cycleStartOverride >= 0 ? c[0].minusDays(30) : c[0].minusMonths(1);
            c = new LocalDate[]{start, c[0]};
        }
        return c;
    }

    /** 리포트를 처음 열 때 보여 줄 주기: 지난달에 쓴 기록이 있으면 지난달, 없으면(첫 달) 이번 달. */
    static int defaultOffset(Settings s, List<Record> records, LocalDate today, ZoneId zone) {
        Data prev = Data.of(s, records, cycleAt(s, today, -1), zone);
        return prev.total > 0 || !prev.regretted.isEmpty() ? -1 : 0;
    }

    /** 이 주기보다 앞선 기록이 있으면 더 거슬러 볼 수 있다. */
    static boolean hasEarlier(List<Record> records, LocalDate[] cycle, ZoneId zone) {
        for (Record r : records) {
            if (Instant.ofEpochMilli(r.ts).atZone(zone).toLocalDate().isBefore(cycle[0])) return true;
        }
        return false;
    }

    // ================================================================== 화면

    static void build(Context c, LinearLayout out, Store store, Data d, ZoneId zone) {
        Ui.stack(out, categoryCard(c, d), Ui.Space.BLOCK);
        Ui.stack(out, regretCard(c, d, zone), Ui.Space.BLOCK);
        View rc = reduceCard(c, store, d, zone);
        if (rc != null) Ui.stack(out, rc, Ui.Space.BLOCK);
    }

    /** 1) 카테고리별 지출: 원형표 + "전체" + 카테고리 줄 (점 · 이름 · 비율 · 금액). */
    private static View categoryCard(Context c, Data d) {
        LinearLayout card = Ui.card(c);
        card.addView(Ui.caption(c, "어디에 많이 썼나요"));
        List<Category> ranked = d.ranked();
        if (ranked.isEmpty()) {
            Ui.stack(card, Ui.emptyState(c, "이 달 결제가 쌓이면 카테고리별로 보여 드려요."), Ui.Space.ITEM);
            return card;
        }
        // 원형표 조각은 카테고리 순서(고정)로 그리고, 목록은 많이 쓴 순서로 둔다.
        Category[] all = Category.values();
        long[] vals = new long[all.length];
        int[] cols = new int[all.length];
        for (int i = 0; i < all.length; i++) {
            vals[i] = d.sums.getOrDefault(all[i], 0L);
            cols[i] = all[i].color;
        }
        // 가운데: 가장 많이 쓴 카테고리. 기타(분류 안 된 계좌 지출)가 가장 크면 카테고리 대신 그달 전체 지출.
        Category largest = ranked.get(0);
        for (Category cat : ranked) if (d.sums.get(cat) > d.sums.get(largest)) largest = cat;
        DonutChart chart = largest == Category.OTHER
                ? new DonutChart(c, vals, cols, d.monthLabel + " 지출", null, Money.won(d.total))
                : new DonutChart(c, vals, cols, "가장 많이 쓴 곳", largest.label, d.percent(largest) + "%");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 200), Ui.dp(c, 200));
        lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        lp.topMargin = Ui.dp(c, Ui.Space.WIDE);
        card.addView(chart, lp);

        LinearLayout totalRow = Ui.h(c);
        totalRow.addView(Ui.text(c, "전체", Ui.Font.SMALL, Ui.MUTED, Ui.REGULAR), Ui.weight1());
        totalRow.addView(Ui.text(c, Money.won(d.total), Ui.Font.SMALL, Ui.MUTED, Ui.REGULAR));
        Ui.stack(card, totalRow, Ui.Space.WIDE);
        Ui.stack(card, Ui.divider(c), Ui.Space.ITEM);
        for (Category cat : ranked) {
            Ui.stack(card, categoryRow(c, cat.color, cat.label, d.percent(cat) + "%", Money.won(d.sums.get(cat))), Ui.Space.ROW);
        }
        return card;
    }

    /** 점 · 이름 · 회색 비율 · 오른쪽 굵은 금액. 글자는 글자 색, 점만 카테고리 색. */
    private static LinearLayout categoryRow(Context c, int color, String name, String pct, String amount) {
        LinearLayout r = Ui.h(c);
        r.setGravity(android.view.Gravity.CENTER_VERTICAL);
        View dot = new View(c);
        dot.setBackground(Ui.circle(color));
        r.addView(dot, Ui.square(c, Ui.Size.LIST_DOT + 2));
        TextView n = Ui.text(c, name, Ui.Font.BODY, Ui.TEXT, Ui.MEDIUM);
        LinearLayout.LayoutParams nl = Ui.wrap();
        nl.leftMargin = Ui.dp(c, Ui.Space.ROW);
        r.addView(n, nl);
        TextView p = Ui.text(c, pct, Ui.Font.BODY, Ui.SUBTLE, Ui.REGULAR);
        LinearLayout.LayoutParams pl = Ui.weight1();
        pl.leftMargin = Ui.dp(c, Ui.Space.TIGHT);
        r.addView(p, pl);
        r.addView(Ui.text(c, amount, Ui.Font.BODY, Ui.TEXT, Ui.BOLD));
        return r;
    }

    /** 2) 후회한 결제: 카테고리 요약 태그 + 결제 줄. */
    private static View regretCard(Context c, Data d, ZoneId zone) {
        LinearLayout card = Ui.card(c);
        card.addView(Ui.caption(c, "다음 날 후회한 결제"));
        if (d.regretted.isEmpty()) {
            Ui.stack(card, Ui.bodySmall(c, "다음 날 '후회돼요'를 누른 결제가 여기 남아요."), Ui.Space.ITEM);
            return card;
        }
        List<Category> cats = new ArrayList<>(d.regretCount.keySet());
        Collections.sort(cats, (a, b) -> Long.compare(d.regretSum.get(b), d.regretSum.get(a)));
        Category worst = cats.get(0);
        Ui.stack(card, Ui.text(c, worst.label + "에서 후회가 가장 많았어요", Ui.Font.HEADING, Ui.TEXT, Ui.BOLD), Ui.Space.ITEM);
        FlowLayout tags = Ui.tagFlow(c);
        for (Category cat : cats) {
            tags.addView(Ui.smallTag(c, cat.label + " " + d.regretCount.get(cat) + "건 · " + Money.won(d.regretSum.get(cat)), Ui.Tone.DANGER));
        }
        Ui.stack(card, tags, Ui.Space.ITEM);
        for (Record r : d.regretted) {
            LocalDate day = Instant.ofEpochMilli(r.ts).atZone(zone).toLocalDate();
            String sub = day.getMonthValue() + "/" + day.getDayOfMonth()
                    + (r.chip != null && !r.chip.isEmpty() ? " · \"" + r.chip + "\"" : "");
            LinearLayout row = Ui.listRow(c, AppIcons.icon(c, r.app, Ui.Size.APP_ICON), r.title, sub, Money.won(r.amount), null);
            Ui.stack(card, row, Ui.Space.STACK);
        }
        return card;
    }

    /**
     * 3) 줄이기로 한 결제 — 그 결심이 적용된 달을 볼 때만, 그달의 진행을 보여 준다.
     * (고르기 · 제출은 새 급여 주기에 처음 접속할 때 뜨는 팝업에서 한다: MainActivity.showReducePopup)
     */
    private static View reduceCard(Context c, Store store, Data d, ZoneId zone) {
        Settings s = store.settings();
        if (Reduce.goals(s).isEmpty() || s.reduceBasisStart < 0) return null;
        LocalDate today = LocalDate.now(zone);
        LocalDate goalStart = null; // 기준 달 바로 다음 주기 = 결심을 지키는 달
        for (int off = -1; off >= -36; off--) {
            if (cycleAt(s, today, off)[0].toEpochDay() == s.reduceBasisStart) { goalStart = cycleAt(s, today, off + 1)[0]; break; }
        }
        if (goalStart == null || !goalStart.equals(d.cycle[0])) return null;
        boolean current = goalStart.equals(cycleAt(s, today, 0)[0]);
        LinearLayout box = Ui.tintBox(c, Ui.BRAND_LIGHT, Ui.Pad.CARD, Ui.Pad.CARD);
        box.addView(Ui.text(c, current ? "이번 달은" : d.monthLabel + "은", Ui.Font.CAPTION, Ui.GREEN, Ui.BOLD));
        Ui.stack(box, Ui.text(c, "줄이기로 한 결제", Ui.Font.TITLE, Ui.TEXT, Ui.BOLD), Ui.Space.ITEM);
        Ui.stack(box, goalRows(c, s, d, current ? "이번 달" : d.monthLabel), Ui.Space.BLOCK);
        return box;
    }

    /**
     * 새 급여 주기 팝업 안의 고르기: 지난달(d)에 어디에 얼마를 썼는지 줄마다 보여 주고,
     * 사용자가 보고 줄이고 싶은 곳을 눌러 고른 뒤 [제출하기]. onSubmit에 고른 이름들을 넘긴다.
     */
    /** 줄일 결제로 고를 수 있는 곳: 쉼표가 결제 직전에 감지하는 앱(배민 · 무신사 · 쿠팡)의 카테고리. */
    static final java.util.EnumSet<Category> PICKABLE = java.util.EnumSet.of(Category.DELIVERY, Category.FASHION, Category.GROCERY, Category.LIVING);

    /** 색을 흰색 쪽으로 t만큼 옅게. */
    static int tint(int color, float t) {
        int r = android.graphics.Color.red(color), g = android.graphics.Color.green(color), b = android.graphics.Color.blue(color);
        return android.graphics.Color.rgb((int) (r + (255 - r) * t), (int) (g + (255 - g) * t), (int) (b + (255 - b) * t));
    }

    static int categoryPicture(Category cat) {
        switch (cat) {
            case DELIVERY: return Ui.CategoryDrawable.DELIVERY;
            case FASHION: return Ui.CategoryDrawable.FASHION;
            case GROCERY: return Ui.CategoryDrawable.GROCERY;
            case LIVING: return Ui.CategoryDrawable.LIVING;
            default: return Ui.CategoryDrawable.DINING;
        }
    }

    static View reducePicker(Context c, Data d, java.util.function.Consumer<Set<String>> onSubmit) {
        LinearLayout box = Ui.v(c);
        LinearLayout head = Ui.h(c);
        head.addView(Ui.text(c, d.monthLabel + "에 쓴 돈", Ui.Font.SMALL, Ui.MUTED, Ui.REGULAR), Ui.weight1());
        head.addView(Ui.text(c, "전체 " + Money.won(d.total), Ui.Font.SMALL, Ui.MUTED, Ui.REGULAR));
        box.addView(head, Ui.fillW());
        Set<String> chosen = new LinkedHashSet<>();
        TextView submit = Ui.button(c, "제출하기", true, null);
        submit.setEnabled(false);
        submit.setAlpha(0.4f);
        long picked = 0;
        for (Category cat : d.ranked()) {
            // MVP: 결제 직전 질문까지 이어지는 곳(배민 · 무신사 · 쿠팡)만 고를 수 있다
            if (!PICKABLE.contains(cat)) continue;
            picked += d.sums.getOrDefault(cat, 0L);
            int regret = d.regretCount.getOrDefault(cat, 0);
            LinearLayout row = Ui.h(c);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            Ui.pad(row, c, 12, 10, 12, 10);
            TextView check = new TextView(c);
            check.setGravity(android.view.Gravity.CENTER);
            check.setTextSize(13);
            check.setTypeface(null, android.graphics.Typeface.BOLD);
            row.addView(check, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
            // 두 줄: [● 이름 ······ 금액] / [비율 · 후회 n건]
            // 카테고리 그림 (색 점 대신): 옅은 카테고리 색 바탕 위 작은 그림
            View pic = Ui.iconBadge(c, new Ui.CategoryDrawable(categoryPicture(cat)), tint(cat.color, 0.86f), 34);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(Ui.dp(c, 34), Ui.dp(c, 34));
            pl.leftMargin = Ui.dp(c, 10);
            row.addView(pic, pl);
            LinearLayout info = Ui.v(c);
            LinearLayout l1 = Ui.h(c);
            l1.setGravity(android.view.Gravity.CENTER_VERTICAL);
            l1.addView(Ui.text(c, cat.label, Ui.Font.BODY, Ui.TEXT, Ui.MEDIUM), Ui.weight1());
            l1.addView(Ui.text(c, Money.won(d.sums.get(cat)), Ui.Font.BODY, Ui.TEXT, Ui.BOLD));
            info.addView(l1, Ui.fillW());
            LinearLayout l2 = Ui.h(c);
            l2.addView(Ui.text(c, d.monthLabel + " 지출의 " + d.percent(cat) + "%", Ui.Font.CAPTION, Ui.MUTED, Ui.REGULAR));
            if (regret > 0) Ui.inline(l2, Ui.text(c, "후회 " + regret + "건", Ui.Font.CAPTION, Ui.RED, Ui.MEDIUM), Ui.Space.ITEM);
            Ui.stack(info, l2, Ui.Space.TEXT);
            LinearLayout.LayoutParams il = Ui.weight1();
            il.leftMargin = Ui.dp(c, 10);
            row.addView(info, il);
            Runnable paint = () -> {
                boolean on = chosen.contains(cat.label);
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setCornerRadius(Ui.dp(c, 12));
                bg.setColor(on ? Ui.BRAND_LIGHT : Ui.WHITE);
                bg.setStroke(Ui.dp(c, on ? 2 : 1), on ? Ui.GREEN : Ui.LINE);
                row.setBackground(bg);
                android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
                dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                dot.setColor(on ? Ui.GREEN : Ui.WHITE);
                dot.setStroke(Ui.dp(c, 1.5f), on ? Ui.GREEN : Ui.LINE);
                check.setBackground(dot);
                check.setText(on ? "✓" : "");
                check.setTextColor(Ui.WHITE);
            };
            paint.run();
            row.setOnClickListener(v -> {
                if (!chosen.remove(cat.label)) chosen.add(cat.label);
                paint.run();
                submit.setEnabled(!chosen.isEmpty());
                submit.animate().alpha(chosen.isEmpty() ? 0.4f : 1f).setDuration(160).start();
            });
            Ui.stack(box, row, Ui.Space.ITEM);
        }
        // 나머지(외식 · 분류 안 된 계좌 지출)는 고를 수 없게 한 줄로만
        long rest = d.total - picked;
        if (rest > 0) {
            LinearLayout r = Ui.h(c);
            Ui.pad(r, c, 14, 6, 14, 2);
            r.addView(Ui.text(c, "그 밖의 계좌 지출", Ui.Font.SMALL, Ui.MUTED, Ui.REGULAR), Ui.weight1());
            r.addView(Ui.text(c, Money.won(rest), Ui.Font.SMALL, Ui.MUTED, Ui.REGULAR));
            Ui.stack(box, r, Ui.Space.ITEM);
        }
        submit.setOnClickListener(v -> { if (!chosen.isEmpty()) onSubmit.accept(new LinkedHashSet<>(chosen)); });
        Ui.stack(box, submit, Ui.Space.BLOCK);
        return box;
    }

    /** 흰 상자: 결심마다 "기준 달 ○원 → 이 달 ○원" + 막대 (기준 달 금액 대비). */
    private static View goalRows(Context c, Settings s, Data d, String nowName) {
        String month = s.reduceMonth == null || s.reduceMonth.isEmpty() ? "지난달" : s.reduceMonth;
        LinearLayout list = Ui.v(c);
        list.setBackground(Ui.round(c, Ui.WHITE, Ui.Radius.INPUT));
        Ui.pad(list, c, Ui.Pad.BOX_H, Ui.Pad.BOX_V);
        list.addView(Ui.text(c, month + "에 쓴 돈 → " + nowName, Ui.Font.CAPTION, Ui.MUTED, Ui.REGULAR));
        for (Reduce.Goal g : Reduce.goals(s)) {
            long sum; int cnt = 0;
            if (g.lateNight()) { sum = d.lateSum; cnt = d.lateCount; }
            else { Category cat = Category.byLabel(g.label); sum = cat == null ? 0 : d.sums.getOrDefault(cat, 0L); }
            String before = g.lateNight() ? g.lastCount + "번 · " + Money.won(g.lastSum) : Money.won(g.lastSum);
            String now = g.lateNight() ? cnt + "번 · " + Money.won(sum) : Money.won(sum);
            Ui.stack(list, Ui.kv(c, g.label, before + " → " + now, false), Ui.Space.ITEM);
            float ratio = g.lastSum <= 0 ? (sum > 0 ? 1f : 0f) : Math.min(1f, sum / (float) g.lastSum);
            Ui.stack(list, Ui.bar(c, ratio, sum > g.lastSum ? Ui.RED : Ui.GREEN, Ui.BRAND_LIGHT), Ui.Space.TEXT);
        }
        return list;
    }

    private static void fillSummary(Context c, LinearLayout summary, Set<String> chosen, Data d) {
        summary.removeAllViews();
        if (chosen.isEmpty()) return;
        LinearLayout list = Ui.v(c);
        list.setBackground(Ui.round(c, Ui.BRAND_LIGHT, Ui.Radius.INPUT));
        Ui.pad(list, c, Ui.Pad.BOX_H, Ui.Pad.BOX_V);
        list.addView(Ui.text(c, "줄이기로 한 결제 · " + d.monthLabel + "에 쓴 돈", Ui.Font.CAPTION, Ui.MUTED, Ui.REGULAR));
        for (String o : chosen) {
            long sum;
            if (LATE_NIGHT.equals(o)) sum = d.lateSum;
            else {
                Category cat = Category.byLabel(o);
                sum = cat == null ? 0 : d.sums.getOrDefault(cat, 0L);
            }
            String right = LATE_NIGHT.equals(o) ? d.lateCount + "번 · " + Money.won(sum) : Money.won(sum);
            Ui.stack(list, Ui.kv(c, o, right, false), Ui.Space.ITEM);
        }
        summary.addView(list, Ui.fillW());
    }
}
