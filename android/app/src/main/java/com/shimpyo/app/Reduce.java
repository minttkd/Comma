package com.shimpyo.app;

import com.shimpyo.app.core.Enums.TargetApp;
import com.shimpyo.app.core.Money;
import com.shimpyo.app.core.QuestionTemplates;
import com.shimpyo.app.core.Record;
import com.shimpyo.app.core.Settings;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * "앞으로 줄이고 싶은 결제": 돌아보기에서 지난달을 보고 한 달에 한 번 골라 제출한 결심.
 * 제출할 때 지난달에 쓴 돈을 기준(basis)으로 함께 남겨 두고, 이번 달 결제 질문 · 홈 말풍선에서 다시 꺼낸다.
 *
 * 저장(Settings): reduceTargets = 고른 이름들, reduceBasisStart = 기준 달(급여 주기) 시작일,
 * reduceBasis = "이름:금액:횟수|…", reduceMonth = 기준 달 이름("10월").
 */
final class Reduce {
    private Reduce() {}

    static final class Goal {
        final String label;
        final long lastSum;
        final int lastCount;

        Goal(String label, long lastSum, int lastCount) {
            this.label = label;
            this.lastSum = lastSum;
            this.lastCount = lastCount;
        }

        boolean lateNight() {
            return ReportViews.LATE_NIGHT.equals(label);
        }
    }

    /** 제출한 결심들 (없으면 빈 목록). */
    static List<Goal> goals(Settings s) {
        List<Goal> l = new ArrayList<>();
        if (s.reduceBasis == null || s.reduceBasis.isEmpty()) return l;
        for (String part : s.reduceBasis.split("\\|")) {
            String[] f = part.split(":");
            if (f.length < 1 || f[0].trim().isEmpty()) continue;
            long sum = f.length > 1 ? parseLong(f[1]) : 0;
            int cnt = f.length > 2 ? (int) parseLong(f[2]) : 0;
            l.add(new Goal(f[0].trim(), sum, cnt));
        }
        return l;
    }

    private static long parseLong(String v) {
        try { return Long.parseLong(v.trim()); } catch (Exception e) { return 0; }
    }

    /** 이 달(급여 주기)을 보고 이미 제출했는지. */
    static boolean submittedFor(Settings s, LocalDate cycleStart) {
        return s.reduceBasisStart >= 0 && s.reduceBasisStart == cycleStart.toEpochDay() && !goals(s).isEmpty();
    }

    /** 지난달(d)을 보고 고른 것을 제출한다. 기준 금액은 그달에 쓴 돈. */
    static void submit(Settings s, Collection<String> labels, ReportViews.Data d) {
        StringBuilder b = new StringBuilder();
        for (String l : labels) {
            if (b.length() > 0) b.append('|');
            long sum;
            int cnt = 0;
            if (ReportViews.LATE_NIGHT.equals(l)) { sum = d.lateSum; cnt = d.lateCount; }
            else {
                ReportViews.Category c = ReportViews.Category.byLabel(l);
                sum = c == null ? 0 : d.sums.getOrDefault(c, 0L);
            }
            b.append(l.replace(":", " ").replace("|", " ")).append(':').append(sum).append(':').append(cnt);
        }
        s.reduceBasis = b.toString();
        s.setReduceTargets(new ArrayList<>(labels));
        s.reduceBasisStart = d.cycle[0].toEpochDay();
        s.reduceMonth = d.monthLabel;
    }

    /** 결심이 이번 달에 적용되는지: 바로 지난달을 보고 제출한 것만 (더 오래된 결심은 다음 돌아보기 때 새로 고른다). */
    static boolean active(Settings s, LocalDate today) {
        if (goals(s).isEmpty() || s.reduceBasisStart < 0) return false;
        return ReportViews.cycleAt(s, today, -1)[0].toEpochDay() == s.reduceBasisStart;
    }

    /** 이번 달(진행 중) 지금까지 그 결제에 쓴 돈 [금액, 횟수]. */
    static long[] thisMonth(Settings s, List<Record> recs, Goal g, long now, ZoneId zone) {
        ReportViews.Data cur = ReportViews.Data.of(s, recs, now, zone);
        if (g.lateNight()) return new long[]{cur.lateSum, cur.lateCount};
        ReportViews.Category c = ReportViews.Category.byLabel(g.label);
        return new long[]{c == null ? 0 : cur.sums.getOrDefault(c, 0L), 0};
    }

    /** 지금 결제가 어느 결심에 해당하는지 (야식이 먼저). 없으면 null. */
    static Goal matchFor(Settings s, TargetApp app, boolean isFood, boolean lateHour, LocalDate today) {
        if (!active(s, today)) return null;
        String cat;
        switch (app) {
            case BAEMIN: cat = ReportViews.Category.DELIVERY.label; break;
            case MUSINSA: cat = ReportViews.Category.FASHION.label; break;
            case COUPANG: cat = isFood ? ReportViews.Category.GROCERY.label : ReportViews.Category.LIVING.label; break;
            default: cat = null;
        }
        Goal hit = null;
        for (Goal g : goals(s)) {
            if (g.lateNight() && lateHour && app == TargetApp.BAEMIN) return g;
            if (hit == null && g.label.equals(cat)) hit = g;
        }
        return hit;
    }

    /** 질문 템플릿에 넘길 결심 정보를 채운다. */
    static void fill(QuestionTemplates.History h, Settings s, Goal g, long[] cur) {
        h.reduceLabel = g.label;
        h.reduceMonth = s.reduceMonth == null || s.reduceMonth.isEmpty() ? "지난달" : s.reduceMonth;
        h.reduceLastSum = g.lastSum;
        h.reduceLastCount = g.lastCount;
        h.reduceThisSum = cur[0];
        h.reduceThisCount = (int) cur[1];
    }

    /** 홈 말풍선 한마디: "줄이기로 한 배달 음식 지출,\n이번 달 24,000원 썼어요 (10월 79,000원)". */
    static String bubbleLine(Settings s, Goal g, long[] cur) {
        String month = s.reduceMonth == null || s.reduceMonth.isEmpty() ? "지난달" : s.reduceMonth;
        String now = g.lateNight() ? cur[1] + "번 · " + Money.won(cur[0]) : Money.won(cur[0]);
        String before = g.lateNight() ? g.lastCount + "번 · " + Money.won(g.lastSum) : Money.won(g.lastSum);
        if (cur[0] == 0) return "줄이기로 한 " + g.label + " 지출,\n이번 달은 아직 0원이에요! (" + month + " " + before + ")";
        return "줄이기로 한 " + g.label + " 지출,\n이번 달 " + now + " 썼어요 (" + month + " " + before + ")";
    }
}
